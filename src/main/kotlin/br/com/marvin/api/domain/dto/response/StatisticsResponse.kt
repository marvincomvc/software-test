package br.com.marvin.api.domain.dto.response

import br.com.marvin.api.domain.model.CategoryStatistics
import br.com.marvin.api.domain.model.RunStatistics
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

data class StatisticsResponse(
    val runId: UUID,
    val referenceDate: LocalDate,
    val totalTransactions: Long,
    val byCategory: List<CategoryStatistics>,
    val discrepancyCount: Long,
    val discrepancyPercentage: BigDecimal,
    val alertThresholdPercentage: BigDecimal,
    val alertTriggered: Boolean,
    val totalRows: Int,
    val invalidRows: Int,
    val duplicateRows: Int,
    val byMerchant: List<MerchantStatisticsResponse>,
) {
    companion object {
        fun from(runStatistics: RunStatistics): StatisticsResponse {
            val run = runStatistics.run
            val statistics = runStatistics.statistics
            return StatisticsResponse(
                runId = run.id,
                referenceDate = run.referenceDate,
                totalTransactions = statistics.totalTransactions,
                byCategory = statistics.categories,
                discrepancyCount = statistics.discrepancyCount,
                discrepancyPercentage = statistics.discrepancyPercentage,
                alertThresholdPercentage = statistics.alertThresholdPercentage,
                alertTriggered = statistics.alertTriggered,
                totalRows = run.totalRows,
                invalidRows = run.invalidRows,
                duplicateRows = run.duplicateRows,
                byMerchant = runStatistics.byMerchant.map { (merchantId, counts) ->
                    MerchantStatisticsResponse(merchantId, counts.values.sum(), counts)
                },
            )
        }
    }
}
