package br.com.marvin.api.domain.repository

import br.com.marvin.api.domain.entity.Transaction
import java.time.Instant
import java.util.UUID

interface TransactionRepository {
    fun findById(id: UUID): Transaction?
    fun save(transaction: Transaction): Transaction
    fun findByCreatedAtBetween(from: Instant, to: Instant): List<Transaction>
}