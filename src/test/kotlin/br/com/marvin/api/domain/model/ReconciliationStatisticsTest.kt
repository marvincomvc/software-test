package br.com.marvin.api.domain.model

import br.com.marvin.api.domain.enums.ReconciliationCategory.MATCHED
import br.com.marvin.api.domain.enums.ReconciliationCategory.MISMATCHED
import br.com.marvin.api.domain.enums.ReconciliationCategory.UNRECONCILED_INTERNAL
import br.com.marvin.api.domain.enums.ReconciliationCategory.UNRECONCILED_PROCESSOR
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReconciliationStatisticsTest {

    private val threshold = BigDecimal("5.0")

    @Test
    fun `computes percentages per category and triggers the alert above 5 percent`() {
        val stats = ReconciliationStatistics.from(
            mapOf(MATCHED to CategoryTotals(13), MISMATCHED to CategoryTotals(2), UNRECONCILED_INTERNAL to CategoryTotals(5)),
            threshold,
        )

        assertEquals(20, stats.totalTransactions)
        assertEquals(BigDecimal("65.00"), stats.categories.first { it.category == MATCHED }.percentage)
        assertEquals(0, stats.countOf(UNRECONCILED_PROCESSOR))
        assertEquals(7, stats.discrepancyCount)
        assertEquals(BigDecimal("35.00"), stats.discrepancyPercentage)
        assertTrue(stats.alertTriggered)
    }

    @Test
    fun `exactly 5 percent does not trigger the alert and anything above does`() {
        val atThreshold = ReconciliationStatistics.from(
            mapOf(MATCHED to CategoryTotals(95), MISMATCHED to CategoryTotals(5)),
            threshold,
        )
        val justAbove = ReconciliationStatistics.from(
            mapOf(MATCHED to CategoryTotals(9_499), UNRECONCILED_PROCESSOR to CategoryTotals(501)),
            threshold,
        )

        assertFalse(atThreshold.alertTriggered)
        assertTrue(justAbove.alertTriggered)
    }

    @Test
    fun `empty run has zero percentages and no alert`() {
        val stats = ReconciliationStatistics.from(emptyMap(), threshold)

        assertEquals(0, stats.totalTransactions)
        assertEquals(4, stats.categories.size)
        assertFalse(stats.alertTriggered)
    }
}
