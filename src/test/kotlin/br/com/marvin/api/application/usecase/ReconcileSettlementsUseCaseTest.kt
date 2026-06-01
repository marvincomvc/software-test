package br.com.marvin.api.application.usecase

import br.com.marvin.api.application.port.CsvStoragePort
import br.com.marvin.api.application.port.ReconciliationEventPort
import br.com.marvin.api.domain.entity.ReconciliationCategory
import br.com.marvin.api.domain.entity.RunStatus
import br.com.marvin.api.domain.entity.Transaction
import br.com.marvin.api.domain.event.ReconciliationCompletedEvent
import br.com.marvin.api.domain.exception.DuplicateReconciliationRunException
import br.com.marvin.api.domain.exception.InvalidReferenceDateException
import br.com.marvin.api.domain.repository.ReconciliationRunRepository
import br.com.marvin.api.domain.repository.TransactionRepository
import br.com.marvin.api.infrastructure.csv.SettlementCsvParser
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReconcileSettlementsUseCaseTest {

    private val transactionRepository = mockk<TransactionRepository>()
    private val reconciliationRunRepository = mockk<ReconciliationRunRepository>()
    private val csvStoragePort = mockk<CsvStoragePort>()
    private val reconciliationEventPort = mockk<ReconciliationEventPort>()
    private val csvParser = SettlementCsvParser()

    private val useCase = ReconcileSettlementsUseCase(
        transactionRepository,
        reconciliationRunRepository,
        csvParser,
        csvStoragePort,
        reconciliationEventPort
    )

    private val referenceDate = LocalDate.now(ZoneOffset.UTC).minusDays(1)

    @BeforeEach
    fun setUp() {
        every { reconciliationRunRepository.existsByReferenceDate(any()) } returns false
        every { reconciliationRunRepository.save(any()) } answers { firstArg() }
        every { csvStoragePort.store(any(), any(), any()) } returns "reconciliations/test/file.csv"
        every { reconciliationEventPort.publish(any()) } just runs
    }

    @Test
    fun `should classify transaction as MATCHED when amounts are identical`() {
        val txId = "a1b2c3d4-e5f6-7890-abcd-ef1234567890"
        every { transactionRepository.findByCreatedAtBetween(any(), any()) } returns listOf(
            buildTransaction(txId, BigDecimal("250.00"))
        )

        val result = useCase.execute(buildCommand(csvRows = listOf(txId to "250.00")))

        assertEquals(1, result.entries.size)
        assertEquals(ReconciliationCategory.MATCHED, result.entries[0].category)
        assertNull(result.entries[0].difference)
        assertEquals(RunStatus.COMPLETED, result.status)
    }

    @Test
    fun `should classify transaction as MATCHED when amount difference is within tolerance`() {
        val txId = "a1b2c3d4-e5f6-7890-abcd-ef1234567890"
        every { transactionRepository.findByCreatedAtBetween(any(), any()) } returns listOf(
            buildTransaction(txId, BigDecimal("100.00"))
        )

        val result = useCase.execute(buildCommand(csvRows = listOf(txId to "99.99")))

        assertEquals(ReconciliationCategory.MATCHED, result.entries[0].category)
    }

    @Test
    fun `should classify transaction as MISMATCHED when amount difference exceeds tolerance`() {
        val txId = "b2c3d4e5-f6a7-8901-bcde-f12345678901"
        every { transactionRepository.findByCreatedAtBetween(any(), any()) } returns listOf(
            buildTransaction(txId, BigDecimal("1050.00"))
        )

        val result = useCase.execute(buildCommand(csvRows = listOf(txId to "999.99")))

        assertEquals(ReconciliationCategory.MISMATCHED, result.entries[0].category)
        assertNotNull(result.entries[0].difference)
        assertEquals(BigDecimal("50.01"), result.entries[0].difference)
    }

    @Test
    fun `should classify as UNRECONCILED_PROCESSOR when CSV transaction has no internal match`() {
        val txId = "c3d4e5f6-a7b8-9012-cdef-123456789012"
        every { transactionRepository.findByCreatedAtBetween(any(), any()) } returns emptyList()

        val result = useCase.execute(buildCommand(csvRows = listOf(txId to "150.00")))

        assertEquals(ReconciliationCategory.UNRECONCILED_PROCESSOR, result.entries[0].category)
        assertEquals(BigDecimal("150.00"), result.entries[0].processorAmount)
        assertNull(result.entries[0].internalAmount)
    }

    @Test
    fun `should classify as UNRECONCILED_INTERNAL when internal transaction has no CSV match`() {
        val txId = "d4e5f6a7-b8c9-0123-defa-234567890123"
        every { transactionRepository.findByCreatedAtBetween(any(), any()) } returns listOf(
            buildTransaction(txId, BigDecimal("320.50"))
        )

        val result = useCase.execute(buildCommand(csvRows = emptyList()))

        assertEquals(1, result.entries.size)
        assertEquals(ReconciliationCategory.UNRECONCILED_INTERNAL, result.entries[0].category)
        assertNull(result.entries[0].processorAmount)
        assertEquals(BigDecimal("320.50"), result.entries[0].internalAmount)
    }

    @Test
    fun `should populate merchantId from CSV row for processor-side entries`() {
        val txId = "a1b2c3d4-e5f6-7890-abcd-ef1234567890"
        every { transactionRepository.findByCreatedAtBetween(any(), any()) } returns listOf(
            buildTransaction(txId, BigDecimal("100.00"), merchantId = "MERCH_001")
        )

        val result = useCase.execute(buildCommand(csvRows = listOf(txId to "100.00"), merchantId = "MERCH_002"))

        assertEquals("MERCH_002", result.entries[0].merchantId)
    }

    @Test
    fun `should populate merchantId from internal transaction for UNRECONCILED_INTERNAL`() {
        val txId = "d4e5f6a7-b8c9-0123-defa-234567890123"
        every { transactionRepository.findByCreatedAtBetween(any(), any()) } returns listOf(
            buildTransaction(txId, BigDecimal("100.00"), merchantId = "MERCH_003")
        )

        val result = useCase.execute(buildCommand(csvRows = emptyList()))

        assertEquals("MERCH_003", result.entries[0].merchantId)
    }

    @Test
    fun `should deduplicate CSV rows with same transaction_id`() {
        val txId = "b4c5d6e7-f8a9-0123-bcde-234567890bcd"
        every { transactionRepository.findByCreatedAtBetween(any(), any()) } returns listOf(
            buildTransaction(txId, BigDecimal("999.99"))
        )

        val csvContent = buildCsv(listOf(txId to "999.99", txId to "999.99"))
        val result = useCase.execute(ReconcileSettlementsCommand(referenceDate, "test.csv", csvContent))

        assertEquals(1, result.entries.size)
        assertEquals(ReconciliationCategory.MATCHED, result.entries[0].category)
    }

    @Test
    fun `should produce mixed categories from a realistic set`() {
        val matchedId = "aaaa0000-0000-0000-0000-000000000001"
        val mismatchId = "bbbb0000-0000-0000-0000-000000000002"
        val unreconciledProcessorId = "cccc0000-0000-0000-0000-000000000003"
        val unreconciledInternalId = "dddd0000-0000-0000-0000-000000000004"

        every { transactionRepository.findByCreatedAtBetween(any(), any()) } returns listOf(
            buildTransaction(matchedId, BigDecimal("100.00")),
            buildTransaction(mismatchId, BigDecimal("200.00")),
            buildTransaction(unreconciledInternalId, BigDecimal("50.00"))
        )

        val csvContent = buildCsv(listOf(
            matchedId to "100.00",
            mismatchId to "250.00",
            unreconciledProcessorId to "75.00"
        ))

        val result = useCase.execute(ReconcileSettlementsCommand(referenceDate, "test.csv", csvContent))

        val byCategory = result.entries.groupBy { it.category }
        assertEquals(1, byCategory[ReconciliationCategory.MATCHED]?.size)
        assertEquals(1, byCategory[ReconciliationCategory.MISMATCHED]?.size)
        assertEquals(1, byCategory[ReconciliationCategory.UNRECONCILED_PROCESSOR]?.size)
        assertEquals(1, byCategory[ReconciliationCategory.UNRECONCILED_INTERNAL]?.size)
    }

    @Test
    fun `should publish Kafka event after successful reconciliation`() {
        every { transactionRepository.findByCreatedAtBetween(any(), any()) } returns emptyList()

        useCase.execute(buildCommand())

        verify(exactly = 1) { reconciliationEventPort.publish(any()) }
    }

    @Test
    fun `should set alertRequired=true when discrepancy rate exceeds 5 percent`() {
        val ids = (1..20).map { "txid-$it-000-0000-0000-000000000000" }
        every { transactionRepository.findByCreatedAtBetween(any(), any()) } returns
                ids.map { buildTransaction(it, BigDecimal("100.00")) }

        // 2 matched out of 20 = 10% match, 90% discrepancy (processor has only 2)
        val csvContent = buildCsv(listOf(ids[0] to "100.00", ids[1] to "100.00"))

        val eventSlot = slot<ReconciliationCompletedEvent>()
        every { reconciliationEventPort.publish(capture(eventSlot)) } just runs

        useCase.execute(ReconcileSettlementsCommand(referenceDate, "test.csv", csvContent))

        assertTrue(eventSlot.captured.alertRequired)
        assertTrue(eventSlot.captured.discrepancyRate > 0.05)
    }

    @Test
    fun `should set alertRequired=false when discrepancy rate is within threshold`() {
        val txId = "a1b2c3d4-e5f6-7890-abcd-ef1234567890"
        every { transactionRepository.findByCreatedAtBetween(any(), any()) } returns listOf(
            buildTransaction(txId, BigDecimal("100.00"))
        )

        val eventSlot = slot<ReconciliationCompletedEvent>()
        every { reconciliationEventPort.publish(capture(eventSlot)) } just runs

        useCase.execute(buildCommand(csvRows = listOf(txId to "100.00")))

        assertTrue(!eventSlot.captured.alertRequired)
    }

    @Test
    fun `should store CSV in S3 before running reconciliation`() {
        every { transactionRepository.findByCreatedAtBetween(any(), any()) } returns emptyList()

        useCase.execute(buildCommand())

        verify(exactly = 1) { csvStoragePort.store(referenceDate, "test.csv", any()) }
    }

    @Test
    fun `should persist S3 storage key in the reconciliation run`() {
        every { csvStoragePort.store(any(), any(), any()) } returns "reconciliations/2025-03-15/run.csv"
        every { transactionRepository.findByCreatedAtBetween(any(), any()) } returns emptyList()

        val result = useCase.execute(buildCommand())

        assertEquals("reconciliations/2025-03-15/run.csv", result.storageKey)
    }

    @Test
    fun `should throw InvalidReferenceDateException when referenceDate is in the future`() {
        assertThrows<InvalidReferenceDateException> {
            useCase.execute(buildCommand(date = LocalDate.now(ZoneOffset.UTC).plusDays(1)))
        }
    }

    @Test
    fun `should throw InvalidReferenceDateException when referenceDate is older than 90 days`() {
        assertThrows<InvalidReferenceDateException> {
            useCase.execute(buildCommand(date = LocalDate.now(ZoneOffset.UTC).minusDays(91)))
        }
    }

    @Test
    fun `should throw DuplicateReconciliationRunException when run already exists for referenceDate`() {
        every { reconciliationRunRepository.existsByReferenceDate(referenceDate) } returns true

        assertThrows<DuplicateReconciliationRunException> {
            useCase.execute(buildCommand())
        }

        verify(exactly = 0) { transactionRepository.findByCreatedAtBetween(any(), any()) }
    }

    @Test
    fun `should query internal transactions within 7-day window`() {
        every { transactionRepository.findByCreatedAtBetween(any(), any()) } returns emptyList()

        useCase.execute(buildCommand())

        val fromSlot = slot<Instant>()
        val toSlot = slot<Instant>()
        verify { transactionRepository.findByCreatedAtBetween(capture(fromSlot), capture(toSlot)) }

        assertEquals(referenceDate.minusDays(7).atStartOfDay(ZoneOffset.UTC).toInstant(), fromSlot.captured)
        assertEquals(referenceDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().minusNanos(1), toSlot.captured)
    }

    @Test
    fun `should handle empty CSV and empty internal transactions`() {
        every { transactionRepository.findByCreatedAtBetween(any(), any()) } returns emptyList()

        val result = useCase.execute(buildCommand(csvRows = emptyList()))

        assertTrue(result.entries.isEmpty())
        assertEquals(RunStatus.COMPLETED, result.status)
    }

    private fun buildTransaction(
        txId: String,
        amount: BigDecimal,
        merchantId: String = "MERCH_001"
    ) = Transaction(
        id = UUID.randomUUID(),
        transactionId = txId,
        merchantId = merchantId,
        amount = amount,
        currency = "BRL",
        createdAt = referenceDate.atStartOfDay(ZoneOffset.UTC).toInstant(),
        status = "COMPLETED",
        description = null
    )

    private fun buildCommand(
        date: LocalDate = referenceDate,
        csvRows: List<Pair<String, String>> = emptyList(),
        merchantId: String = "MERCH_001"
    ) = ReconcileSettlementsCommand(
        referenceDate = date,
        fileName = "test.csv",
        csvContent = buildCsv(csvRows, merchantId)
    )

    private fun buildCsv(rows: List<Pair<String, String>>, merchantId: String = "MERCH_001"): String {
        val header = "transaction_id,merchant_id,amount,currency,settled_at,processor_reference,status"
        val lines = rows.map { (txId, amount) ->
            "$txId,$merchantId,$amount,BRL,2025-03-15T10:30:00Z,PS-2025-00001,SETTLED"
        }
        return (listOf(header) + lines).joinToString("\n")
    }
}
