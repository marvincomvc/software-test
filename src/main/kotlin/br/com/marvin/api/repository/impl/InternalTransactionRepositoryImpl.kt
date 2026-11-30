package br.com.marvin.api.repository.impl

import br.com.marvin.api.domain.model.InternalTransaction
import br.com.marvin.api.repository.InternalTransactionRepository
import br.com.marvin.api.utils.getInstant
import br.com.marvin.api.utils.toOffsetDateTime
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import org.springframework.stereotype.Repository

@Repository
class InternalTransactionRepositoryImpl(
    private val jdbc: NamedParameterJdbcTemplate,
) : InternalTransactionRepository {

    override fun findByIds(ids: Collection<String>): Map<String, InternalTransaction> {
        if (ids.isEmpty()) return emptyMap()
        return jdbc.query(
            """
            SELECT transaction_id, merchant_id, amount, currency, created_at, status, description
            FROM internal_transaction
            WHERE transaction_id IN (:ids)
            """.trimIndent(),
            MapSqlParameterSource("ids", ids),
        ) { rs, _ ->
            InternalTransaction(
                transactionId = rs.getString("transaction_id"),
                merchantId = rs.getString("merchant_id"),
                amount = rs.getBigDecimal("amount"),
                currency = rs.getString("currency"),
                createdAt = requireNotNull(rs.getInstant("created_at")),
                status = rs.getString("status"),
                description = rs.getString("description"),
            )
        }.associateBy { it.transactionId }
    }

    override fun insertIgnoringExisting(transactions: List<InternalTransaction>): Int {
        if (transactions.isEmpty()) return 0
        val countBefore = countAll()
        jdbc.batchUpdate(
            """
            INSERT INTO internal_transaction (transaction_id, merchant_id, amount, currency, created_at, status, description)
            VALUES (:transactionId, :merchantId, :amount, :currency, :createdAt, :status, :description)
            ON CONFLICT (transaction_id) DO NOTHING
            """.trimIndent(),
            transactions.map {
                MapSqlParameterSource()
                    .addValue("transactionId", it.transactionId)
                    .addValue("merchantId", it.merchantId)
                    .addValue("amount", it.amount)
                    .addValue("currency", it.currency)
                    .addValue("createdAt", it.createdAt.toOffsetDateTime())
                    .addValue("status", it.status)
                    .addValue("description", it.description)
            }.toTypedArray(),
        )
        return (countAll() - countBefore).toInt()
    }

    private fun countAll(): Long =
        jdbc.queryForObject("SELECT COUNT(*) FROM internal_transaction", MapSqlParameterSource(), Long::class.java) ?: 0L
}
