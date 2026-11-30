package br.com.marvin.api.service.impl

import br.com.marvin.api.domain.enums.ProcessorStatus
import br.com.marvin.api.domain.exception.InvalidSettlementFileException
import br.com.marvin.api.domain.model.CsvRow
import br.com.marvin.api.domain.model.SettlementRecord
import br.com.marvin.api.service.CsvSettlementReader
import org.apache.commons.csv.CSVFormat
import org.apache.commons.csv.CSVParser
import org.apache.commons.csv.CSVRecord
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.time.Instant
import java.time.format.DateTimeParseException

@Service
class CsvSettlementReaderImpl : CsvSettlementReader {

    private val log = LoggerFactory.getLogger(javaClass)

    override fun <T> read(input: InputStream, block: (Sequence<CsvRow>) -> T): T =
        open(input).use { parser ->
            validateHeader(parser)
            block(parser.asSequence().map(::toRow))
        }

    override fun validateHeader(input: InputStream) {
        open(input).use(::validateHeader)
    }

    private fun open(input: InputStream): CSVParser {
        val reader = BufferedReader(InputStreamReader(input, Charsets.UTF_8))
        skipByteOrderMark(reader)
        return CSV_FORMAT.parse(reader)
    }

    private fun skipByteOrderMark(reader: BufferedReader) {
        reader.mark(1)
        if (reader.read() != BYTE_ORDER_MARK) reader.reset()
    }

    private fun validateHeader(parser: CSVParser) {
        val header = parser.headerNames.map { it.trim().lowercase() }.toSet()
        log.debug("Settlement file header: {}", header)
        if (header.isEmpty()) throw InvalidSettlementFileException("Settlement file is empty or has no header line")
        val missing = REQUIRED_COLUMNS - header
        if (missing.isNotEmpty()) {
            throw InvalidSettlementFileException("Settlement file header is missing columns: ${missing.sorted()}")
        }
    }

    private fun toRow(csv: CSVRecord): CsvRow {
        val lineNumber = csv.recordNumber + 1
        return try {
            CsvRow.Valid(lineNumber, parse(csv))
        } catch (e: IllegalArgumentException) {
            CsvRow.Invalid(lineNumber, csv.values().joinToString(","), e.message ?: "invalid line")
        }
    }

    private fun parse(csv: CSVRecord): SettlementRecord {
        fun field(name: String): String {
            require(csv.isSet(name)) { "missing column '$name'" }
            return csv.get(name).trim()
        }

        fun required(name: String): String = field(name).also { require(it.isNotEmpty()) { "'$name' is empty" } }

        val amountText = required("amount")
        val amount = amountText.toBigDecimalOrNull()
            ?: throw IllegalArgumentException("'amount' is not a decimal number: '$amountText'")

        val currency = required("currency").uppercase()
        require(currency.length == 3 && currency.all { it in 'A'..'Z' }) { "'currency' is not ISO 4217: '$currency'" }

        val settledAtText = required("settled_at")
        val settledAt = try {
            Instant.parse(settledAtText)
        } catch (_: DateTimeParseException) {
            throw IllegalArgumentException("'settled_at' is not an ISO-8601 UTC timestamp: '$settledAtText'")
        }

        val statusText = required("status").uppercase()
        val status = ProcessorStatus.entries.firstOrNull { it.name == statusText }
            ?: throw IllegalArgumentException("'status' must be one of ${ProcessorStatus.entries}: '$statusText'")

        return SettlementRecord(
            transactionId = required("transaction_id"),
            merchantId = required("merchant_id"),
            amount = amount,
            currency = currency,
            settledAt = settledAt,
            processorReference = field("processor_reference").ifEmpty { null },
            status = status,
        )
    }

    private companion object {
        const val BYTE_ORDER_MARK = 0xFEFF

        val REQUIRED_COLUMNS = setOf(
            "transaction_id", "merchant_id", "amount", "currency", "settled_at", "processor_reference", "status",
        )

        val CSV_FORMAT: CSVFormat = CSVFormat.DEFAULT.builder()
            .setHeader()
            .setSkipHeaderRecord(true)
            .setIgnoreEmptyLines(true)
            .setIgnoreHeaderCase(true)
            .setTrim(true)
            .get()
    }
}
