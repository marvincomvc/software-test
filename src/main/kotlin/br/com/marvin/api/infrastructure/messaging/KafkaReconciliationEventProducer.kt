package br.com.marvin.api.infrastructure.messaging

import br.com.marvin.api.application.port.ReconciliationEventPort
import br.com.marvin.api.domain.event.ReconciliationCompletedEvent
import org.slf4j.LoggerFactory
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.stereotype.Component

@Component
class KafkaReconciliationEventProducer(
    private val kafkaTemplate: KafkaTemplate<String, Any>
) : ReconciliationEventPort {

    companion object {
        private const val TOPIC = "settlement.reconciliation.events"
        private val log = LoggerFactory.getLogger(KafkaReconciliationEventProducer::class.java)
    }

    override fun publish(event: ReconciliationCompletedEvent) {
        kafkaTemplate.send(TOPIC, event.runId.toString(), event)
            .whenComplete { _, ex ->
                if (ex != null) {
                    log.error("Failed to publish reconciliation event for run ${event.runId}: ${ex.message}")
                } else if (event.alertRequired) {
                    log.warn(
                        "ALERT: run ${event.runId} has discrepancy rate of ${
                            "%.1f".format(event.discrepancyRate * 100)
                        }% (threshold 5%)"
                    )
                }
            }
    }
}
