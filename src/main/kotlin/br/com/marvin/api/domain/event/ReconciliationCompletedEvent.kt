package br.com.marvin.api.domain.event

import br.com.marvin.api.domain.enums.ReconciliationCategory
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

data class ReconciliationCompletedEvent(
    val runId: UUID,
    val referenceDate: LocalDate,
    val fileName: String,
    val finishedAt: Instant,
    val totalTransactions: Long,
    val countsByCategory: Map<ReconciliationCategory, Long>,
    val discrepancyPercentage: BigDecimal,
    val alertThresholdPercentage: BigDecimal,
    val alertTriggered: Boolean,
)
