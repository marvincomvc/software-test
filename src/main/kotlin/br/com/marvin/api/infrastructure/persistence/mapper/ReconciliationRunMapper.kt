package br.com.marvin.api.infrastructure.persistence.mapper

import br.com.marvin.api.domain.entity.ReconciliationEntry
import br.com.marvin.api.domain.entity.ReconciliationRun
import br.com.marvin.api.infrastructure.persistence.entity.ReconciliationEntryJpaEntity
import br.com.marvin.api.infrastructure.persistence.entity.ReconciliationRunJpaEntity

fun ReconciliationRun.toJpaEntity(): ReconciliationRunJpaEntity {
    val runJpa = ReconciliationRunJpaEntity(
        id = id,
        referenceDate = referenceDate,
        fileName = fileName,
        storageKey = storageKey,
        status = status,
        startedAt = startedAt,
        finishedAt = finishedAt
    )
    entries.mapTo(runJpa.entries) { it.toJpaEntity(runJpa) }
    return runJpa
}

fun ReconciliationEntry.toJpaEntity(run: ReconciliationRunJpaEntity) = ReconciliationEntryJpaEntity(
    id = id,
    run = run,
    transactionId = transactionId,
    merchantId = merchantId,
    category = category,
    processorAmount = processorAmount,
    internalAmount = internalAmount,
    difference = difference,
    processorStatus = processorStatus
)

fun ReconciliationRunJpaEntity.toDomain() = ReconciliationRun(
    id = id,
    referenceDate = referenceDate,
    fileName = fileName,
    storageKey = storageKey,
    status = status,
    startedAt = startedAt,
    finishedAt = finishedAt,
    entries = entries.map { it.toDomain() }
)

fun ReconciliationEntryJpaEntity.toDomain() = ReconciliationEntry(
    id = id,
    transactionId = transactionId,
    merchantId = merchantId,
    category = category,
    processorAmount = processorAmount,
    internalAmount = internalAmount,
    difference = difference,
    processorStatus = processorStatus
)
