package br.com.marvin.api.presentation.controller

import br.com.marvin.api.application.usecase.GetReconciliationRunUseCase
import br.com.marvin.api.application.usecase.ReconcileSettlementsUseCase
import br.com.marvin.api.domain.entity.ReconciliationCategory
import br.com.marvin.api.domain.entity.ReconciliationEntry
import br.com.marvin.api.domain.entity.ReconciliationRun
import br.com.marvin.api.domain.entity.RunStatus
import br.com.marvin.api.domain.exception.DuplicateReconciliationRunException
import br.com.marvin.api.domain.exception.InvalidReferenceDateException
import br.com.marvin.api.presentation.exception.GlobalExceptionHandler
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class ReconciliationControllerTest {

    private val reconcileSettlementsUseCase = mockk<ReconcileSettlementsUseCase>()
    private val getReconciliationRunUseCase = mockk<GetReconciliationRunUseCase>()

    private val mockMvc: MockMvc = MockMvcBuilders
        .standaloneSetup(ReconciliationController(reconcileSettlementsUseCase, getReconciliationRunUseCase))
        .setControllerAdvice(GlobalExceptionHandler())
        .build()

    private val runId = UUID.fromString("00000000-0000-0000-0000-000000000001")
    private val referenceDate = LocalDate.of(2025, 3, 15)

    @BeforeEach
    fun setUp() {
        every { reconcileSettlementsUseCase.execute(any()) } returns buildRun()
        every { getReconciliationRunUseCase.execute(runId) } returns buildRun()
        every { getReconciliationRunUseCase.execute(runId, any()) } returns buildRun()
    }

    @Test
    fun `POST run should return 200 with reconciliation result`() {
        mockMvc.perform(
            multipart("/api/v1/reconciliation/run")
                .file(MockMultipartFile("file", "settlement.csv", "text/csv", csvContent().toByteArray()))
                .param("referenceDate", "2025-03-15")
                .contentType(MediaType.MULTIPART_FORM_DATA)
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.id").value(runId.toString()))
            .andExpect(jsonPath("$.status").value("COMPLETED"))
            .andExpect(jsonPath("$.statistics.total").value(2))
    }

    @Test
    fun `POST run should return 400 when referenceDate has invalid format`() {
        mockMvc.perform(
            multipart("/api/v1/reconciliation/run")
                .file(MockMultipartFile("file", "s.csv", "text/csv", "data".toByteArray()))
                .param("referenceDate", "not-a-date")
        )
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.message").exists())
    }

    @Test
    fun `POST run should return 400 when referenceDate is in the future`() {
        every { reconcileSettlementsUseCase.execute(any()) } throws
                InvalidReferenceDateException("referenceDate cannot be in the future")

        mockMvc.perform(
            multipart("/api/v1/reconciliation/run")
                .file(MockMultipartFile("file", "s.csv", "text/csv", csvContent().toByteArray()))
                .param("referenceDate", "2099-01-01")
        )
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.message").value("referenceDate cannot be in the future"))
    }

    @Test
    fun `POST run should return 409 when reconciliation already exists for referenceDate`() {
        every { reconcileSettlementsUseCase.execute(any()) } throws
                DuplicateReconciliationRunException("2025-03-15")

        mockMvc.perform(
            multipart("/api/v1/reconciliation/run")
                .file(MockMultipartFile("file", "s.csv", "text/csv", csvContent().toByteArray()))
                .param("referenceDate", "2025-03-15")
        )
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.message").exists())
    }

    @Test
    fun `GET results should return 200 with run details`() {
        mockMvc.perform(get("/api/v1/reconciliation/results/$runId"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.id").value(runId.toString()))
            .andExpect(jsonPath("$.referenceDate").value("2025-03-15"))
            .andExpect(jsonPath("$.entries").isArray)
            .andExpect(jsonPath("$.statistics").exists())
    }

    @Test
    fun `GET results should return 404 when run does not exist`() {
        val unknownId = UUID.randomUUID()
        every { getReconciliationRunUseCase.execute(unknownId) } returns null
        every { getReconciliationRunUseCase.execute(unknownId, any()) } returns null

        mockMvc.perform(get("/api/v1/reconciliation/results/$unknownId"))
            .andExpect(status().isNotFound)
    }

    @Test
    fun `GET results with category filter should return filtered entries`() {
        val filteredRun = buildRun(entries = listOf(buildEntry("tx-1", ReconciliationCategory.MATCHED)))
        every { getReconciliationRunUseCase.execute(runId, any()) } returns filteredRun

        mockMvc.perform(get("/api/v1/reconciliation/results/$runId?category=MATCHED"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.entries.length()").value(1))
            .andExpect(jsonPath("$.entries[0].category").value("MATCHED"))
    }

    @Test
    fun `GET results with merchantId filter should return only that merchant entries`() {
        val filteredRun = buildRun(entries = listOf(buildEntry("tx-1", ReconciliationCategory.MATCHED, "MERCH_001")))
        every { getReconciliationRunUseCase.execute(runId, any()) } returns filteredRun

        mockMvc.perform(get("/api/v1/reconciliation/results/$runId?merchantId=MERCH_001"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.entries[0].merchantId").value("MERCH_001"))
    }

    @Test
    fun `GET results should return 400 when category filter value is invalid`() {
        mockMvc.perform(get("/api/v1/reconciliation/results/$runId?category=INVALID_CATEGORY"))
            .andExpect(status().isBadRequest)
    }

    @Test
    fun `GET statistics should return 200 with full statistics`() {
        mockMvc.perform(get("/api/v1/reconciliation/results/$runId/statistics"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.runId").value(runId.toString()))
            .andExpect(jsonPath("$.totalTransactions").value(2))
            .andExpect(jsonPath("$.matchedCount").exists())
            .andExpect(jsonPath("$.discrepancyRate").exists())
            .andExpect(jsonPath("$.alertRequired").exists())
    }

    @Test
    fun `GET statistics should return 404 when run does not exist`() {
        val unknownId = UUID.randomUUID()
        every { getReconciliationRunUseCase.execute(unknownId) } returns null

        mockMvc.perform(get("/api/v1/reconciliation/results/$unknownId/statistics"))
            .andExpect(status().isNotFound)
    }

    private fun buildRun(entries: List<ReconciliationEntry> = buildDefaultEntries()) = ReconciliationRun(
        id = runId,
        referenceDate = referenceDate,
        fileName = "settlement.csv",
        storageKey = "reconciliations/2025-03-15/settlement.csv",
        status = RunStatus.COMPLETED,
        startedAt = Instant.now(),
        finishedAt = Instant.now(),
        entries = entries
    )

    private fun buildDefaultEntries() = listOf(
        buildEntry("tx-1", ReconciliationCategory.MATCHED),
        buildEntry("tx-2", ReconciliationCategory.UNRECONCILED_INTERNAL)
    )

    private fun buildEntry(
        txId: String,
        category: ReconciliationCategory,
        merchantId: String = "MERCH_001"
    ) = ReconciliationEntry(
        id = UUID.randomUUID(),
        transactionId = txId,
        merchantId = merchantId,
        category = category,
        processorAmount = BigDecimal("100.00"),
        internalAmount = BigDecimal("100.00"),
        difference = null,
        processorStatus = "SETTLED"
    )

    private fun csvContent() = "transaction_id,merchant_id,amount,currency,settled_at,processor_reference,status\n" +
            "a1b2c3d4-e5f6-7890-abcd-ef1234567890,MERCH_001,250.00,BRL,2025-03-15T10:30:00Z,PS-001,SETTLED"
}
