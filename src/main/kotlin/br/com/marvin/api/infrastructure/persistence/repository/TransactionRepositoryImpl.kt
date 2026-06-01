package br.com.marvin.api.infrastructure.persistence.repository

import br.com.marvin.api.domain.entity.Transaction
import br.com.marvin.api.domain.repository.TransactionRepository
import br.com.marvin.api.infrastructure.persistence.jpa.TransactionJpaRepository
import br.com.marvin.api.infrastructure.persistence.mapper.toDomain
import br.com.marvin.api.infrastructure.persistence.mapper.toJpaEntity
import org.springframework.stereotype.Repository
import java.time.Instant
import java.util.UUID

@Repository
class TransactionRepositoryImpl(
    private val jpaRepository: TransactionJpaRepository
) : TransactionRepository {

    override fun findById(id: UUID): Transaction? =
        jpaRepository.findById(id).map { it.toDomain() }.orElse(null)

    override fun save(transaction: Transaction): Transaction =
        jpaRepository.save(transaction.toJpaEntity()).toDomain()

    override fun findByCreatedAtBetween(from: Instant, to: Instant): List<Transaction> =
        jpaRepository.findByCreatedAtBetween(from, to).map { it.toDomain() }
}
