package br.com.marvin.api.application.usecase

import br.com.marvin.api.domain.entity.ReconciliationCategory
import br.com.marvin.api.domain.entity.ReconciliationRun
import br.com.marvin.api.domain.repository.ReconciliationRunRepository
import org.springframework.stereotype.Service
import java.util.UUID

data class ReconciliationRunFilter(
    val category: ReconciliationCategory? = null,
    val merchantId: String? = null
)

@Service
class GetReconciliationRunUseCase(
    private val reconciliationRunRepository: ReconciliationRunRepository
) {
    fun execute(id: UUID, filter: ReconciliationRunFilter = ReconciliationRunFilter()): ReconciliationRun? {
        val run = reconciliationRunRepository.findById(id) ?: return null
        if (filter.category == null && filter.merchantId == null) return run
        return run.copy(
            entries = run.entries.filter { entry ->
                (filter.category == null || entry.category == filter.category) &&
                        (filter.merchantId == null || entry.merchantId == filter.merchantId)
            }
        )
    }
}
