package br.com.marvin.api.service

import br.com.marvin.api.config.ReconciliationProperties
import br.com.marvin.api.domain.enums.MismatchReason
import br.com.marvin.api.domain.enums.ProcessorStatus
import br.com.marvin.api.domain.enums.ReconciliationCategory
import br.com.marvin.api.domain.model.InternalTransaction
import br.com.marvin.api.domain.model.SettlementRecord
import br.com.marvin.api.service.impl.TransactionClassifierImpl
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.math.BigDecimal
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TransactionClassifierImplTest {

    private val classifier = TransactionClassifierImpl(ReconciliationProperties())

    @Test
    fun `identical transaction is matched`() {
        val result = classifier.classify(processor(amount = "250.00"), internal(amount = "250.00"))

        assertEquals(ReconciliationCategory.MATCHED, result.category)
        assertNull(result.reason)
        assertEquals(BigDecimal("0.00"), result.amountDifference)
    }

    @ParameterizedTest(name = "processor {0} vs internal {1} -> {2}")
    @CsvSource(
        "75.00, 75.01, MATCHED",
        "550.01, 550.00, MATCHED",
        "100.00, 100.02, MISMATCHED",
        "100.011, 100.00, MISMATCHED",
        "999.99, 1050.00, MISMATCHED",
    )
    fun `tolerance of one cent is inclusive`(processorAmount: String, internalAmount: String, expected: ReconciliationCategory) {
        val result = classifier.classify(processor(amount = processorAmount), internal(amount = internalAmount))

        assertEquals(expected, result.category)
        if (expected == ReconciliationCategory.MISMATCHED) assertEquals(MismatchReason.AMOUNT_MISMATCH, result.reason)
    }

    @Test
    fun `processor record without internal counterpart is unreconciled processor`() {
        val result = classifier.classify(processor(), internal = null)

        assertEquals(ReconciliationCategory.UNRECONCILED_PROCESSOR, result.category)
    }

    @Test
    fun `reversed settlement against a completed internal transaction is a status mismatch`() {
        val result = classifier.classify(processor(status = ProcessorStatus.REVERSED), internal(status = "COMPLETED"))

        assertEquals(ReconciliationCategory.MISMATCHED, result.category)
        assertEquals(MismatchReason.STATUS_MISMATCH, result.reason)
    }

    @Test
    fun `reversed settlement against a refunded internal transaction is matched`() {
        val result = classifier.classify(processor(status = ProcessorStatus.REVERSED), internal(status = "REFUNDED"))

        assertEquals(ReconciliationCategory.MATCHED, result.category)
    }

    @Test
    fun `different currency is a mismatch even with the same amount`() {
        val result = classifier.classify(processor(currency = "USD"), internal(currency = "BRL"))

        assertEquals(MismatchReason.CURRENCY_MISMATCH, result.reason)
    }

    @Test
    fun `different merchant is a mismatch`() {
        val result = classifier.classify(processor(merchantId = "MERCH_002"), internal(merchantId = "MERCH_001"))

        assertEquals(MismatchReason.MERCHANT_MISMATCH, result.reason)
    }

    private fun processor(
        amount: String = "10.00",
        currency: String = "BRL",
        merchantId: String = "MERCH_001",
        status: ProcessorStatus = ProcessorStatus.SETTLED,
    ) = SettlementRecord("tx-1", merchantId, BigDecimal(amount), currency, Instant.parse("2025-03-15T10:00:00Z"), "PS-1", status)

    private fun internal(
        amount: String = "10.00",
        currency: String = "BRL",
        merchantId: String = "MERCH_001",
        status: String = "COMPLETED",
    ) = InternalTransaction("tx-1", merchantId, BigDecimal(amount), currency, Instant.parse("2025-03-15T09:58:00Z"), status)
}
