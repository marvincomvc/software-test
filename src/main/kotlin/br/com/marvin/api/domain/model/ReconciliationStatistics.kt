package br.com.marvin.api.domain.model

import br.com.marvin.api.domain.enums.ReconciliationCategory
import java.math.BigDecimal
import java.math.RoundingMode

data class ReconciliationStatistics(
    val totalTransactions: Long,
    val categories: List<CategoryStatistics>,
    val discrepancyCount: Long,
    val discrepancyPercentage: BigDecimal,
    val alertThresholdPercentage: BigDecimal,
    val alertTriggered: Boolean,
) {
    fun countOf(category: ReconciliationCategory): Long = categories.first { it.category == category }.count

    companion object {
        private val HUNDRED = BigDecimal(100)
        private val DISCREPANCY_CATEGORIES = ReconciliationCategory.entries - ReconciliationCategory.MATCHED

        fun from(
            totals: Map<ReconciliationCategory, CategoryTotals>,
            alertThresholdPercentage: BigDecimal,
        ): ReconciliationStatistics {
            val total = totals.values.sumOf { it.count }
            val categories = ReconciliationCategory.entries.map { category ->
                val t = totals[category] ?: CategoryTotals(0)
                CategoryStatistics(category, t.count, percentage(t.count, total), t.processorAmount, t.internalAmount)
            }
            val discrepancies = DISCREPANCY_CATEGORIES.sumOf { totals[it]?.count ?: 0L }
            return ReconciliationStatistics(
                totalTransactions = total,
                categories = categories,
                discrepancyCount = discrepancies,
                discrepancyPercentage = percentage(discrepancies, total),
                alertThresholdPercentage = alertThresholdPercentage,
                alertTriggered = total > 0 &&
                    BigDecimal(discrepancies).multiply(HUNDRED) > alertThresholdPercentage.multiply(BigDecimal(total)),
            )
        }

        private fun percentage(part: Long, total: Long): BigDecimal =
            if (total == 0L) {
                BigDecimal.ZERO.setScale(2)
            } else {
                BigDecimal(part).multiply(HUNDRED).divide(BigDecimal(total), 2, RoundingMode.HALF_UP)
            }
    }
}
