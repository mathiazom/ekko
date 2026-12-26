package no.oterbust.ekko.playback

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.guava.future
import no.oterbust.ekko.data.EpisodeRepository
import no.oterbust.ekko.data.ListeningRepository

/**
 * Answers a headphone or Bluetooth button when nothing is loaded, typically because the app
 * has been killed: the session asks what to play, and from where.
 */
@OptIn(UnstableApi::class)
class ResumptionCallback(
    private val episodes: EpisodeRepository,
    private val listening: ListeningRepository,
    private val scope: CoroutineScope
) : MediaSession.Callback {
    override fun onPlaybackResumption(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        isForPlayback: Boolean
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
        val episode = checkNotNull(episodes.currentEpisode.first()) { "No episode to resume" }
        val saved = listening.savedPosition(episode.id, isCurrent = true)
        MediaSession.MediaItemsWithStartPosition(
            listOf(episode.toMediaItem()),
            0,
            saved?.position?.inWholeMilliseconds ?: 0
        )
    }
}
