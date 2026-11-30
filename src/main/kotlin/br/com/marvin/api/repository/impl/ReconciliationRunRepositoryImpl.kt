package br.com.marvin.api.repository.impl

import br.com.marvin.api.domain.enums.RunStatus
import br.com.marvin.api.domain.model.PageResult
import br.com.marvin.api.domain.model.ReconciliationRun
import br.com.marvin.api.repository.ReconciliationRunRepository
import br.com.marvin.api.utils.getInstant
import br.com.marvin.api.utils.getUuid
import br.com.marvin.api.utils.toOffsetDateTime
import org.springframework.jdbc.core.RowMapper
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import org.springframework.stereotype.Repository
import java.time.Instant
import java.util.UUID

@Repository
class ReconciliationRunRepositoryImpl(
    private val jdbc: NamedParameterJdbcTemplate,
) : ReconciliationRunRepository {

    override fun insert(run: ReconciliationRun) {
        jdbc.update(
            """
            INSERT INTO reconciliation_run (
                id, file_name, file_sha256, reference_date, window_start, window_end, status, created_at,
                started_at, finished_at, total_rows, invalid_rows, duplicate_rows, error_message)
            VALUES (
                :id, :fileName, :fileSha256, :referenceDate, :windowStart, :windowEnd, :status, :createdAt,
                :startedAt, :finishedAt, :totalRows, :invalidRows, :duplicateRows, :errorMessage)
            """.trimIndent(),
            MapSqlParameterSource()
                .addValue("id", run.id)
                .addValue("fileName", run.fileName)
                .addValue("fileSha256", run.fileSha256)
                .addValue("referenceDate", run.referenceDate)
                .addValue("windowStart", run.windowStart.toOffsetDateTime())
                .addValue("windowEnd", run.windowEnd.toOffsetDateTime())
                .addValue("status", run.status.name)
                .addValue("createdAt", run.createdAt.toOffsetDateTime())
                .addValue("startedAt", run.startedAt?.toOffsetDateTime())
                .addValue("finishedAt", run.finishedAt?.toOffsetDateTime())
                .addValue("totalRows", run.totalRows)
                .addValue("invalidRows", run.invalidRows)
                .addValue("duplicateRows", run.duplicateRows)
                .addValue("errorMessage", run.errorMessage),
        )
    }

    override fun findById(id: UUID): ReconciliationRun? =
        jdbc.query("$SELECT_RUN WHERE id = :id", MapSqlParameterSource("id", id), ROW_MAPPER).firstOrNull()

    override fun findAll(page: Int, size: Int): PageResult<ReconciliationRun> {
        val content = jdbc.query(
            "$SELECT_RUN ORDER BY created_at DESC, id LIMIT :limit OFFSET :offset",
            MapSqlParameterSource().addValue("limit", size).addValue("offset", page.toLong() * size),
            ROW_MAPPER,
        )
        val total = jdbc.queryForObject(
            "SELECT COUNT(*) FROM reconciliation_run",
            MapSqlParameterSource(),
            Long::class.java,
        ) ?: 0L
        return PageResult(content, page, size, total)
    }

    override fun markStarted(id: UUID, startedAt: Instant) {
        jdbc.update(
            "UPDATE reconciliation_run SET started_at = :startedAt WHERE id = :id",
            MapSqlParameterSource().addValue("id", id).addValue("startedAt", startedAt.toOffsetDateTime()),
        )
    }

    override fun markCompleted(id: UUID, finishedAt: Instant, totalRows: Int, invalidRows: Int, duplicateRows: Int) {
        jdbc.update(
            """
            UPDATE reconciliation_run
            SET status = :status, finished_at = :finishedAt, total_rows = :totalRows,
                invalid_rows = :invalidRows, duplicate_rows = :duplicateRows
            WHERE id = :id
            """.trimIndent(),
            MapSqlParameterSource()
                .addValue("id", id)
                .addValue("status", RunStatus.COMPLETED.name)
                .addValue("finishedAt", finishedAt.toOffsetDateTime())
                .addValue("totalRows", totalRows)
                .addValue("invalidRows", invalidRows)
                .addValue("duplicateRows", duplicateRows),
        )
    }

    override fun markFailed(id: UUID, finishedAt: Instant, errorMessage: String) {
        jdbc.update(
            """
            UPDATE reconciliation_run
            SET status = :status, finished_at = :finishedAt, error_message = :errorMessage
            WHERE id = :id
            """.trimIndent(),
            MapSqlParameterSource()
                .addValue("id", id)
                .addValue("status", RunStatus.FAILED.name)
                .addValue("finishedAt", finishedAt.toOffsetDateTime())
                .addValue("errorMessage", errorMessage.take(1000)),
        )
    }

    private companion object {
        const val SELECT_RUN = """
            SELECT id, file_name, file_sha256, reference_date, window_start, window_end, status, created_at,
                   started_at, finished_at, total_rows, invalid_rows, duplicate_rows, error_message
            FROM reconciliation_run
        """

        val ROW_MAPPER = RowMapper { rs, _ ->
            ReconciliationRun(
                id = rs.getUuid("id"),
                fileName = rs.getString("file_name"),
                fileSha256 = rs.getString("file_sha256"),
                referenceDate = rs.getDate("reference_date").toLocalDate(),
                windowStart = requireNotNull(rs.getInstant("window_start")),
                windowEnd = requireNotNull(rs.getInstant("window_end")),
                status = RunStatus.valueOf(rs.getString("status")),
                createdAt = requireNotNull(rs.getInstant("created_at")),
                startedAt = rs.getInstant("started_at"),
                finishedAt = rs.getInstant("finished_at"),
                totalRows = rs.getInt("total_rows"),
                invalidRows = rs.getInt("invalid_rows"),
                duplicateRows = rs.getInt("duplicate_rows"),
                errorMessage = rs.getString("error_message"),
            )
        }
    }
}
