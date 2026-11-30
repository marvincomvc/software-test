package br.com.marvin.api.service

import br.com.marvin.api.domain.model.Classification
import br.com.marvin.api.domain.model.InternalTransaction
import br.com.marvin.api.domain.model.SettlementRecord

interface TransactionClassifier {

    fun classify(processor: SettlementRecord, internal: InternalTransaction?): Classification
}
