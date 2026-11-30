package br.com.marvin.api.repository

import br.com.marvin.api.domain.model.CsvRow
import java.util.UUID

interface ReconciliationRowErrorRepository {

    fun insertAll(runId: UUID, errors: List<CsvRow.Invalid>)
}
