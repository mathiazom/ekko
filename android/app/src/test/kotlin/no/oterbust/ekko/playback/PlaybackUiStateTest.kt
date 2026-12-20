package no.oterbust.ekko.playback

import androidx.media3.common.C
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackUiStateTest {
    private fun player(playing: Boolean, position: Long, duration: Long) = FakePlayer(
        mapOf("isPlaying" to playing, "getCurrentPosition" to position, "getDuration" to duration)
    ).player

    @Test
    fun `maps what the player reports`() {
        val state = player(playing = true, position = 1_000, duration = 60_000).toUiState()
        assertEquals(PlaybackUiState(true, true, 1_000, 60_000), state)
    }

    @Test
    fun `unknown duration becomes null`() {
        val state = player(playing = false, position = 0, duration = C.TIME_UNSET).toUiState()
        assertNull(state.durationMs)
    }
}
