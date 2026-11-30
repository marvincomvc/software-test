package br.com.marvin.api.repository

import br.com.marvin.api.domain.model.PageResult
import br.com.marvin.api.domain.model.ReconciliationRun
import java.time.Instant
import java.util.UUID

interface ReconciliationRunRepository {

    fun insert(run: ReconciliationRun)

    fun findById(id: UUID): ReconciliationRun?

    fun findAll(page: Int, size: Int): PageResult<ReconciliationRun>

    fun markStarted(id: UUID, startedAt: Instant)

    fun markCompleted(id: UUID, finishedAt: Instant, totalRows: Int, invalidRows: Int, duplicateRows: Int)

    fun markFailed(id: UUID, finishedAt: Instant, errorMessage: String)
}
