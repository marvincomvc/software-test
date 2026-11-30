package br.com.marvin.api.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

data class ReconciliationWindow(val start: Instant, val endExclusive: Instant) {

    fun contains(instant: Instant): Boolean = !instant.isBefore(start) && instant.isBefore(endExclusive)

    companion object {
        fun of(referenceDate: LocalDate, days: Long): ReconciliationWindow {
            require(days >= 0) { "window days must not be negative" }
            return ReconciliationWindow(
                start = referenceDate.minusDays(days).atStartOfDay(ZoneOffset.UTC).toInstant(),
                endExclusive = referenceDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant(),
            )
        }
    }
}
