package br.com.marvin.api.infrastructure.persistence.entity

import br.com.marvin.api.domain.entity.ReconciliationCategory
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import java.math.BigDecimal
import java.util.UUID

@Entity
@Table(name = "reconciliation_entry")
class ReconciliationEntryJpaEntity(
    @Id
    val id: UUID,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "run_id", nullable = false)
    var run: ReconciliationRunJpaEntity,

    @Column(name = "transaction_id", nullable = false)
    val transactionId: String,

    @Column(name = "merchant_id")
    val merchantId: String?,

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    val category: ReconciliationCategory,

    @Column(name = "processor_amount", precision = 19, scale = 2)
    val processorAmount: BigDecimal?,

    @Column(name = "internal_amount", precision = 19, scale = 2)
    val internalAmount: BigDecimal?,

    @Column(precision = 19, scale = 2)
    val difference: BigDecimal?,

    @Column(name = "processor_status")
    val processorStatus: String?
)
