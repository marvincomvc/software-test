package br.com.marvin.api.controller

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.multipart
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import tools.jackson.databind.ObjectMapper
import kotlin.test.assertNotNull

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = ["reconciliation.clock.fixed-date=2025-03-20", "reconciliation.async=false"])
class ReconciliationControllerIntegrationTest {

    companion object {
        @Container
        @ServiceConnection
        @JvmStatic
        val postgres: PostgreSQLContainer = PostgreSQLContainer("postgres:16-alpine")
            .withUrlParam("reWriteBatchedInserts", "true")
    }

    @Autowired
    lateinit var mockMvc: MockMvc

    @Autowired
    lateinit var objectMapper: ObjectMapper

    @Test
    fun `reconciles the sample files end to end`() {
        val runId = upload(referenceDate = "2025-03-15")

        mockMvc.get("/api/v1/reconciliations/$runId").andExpect {
            status { isOk() }
            jsonPath("$.status") { value("COMPLETED") }
            jsonPath("$.totalRows") { value(16) }
            jsonPath("$.duplicateRows") { value(1) }
            jsonPath("$.invalidRows") { value(0) }
        }

        mockMvc.get("/api/v1/reconciliations/$runId/statistics").andExpect {
            status { isOk() }
            jsonPath("$.totalTransactions") { value(20) }
            jsonPath("$.byCategory[?(@.category == 'MATCHED')].count") { value(13) }
            jsonPath("$.byCategory[?(@.category == 'MISMATCHED')].count") { value(2) }
            jsonPath("$.byCategory[?(@.category == 'UNRECONCILED_PROCESSOR')].count") { value(0) }
            jsonPath("$.byCategory[?(@.category == 'UNRECONCILED_INTERNAL')].count") { value(5) }
            jsonPath("$.discrepancyPercentage") { value(35.00) }
            jsonPath("$.alertTriggered") { value(true) }
        }

        mockMvc.get("/api/v1/reconciliations/$runId/results?category=MISMATCHED&merchantId=MERCH_002").andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(1) }
            jsonPath("$.content[0].transactionId") { value("b4c5d6e7-f8a9-0123-bcde-234567890bcd") }
            jsonPath("$.content[0].reason") { value("AMOUNT_MISMATCH") }
            jsonPath("$.content[0].duplicateCount") { value(1) }
        }
    }

    @Test
    fun `rejects invalid reference dates with 400`() {
        listOf(null, "15/03/2025", "2025-03-21", "2024-12-01").forEach { referenceDate ->
            mockMvc.multipart("/api/v1/reconciliations") {
                file(sampleFile())
                referenceDate?.let { param("referenceDate", it) }
            }.andExpect {
                status { isBadRequest() }
                jsonPath("$.detail") { exists() }
            }
        }
    }

    @Test
    fun `unknown run returns 404`() {
        mockMvc.get("/api/v1/reconciliations/00000000-0000-0000-0000-000000000000").andExpect {
            status { isNotFound() }
        }
    }

    private fun upload(referenceDate: String): String {
        val response = mockMvc.multipart("/api/v1/reconciliations") {
            file(sampleFile())
            param("referenceDate", referenceDate)
        }.andExpect {
            status { isAccepted() }
            header { exists("Location") }
        }.andReturn().response.contentAsString
        return objectMapper.readTree(response).get("id").asString()
    }

    private fun sampleFile(): MockMultipartFile {
        val sample = assertNotNull(javaClass.getResourceAsStream("/settlement-example.csv"))
        return MockMultipartFile("file", "settlement-example.csv", "text/csv", sample.use { it.readAllBytes() })
    }
}
