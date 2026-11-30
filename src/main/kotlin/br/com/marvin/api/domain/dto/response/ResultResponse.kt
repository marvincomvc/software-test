package br.com.marvin.api.domain.dto.response

import br.com.marvin.api.domain.enums.MismatchReason
import br.com.marvin.api.domain.enums.ReconciliationCategory
import br.com.marvin.api.domain.model.ReconciliationResult
import java.math.BigDecimal
import java.time.Instant

data class ResultResponse(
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
) {
    companion object {
        fun from(result: ReconciliationResult) = ResultResponse(
            transactionId = result.transactionId,
            merchantId = result.merchantId,
            category = result.category,
            reason = result.reason,
            processorAmount = result.processorAmount,
            internalAmount = result.internalAmount,
            amountDifference = result.amountDifference,
            currency = result.currency,
            processorStatus = result.processorStatus,
            internalStatus = result.internalStatus,
            settledAt = result.settledAt,
            internalCreatedAt = result.internalCreatedAt,
            processorReference = result.processorReference,
            duplicateCount = result.duplicateCount,
            duplicateConflict = result.duplicateConflict,
        )
    }
}
