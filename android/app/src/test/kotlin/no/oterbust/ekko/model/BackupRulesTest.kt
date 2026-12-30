package no.oterbust.ekko.model

import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupRulesTest {
    private val now = Instant.parse("2026-12-24T12:00:00Z")

    @Test
    fun `nothing is said for three days`() {
        assertNull(overdueBackupDays(now, now))
        assertNull(overdueBackupDays(now - 3.days, now))
    }

    @Test
    fun `after that, the whole days since the last success are given`() {
        assertEquals(3, overdueBackupDays(now - 3.days - 1.minutes, now))
        assertEquals(4, overdueBackupDays(now - 4.days - 23.hours, now))
    }

    @Test
    fun `with no success to count from, there is nothing to say`() {
        assertNull(overdueBackupDays(null, now))
    }

    // The phone's clock can be set back.
    @Test
    fun `a success in the future says nothing`() {
        assertNull(overdueBackupDays(now + 10.days, now))
    }
}
