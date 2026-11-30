package br.com.marvin.api.service

import java.nio.file.Path
import java.util.UUID

interface ReconciliationProcessor {

    fun process(runId: UUID, file: Path)
}
