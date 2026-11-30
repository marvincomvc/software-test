package br.com.marvin.api.service.impl

import br.com.marvin.api.config.ReconciliationProperties
import br.com.marvin.api.domain.exception.InvalidReferenceDateException
import br.com.marvin.api.service.ReferenceDateValidator
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeParseException

@Service
class ReferenceDateValidatorImpl(
    private val clock: Clock,
    properties: ReconciliationProperties,
) : ReferenceDateValidator {

    private val log = LoggerFactory.getLogger(javaClass)

    private val maxAgeDays = properties.maxReferenceDateAgeDays

    override fun validate(raw: String?): LocalDate {
        if (raw.isNullOrBlank()) {
            throw InvalidReferenceDateException("referenceDate is required (format YYYY-MM-DD)")
        }
        val date = try {
            LocalDate.parse(raw.trim())
        } catch (_: DateTimeParseException) {
            throw InvalidReferenceDateException("referenceDate '$raw' is not a valid ISO-8601 date (YYYY-MM-DD)")
        }

        val today = LocalDate.now(clock.withZone(ZoneOffset.UTC))
        if (date.isAfter(today)) {
            throw InvalidReferenceDateException("referenceDate $date is in the future (today is $today UTC)")
        }
        val oldestAllowed = today.minusDays(maxAgeDays)
        if (date.isBefore(oldestAllowed)) {
            throw InvalidReferenceDateException(
                "referenceDate $date is older than $maxAgeDays days (oldest allowed is $oldestAllowed)",
            )
        }
        log.debug("referenceDate {} accepted (today is {} UTC)", date, today)
        return date
    }
}
