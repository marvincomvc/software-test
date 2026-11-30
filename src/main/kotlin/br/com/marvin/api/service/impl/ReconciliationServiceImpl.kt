package br.com.marvin.api.service.impl

import br.com.marvin.api.config.ReconciliationProperties
import br.com.marvin.api.domain.enums.ReconciliationCategory
import br.com.marvin.api.domain.enums.RunStatus
import br.com.marvin.api.domain.exception.InvalidPaginationException
import br.com.marvin.api.domain.exception.InvalidSettlementFileException
import br.com.marvin.api.domain.exception.ReconciliationBusyException
import br.com.marvin.api.domain.exception.RunNotCompletedException
import br.com.marvin.api.domain.exception.RunNotFoundException
import br.com.marvin.api.domain.model.MerchantCategoryCount
import br.com.marvin.api.domain.model.PageResult
import br.com.marvin.api.domain.model.ReconciliationResult
import br.com.marvin.api.domain.model.ReconciliationRun
import br.com.marvin.api.domain.model.ReconciliationStatistics
import br.com.marvin.api.domain.model.ReconciliationWindow
import br.com.marvin.api.domain.model.RunStatistics
import br.com.marvin.api.repository.ReconciliationResultRepository
import br.com.marvin.api.repository.ReconciliationRunRepository
import br.com.marvin.api.service.CsvSettlementReader
import br.com.marvin.api.service.ReconciliationProcessor
import br.com.marvin.api.service.ReconciliationService
import br.com.marvin.api.service.ReferenceDateValidator
import br.com.marvin.api.utils.copyToTempFileWithSha256
import org.slf4j.LoggerFactory
import org.springframework.core.task.TaskExecutor
import org.springframework.core.task.TaskRejectedException
import org.springframework.stereotype.Service
import java.io.InputStream
import java.nio.file.Files
import java.time.Clock
import java.util.UUID

@Service
class ReconciliationServiceImpl(
    private val referenceDateValidator: ReferenceDateValidator,
    private val csvReader: CsvSettlementReader,
    private val processor: ReconciliationProcessor,
    private val runRepository: ReconciliationRunRepository,
    private val resultRepository: ReconciliationResultRepository,
    private val reconciliationExecutor: TaskExecutor,
    private val properties: ReconciliationProperties,
    private val clock: Clock,
) : ReconciliationService {

    private val log = LoggerFactory.getLogger(javaClass)

    override fun startRun(fileName: String, content: InputStream, rawReferenceDate: String?): ReconciliationRun {
        val referenceDate = referenceDateValidator.validate(rawReferenceDate)
        val (file, fileSize, sha256) = content.copyToTempFileWithSha256(TEMP_FILE_PREFIX, TEMP_FILE_SUFFIX)
        log.debug("Upload '{}' stored at {} ({} bytes, sha256={})", fileName, file, fileSize, sha256)
        try {
            if (fileSize == 0L) throw InvalidSettlementFileException("Settlement file is empty")
            Files.newInputStream(file).use(csvReader::validateHeader)
        } catch (e: Exception) {
            Files.deleteIfExists(file)
            throw e
        }

        val window = ReconciliationWindow.of(referenceDate, properties.windowDays)
        val run = ReconciliationRun(
            id = UUID.randomUUID(),
            fileName = fileName,
            fileSha256 = sha256,
            referenceDate = referenceDate,
            windowStart = window.start,
            windowEnd = window.endExclusive,
            status = RunStatus.RUNNING,
            createdAt = clock.instant(),
        )
        runRepository.insert(run)
        log.info(
            "Run {} created: file='{}' size={} bytes referenceDate={} window=[{}, {})",
            run.id, fileName, fileSize, referenceDate, window.start, window.endExclusive,
        )

        try {
            reconciliationExecutor.execute { processor.process(run.id, file) }
        } catch (_: TaskRejectedException) {
            log.warn("Run {} rejected: processing queue is full", run.id)
            Files.deleteIfExists(file)
            runRepository.markFailed(run.id, clock.instant(), "Rejected: processing queue is full")
            throw ReconciliationBusyException()
        }
        log.debug("Run {} submitted for processing", run.id)
        return getRun(run.id)
    }

    override fun getRun(runId: UUID): ReconciliationRun =
        runRepository.findById(runId) ?: throw RunNotFoundException(runId)

    override fun listRuns(page: Int, size: Int): PageResult<ReconciliationRun> {
        validatePagination(page, size)
        return runRepository.findAll(page, size)
    }

    override fun findResults(
        runId: UUID,
        category: ReconciliationCategory?,
        merchantId: String?,
        page: Int,
        size: Int,
    ): PageResult<ReconciliationResult> {
        validatePagination(page, size)
        requireCompleted(runId)
        return resultRepository.search(runId, category, merchantId?.takeIf { it.isNotBlank() }, page, size)
    }

    override fun statistics(runId: UUID): RunStatistics {
        val run = requireCompleted(runId)
        val statistics = ReconciliationStatistics.from(resultRepository.categoryTotals(runId), properties.alertThresholdPercent)
        val byMerchant = resultRepository.merchantCategoryCounts(runId)
            .groupBy(MerchantCategoryCount::merchantId)
            .mapValues { (_, rows) -> rows.associate { it.category to it.count } }
        log.debug(
            "Statistics for run {}: total={} discrepancy={}% merchants={}",
            runId, statistics.totalTransactions, statistics.discrepancyPercentage, byMerchant.size,
        )
        return RunStatistics(run, statistics, byMerchant)
    }

    private fun requireCompleted(runId: UUID): ReconciliationRun {
        val run = getRun(runId)
        if (run.status != RunStatus.COMPLETED) {
            log.debug("Run {} requested while {}", runId, run.status)
            throw RunNotCompletedException(runId, run.status)
        }
        return run
    }

    private fun validatePagination(page: Int, size: Int) {
        if (page < 0 || size !in 1..MAX_PAGE_SIZE) throw InvalidPaginationException(MAX_PAGE_SIZE)
    }

    private companion object {
        const val MAX_PAGE_SIZE = 500
        const val TEMP_FILE_PREFIX = "settlement-"
        const val TEMP_FILE_SUFFIX = ".csv"
    }
}
