package br.com.marvin.api.infrastructure.persistence.jpa

import br.com.marvin.api.infrastructure.persistence.entity.ReconciliationRunJpaEntity
import org.springframework.data.jpa.repository.JpaRepository
import java.time.LocalDate
import java.util.UUID

interface ReconciliationRunJpaRepository : JpaRepository<ReconciliationRunJpaEntity, UUID> {
    fun existsByReferenceDate(referenceDate: LocalDate): Boolean
}
