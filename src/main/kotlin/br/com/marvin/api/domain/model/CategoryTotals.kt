package br.com.marvin.api.domain.model

import java.math.BigDecimal

data class CategoryTotals(
    val count: Long,
    val processorAmount: BigDecimal = BigDecimal.ZERO,
    val internalAmount: BigDecimal = BigDecimal.ZERO,
)
