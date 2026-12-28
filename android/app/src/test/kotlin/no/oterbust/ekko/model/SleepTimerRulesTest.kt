package no.oterbust.ekko.model

import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private val twentyMinutes = SleepSetting.Minutes(20.minutes)

class SleepTimerRulesTest {
    private val now = Instant.parse("2026-12-24T23:00:00Z")

    private fun ranOut(setting: SleepSetting) =
        SleepTimerState.RanOut(setting, stoppedPlayback = true)

    @Test
    fun `the volume is full until the last 30 seconds`() {
        assertEquals(1f, fadeVolume(20.minutes), 0f)
        assertEquals(1f, fadeVolume(30.seconds), 0f)
    }

    @Test
    fun `then it fades evenly to silence`() {
        assertEquals(0.5f, fadeVolume(15.seconds), 0.001f)
        assertEquals(0f, fadeVolume(Duration.ZERO), 0f)
        assertEquals(0f, fadeVolume((-1).seconds), 0f)
    }

    @Test
    fun `a minute timer lets episodes run on`() {
        assertTrue(allowsNextEpisode(twentyMinutes.startedAt(now)))
    }

    @Test
    fun `an episode timer makes the next episode wait`() {
        assertFalse(allowsNextEpisode(SleepTimerState.AtEpisodeEnd))
    }

    @Test
    fun `without a running timer the next episode waits`() {
        assertFalse(allowsNextEpisode(SleepTimerState.Off))
        assertFalse(allowsNextEpisode(ranOut(twentyMinutes)))
    }

    @Test
    fun `play within 5 minutes of running out starts the timer again`() {
        val state = stateOnPlay(ranOut(twentyMinutes), pausedAt = now - 4.minutes, now = now)

        assertEquals(twentyMinutes.startedAt(now), state)
    }

    @Test
    fun `an episode timer starts again too`() {
        val setting = SleepSetting.EndOfEpisode

        val state = stateOnPlay(ranOut(setting), pausedAt = now - 1.minutes, now = now)

        assertEquals(SleepTimerState.AtEpisodeEnd, state)
    }

    @Test
    fun `from 5 minutes on it stays off`() {
        val state = stateOnPlay(ranOut(twentyMinutes), pausedAt = now - 5.minutes, now = now)

        assertEquals(SleepTimerState.Off, state)
    }

    @Test
    fun `a deadline that passed unnoticed counts as run out`() {
        val passed = SleepTimerState.Until(now - 1.hours, 20.minutes)

        assertEquals(
            SleepTimerState.Off,
            stateOnPlay(passed, pausedAt = now - 2.hours, now = now)
        )
        assertEquals(
            twentyMinutes.startedAt(now),
            stateOnPlay(passed, pausedAt = now - 1.minutes, now = now)
        )
    }

    @Test
    fun `a timer that ran out before anything played stays off`() {
        val state = stateOnPlay(ranOut(twentyMinutes), pausedAt = null, now = now)

        assertEquals(SleepTimerState.Off, state)
    }

    @Test
    fun `play leaves a running timer alone`() {
        val running = twentyMinutes.startedAt(now - 10.minutes)
        val atEpisodeEnd = SleepTimerState.AtEpisodeEnd

        assertEquals(running, stateOnPlay(running, pausedAt = now - 1.minutes, now = now))
        assertEquals(atEpisodeEnd, stateOnPlay(atEpisodeEnd, pausedAt = null, now = now))
        assertEquals(SleepTimerState.Off, stateOnPlay(SleepTimerState.Off, null, now))
    }
}
