package br.com.marvin.api.domain.model

import br.com.marvin.api.domain.enums.RunStatus
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

data class ReconciliationRun(
    val id: UUID,
    val fileName: String,
    val fileSha256: String,
    val referenceDate: LocalDate,
    val windowStart: Instant,
    val windowEnd: Instant,
    val status: RunStatus,
    val createdAt: Instant,
    val startedAt: Instant? = null,
    val finishedAt: Instant? = null,
    val totalRows: Int = 0,
    val invalidRows: Int = 0,
    val duplicateRows: Int = 0,
    val errorMessage: String? = null,
) {
    val window: ReconciliationWindow
        get() = ReconciliationWindow(windowStart, windowEnd)
}
