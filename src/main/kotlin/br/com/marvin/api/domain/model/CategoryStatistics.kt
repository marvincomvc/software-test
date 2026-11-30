package br.com.marvin.api.domain.model

import br.com.marvin.api.domain.enums.ReconciliationCategory
import java.math.BigDecimal

data class CategoryStatistics(
    val category: ReconciliationCategory,
    val count: Long,
    val percentage: BigDecimal,
    val processorAmount: BigDecimal,
    val internalAmount: BigDecimal,
)
