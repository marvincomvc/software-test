package br.com.marvin.api.domain.model

import java.math.BigDecimal
import java.time.Instant

data class InternalTransaction(
    val transactionId: String,
    val merchantId: String,
    val amount: BigDecimal,
    val currency: String,
    val createdAt: Instant,
    val status: String,
    val description: String? = null,
)
