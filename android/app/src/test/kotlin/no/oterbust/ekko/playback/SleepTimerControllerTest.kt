package no.oterbust.ekko.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import no.oterbust.ekko.data.TestClock
import no.oterbust.ekko.model.SleepSetting
import no.oterbust.ekko.model.SleepTimerState
import no.oterbust.ekko.model.startedAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private val oneMinute = SleepSetting.Minutes(1.minutes)

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SleepTimerControllerTest {
    private val dispatcher = StandardTestDispatcher()
    private val noon = Instant.parse("2026-12-24T12:00:00Z")
    private val clock = TestClock(noon)
    private val timer = SleepTimer(clock)
    private lateinit var testPlayer: TestPlayer
    private val player get() = testPlayer.exo
    private lateinit var controller: SleepTimerController

    private fun test(body: TestScope.() -> Unit) = runTest(dispatcher) {
        testPlayer = TestPlayer()
        controller = SleepTimerController(player, timer, clock, backgroundScope)
        controller.start()
        player.setMediaItems((1..3).map(::item))
        player.prepare()
        settle()
        body()
        controller.release()
        player.release()
    }

    private fun item(number: Int) = MediaItem.Builder()
        .setMediaId("rr:e$number")
        .setUri("https://a.example.test/e$number")
        .build()

    private fun TestScope.settle() {
        repeat(3) {
            testPlayer.finishBuffering()
            runCurrent()
        }
    }

    private fun TestScope.play() {
        player.play()
        settle()
    }

    private fun TestScope.pause() {
        player.pause()
        settle()
    }

    private fun TestScope.set(setting: SleepSetting) {
        timer.set(setting)
        settle()
    }

    /** The wall clock, the player and the dispatcher move together, as they do on a device. */
    private fun TestScope.listenFor(time: Duration) {
        repeat(time.inWholeSeconds.toInt()) {
            clock.now += 1.seconds
            testPlayer.advanceTime(1.seconds)
            advanceTimeBy(1.seconds)
            settle()
        }
    }

    private fun TestScope.playOut() {
        testPlayer.playOut()
        settle()
    }

    private fun TestScope.seekNearEnd(left: Duration) {
        player.seekTo((1.hours - left).inWholeMilliseconds)
        settle()
    }

    private fun ranOut(setting: SleepSetting, stoppedPlayback: Boolean = true) =
        SleepTimerState.RanOut(setting, stoppedPlayback)

    @Test
    fun `without a timer the player pauses at the end of an episode`() = test {
        play()

        playOut()

        assertFalse(player.playWhenReady)
    }

    @Test
    fun `with a minute timer it runs on into the next episode`() = test {
        set(SleepSetting.Minutes(2.hours))
        play()

        playOut()

        assertEquals("rr:e2", player.currentEpisodeId)
        assertTrue(player.playWhenReady)
    }

    @Test
    fun `a minute timer stops playback when the time is up`() = test {
        set(oneMinute)
        play()

        listenFor(59.seconds)
        assertTrue(player.playWhenReady)
        listenFor(2.seconds)

        assertFalse(player.playWhenReady)
        assertEquals(ranOut(oneMinute), timer.state.value)
    }

    // Restoring it around the pause would let a moment of full volume through.
    @Test
    fun `the volume stays down after the stop, until play`() = test {
        set(oneMinute)
        play()

        listenFor(61.seconds)
        assertEquals(0f, player.volume, 0.1f)

        play()
        assertEquals(1f, player.volume, 0f)
    }

    @Test
    fun `it fades out over the last 30 seconds`() = test {
        set(oneMinute)
        play()

        listenFor(20.seconds)
        assertEquals(1f, player.volume, 0f)
        listenFor(25.seconds)

        assertEquals(0.5f, player.volume, 0.05f)
    }

    @Test
    fun `turning the timer off restores the volume and the pause at the end`() = test {
        set(oneMinute)
        play()
        listenFor(45.seconds)

        timer.cancel()
        settle()

        assertEquals(1f, player.volume, 0f)
        assertTrue(player.pauseAtEndOfMediaItems)
        listenFor(1.minutes)
        assertTrue(player.playWhenReady)
    }

    @Test
    fun `a time that passes while paused turns the timer off without stopping anything`() = test {
        set(oneMinute)
        play()
        pause()

        listenFor(61.seconds)

        assertEquals(ranOut(oneMinute, stoppedPlayback = false), timer.state.value)
    }

    @Test
    fun `play soon after it stopped starts it again`() = test {
        set(oneMinute)
        play()
        listenFor(61.seconds)

        play()

        assertEquals(oneMinute.startedAt(clock.now), timer.state.value)
    }

    @Test
    fun `play much later leaves it off`() = test {
        set(oneMinute)
        play()
        listenFor(61.seconds)

        clock.now += 8.hours
        play()

        assertEquals(SleepTimerState.Off, timer.state.value)
        assertTrue(player.pauseAtEndOfMediaItems)
    }

    @Test
    fun `end of this episode stops there, without fading`() = test {
        set(SleepSetting.EndOfEpisode)
        play()
        seekNearEnd(20.seconds)
        listenFor(5.seconds)
        assertEquals(1f, player.volume, 0f)

        playOut()

        assertFalse(player.playWhenReady)
        assertEquals(ranOut(SleepSetting.EndOfEpisode), timer.state.value)
    }

    // PlaybackTracker reads this in the pause callback, to store it with the position.
    @Test
    fun `the timer says it stopped playback by the time the player reports the pause`() = test {
        var seenOnPause: Duration? = null
        player.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady) seenOnPause = timer.stoppedPlaybackAfter
            }
        })
        set(oneMinute)
        play()

        listenFor(61.seconds)

        assertEquals(1.minutes, seenOnPause)
    }

    @Test
    fun `pausing does not use up an end of episode timer`() = test {
        set(SleepSetting.EndOfEpisode)
        play()

        pause()

        assertEquals(SleepTimerState.AtEpisodeEnd, timer.state.value)
    }

    @Test
    fun `replacing the playlist is not an episode ending`() = test {
        set(SleepSetting.EndOfEpisode)

        player.setMediaItems(listOf(item(7), item(8)))
        settle()

        assertEquals(SleepTimerState.AtEpisodeEnd, timer.state.value)
    }
}
