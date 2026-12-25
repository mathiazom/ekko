package no.oterbust.ekko.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import no.oterbust.ekko.model.Episode
import no.oterbust.ekko.model.dateText
import no.oterbust.ekko.model.weekdayText

fun Episode.toMediaItem(): MediaItem = MediaItem.Builder()
    .setUri(audioUrl)
    .setMediaId(id)
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle("${airDate.weekdayText()} ${airDate.dateText()}")
            // The system media controls show title and artist, not subtitle.
            .setArtist("#$number")
            .build()
    )
    .build()

/** The episode the player holds; [toMediaItem] sets its id as the media id. */
val Player.currentEpisodeId: String?
    get() = currentMediaItem?.mediaId
