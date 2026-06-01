package br.com.marvin.api.presentation.mapper

import br.com.marvin.api.domain.entity.ReconciliationCategory
import br.com.marvin.api.domain.entity.ReconciliationEntry
import br.com.marvin.api.domain.entity.ReconciliationRun
import br.com.marvin.api.presentation.dto.ReconciliationEntryResponse
import br.com.marvin.api.presentation.dto.ReconciliationRunResponse
import br.com.marvin.api.presentation.dto.ReconciliationStatisticsResponse
import br.com.marvin.api.presentation.dto.ReconciliationSummary
import java.math.BigDecimal

fun ReconciliationRun.toResponse() = ReconciliationRunResponse(
    id = id,
    referenceDate = referenceDate,
    fileName = fileName,
    storageKey = storageKey,
    status = status.name,
    startedAt = startedAt,
    finishedAt = finishedAt,
    statistics = buildSummary(entries),
    entries = entries.map { it.toResponse() }
)

fun ReconciliationEntry.toResponse() = ReconciliationEntryResponse(
    transactionId = transactionId,
    merchantId = merchantId,
    category = category.name,
    processorAmount = processorAmount,
    internalAmount = internalAmount,
    difference = difference,
    processorStatus = processorStatus
)

fun ReconciliationRun.toStatisticsResponse(): ReconciliationStatisticsResponse {
    val total = entries.size
    val matched = entries.count { it.category == ReconciliationCategory.MATCHED }
    val mismatched = entries.count { it.category == ReconciliationCategory.MISMATCHED }
    val unreconciledProcessor = entries.count { it.category == ReconciliationCategory.UNRECONCILED_PROCESSOR }
    val unreconciledInternal = entries.count { it.category == ReconciliationCategory.UNRECONCILED_INTERNAL }
    val discrepancyCount = mismatched + unreconciledProcessor + unreconciledInternal
    val discrepancyRate = if (total == 0) 0.0 else discrepancyCount.toDouble() / total
    val totalDiscrepancy = entries.mapNotNull { it.difference }.fold(BigDecimal.ZERO, BigDecimal::add)

    fun pct(count: Int) = if (total == 0) 0.0 else count.toDouble() / total * 100

    return ReconciliationStatisticsResponse(
        runId = id,
        referenceDate = referenceDate,
        totalTransactions = total,
        matchedCount = matched,
        matchedPercentage = pct(matched),
        mismatchedCount = mismatched,
        mismatchedPercentage = pct(mismatched),
        unreconciledProcessorCount = unreconciledProcessor,
        unreconciledProcessorPercentage = pct(unreconciledProcessor),
        unreconciledInternalCount = unreconciledInternal,
        unreconciledInternalPercentage = pct(unreconciledInternal),
        totalDiscrepancyAmount = totalDiscrepancy,
        discrepancyRate = discrepancyRate,
        alertRequired = discrepancyRate > 0.05
    )
}

private fun buildSummary(entries: List<ReconciliationEntry>) = ReconciliationSummary(
    total = entries.size,
    matched = entries.count { it.category == ReconciliationCategory.MATCHED },
    mismatched = entries.count { it.category == ReconciliationCategory.MISMATCHED },
    unreconciledProcessor = entries.count { it.category == ReconciliationCategory.UNRECONCILED_PROCESSOR },
    unreconciledInternal = entries.count { it.category == ReconciliationCategory.UNRECONCILED_INTERNAL }
)
