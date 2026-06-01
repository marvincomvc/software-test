package br.com.marvin.api.infrastructure.persistence.mapper

import br.com.marvin.api.domain.entity.Transaction
import br.com.marvin.api.infrastructure.persistence.entity.TransactionJpaEntity

fun TransactionJpaEntity.toDomain() = Transaction(
    id = id,
    transactionId = transactionId,
    merchantId = merchantId,
    amount = amount,
    currency = currency,
    createdAt = createdAt,
    status = status,
    description = description
)

fun Transaction.toJpaEntity() = TransactionJpaEntity(
    id = id,
    transactionId = transactionId,
    merchantId = merchantId,
    amount = amount,
    currency = currency,
    createdAt = createdAt,
    status = status,
    description = description
)
