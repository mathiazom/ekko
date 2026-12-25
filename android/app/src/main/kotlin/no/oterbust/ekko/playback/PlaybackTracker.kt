package no.oterbust.ekko.playback

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import no.oterbust.ekko.data.ListeningRepository
import no.oterbust.ekko.model.isFinished
import no.oterbust.ekko.model.rewindFor
import no.oterbust.ekko.model.startsNewPlaythrough

/**
 * Follows the session's player and writes down where it is and what has been heard. It lives in
 * the service, because headphones and the notification play without any UI.
 *
 * Player callbacks and [scope] are both on the main thread.
 */
class PlaybackTracker(
    private val player: Player,
    private val repository: ListeningRepository,
    private val clock: Clock,
    private val scope: CoroutineScope
) : Player.Listener {
    /** Whether the current playthrough has already been counted as a listen. */
    private var listenRecorded = false

    private var periodicSave: Job? = null

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (playWhenReady) {
            rewindOnResume()
            return
        }
        saveProgress()
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) = savePeriodically(isPlaying)

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED) {
            saveProgress()
        }
    }

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int
    ) {
        if (reason == Player.DISCONTINUITY_REASON_SEEK) {
            saveProgress()
        }
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        listenRecorded = false
    }

    /** Stores the position, or counts a listen if the episode is finished. */
    private fun saveProgress() {
        val episodeId = player.currentEpisodeId ?: return
        val position = player.currentPosition.milliseconds
        val duration = player.duration.takeIf { it != C.TIME_UNSET }?.milliseconds

        if (duration != null && isFinished(position, duration)) {
            // Set before launching, so that a second call can't count the listen again.
            if (!listenRecorded) {
                listenRecorded = true
                scope.launch { repository.recordListen(episodeId) }
            }
        } else {
            if (duration != null && startsNewPlaythrough(position, duration)) listenRecorded = false
            scope.launch { repository.savePosition(episodeId, position) }
        }
    }

    /** Saves every 10 seconds while [isPlaying], and not at all otherwise. */
    private fun savePeriodically(isPlaying: Boolean) {
        if (!isPlaying) {
            periodicSave?.cancel()
            return
        }
        periodicSave = scope.launch {
            while (true) {
                delay(10.seconds)
                saveProgress()
            }
        }
    }

    /** Jumps back a little, depending on how long ago the position was saved. */
    private fun rewindOnResume() {
        val episodeId = player.currentEpisodeId ?: return
        scope.launch {
            val position = repository.savedPosition(episodeId, isCurrent = true) ?: return@launch
            val rewind = rewindFor(clock.now() - position.updatedAt)
            player.seekTo(maxOf(0, (position.position - rewind).inWholeMilliseconds))
        }
    }

    /** Called before the player is released. */
    fun release() {
        savePeriodically(false)
        if (player.isPlaying) {
            saveProgress()
        }
    }
}
