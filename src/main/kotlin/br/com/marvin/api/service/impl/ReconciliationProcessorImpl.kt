package br.com.marvin.api.service.impl

import br.com.marvin.api.config.ReconciliationProperties
import br.com.marvin.api.domain.event.ReconciliationCompletedEvent
import br.com.marvin.api.domain.model.CsvRow
import br.com.marvin.api.domain.model.ProcessorResult
import br.com.marvin.api.domain.model.ReconciliationRun
import br.com.marvin.api.domain.model.ReconciliationStatistics
import br.com.marvin.api.domain.model.SettlementRecord
import br.com.marvin.api.repository.InternalTransactionRepository
import br.com.marvin.api.repository.ReconciliationResultRepository
import br.com.marvin.api.repository.ReconciliationRowErrorRepository
import br.com.marvin.api.repository.ReconciliationRunRepository
import br.com.marvin.api.service.CsvSettlementReader
import br.com.marvin.api.service.ReconciliationEventPublisher
import br.com.marvin.api.service.ReconciliationProcessor
import br.com.marvin.api.service.TransactionClassifier
import br.com.marvin.api.utils.elapsedMillisSince
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionTemplate
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.util.UUID

@Service
class ReconciliationProcessorImpl(
    private val csvReader: CsvSettlementReader,
    private val classifier: TransactionClassifier,
    private val runRepository: ReconciliationRunRepository,
    private val resultRepository: ReconciliationResultRepository,
    private val rowErrorRepository: ReconciliationRowErrorRepository,
    private val internalTransactionRepository: InternalTransactionRepository,
    private val eventPublisher: ReconciliationEventPublisher,
    private val transactionTemplate: TransactionTemplate,
    private val properties: ReconciliationProperties,
    private val clock: Clock,
) : ReconciliationProcessor {

    private val log = LoggerFactory.getLogger(javaClass)

    override fun process(runId: UUID, file: Path) {
        val startedAt = System.nanoTime()
        try {
            val run = runRepository.findById(runId) ?: error("run $runId not found")
            runRepository.markStarted(runId, clock.instant())
            log.info("Run {} started: file='{}' referenceDate={}", runId, run.fileName, run.referenceDate)

            val counters = processFile(runId, file)
            val unreconciledInternal = transactionTemplate.execute {
                resultRepository.insertUnreconciledInternal(runId, run.window)
            }
            log.debug("Run {}: {} internal transactions in the window had no processor match", runId, unreconciledInternal)

            val duplicateRows = resultRepository.sumDuplicateCount(runId)
            runRepository.markCompleted(runId, clock.instant(), counters.totalRows, counters.invalidRows, duplicateRows)
            warnAboutFileQuality(runId, counters, duplicateRows)

            val statistics = ReconciliationStatistics.from(resultRepository.categoryTotals(runId), properties.alertThresholdPercent)
            log.info(
                "Run {} completed in {} ms: lines={} transactions={} discrepancy={}% counts={}",
                runId, elapsedMillisSince(startedAt), counters.totalRows, statistics.totalTransactions,
                statistics.discrepancyPercentage, statistics.categories.associate { it.category to it.count },
            )
            publish(runRepository.findById(runId) ?: run, statistics)
        } catch (e: Exception) {
            log.error("Run {} failed after {} ms", runId, elapsedMillisSince(startedAt), e)
            markFailed(runId, e)
        } finally {
            Files.deleteIfExists(file)
        }
    }

    private class Counters(var totalRows: Int = 0, var invalidRows: Int = 0, var chunks: Int = 0)

    private fun processFile(runId: UUID, file: Path): Counters {
        val counters = Counters()
        Files.newInputStream(file).use { input ->
            csvReader.read(input) { rows ->
                rows.chunked(properties.chunkSize).forEach { chunk ->
                    val chunkStartedAt = System.nanoTime()
                    counters.chunks++
                    counters.totalRows += chunk.size
                    val invalid = chunk.filterIsInstance<CsvRow.Invalid>()
                    counters.invalidRows += invalid.size
                    invalid.forEach { log.debug("Run {}: line {} rejected: {}", runId, it.lineNumber, it.message) }

                    val valid = chunk.filterIsInstance<CsvRow.Valid>().map { it.record }
                    val results = classifyChunk(valid)
                    transactionTemplate.executeWithoutResult {
                        resultRepository.insertProcessorResults(runId, results)
                        rowErrorRepository.insertAll(runId, invalid)
                    }
                    log.debug(
                        "Run {}: chunk {} processed ({} lines, {} distinct ids, {} matched internally, {} invalid) in {} ms",
                        runId, counters.chunks, chunk.size, results.size, results.count { it.internal != null },
                        invalid.size, elapsedMillisSince(chunkStartedAt),
                    )
                }
            }
        }
        return counters
    }

    private fun classifyChunk(records: List<SettlementRecord>): List<ProcessorResult> {
        val byId = records.groupBy { it.transactionId }
        val internals = internalTransactionRepository.findByIds(byId.keys)
        return byId.values.map { occurrences ->
            val first = occurrences.first()
            val internal = internals[first.transactionId]
            val classification = classifier.classify(first, internal)
            log.trace("Transaction {} classified as {} ({})", first.transactionId, classification.category, classification.reason)
            ProcessorResult(
                record = first,
                internal = internal,
                classification = classification,
                duplicateCount = occurrences.size - 1,
                duplicateConflict = occurrences.any { it.amount.compareTo(first.amount) != 0 || it.status != first.status },
            )
        }
    }

    private fun warnAboutFileQuality(runId: UUID, counters: Counters, duplicateRows: Int) {
        if (counters.invalidRows > 0) {
            log.warn("Run {}: {} of {} lines were invalid and skipped", runId, counters.invalidRows, counters.totalRows)
        }
        if (duplicateRows > 0) {
            log.warn("Run {}: processor file had {} duplicated lines", runId, duplicateRows)
        }
    }

    private fun publish(run: ReconciliationRun, statistics: ReconciliationStatistics) {
        runCatching {
            eventPublisher.publish(
                ReconciliationCompletedEvent(
                    runId = run.id,
                    referenceDate = run.referenceDate,
                    fileName = run.fileName,
                    finishedAt = run.finishedAt ?: clock.instant(),
                    totalTransactions = statistics.totalTransactions,
                    countsByCategory = statistics.categories.associate { it.category to it.count },
                    discrepancyPercentage = statistics.discrepancyPercentage,
                    alertThresholdPercentage = statistics.alertThresholdPercentage,
                    alertTriggered = statistics.alertTriggered,
                ),
            )
        }.onFailure { log.error("Could not publish completion event for run {}", run.id, it) }
    }

    private fun markFailed(runId: UUID, error: Exception) {
        runCatching {
            runRepository.markFailed(runId, clock.instant(), error.message ?: error.javaClass.simpleName)
        }.onFailure { log.error("Could not mark run {} as FAILED", runId, it) }
    }
}
