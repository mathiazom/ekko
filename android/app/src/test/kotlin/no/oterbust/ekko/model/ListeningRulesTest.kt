package no.oterbust.ekko.model

import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningRulesTest {
    private val now = Instant.parse("2026-12-24T12:00:00Z")
    private val hour = 1.hours

    @Test
    fun `a pause under a minute does not rewind`() {
        assertRewind(Duration.ZERO, pausedFor = Duration.ZERO)
        assertRewind(Duration.ZERO, pausedFor = 59.seconds)
    }

    @Test
    fun `a pause from a minute up to an hour rewinds 5 seconds`() {
        assertRewind(5.seconds, pausedFor = 1.minutes)
        assertRewind(5.seconds, pausedFor = 59.minutes)
    }

    @Test
    fun `a pause from an hour up to a day rewinds 15 seconds`() {
        assertRewind(15.seconds, pausedFor = 1.hours)
        assertRewind(15.seconds, pausedFor = 23.hours)
    }

    @Test
    fun `a pause of a day or more rewinds 30 seconds`() {
        assertRewind(30.seconds, pausedFor = 1.days)
        assertRewind(30.seconds, pausedFor = 400.days)
    }

    // The device clock can be set back, which puts the pause in the future.
    @Test
    fun `a negative pause does not rewind`() {
        assertRewind(Duration.ZERO, pausedFor = (-2).hours)
    }

    @Test
    fun `a position is kept for two weeks`() {
        assertFalse(isExpired(updatedAt = daysAgo(0), now = now, isCurrent = false))
        assertFalse(isExpired(updatedAt = daysAgo(14), now = now, isCurrent = false))
    }

    @Test
    fun `a position older than two weeks is expired`() {
        val justOver = daysAgo(14) - 1.seconds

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
        assertTrue(isFinished(position = hour - 2.seconds, duration = hour))
    }

    @Test
    fun `an episode is not finished more than 2 seconds before the end`() {
        assertFalse(isFinished(position = hour - 2_001.milliseconds, duration = hour))
        assertFalse(isFinished(position = Duration.ZERO, duration = hour))
    }

    @Test
    fun `a position past the reported end counts as finished`() {
        assertTrue(isFinished(position = hour + 300.milliseconds, duration = hour))
    }

    @Test
    fun `a new playthrough starts when playback is back in the first five minutes`() {
        assertTrue(startsNewPlaythrough(position = Duration.ZERO, duration = hour))
        assertTrue(startsNewPlaythrough(position = 5.minutes - 1.seconds, duration = hour))
        assertFalse(startsNewPlaythrough(position = 5.minutes, duration = hour))
        assertFalse(startsNewPlaythrough(position = hour - 30.seconds, duration = hour))
    }

    @Test
    fun `in an episode under ten minutes it takes going back to the first half`() {
        assertTrue(startsNewPlaythrough(position = 3.minutes - 1.seconds, duration = 6.minutes))
        assertFalse(startsNewPlaythrough(position = 3.minutes, duration = 6.minutes))
    }

    @Test
    fun `within 5 minutes of a sleep timer the rewind is the usual one`() {
        val pausedFor = 4.minutes

        assertEquals(5.seconds, rewindFor(pausedFor, stoppedByTimer = 20.minutes))
        assertEquals(Duration.ZERO, rewindFor(30.seconds, stoppedByTimer = 60.minutes))
    }

    @Test
    fun `later than that it is a quarter of the timer's length`() {
        assertEquals(5.minutes, rewindFor(5.minutes, stoppedByTimer = 20.minutes))
        assertEquals(15.minutes, rewindFor(9.hours, stoppedByTimer = 60.minutes))
    }

    @Test
    fun `a short timer never rewinds less than usual`() {
        assertEquals(30.seconds, rewindFor(2.days, stoppedByTimer = 1.minutes))
    }

    private fun assertRewind(expected: Duration, pausedFor: Duration) {
        assertEquals("paused for $pausedFor", expected, rewindFor(pausedFor))
    }

    private fun daysAgo(days: Long): Instant = now - days.days
}
