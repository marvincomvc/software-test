package br.com.marvin.api.domain.entity

import java.math.BigDecimal
import java.util.UUID

data class ReconciliationEntry(
    val id: UUID,
    val transactionId: String,
    val merchantId: String?,
    val category: ReconciliationCategory,
    val processorAmount: BigDecimal?,
    val internalAmount: BigDecimal?,
    val difference: BigDecimal?,
    val processorStatus: String?
)

enum class ReconciliationCategory {
    MATCHED,
    MISMATCHED,
    UNRECONCILED_PROCESSOR,
    UNRECONCILED_INTERNAL
}
