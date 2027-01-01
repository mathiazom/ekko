package no.oterbust.ekko.playback

import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.guava.future
import no.oterbust.ekko.data.LaneRepository
import no.oterbust.ekko.data.ListeningRepository
import no.oterbust.ekko.model.QueuedEpisode
import no.oterbust.ekko.model.playlist

/**
 * Answers a headphone or Bluetooth button when nothing is loaded, typically because the app
 * has been killed: the session asks what to play, and from where.
 */
@OptIn(UnstableApi::class)
class ResumptionCallback(
    private val lanes: LaneRepository,
    private val artwork: Flow<String?>,
    private val listening: ListeningRepository,
    private val scope: CoroutineScope,
    private val toMediaItem: (QueuedEpisode, String?) -> MediaItem
) : MediaSession.Callback {
    override fun onPlaybackResumption(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        isForPlayback: Boolean
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
        val queue = checkNotNull(lanes.queue.first()) { "No episode to resume" }
        val saved = listening.savedPosition(queue.current.id)
        val artworkUrl = artwork.first()
        MediaSession.MediaItemsWithStartPosition(
            queue.playlist.map { toMediaItem(it, artworkUrl) },
            0,
            saved?.position?.inWholeMilliseconds ?: 0
        )
    }
}
