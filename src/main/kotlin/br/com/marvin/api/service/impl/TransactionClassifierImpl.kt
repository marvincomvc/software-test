package br.com.marvin.api.service.impl

import br.com.marvin.api.config.ReconciliationProperties
import br.com.marvin.api.domain.enums.MismatchReason
import br.com.marvin.api.domain.enums.ProcessorStatus
import br.com.marvin.api.domain.enums.ReconciliationCategory
import br.com.marvin.api.domain.model.Classification
import br.com.marvin.api.domain.model.InternalTransaction
import br.com.marvin.api.domain.model.SettlementRecord
import br.com.marvin.api.service.TransactionClassifier
import org.springframework.stereotype.Service

@Service
class TransactionClassifierImpl(properties: ReconciliationProperties) : TransactionClassifier {

    private val tolerance = properties.tolerance

    init {
        require(tolerance.signum() >= 0) { "tolerance must not be negative" }
    }

    override fun classify(processor: SettlementRecord, internal: InternalTransaction?): Classification {
        if (internal == null) {
            return Classification(ReconciliationCategory.UNRECONCILED_PROCESSOR)
        }

        val difference = processor.amount.subtract(internal.amount)
        val reason = when {
            !processor.currency.equals(internal.currency, ignoreCase = true) -> MismatchReason.CURRENCY_MISMATCH
            difference.abs() > tolerance -> MismatchReason.AMOUNT_MISMATCH
            processor.merchantId != internal.merchantId -> MismatchReason.MERCHANT_MISMATCH
            !statusesAgree(processor.status, internal.status) -> MismatchReason.STATUS_MISMATCH
            else -> null
        }

        val category = if (reason == null) ReconciliationCategory.MATCHED else ReconciliationCategory.MISMATCHED
        return Classification(category, reason, difference)
    }

    private fun statusesAgree(processorStatus: ProcessorStatus, internalStatus: String): Boolean {
        val internalIsReversal = internalStatus.uppercase() in INTERNAL_REVERSAL_STATUSES
        return when (processorStatus) {
            ProcessorStatus.SETTLED -> !internalIsReversal
            ProcessorStatus.REVERSED -> internalIsReversal
        }
    }

    private companion object {
        val INTERNAL_REVERSAL_STATUSES = setOf("REVERSED", "REFUNDED", "CHARGEBACK", "CHARGED_BACK", "CANCELLED")
    }
}
