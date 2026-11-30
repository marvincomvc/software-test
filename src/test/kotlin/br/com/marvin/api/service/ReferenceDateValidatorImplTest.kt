package br.com.marvin.api.service

import br.com.marvin.api.config.ReconciliationProperties
import br.com.marvin.api.domain.exception.InvalidReferenceDateException
import br.com.marvin.api.service.impl.ReferenceDateValidatorImpl
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.NullAndEmptySource
import org.junit.jupiter.params.provider.ValueSource
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ReferenceDateValidatorImplTest {

    private val clock = Clock.fixed(Instant.parse("2025-03-20T23:30:00Z"), ZoneOffset.UTC)
    private val validator = ReferenceDateValidatorImpl(clock, ReconciliationProperties(maxReferenceDateAgeDays = 90))

    @ParameterizedTest
    @ValueSource(strings = ["2025-03-20", "2025-03-15", "2024-12-20"])
    fun `accepts dates from today back to the age limit`(raw: String) {
        assertEquals(LocalDate.parse(raw), validator.validate(raw))
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = ["20/03/2025", "2025-3-20", "2025-02-30", "2025-03-20T00:00:00Z"])
    fun `rejects missing or malformed dates`(raw: String?) {
        assertFailsWith<InvalidReferenceDateException> { validator.validate(raw) }
    }

    @Test
    fun `rejects a date in the future in UTC`() {
        assertFailsWith<InvalidReferenceDateException> { validator.validate("2025-03-21") }
    }

    @Test
    fun `rejects a date older than 90 days`() {
        assertFailsWith<InvalidReferenceDateException> { validator.validate("2024-12-19") }
    }
}
