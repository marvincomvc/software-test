package br.com.marvin.api.repository

import br.com.marvin.api.domain.model.InternalTransaction
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID
import kotlin.test.assertEquals

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class InternalTransactionRepositoryImplIntegrationTest {

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres: PostgreSQLContainer = PostgreSQLContainer("postgres:16-alpine")
            .withUrlParam("reWriteBatchedInserts", "true")
    }

    @Autowired
    lateinit var repository: InternalTransactionRepository

    @Test
    fun `counts only newly inserted rows even when the driver rewrites the batch`() {
        val first = transaction()
        val second = transaction()

        assertEquals(2, repository.insertIgnoringExisting(listOf(first, second)))
        assertEquals(1, repository.insertIgnoringExisting(listOf(first, second, transaction())))
        assertEquals(0, repository.insertIgnoringExisting(listOf(first, second)))
    }

    @Test
    fun `seed rows are already present after startup`() {
        val seedIds = listOf("a1b2c3d4-e5f6-7890-abcd-ef1234567890", "b0c1d2e3-f4a5-6789-bcde-890123456bcd")

        assertEquals(seedIds.toSet(), repository.findByIds(seedIds).keys)
    }

    private fun transaction() = InternalTransaction(
        transactionId = UUID.randomUUID().toString(),
        merchantId = "MERCH_TEST",
        amount = BigDecimal("10.00"),
        currency = "BRL",
        createdAt = Instant.parse("2025-03-15T10:00:00Z"),
        status = "COMPLETED",
    )
}
