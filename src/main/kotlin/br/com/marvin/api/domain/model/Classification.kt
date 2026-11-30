package br.com.marvin.api.domain.model

import br.com.marvin.api.domain.enums.MismatchReason
import br.com.marvin.api.domain.enums.ReconciliationCategory
import java.math.BigDecimal

data class Classification(
    val category: ReconciliationCategory,
    val reason: MismatchReason? = null,
    val amountDifference: BigDecimal? = null,
)
