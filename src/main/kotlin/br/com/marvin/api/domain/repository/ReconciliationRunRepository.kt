package br.com.marvin.api.domain.repository

import br.com.marvin.api.domain.entity.ReconciliationRun
import java.time.LocalDate
import java.util.UUID

interface ReconciliationRunRepository {
    fun findById(id: UUID): ReconciliationRun?
    fun save(run: ReconciliationRun): ReconciliationRun
    fun existsByReferenceDate(referenceDate: LocalDate): Boolean
}