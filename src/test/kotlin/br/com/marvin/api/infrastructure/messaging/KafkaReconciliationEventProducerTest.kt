package br.com.marvin.api.infrastructure.messaging

import br.com.marvin.api.domain.event.ReconciliationCompletedEvent
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.Test
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.kafka.support.SendResult
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.CompletableFuture
import kotlin.test.assertEquals

class KafkaReconciliationEventProducerTest {

    private val kafkaTemplate = mockk<KafkaTemplate<String, Any>>()
    private val producer = KafkaReconciliationEventProducer(kafkaTemplate)

    @Test
    fun `should send event to settlement reconciliation events topic`() {
        val future = CompletableFuture<SendResult<String, Any>>()
        val topicSlot = slot<String>()
        val keySlot = slot<String>()

        every { kafkaTemplate.send(capture(topicSlot), capture(keySlot), any()) } returns future

        val event = buildEvent()
        producer.publish(event)

        assertEquals("settlement.reconciliation.events", topicSlot.captured)
        assertEquals(event.runId.toString(), keySlot.captured)
    }

    @Test
    fun `should use runId as partition key for ordering`() {
        val future = CompletableFuture<SendResult<String, Any>>()
        val keySlot = slot<String>()
        every { kafkaTemplate.send(any(), capture(keySlot), any()) } returns future

        val event = buildEvent()
        producer.publish(event)

        assertEquals(event.runId.toString(), keySlot.captured)
    }

    @Test
    fun `should send event payload with all reconciliation data`() {
        val future = CompletableFuture<SendResult<String, Any>>()
        val eventSlot = slot<ReconciliationCompletedEvent>()
        every { kafkaTemplate.send(any(), any(), capture(eventSlot)) } returns future

        val event = buildEvent(totalTransactions = 100, matchedCount = 90, mismatchedCount = 10)
        producer.publish(event)

        verify { kafkaTemplate.send(any(), any(), event) }
        assertEquals(100, eventSlot.captured.totalTransactions)
        assertEquals(90, eventSlot.captured.matchedCount)
        assertEquals(10, eventSlot.captured.mismatchedCount)
    }

    @Test
    fun `should not throw when Kafka send fails`() {
        val future = CompletableFuture<SendResult<String, Any>>()
        every { kafkaTemplate.send(any(), any(), any()) } returns future

        producer.publish(buildEvent())
        future.completeExceptionally(RuntimeException("Kafka unavailable"))
    }

    private fun buildEvent(
        totalTransactions: Int = 10,
        matchedCount: Int = 10,
        mismatchedCount: Int = 0
    ) = ReconciliationCompletedEvent(
        runId = UUID.randomUUID(),
        referenceDate = LocalDate.of(2025, 3, 15),
        totalTransactions = totalTransactions,
        matchedCount = matchedCount,
        mismatchedCount = mismatchedCount,
        unreconciledProcessorCount = 0,
        unreconciledInternalCount = 0,
        discrepancyRate = if (totalTransactions == 0) 0.0 else mismatchedCount.toDouble() / totalTransactions,
        alertRequired = mismatchedCount.toDouble() / totalTransactions > 0.05
    )
}
