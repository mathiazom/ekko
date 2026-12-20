package no.oterbust.ekko.playback

import androidx.media3.common.C
import androidx.media3.common.Player

data class PlaybackUiState(
    val isConnected: Boolean = false,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long? = null
)

fun Player.toUiState() = PlaybackUiState(
    isConnected = true,
    isPlaying = isPlaying,
    positionMs = currentPosition,
    durationMs = duration.takeIf { it != C.TIME_UNSET }
)
