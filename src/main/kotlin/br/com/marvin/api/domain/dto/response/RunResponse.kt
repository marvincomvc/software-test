package br.com.marvin.api.domain.dto.response

import br.com.marvin.api.domain.enums.RunStatus
import br.com.marvin.api.domain.model.ReconciliationRun
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

data class RunResponse(
    val id: UUID,
    val status: RunStatus,
    val fileName: String,
    val fileSha256: String,
    val referenceDate: LocalDate,
    val windowStart: Instant,
    val windowEnd: Instant,
    val createdAt: Instant,
    val startedAt: Instant?,
    val finishedAt: Instant?,
    val totalRows: Int,
    val invalidRows: Int,
    val duplicateRows: Int,
    val errorMessage: String?,
) {
    companion object {
        fun from(run: ReconciliationRun) = RunResponse(
            id = run.id,
            status = run.status,
            fileName = run.fileName,
            fileSha256 = run.fileSha256,
            referenceDate = run.referenceDate,
            windowStart = run.windowStart,
            windowEnd = run.windowEnd,
            createdAt = run.createdAt,
            startedAt = run.startedAt,
            finishedAt = run.finishedAt,
            totalRows = run.totalRows,
            invalidRows = run.invalidRows,
            duplicateRows = run.duplicateRows,
            errorMessage = run.errorMessage,
        )
    }
}
