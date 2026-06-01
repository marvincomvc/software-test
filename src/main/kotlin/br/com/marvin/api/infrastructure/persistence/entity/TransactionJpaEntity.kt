package br.com.marvin.api.infrastructure.persistence.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "internal_transaction")
class TransactionJpaEntity(
    @Id
    val id: UUID,

    @Column(name = "transaction_id", nullable = false, unique = true)
    val transactionId: String,

    @Column(name = "merchant_id", nullable = false)
    val merchantId: String,

    @Column(nullable = false, precision = 19, scale = 2)
    val amount: BigDecimal,

    @Column(nullable = false, length = 3)
    val currency: String,

    @Column(name = "created_at", nullable = false)
    val createdAt: Instant,

    @Column(nullable = false)
    val status: String,

    @Column
    val description: String?
)
