package br.com.marvin.api.domain.model

import br.com.marvin.api.domain.enums.ReconciliationCategory

data class RunStatistics(
    val run: ReconciliationRun,
    val statistics: ReconciliationStatistics,
    val byMerchant: Map<String, Map<ReconciliationCategory, Long>>,
)
