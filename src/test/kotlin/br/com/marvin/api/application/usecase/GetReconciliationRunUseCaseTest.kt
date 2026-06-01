package br.com.marvin.api.application.usecase

import br.com.marvin.api.domain.entity.ReconciliationCategory
import br.com.marvin.api.domain.entity.ReconciliationEntry
import br.com.marvin.api.domain.entity.ReconciliationRun
import br.com.marvin.api.domain.entity.RunStatus
import br.com.marvin.api.domain.repository.ReconciliationRunRepository
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GetReconciliationRunUseCaseTest {

    private val repository = mockk<ReconciliationRunRepository>()
    private val useCase = GetReconciliationRunUseCase(repository)

    private val runId = UUID.randomUUID()
    private val baseRun = buildRun(
        listOf(
            buildEntry("tx-1", "MERCH_001", ReconciliationCategory.MATCHED),
            buildEntry("tx-2", "MERCH_001", ReconciliationCategory.MISMATCHED),
            buildEntry("tx-3", "MERCH_002", ReconciliationCategory.UNRECONCILED_PROCESSOR),
            buildEntry("tx-4", "MERCH_002", ReconciliationCategory.UNRECONCILED_INTERNAL)
        )
    )

    @Test
    fun `should return full run when no filter is applied`() {
        every { repository.findById(runId) } returns baseRun

        val result = useCase.execute(runId)

        assertEquals(4, result?.entries?.size)
    }

    @Test
    fun `should return null when run does not exist`() {
        every { repository.findById(runId) } returns null

        assertNull(useCase.execute(runId))
    }

    @Test
    fun `should filter entries by category`() {
        every { repository.findById(runId) } returns baseRun

        val result = useCase.execute(runId, ReconciliationRunFilter(category = ReconciliationCategory.MATCHED))

        assertEquals(1, result?.entries?.size)
        assertEquals(ReconciliationCategory.MATCHED, result?.entries?.first()?.category)
    }

    @Test
    fun `should filter entries by merchantId`() {
        every { repository.findById(runId) } returns baseRun

        val result = useCase.execute(runId, ReconciliationRunFilter(merchantId = "MERCH_002"))

        assertEquals(2, result?.entries?.size)
        assert(result?.entries?.all { it.merchantId == "MERCH_002" } == true)
    }

    @Test
    fun `should filter entries by both category and merchantId`() {
        every { repository.findById(runId) } returns baseRun

        val result = useCase.execute(
            runId,
            ReconciliationRunFilter(category = ReconciliationCategory.UNRECONCILED_PROCESSOR, merchantId = "MERCH_002")
        )

        assertEquals(1, result?.entries?.size)
        assertEquals("tx-3", result?.entries?.first()?.transactionId)
    }

    @Test
    fun `should return empty entries list when filter matches nothing`() {
        every { repository.findById(runId) } returns baseRun

        val result = useCase.execute(runId, ReconciliationRunFilter(merchantId = "MERCH_999"))

        assertEquals(0, result?.entries?.size)
    }

    private fun buildRun(entries: List<ReconciliationEntry>) = ReconciliationRun(
        id = runId,
        referenceDate = LocalDate.of(2025, 3, 15),
        fileName = "test.csv",
        storageKey = "reconciliations/2025-03-15/test.csv",
        status = RunStatus.COMPLETED,
        startedAt = Instant.now(),
        finishedAt = Instant.now(),
        entries = entries
    )

    private fun buildEntry(txId: String, merchantId: String, category: ReconciliationCategory) = ReconciliationEntry(
        id = UUID.randomUUID(),
        transactionId = txId,
        merchantId = merchantId,
        category = category,
        processorAmount = BigDecimal("100.00"),
        internalAmount = BigDecimal("100.00"),
        difference = null,
        processorStatus = "SETTLED"
    )
}
