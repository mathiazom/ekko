package no.oterbust.ekko.model

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningRulesTest {
    private val now = Instant.parse("2026-12-24T12:00:00Z")
    private val hour = Duration.ofHours(1)

    @Test
    fun `a pause under a minute does not rewind`() {
        assertRewind(Duration.ZERO, pausedFor = Duration.ZERO)
        assertRewind(Duration.ZERO, pausedFor = Duration.ofSeconds(59))
    }

    @Test
    fun `a pause from a minute up to an hour rewinds 5 seconds`() {
        assertRewind(Duration.ofSeconds(5), pausedFor = Duration.ofMinutes(1))
        assertRewind(Duration.ofSeconds(5), pausedFor = Duration.ofMinutes(59))
    }

    @Test
    fun `a pause from an hour up to a day rewinds 15 seconds`() {
        assertRewind(Duration.ofSeconds(15), pausedFor = Duration.ofHours(1))
        assertRewind(Duration.ofSeconds(15), pausedFor = Duration.ofHours(23))
    }

    @Test
    fun `a pause of a day or more rewinds 30 seconds`() {
        assertRewind(Duration.ofSeconds(30), pausedFor = Duration.ofDays(1))
        assertRewind(Duration.ofSeconds(30), pausedFor = Duration.ofDays(400))
    }

    // The device clock can be set back, which puts the pause in the future.
    @Test
    fun `a negative pause does not rewind`() {
        assertRewind(Duration.ZERO, pausedFor = Duration.ofHours(-2))
    }

    @Test
    fun `a position is kept for two weeks`() {
        assertFalse(isExpired(updatedAt = daysAgo(0), now = now, isCurrent = false))
        assertFalse(isExpired(updatedAt = daysAgo(14), now = now, isCurrent = false))
    }

    @Test
    fun `a position older than two weeks is expired`() {
        val justOver = daysAgo(14).minusSeconds(1)

        assertTrue(isExpired(updatedAt = justOver, now = now, isCurrent = false))
        assertTrue(isExpired(updatedAt = daysAgo(400), now = now, isCurrent = false))
    }

    @Test
    fun `the current episode's position never expires`() {
        assertFalse(isExpired(updatedAt = daysAgo(400), now = now, isCurrent = true))
    }

    @Test
    fun `an episode is finished within 2 seconds of the end`() {
        assertTrue(isFinished(position = hour, duration = hour))
        assertTrue(isFinished(position = hour.minusSeconds(2), duration = hour))
    }

    @Test
    fun `an episode is not finished more than 2 seconds before the end`() {
        assertFalse(isFinished(position = hour.minusMillis(2_001), duration = hour))
        assertFalse(isFinished(position = Duration.ZERO, duration = hour))
    }

    @Test
    fun `a position past the reported end counts as finished`() {
        assertTrue(isFinished(position = hour.plusMillis(300), duration = hour))
    }

    private fun assertRewind(expected: Duration, pausedFor: Duration) {
        assertEquals("paused for $pausedFor", expected, rewindFor(pausedFor))
    }

    private fun daysAgo(days: Long): Instant = now.minus(Duration.ofDays(days))
}
