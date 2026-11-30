package br.com.marvin.api.repository

import br.com.marvin.api.domain.model.InternalTransaction

interface InternalTransactionRepository {

    fun findByIds(ids: Collection<String>): Map<String, InternalTransaction>

    fun insertIgnoringExisting(transactions: List<InternalTransaction>): Int
}
