package br.com.marvin.api.seed

import br.com.marvin.api.domain.model.InternalTransaction
import br.com.marvin.api.repository.InternalTransactionRepository
import com.fasterxml.jackson.annotation.JsonProperty
import org.slf4j.LoggerFactory
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.core.io.ClassPathResource
import org.springframework.stereotype.Component
import tools.jackson.core.type.TypeReference
import tools.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.time.Instant

@Component
@ConditionalOnProperty("reconciliation.seed.enabled", havingValue = "true", matchIfMissing = true)
class InternalTransactionSeeder(
    private val objectMapper: ObjectMapper,
    private val repository: InternalTransactionRepository,
) : ApplicationRunner {

    private val log = LoggerFactory.getLogger(javaClass)

    override fun run(args: ApplicationArguments) {
        val resource = ClassPathResource(SEED_FILE)
        if (!resource.exists()) {
            log.warn("Seed file {} not found on the classpath, skipping seed", SEED_FILE)
            return
        }
        log.debug("Loading seed file {}", SEED_FILE)
        val rows: List<SeedTransaction> = resource.inputStream.use {
            objectMapper.readValue(it, object : TypeReference<List<SeedTransaction>>() {})
        }
        val inserted = repository.insertIgnoringExisting(rows.map(SeedTransaction::toDomain))
        log.info("Seed: {} internal transactions in file, {} newly inserted", rows.size, inserted)
    }

    data class SeedTransaction(
        @param:JsonProperty("transaction_id") val transactionId: String,
        @param:JsonProperty("merchant_id") val merchantId: String,
        @param:JsonProperty("amount") val amount: BigDecimal,
        @param:JsonProperty("currency") val currency: String,
        @param:JsonProperty("created_at") val createdAt: String,
        @param:JsonProperty("status") val status: String,
        @param:JsonProperty("description") val description: String? = null,
    ) {
        fun toDomain() = InternalTransaction(
            transactionId = transactionId,
            merchantId = merchantId,
            amount = amount,
            currency = currency,
            createdAt = Instant.parse(createdAt),
            status = status,
            description = description,
        )
    }

    private companion object {
        const val SEED_FILE = "seed/internal-transactions.json"
    }
}
