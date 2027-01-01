package no.oterbust.ekko.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import no.oterbust.ekko.R
import no.oterbust.ekko.model.Lane
import no.oterbust.ekko.model.QueuedEpisode
import no.oterbust.ekko.model.dateText
import no.oterbust.ekko.model.weekdayText

@OptIn(UnstableApi::class)
fun QueuedEpisode.toMediaItem(laneName: String, artworkUrl: String? = null): MediaItem =
    MediaItem.Builder()
        .setUri(episode.audioUrl)
        .setMediaId(episode.id)
        // The key the download is filed under (download/Media3Downloads.kt).
        .setCustomCacheKey(episode.id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle("${episode.airDate.weekdayText()} ${episode.airDate.dateText()}")
                // The system media controls show title and artist, not subtitle.
                .setArtist("#${episode.number} · $laneName")
                .setArtworkUri(artworkUrl?.toUri())
                .build()
        )
        .build()

fun QueuedEpisode.toMediaItem(context: Context, artworkUrl: String?): MediaItem =
    toMediaItem(context.getString(lane.nameRes()), artworkUrl)

fun Lane.nameRes(): Int = when (this) {
    Lane.CHRONOLOGICAL -> R.string.lane_chronological
    Lane.UNHEARD -> R.string.lane_unheard
    Lane.DETOUR -> R.string.lane_detour
}

/** The episode the player holds; [toMediaItem] sets its id as the media id. */
val Player.currentEpisodeId: String?
    get() = currentMediaItem?.mediaId
