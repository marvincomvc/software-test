package br.com.marvin.api.domain.dto.response

import br.com.marvin.api.domain.enums.ReconciliationCategory

data class MerchantStatisticsResponse(
    val merchantId: String,
    val total: Long,
    val byCategory: Map<ReconciliationCategory, Long>,
)
