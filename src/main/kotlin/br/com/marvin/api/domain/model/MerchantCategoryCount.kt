package br.com.marvin.api.domain.model

import br.com.marvin.api.domain.enums.ReconciliationCategory

data class MerchantCategoryCount(
    val merchantId: String,
    val category: ReconciliationCategory,
    val count: Long,
)
