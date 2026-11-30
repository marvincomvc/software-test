package br.com.marvin.api.domain.exception

import java.util.UUID

class RunNotFoundException(runId: UUID) : RuntimeException("Reconciliation run $runId not found")
