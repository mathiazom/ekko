package no.oterbust.ekko.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import no.oterbust.ekko.data.ListeningRepository
import no.oterbust.ekko.model.ListeningSession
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
    private val scope: CoroutineScope,
    private val sleepTimer: SleepTimer,
    private val rewindNotice: RewindNotice
) : Player.Listener {
    /** Whether the current playthrough has already been counted as a listen. */
    private var listenRecorded = false

    private var periodicSave: Job? = null

    private var noticeExpiry: Job? = null

    /** The stretch of playback going on now, or null while nothing is heard. */
    private var session: ListeningSession? = null

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (playWhenReady) {
            rewindOnResume()
            return
        }
        saveProgress(stoppedByTimer = sleepTimer.stoppedPlaybackAfter)
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) startSession() else endSession()
        savePeriodically(isPlaying)
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED) {
            saveProgress()
        }
    }

    @OptIn(UnstableApi::class)
    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int
    ) {
        // The player is already at the new position, so a session ends where the jump left from.
        val left = oldPosition.positionMs.milliseconds
        val leftEpisodeId = oldPosition.mediaItem?.mediaId
        when (reason) {
            Player.DISCONTINUITY_REASON_SEEK -> {
                rewindNotice.clear()
                // A seek to another item moves on from a finished episode, and must not touch
                // the saved position of the next one.
                if (leftEpisodeId == newPosition.mediaItem?.mediaId) saveProgress()
                endSession(left)
                if (player.isPlaying) startSession()
            }

            // The episode was swapped out; onMediaItemTransition starts on the next one.
            Player.DISCONTINUITY_REASON_REMOVE -> {
                // A session, not player.isPlaying, says whether the old episode was being
                // heard: the player is already buffering the new one.
                if (leftEpisodeId != null && session != null && !listenRecorded) {
                    scope.launch { repository.savePosition(leftEpisodeId, left) }
                }
                endSession(left)
            }

            // The player ran on into the next episode, so this one has been heard to the end.
            // onMediaItemTransition starts on the next one.
            Player.DISCONTINUITY_REASON_AUTO_TRANSITION -> {
                // saveProgress may have counted it already, within a few seconds of the end.
                if (leftEpisodeId != null && !listenRecorded) {
                    scope.launch { repository.recordListen(leftEpisodeId) }
                }
                endSession(left)
            }

            // No ads, so the other reasons never leave what is being heard.
            else -> Unit
        }
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        listenRecorded = false
        rewindNotice.clear()
        if (player.isPlaying) {
            startSession()
        }
    }

    /** Stores the position, or counts a listen if the episode is finished. */
    private fun saveProgress(stoppedByTimer: Duration? = null) {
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
            scope.launch { repository.savePosition(episodeId, position, stoppedByTimer) }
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
                extendSession()
            }
        }
    }

    /** Jumps back a little, depending on how long ago the position was saved. */
    private fun rewindOnResume() {
        val episodeId = player.currentEpisodeId ?: return
        scope.launch {
            val position = repository.savedPosition(episodeId) ?: return@launch
            // Another episode may have been loaded while the position was read.
            if (player.currentEpisodeId != episodeId) return@launch
            val rewind = rewindFor(clock.now() - position.updatedAt, position.stoppedByTimer)
            val resumeAt = (position.position - rewind).coerceAtLeast(Duration.ZERO)
            // No rewind, or already at the start: nothing moves, so there is nothing to show.
            if (resumeAt == position.position) return@launch
            player.seekTo(resumeAt.inWholeMilliseconds)
            // After the seek, which clears the notice like any other.
            showNotice(Rewind(from = position.position, to = resumeAt))
        }
    }

    private fun showNotice(rewind: Rewind) {
        noticeExpiry?.cancel()
        rewindNotice.show(rewind)
        noticeExpiry = scope.launch {
            delay(rewindNoticeDuration)
            rewindNotice.clear()
        }
    }

    private fun startSession() {
        val episodeId = player.currentEpisodeId ?: return
        val position = player.currentPosition.milliseconds
        val now = clock.now()
        val started =
            ListeningSession(Uuid.random().toString(), episodeId, position, position, now, now)
        session = started
        scope.launch { repository.saveSession(started) }
    }

    /** Moves the end of the current session to now and stores it. */
    private fun extendSession(position: Duration = player.currentPosition.milliseconds) {
        val extended = session?.copy(endPosition = position, endedAt = clock.now()) ?: return
        session = extended
        scope.launch { repository.saveSession(extended) }
    }

    private fun endSession(position: Duration = player.currentPosition.milliseconds) {
        extendSession(position)
        session = null
    }

    /** Called before the player is released. */
    fun release() {
        savePeriodically(false)
        // The scope outlives the service, and so would the notice and its timer.
        noticeExpiry?.cancel()
        rewindNotice.clear()
        if (player.isPlaying) saveProgress()
        endSession()
    }
}
