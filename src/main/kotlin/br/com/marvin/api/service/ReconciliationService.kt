package br.com.marvin.api.service

import br.com.marvin.api.domain.enums.ReconciliationCategory
import br.com.marvin.api.domain.model.PageResult
import br.com.marvin.api.domain.model.ReconciliationResult
import br.com.marvin.api.domain.model.ReconciliationRun
import br.com.marvin.api.domain.model.RunStatistics
import java.io.InputStream
import java.util.UUID

interface ReconciliationService {

    fun startRun(fileName: String, content: InputStream, rawReferenceDate: String?): ReconciliationRun

    fun getRun(runId: UUID): ReconciliationRun

    fun listRuns(page: Int, size: Int): PageResult<ReconciliationRun>

    fun findResults(
        runId: UUID,
        category: ReconciliationCategory?,
        merchantId: String?,
        page: Int,
        size: Int,
    ): PageResult<ReconciliationResult>

    fun statistics(runId: UUID): RunStatistics
}
