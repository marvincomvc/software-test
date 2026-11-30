package br.com.marvin.api.domain.model

import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReconciliationWindowTest {

    private val window = ReconciliationWindow.of(LocalDate.parse("2025-03-15"), days = 7)

    @Test
    fun `includes the first instant of the window and the whole reference day`() {
        assertTrue(window.contains(Instant.parse("2025-03-08T00:00:00Z")))
        assertTrue(window.contains(Instant.parse("2025-03-15T23:59:59.999Z")))
    }

    @Test
    fun `excludes the day before the window and the day after the reference date`() {
        assertFalse(window.contains(Instant.parse("2025-03-07T23:59:59.999Z")))
        assertFalse(window.contains(Instant.parse("2025-03-16T00:00:00Z")))
    }
}
