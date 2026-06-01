package br.com.marvin.api.domain.event

import java.time.LocalDate
import java.util.UUID

data class ReconciliationCompletedEvent(
    val runId: UUID,
    val referenceDate: LocalDate,
    val totalTransactions: Int,
    val matchedCount: Int,
    val mismatchedCount: Int,
    val unreconciledProcessorCount: Int,
    val unreconciledInternalCount: Int,
    val discrepancyRate: Double,
    val alertRequired: Boolean
)
