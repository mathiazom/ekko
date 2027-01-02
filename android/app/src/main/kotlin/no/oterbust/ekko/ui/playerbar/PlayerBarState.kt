package no.oterbust.ekko.ui.playerbar

import java.time.LocalDate
import no.oterbust.ekko.model.Lane
import no.oterbust.ekko.model.LaneQueue
import no.oterbust.ekko.playback.PlaybackUiState

data class PlayerBarState(
    val airDate: LocalDate,
    val number: Int,
    val lane: Lane,
    val artworkUrl: String?,
    val isPlaying: Boolean,
    /** How much of the episode is behind, from 0 to 1. */
    val progress: Float
)

/** Null while there is nothing loaded to show. */
fun playerBarState(
    queue: LaneQueue?,
    playback: PlaybackUiState,
    artworkUrl: String?
): PlayerBarState? {
    if (queue == null || !playback.isConnected) return null
    val durationMs = playback.durationMs?.takeIf { it > 0 }
    return PlayerBarState(
        airDate = queue.current.airDate,
        number = queue.current.number,
        lane = queue.lane,
        artworkUrl = artworkUrl,
        isPlaying = playback.isPlaying,
        progress = durationMs?.let { (playback.positionMs.toFloat() / it).coerceIn(0f, 1f) } ?: 0f
    )
}
