package br.com.marvin.api.domain.exception

import br.com.marvin.api.domain.enums.RunStatus
import java.util.UUID

class RunNotCompletedException(runId: UUID, status: RunStatus) :
    RuntimeException("Reconciliation run $runId is $status; results are only available for COMPLETED runs")
