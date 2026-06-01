package br.com.marvin.api.infrastructure.csv

import org.springframework.stereotype.Component
import java.math.BigDecimal
import java.time.Instant

data class SettlementCsvRow(
    val transactionId: String,
    val merchantId: String,
    val amount: BigDecimal,
    val currency: String,
    val settledAt: Instant,
    val processorReference: String,
    val status: String
)

@Component
class SettlementCsvParser {

    fun parse(content: String): List<SettlementCsvRow> {
        val lines = content.trim().lines()
        if (lines.size < 2) return emptyList()

        return lines.drop(1)
            .filter { it.isNotBlank() }
            .map { line ->
                val cols = parseLine(line)
                require(cols.size >= 7) { "Invalid CSV line: $line" }
                SettlementCsvRow(
                    transactionId = cols[0].trim(),
                    merchantId = cols[1].trim(),
                    amount = BigDecimal(cols[2].trim()),
                    currency = cols[3].trim(),
                    settledAt = Instant.parse(cols[4].trim()),
                    processorReference = cols[5].trim(),
                    status = cols[6].trim()
                )
            }
    }

    private fun parseLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false

        for (ch in line) {
            when (ch) {
                '"' -> inQuotes = !inQuotes
                ',' if !inQuotes -> {
                    result.add(current.toString())
                    current.clear()
                }

                else -> current.append(ch)
            }
        }
        result.add(current.toString())
        return result
    }
}
