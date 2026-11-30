package br.com.marvin.api.repository

import br.com.marvin.api.domain.enums.ReconciliationCategory
import br.com.marvin.api.domain.model.CategoryTotals
import br.com.marvin.api.domain.model.MerchantCategoryCount
import br.com.marvin.api.domain.model.PageResult
import br.com.marvin.api.domain.model.ProcessorResult
import br.com.marvin.api.domain.model.ReconciliationResult
import br.com.marvin.api.domain.model.ReconciliationWindow
import java.util.UUID

interface ReconciliationResultRepository {

    fun insertProcessorResults(runId: UUID, results: List<ProcessorResult>)

    fun insertUnreconciledInternal(runId: UUID, window: ReconciliationWindow): Int

    fun search(
        runId: UUID,
        category: ReconciliationCategory?,
        merchantId: String?,
        page: Int,
        size: Int,
    ): PageResult<ReconciliationResult>

    fun categoryTotals(runId: UUID): Map<ReconciliationCategory, CategoryTotals>

    fun merchantCategoryCounts(runId: UUID): List<MerchantCategoryCount>

    fun sumDuplicateCount(runId: UUID): Int
}
