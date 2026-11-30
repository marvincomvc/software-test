package br.com.marvin.api.repository.impl

import br.com.marvin.api.domain.enums.MismatchReason
import br.com.marvin.api.domain.enums.ReconciliationCategory
import br.com.marvin.api.domain.model.CategoryTotals
import br.com.marvin.api.domain.model.MerchantCategoryCount
import br.com.marvin.api.domain.model.PageResult
import br.com.marvin.api.domain.model.ProcessorResult
import br.com.marvin.api.domain.model.ReconciliationResult
import br.com.marvin.api.domain.model.ReconciliationWindow
import br.com.marvin.api.repository.ReconciliationResultRepository
import br.com.marvin.api.utils.getInstant
import br.com.marvin.api.utils.getUuid
import br.com.marvin.api.utils.toOffsetDateTime
import org.springframework.jdbc.core.RowMapper
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
class ReconciliationResultRepositoryImpl(
    private val jdbc: NamedParameterJdbcTemplate,
) : ReconciliationResultRepository {

    override fun insertProcessorResults(runId: UUID, results: List<ProcessorResult>) {
        if (results.isEmpty()) return
        jdbc.batchUpdate(
            """
            INSERT INTO reconciliation_result AS r (
                run_id, transaction_id, merchant_id, category, reason, processor_amount, internal_amount,
                amount_difference, currency, processor_status, internal_status, settled_at, internal_created_at,
                processor_reference, duplicate_count, duplicate_conflict)
            VALUES (
                :runId, :transactionId, :merchantId, :category, :reason, :processorAmount, :internalAmount,
                :amountDifference, :currency, :processorStatus, :internalStatus, :settledAt, :internalCreatedAt,
                :processorReference, :duplicateCount, :duplicateConflict)
            ON CONFLICT (run_id, transaction_id) DO UPDATE SET
                duplicate_count = r.duplicate_count + 1 + EXCLUDED.duplicate_count,
                duplicate_conflict = r.duplicate_conflict OR EXCLUDED.duplicate_conflict
                    OR r.processor_amount IS DISTINCT FROM EXCLUDED.processor_amount
                    OR r.processor_status IS DISTINCT FROM EXCLUDED.processor_status
            """.trimIndent(),
            results.map { it.toParameters(runId) }.toTypedArray(),
        )
    }

    override fun insertUnreconciledInternal(runId: UUID, window: ReconciliationWindow): Int =
        jdbc.update(
            """
            INSERT INTO reconciliation_result (
                run_id, transaction_id, merchant_id, category, internal_amount, currency,
                internal_status, internal_created_at)
            SELECT :runId, i.transaction_id, i.merchant_id, :category, i.amount, i.currency, i.status, i.created_at
            FROM internal_transaction i
            WHERE i.created_at >= :windowStart
              AND i.created_at < :windowEnd
              AND NOT EXISTS (
                  SELECT 1 FROM reconciliation_result r
                  WHERE r.run_id = :runId AND r.transaction_id = i.transaction_id)
            """.trimIndent(),
            MapSqlParameterSource()
                .addValue("runId", runId)
                .addValue("category", ReconciliationCategory.UNRECONCILED_INTERNAL.name)
                .addValue("windowStart", window.start.toOffsetDateTime())
                .addValue("windowEnd", window.endExclusive.toOffsetDateTime()),
        )

    override fun search(
        runId: UUID,
        category: ReconciliationCategory?,
        merchantId: String?,
        page: Int,
        size: Int,
    ): PageResult<ReconciliationResult> {
        val params = MapSqlParameterSource("runId", runId)
        val conditions = mutableListOf("run_id = :runId")
        category?.let {
            conditions += "category = :category"
            params.addValue("category", it.name)
        }
        merchantId?.let {
            conditions += "merchant_id = :merchantId"
            params.addValue("merchantId", it)
        }
        val where = conditions.joinToString(" AND ")

        val total = jdbc.queryForObject(
            "SELECT COUNT(*) FROM reconciliation_result WHERE $where",
            params,
            Long::class.java,
        ) ?: 0L
        params.addValue("limit", size).addValue("offset", page.toLong() * size)
        val content = jdbc.query(
            "$SELECT_RESULT WHERE $where ORDER BY id LIMIT :limit OFFSET :offset",
            params,
            ROW_MAPPER,
        )
        return PageResult(content, page, size, total)
    }

    override fun categoryTotals(runId: UUID): Map<ReconciliationCategory, CategoryTotals> =
        jdbc.query(
            """
            SELECT category, COUNT(*) AS total,
                   COALESCE(SUM(processor_amount), 0) AS processor_amount,
                   COALESCE(SUM(internal_amount), 0) AS internal_amount
            FROM reconciliation_result
            WHERE run_id = :runId
            GROUP BY category
            """.trimIndent(),
            MapSqlParameterSource("runId", runId),
        ) { rs, _ ->
            ReconciliationCategory.valueOf(rs.getString("category")) to CategoryTotals(
                count = rs.getLong("total"),
                processorAmount = rs.getBigDecimal("processor_amount"),
                internalAmount = rs.getBigDecimal("internal_amount"),
            )
        }.toMap()

    override fun merchantCategoryCounts(runId: UUID): List<MerchantCategoryCount> =
        jdbc.query(
            """
            SELECT merchant_id, category, COUNT(*) AS total
            FROM reconciliation_result
            WHERE run_id = :runId
            GROUP BY merchant_id, category
            ORDER BY merchant_id
            """.trimIndent(),
            MapSqlParameterSource("runId", runId),
        ) { rs, _ ->
            MerchantCategoryCount(
                merchantId = rs.getString("merchant_id"),
                category = ReconciliationCategory.valueOf(rs.getString("category")),
                count = rs.getLong("total"),
            )
        }

    override fun sumDuplicateCount(runId: UUID): Int =
        jdbc.queryForObject(
            "SELECT COALESCE(SUM(duplicate_count), 0) FROM reconciliation_result WHERE run_id = :runId",
            MapSqlParameterSource("runId", runId),
            Int::class.java,
        ) ?: 0

    private fun ProcessorResult.toParameters(runId: UUID) = MapSqlParameterSource()
        .addValue("runId", runId)
        .addValue("transactionId", record.transactionId)
        .addValue("merchantId", record.merchantId)
        .addValue("category", classification.category.name)
        .addValue("reason", classification.reason?.name)
        .addValue("processorAmount", record.amount)
        .addValue("internalAmount", internal?.amount)
        .addValue("amountDifference", classification.amountDifference)
        .addValue("currency", record.currency)
        .addValue("processorStatus", record.status.name)
        .addValue("internalStatus", internal?.status)
        .addValue("settledAt", record.settledAt.toOffsetDateTime())
        .addValue("internalCreatedAt", internal?.createdAt?.toOffsetDateTime())
        .addValue("processorReference", record.processorReference)
        .addValue("duplicateCount", duplicateCount)
        .addValue("duplicateConflict", duplicateConflict)

    private companion object {
        const val SELECT_RESULT = """
            SELECT id, run_id, transaction_id, merchant_id, category, reason, processor_amount, internal_amount,
                   amount_difference, currency, processor_status, internal_status, settled_at, internal_created_at,
                   processor_reference, duplicate_count, duplicate_conflict
            FROM reconciliation_result
        """

        val ROW_MAPPER = RowMapper { rs, _ ->
            ReconciliationResult(
                id = rs.getLong("id"),
                runId = rs.getUuid("run_id"),
                transactionId = rs.getString("transaction_id"),
                merchantId = rs.getString("merchant_id"),
                category = ReconciliationCategory.valueOf(rs.getString("category")),
                reason = rs.getString("reason")?.let(MismatchReason::valueOf),
                processorAmount = rs.getBigDecimal("processor_amount"),
                internalAmount = rs.getBigDecimal("internal_amount"),
                amountDifference = rs.getBigDecimal("amount_difference"),
                currency = rs.getString("currency"),
                processorStatus = rs.getString("processor_status"),
                internalStatus = rs.getString("internal_status"),
                settledAt = rs.getInstant("settled_at"),
                internalCreatedAt = rs.getInstant("internal_created_at"),
                processorReference = rs.getString("processor_reference"),
                duplicateCount = rs.getInt("duplicate_count"),
                duplicateConflict = rs.getBoolean("duplicate_conflict"),
            )
        }
    }
}
