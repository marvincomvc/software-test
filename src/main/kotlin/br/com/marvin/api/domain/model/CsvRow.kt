package br.com.marvin.api.domain.model

sealed interface CsvRow {
    val lineNumber: Long

    data class Valid(override val lineNumber: Long, val record: SettlementRecord) : CsvRow

    data class Invalid(override val lineNumber: Long, val rawLine: String, val message: String) : CsvRow
}
