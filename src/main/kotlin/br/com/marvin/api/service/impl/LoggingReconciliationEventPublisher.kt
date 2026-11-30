package br.com.marvin.api.service.impl

import br.com.marvin.api.domain.event.ReconciliationCompletedEvent
import br.com.marvin.api.service.ReconciliationEventPublisher
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

@Service
class LoggingReconciliationEventPublisher : ReconciliationEventPublisher {

    private val log = LoggerFactory.getLogger(javaClass)

    override fun publish(event: ReconciliationCompletedEvent) {
        if (event.alertTriggered) {
            log.warn(
                "RECONCILIATION ALERT run={} referenceDate={} discrepancy={}% (threshold {}%) counts={}",
                event.runId, event.referenceDate, event.discrepancyPercentage,
                event.alertThresholdPercentage, event.countsByCategory,
            )
        } else {
            log.debug(
                "Completion event run={} referenceDate={} discrepancy={}% (threshold {}%), no alert",
                event.runId, event.referenceDate, event.discrepancyPercentage, event.alertThresholdPercentage,
            )
        }
    }
}
