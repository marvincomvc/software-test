package br.com.marvin.api.repository.impl

import br.com.marvin.api.domain.model.CsvRow
import br.com.marvin.api.repository.ReconciliationRowErrorRepository
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
class ReconciliationRowErrorRepositoryImpl(
    private val jdbc: NamedParameterJdbcTemplate,
) : ReconciliationRowErrorRepository {

    override fun insertAll(runId: UUID, errors: List<CsvRow.Invalid>) {
        if (errors.isEmpty()) return
        jdbc.batchUpdate(
            """
            INSERT INTO reconciliation_row_error (run_id, line_number, raw_line, message)
            VALUES (:runId, :lineNumber, :rawLine, :message)
            """.trimIndent(),
            errors.map {
                MapSqlParameterSource()
                    .addValue("runId", runId)
                    .addValue("lineNumber", it.lineNumber)
                    .addValue("rawLine", it.rawLine.take(2000))
                    .addValue("message", it.message.take(500))
            }.toTypedArray(),
        )
    }
}
