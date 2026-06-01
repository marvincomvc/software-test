package br.com.marvin.api.domain.entity

import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

data class Transaction(
    val id: UUID,
    val transactionId: String,
    val merchantId: String,
    val amount: BigDecimal,
    val currency: String,
    val createdAt: Instant,
    val status: String,
    val description: String?
)