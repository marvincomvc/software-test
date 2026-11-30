package br.com.marvin.api.service

import br.com.marvin.api.domain.event.ReconciliationCompletedEvent

interface ReconciliationEventPublisher {

    fun publish(event: ReconciliationCompletedEvent)
}
