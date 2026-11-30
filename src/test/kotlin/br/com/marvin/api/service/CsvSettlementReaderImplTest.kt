package br.com.marvin.api.service

import br.com.marvin.api.domain.enums.ProcessorStatus
import br.com.marvin.api.domain.exception.InvalidSettlementFileException
import br.com.marvin.api.domain.model.CsvRow
import br.com.marvin.api.service.impl.CsvSettlementReaderImpl
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CsvSettlementReaderImplTest {

    private val reader = CsvSettlementReaderImpl()
    private val header = "transaction_id,merchant_id,amount,currency,settled_at,processor_reference,status"

    @Test
    fun `parses the sample settlement file including the duplicated line`() {
        val sample = assertNotNull(javaClass.getResourceAsStream("/settlement-example.csv"))
        val rows = sample.use { input -> reader.read(input) { it.toList() } }

        assertEquals(16, rows.size)
        val valid = rows.map { assertIs<CsvRow.Valid>(it).record }
        assertEquals(15, valid.map { it.transactionId }.distinct().size)
        val first = valid.first()
        assertEquals("a1b2c3d4-e5f6-7890-abcd-ef1234567890", first.transactionId)
        assertEquals(BigDecimal("250.00"), first.amount)
        assertEquals(Instant.parse("2025-03-15T10:30:00Z"), first.settledAt)
        assertEquals(ProcessorStatus.REVERSED, valid.single { it.transactionId.startsWith("a3b4") }.status)
    }

    @Test
    fun `handles quoted fields with commas and a UTF-8 byte order mark`() {
        val csv = "﻿$header\n" +
            "tx-1,\"MERCH,001\",10.50,brl,2025-03-15T10:30:00Z,\"PS,1\",settled\n"

        val rows = reader.read(csv.byteInputStream()) { it.toList() }

        val record = assertIs<CsvRow.Valid>(rows.single()).record
        assertEquals("MERCH,001", record.merchantId)
        assertEquals("PS,1", record.processorReference)
        assertEquals("BRL", record.currency)
    }

    @Test
    fun `invalid lines are reported with their line number and do not stop the file`() {
        val csv = "$header\n" +
            "tx-1,M1,abc,BRL,2025-03-15T10:30:00Z,PS-1,SETTLED\n" +
            "tx-2,M1,10.00,BRL,15/03/2025,PS-2,SETTLED\n" +
            "tx-3,M1,10.00,BRL,2025-03-15T10:30:00Z,PS-3,PENDING\n" +
            "tx-4,M1,10.00,BRL,2025-03-15T10:30:00Z,PS-4,SETTLED\n"

        val rows = reader.read(csv.byteInputStream()) { it.toList() }

        val invalid = rows.filterIsInstance<CsvRow.Invalid>()
        assertEquals(listOf(2L, 3L, 4L), invalid.map { it.lineNumber })
        assertTrue(invalid[0].message.contains("amount"))
        assertIs<CsvRow.Valid>(rows.last())
    }

    @Test
    fun `missing columns in the header are rejected`() {
        val csv = "transaction_id,merchant_id,amount\ntx-1,M1,10.00\n"

        val error = assertFailsWith<InvalidSettlementFileException> { reader.validateHeader(csv.byteInputStream()) }
        assertTrue(error.message.orEmpty().contains("settled_at"))
    }
}
