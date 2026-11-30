package br.com.marvin.api.config

import org.springframework.boot.context.properties.ConfigurationProperties
import java.math.BigDecimal
import java.time.LocalDate

@ConfigurationProperties("reconciliation")
data class ReconciliationProperties(
    val tolerance: BigDecimal = BigDecimal("0.01"),
    val windowDays: Long = 7,
    val maxReferenceDateAgeDays: Long = 90,
    val chunkSize: Int = 5000,
    val alertThresholdPercent: BigDecimal = BigDecimal("5.0"),
    val async: Boolean = true,
    val seed: Seed = Seed(),
    val clock: ClockSettings = ClockSettings(),
) {
    data class Seed(val enabled: Boolean = true)

    data class ClockSettings(val fixedDate: LocalDate? = null)
}
