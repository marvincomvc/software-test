package br.com.marvin.api.infrastructure.persistence.repository

import br.com.marvin.api.domain.entity.ReconciliationRun
import br.com.marvin.api.domain.repository.ReconciliationRunRepository
import br.com.marvin.api.infrastructure.persistence.jpa.ReconciliationRunJpaRepository
import br.com.marvin.api.infrastructure.persistence.mapper.toDomain
import br.com.marvin.api.infrastructure.persistence.mapper.toJpaEntity
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate
import java.util.*

@Repository
class ReconciliationRunRepositoryImpl(
    private val jpaRepository: ReconciliationRunJpaRepository
) : ReconciliationRunRepository {

    @Transactional(readOnly = true)
    override fun findById(id: UUID): ReconciliationRun? =
        jpaRepository.findById(id).map { it.toDomain() }.orElse(null)

    @Transactional
    override fun save(run: ReconciliationRun): ReconciliationRun =
        jpaRepository.save(run.toJpaEntity()).toDomain()

    @Transactional(readOnly = true)
    override fun existsByReferenceDate(referenceDate: LocalDate): Boolean =
        jpaRepository.existsByReferenceDate(referenceDate)
}
