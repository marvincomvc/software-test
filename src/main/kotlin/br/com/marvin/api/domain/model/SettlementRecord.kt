package br.com.marvin.api.domain.model

import br.com.marvin.api.domain.enums.ProcessorStatus
import java.math.BigDecimal
import java.time.Instant

data class SettlementRecord(
    val transactionId: String,
    val merchantId: String,
    val amount: BigDecimal,
    val currency: String,
    val settledAt: Instant,
    val processorReference: String?,
    val status: ProcessorStatus,
)
