package no.oterbust.ekko.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import no.oterbust.ekko.data.LaneRepository
import no.oterbust.ekko.data.ListeningRepository
import no.oterbust.ekko.model.LaneQueue
import no.oterbust.ekko.model.QueuedEpisode
import no.oterbust.ekko.model.isFinished
import no.oterbust.ekko.model.queuedCurrent
import no.oterbust.ekko.model.rewindFor

/**
 * Keeps the player's playlist equal to the active lane's queue, and tells the lanes when the
 * player moves on. QueueSyncTest spells out the behavior.
 *
 * [player] must be the player itself, not the [SkipAsSeekPlayer] around it, which turns
 * "next" into a 30-second skip. Player callbacks and [scope] are both on the main thread.
 */
class QueueSync(
    private val player: Player,
    private val lanes: LaneRepository,
    /** The address of the shown photo; the lock screen and notification show it too. */
    private val artwork: Flow<String?>,
    private val listening: ListeningRepository,
    private val clock: Clock,
    private val scope: CoroutineScope,
    private val toMediaItem: (QueuedEpisode, String?) -> MediaItem
) : Player.Listener {
    /** The queue the playlist was last made from. */
    private var appliedQueue: LaneQueue? = null

    private var following: Job? = null

    fun start() {
        player.addListener(this)
        // The photo is part of each item, so a new one is applied like a new queue.
        following = scope.launch {
            combine(lanes.queue.filterNotNull(), artwork) { queue, artworkUrl ->
                queue to artworkUrl
            }
                .collect { (queue, artworkUrl) -> apply(queue, artworkUrl) }
        }
    }

    fun release() {
        following?.cancel()
        player.removeListener(this)
    }

    internal suspend fun apply(queue: LaneQueue, artworkUrl: String?) {
        // The player has moved on and the lane has not caught up: a newer queue is on its way.
        val sameCurrent = queue.current.id == appliedQueue?.current?.id
        if (sameCurrent && player.currentEpisodeId == queue.next?.episode?.id) return

        showCurrent(queue.queuedCurrent, artworkUrl)
        showNext(queue.next, artworkUrl)
        player.prepare()
        appliedQueue = queue
    }

    /** Loads another episode, or updates the details of the one playing without moving in it. */
    private suspend fun showCurrent(queuedEpisode: QueuedEpisode, artworkUrl: String?) {
        val mediaItem = toMediaItem(queuedEpisode, artworkUrl)
        if (player.currentEpisodeId != mediaItem.mediaId) {
            player.setMediaItem(mediaItem, startPositionMs(mediaItem.mediaId))
        } else if (player.currentMediaItem != mediaItem) {
            player.replaceMediaItem(player.currentMediaItemIndex, mediaItem)
        }
    }

    /** Leaves nothing but [next] around the current item. */
    private fun showNext(next: QueuedEpisode?, artworkUrl: String?) {
        player.removeMediaItems(0, player.currentMediaItemIndex)

        val wanted = next?.let { toMediaItem(it, artworkUrl) }
        val held = if (player.mediaItemCount > 1) player.getMediaItemAt(1) else null
        if (held != wanted) {
            player.replaceMediaItems(1, player.mediaItemCount, listOfNotNull(wanted))
        }
    }

    private suspend fun startPositionMs(episodeId: String): Long {
        val savedPosition = listening.savedPosition(episodeId) ?: return 0
        // If it is not about to play, PlaybackTracker rewinds when play is pressed.
        val rewind = if (player.playWhenReady) {
            rewindFor(clock.now() - savedPosition.updatedAt, savedPosition.stoppedByTimer)
        } else {
            Duration.ZERO
        }
        return (savedPosition.position - rewind).coerceAtLeast(Duration.ZERO).inWholeMilliseconds
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        // Our own playlist changes follow the lanes, so there is nothing to tell them.
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) return
        if (reason ==
            Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
        ) {
            seekToSavedPositionAfterAutoTransition()
        }
        val nextEpisode = appliedQueue?.next ?: return
        if (mediaItem?.mediaId != nextEpisode.episode.id) return
        scope.launch { lanes.advanceTo(nextEpisode) }
    }

    private fun seekToSavedPositionAfterAutoTransition() {
        val episodeId = player.currentEpisodeId ?: return
        scope.launch {
            val positionMs = startPositionMs(episodeId)
            // The playlist may have been replaced while the position was read.
            if (positionMs > 0 && player.currentEpisodeId == episodeId) player.seekTo(positionMs)
        }
    }

    @OptIn(UnstableApi::class)
    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int
    ) {
        val soughtWithinEpisode = reason == Player.DISCONTINUITY_REASON_SEEK &&
            oldPosition.mediaItem?.mediaId == newPosition.mediaItem?.mediaId
        if (soughtWithinEpisode) noteListening()
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (playWhenReady) noteListening()
        if (reason != Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) return
        val nextEpisodeId = player.nextEpisodeId ?: return
        scope.launch {
            val positionMs =
                listening.savedPosition(nextEpisodeId)?.position?.inWholeMilliseconds ?: 0
            // The playlist may have been replaced while the position was read.
            if (player.nextEpisodeId == nextEpisodeId) {
                player.seekTo(player.nextMediaItemIndex, positionMs)
            }
        }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState != Player.STATE_ENDED) return
        val endedEpisode = appliedQueue?.queuedCurrent ?: return
        if (player.currentEpisodeId != endedEpisode.episode.id) return
        // Pausing at the end of items has cleared playWhenReady already. Without that, ending
        // leaves it set, and a newer episode would start by itself.
        player.pause()
        scope.launch { lanes.finish(endedEpisode) }
    }

    /** Playing or seeking anywhere but the end is listening to the current episode. */
    private fun noteListening() {
        val current = appliedQueue?.queuedCurrent ?: return
        if (player.currentEpisodeId != current.episode.id) return
        val duration = player.duration.takeIf { it != C.TIME_UNSET }?.milliseconds
        val position = player.currentPosition.milliseconds
        if (duration != null && isFinished(position, duration)) return
        scope.launch { lanes.listenAgain(current) }
    }
}

private val Player.nextEpisodeId: String?
    get() = if (hasNextMediaItem()) getMediaItemAt(nextMediaItemIndex).mediaId else null
