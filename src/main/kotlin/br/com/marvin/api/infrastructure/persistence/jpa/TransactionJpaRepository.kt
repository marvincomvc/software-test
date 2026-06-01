package br.com.marvin.api.infrastructure.persistence.jpa

import br.com.marvin.api.infrastructure.persistence.entity.TransactionJpaEntity
import org.springframework.data.jpa.repository.JpaRepository
import java.time.Instant
import java.util.UUID

interface TransactionJpaRepository : JpaRepository<TransactionJpaEntity, UUID> {
    fun findByCreatedAtBetween(from: Instant, to: Instant): List<TransactionJpaEntity>
}
