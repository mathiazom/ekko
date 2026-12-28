package no.oterbust.ekko.playback

import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import no.oterbust.ekko.model.SleepSetting
import no.oterbust.ekko.model.SleepTimerState
import no.oterbust.ekko.model.allowsNextEpisode
import no.oterbust.ekko.model.fadeVolume

/** Short enough that the fade is not heard as steps. */
private val countdownInterval = 100.milliseconds

/**
 * Makes the player obey the sleep timer: run on into the next episode, fade out and stop.
 * SleepTimerControllerTest spells out the behavior.
 *
 * Player callbacks and [scope] are both on the main thread.
 */
@OptIn(UnstableApi::class)
class SleepTimerController(
    private val player: ExoPlayer,
    private val timer: SleepTimer,
    private val clock: Clock,
    private val scope: CoroutineScope
) : Player.Listener {
    private var pausedAt: Instant? = null

    private var following: Job? = null

    fun start() {
        player.addListener(this)
        // collectLatest cancels the previous state's countdown when the timer changes.
        following = scope.launch { timer.state.collectLatest(::obey) }
    }

    fun release() {
        following?.cancel()
        player.removeListener(this)
    }

    private suspend fun obey(state: SleepTimerState) {
        player.pauseAtEndOfMediaItems = !allowsNextEpisode(state)
        // Not for RanOut: this runs before the timer's own pause(), and would be heard as a blip.
        if (state !is SleepTimerState.RanOut) player.volume = 1f
        // An episode ends by itself, so only a minute timer has something to count down.
        if (state is SleepTimerState.Until) countDown(state)
    }

    /** Fades out towards the deadline and stops there, whether or not anything is playing. */
    private suspend fun countDown(running: SleepTimerState.Until) {
        while (true) {
            val left = running.deadline - clock.now()
            if (left <= Duration.ZERO) break
            player.volume = fadeVolume(left)
            delay(countdownInterval)
        }
        stop(running)
    }

    private fun stop(expired: SleepTimerState.Until) {
        val wasPlaying = player.playWhenReady
        // Before pause(): PlaybackTracker reads this in the pause callback.
        timer.runOut(SleepSetting.Minutes(expired.length), wasPlaying)
        player.pause()
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (playWhenReady) {
            timer.onPlay(pausedAt)
            return
        }
        pausedAt = clock.now()
        val endedTheAwaitedEpisode =
            reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM &&
                timer.state.value == SleepTimerState.AtEpisodeEnd
        if (endedTheAwaitedEpisode) {
            timer.runOut(SleepSetting.EndOfEpisode, stoppedPlayback = true)
        }
    }
}
