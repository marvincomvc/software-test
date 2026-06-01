package br.com.marvin.api.application.port

import br.com.marvin.api.domain.event.ReconciliationCompletedEvent

interface ReconciliationEventPort {
    fun publish(event: ReconciliationCompletedEvent)
}
