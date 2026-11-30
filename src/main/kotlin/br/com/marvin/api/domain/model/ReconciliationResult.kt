package br.com.marvin.api.domain.model

import br.com.marvin.api.domain.enums.MismatchReason
import br.com.marvin.api.domain.enums.ReconciliationCategory
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

data class ReconciliationResult(
    val id: Long,
    val runId: UUID,
    val transactionId: String,
    val merchantId: String,
    val category: ReconciliationCategory,
    val reason: MismatchReason?,
    val processorAmount: BigDecimal?,
    val internalAmount: BigDecimal?,
    val amountDifference: BigDecimal?,
    val currency: String?,
    val processorStatus: String?,
    val internalStatus: String?,
    val settledAt: Instant?,
    val internalCreatedAt: Instant?,
    val processorReference: String?,
    val duplicateCount: Int,
    val duplicateConflict: Boolean,
)
