package br.com.marvin.api.domain.entity

import java.time.Instant
import java.time.LocalDate
import java.util.UUID

data class ReconciliationRun(
    val id: UUID,
    val referenceDate: LocalDate,
    val fileName: String,
    val storageKey: String?,
    val status: RunStatus,
    val startedAt: Instant,
    val finishedAt: Instant?,
    val entries: List<ReconciliationEntry>
)

enum class RunStatus { IN_PROGRESS, COMPLETED, FAILED }
