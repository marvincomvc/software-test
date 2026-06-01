package br.com.marvin.api.application.usecase

import br.com.marvin.api.application.port.CsvStoragePort
import br.com.marvin.api.application.port.ReconciliationEventPort
import br.com.marvin.api.domain.entity.ReconciliationCategory
import br.com.marvin.api.domain.entity.ReconciliationEntry
import br.com.marvin.api.domain.entity.ReconciliationRun
import br.com.marvin.api.domain.entity.RunStatus
import br.com.marvin.api.domain.event.ReconciliationCompletedEvent
import br.com.marvin.api.domain.exception.DuplicateReconciliationRunException
import br.com.marvin.api.domain.exception.InvalidReferenceDateException
import br.com.marvin.api.domain.repository.ReconciliationRunRepository
import br.com.marvin.api.domain.repository.TransactionRepository
import br.com.marvin.api.infrastructure.csv.SettlementCsvParser
import org.springframework.stereotype.Service
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID

data class ReconcileSettlementsCommand(
    val referenceDate: LocalDate,
    val fileName: String,
    val csvContent: String
)

@Service
class ReconcileSettlementsUseCase(
    private val transactionRepository: TransactionRepository,
    private val reconciliationRunRepository: ReconciliationRunRepository,
    private val csvParser: SettlementCsvParser,
    private val csvStoragePort: CsvStoragePort,
    private val reconciliationEventPort: ReconciliationEventPort
) {
    companion object {
        private val TOLERANCE = BigDecimal("0.01")
        private const val WINDOW_DAYS = 7L
        private const val MAX_AGE_DAYS = 90L
        private const val ALERT_THRESHOLD = 0.05
    }

    fun execute(command: ReconcileSettlementsCommand): ReconciliationRun {
        validateReferenceDate(command.referenceDate)

        if (reconciliationRunRepository.existsByReferenceDate(command.referenceDate)) {
            throw DuplicateReconciliationRunException(command.referenceDate.toString())
        }

        val storageKey = csvStoragePort.store(command.referenceDate, command.fileName, command.csvContent)

        val processorMap = csvParser.parse(command.csvContent).associateBy { it.transactionId }

        val windowStart = command.referenceDate.minusDays(WINDOW_DAYS).atStartOfDay(ZoneOffset.UTC).toInstant()
        val windowEnd = command.referenceDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().minusNanos(1)

        val internalMap = transactionRepository
            .findByCreatedAtBetween(windowStart, windowEnd)
            .associateBy { it.transactionId }

        val matchedIds = mutableSetOf<String>()
        val entries = mutableListOf<ReconciliationEntry>()

        for ((txId, csvRow) in processorMap) {
            val internal = internalMap[txId]
            if (internal != null) {
                matchedIds.add(txId)
                val diff = (csvRow.amount - internal.amount).abs()
                val category = if (diff <= TOLERANCE) ReconciliationCategory.MATCHED else ReconciliationCategory.MISMATCHED
                entries.add(
                    ReconciliationEntry(
                        id = UUID.randomUUID(),
                        transactionId = txId,
                        merchantId = csvRow.merchantId,
                        category = category,
                        processorAmount = csvRow.amount,
                        internalAmount = internal.amount,
                        difference = if (category == ReconciliationCategory.MISMATCHED) diff else null,
                        processorStatus = csvRow.status
                    )
                )
            } else {
                entries.add(
                    ReconciliationEntry(
                        id = UUID.randomUUID(),
                        transactionId = txId,
                        merchantId = csvRow.merchantId,
                        category = ReconciliationCategory.UNRECONCILED_PROCESSOR,
                        processorAmount = csvRow.amount,
                        internalAmount = null,
                        difference = null,
                        processorStatus = csvRow.status
                    )
                )
            }
        }

        for ((txId, internal) in internalMap) {
            if (txId !in matchedIds) {
                entries.add(
                    ReconciliationEntry(
                        id = UUID.randomUUID(),
                        transactionId = txId,
                        merchantId = internal.merchantId,
                        category = ReconciliationCategory.UNRECONCILED_INTERNAL,
                        processorAmount = null,
                        internalAmount = internal.amount,
                        difference = null,
                        processorStatus = null
                    )
                )
            }
        }

        val now = Instant.now()
        val run = ReconciliationRun(
            id = UUID.randomUUID(),
            referenceDate = command.referenceDate,
            fileName = command.fileName,
            storageKey = storageKey,
            status = RunStatus.COMPLETED,
            startedAt = now,
            finishedAt = now,
            entries = entries
        )

        val saved = reconciliationRunRepository.save(run)
        reconciliationEventPort.publish(buildEvent(saved))
        return saved
    }

    private fun buildEvent(run: ReconciliationRun): ReconciliationCompletedEvent {
        val total = run.entries.size
        val matched = run.entries.count { it.category == ReconciliationCategory.MATCHED }
        val mismatched = run.entries.count { it.category == ReconciliationCategory.MISMATCHED }
        val unreconciledProcessor = run.entries.count { it.category == ReconciliationCategory.UNRECONCILED_PROCESSOR }
        val unreconciledInternal = run.entries.count { it.category == ReconciliationCategory.UNRECONCILED_INTERNAL }
        val discrepancyCount = mismatched + unreconciledProcessor + unreconciledInternal
        val discrepancyRate = if (total == 0) 0.0 else discrepancyCount.toDouble() / total

        return ReconciliationCompletedEvent(
            runId = run.id,
            referenceDate = run.referenceDate,
            totalTransactions = total,
            matchedCount = matched,
            mismatchedCount = mismatched,
            unreconciledProcessorCount = unreconciledProcessor,
            unreconciledInternalCount = unreconciledInternal,
            discrepancyRate = discrepancyRate,
            alertRequired = discrepancyRate > ALERT_THRESHOLD
        )
    }

    private fun validateReferenceDate(referenceDate: LocalDate) {
        val today = LocalDate.now(ZoneOffset.UTC)
        if (referenceDate.isAfter(today)) {
            throw InvalidReferenceDateException("referenceDate cannot be in the future: $referenceDate")
        }
        if (referenceDate.isBefore(today.minusDays(MAX_AGE_DAYS))) {
            throw InvalidReferenceDateException("referenceDate cannot be older than 90 days: $referenceDate")
        }
    }
}
