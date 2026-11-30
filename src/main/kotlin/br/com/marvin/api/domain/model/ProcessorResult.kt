package br.com.marvin.api.domain.model

data class ProcessorResult(
    val record: SettlementRecord,
    val internal: InternalTransaction?,
    val classification: Classification,
    val duplicateCount: Int,
    val duplicateConflict: Boolean,
)
