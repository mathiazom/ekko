package no.oterbust.ekko.ui.playerbar

import java.time.LocalDate
import no.oterbust.ekko.model.Episode
import no.oterbust.ekko.model.Era
import no.oterbust.ekko.model.Lane
import no.oterbust.ekko.model.LaneQueue
import no.oterbust.ekko.playback.PlaybackUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerBarStateTest {
    private val episode = Episode(
        id = "rr:e412",
        era = Era.RR,
        number = 412,
        airDate = LocalDate.of(2012, 3, 19),
        extra = null,
        description = "",
        audioUrl = "https://audio.example.test/e412.mp3",
        durationSeconds = 3600
    )
    private val queue = LaneQueue(
        lane = Lane.CHRONOLOGICAL,
        current = episode,
        next = null,
        unheardCount = 0,
        detourStartNumber = null,
        detourAvailable = false
    )
    private val playback = PlaybackUiState(
        isConnected = true,
        isPlaying = true,
        positionMs = 900_000,
        durationMs = 3_600_000
    )

    @Test
    fun `it shows the active lane's current episode and how far into it the player is`() {
        assertEquals(
            PlayerBarState(
                airDate = LocalDate.of(2012, 3, 19),
                number = 412,
                lane = Lane.CHRONOLOGICAL,
                artworkUrl = "https://photos.example.test/1.jpg",
                isPlaying = true,
                progress = 0.25f
            ),
            playerBarState(queue, playback, "https://photos.example.test/1.jpg")
        )
    }

    @Test
    fun `there is no bar without an episode`() {
        assertNull(playerBarState(null, playback, null))
    }

    @Test
    fun `there is no bar before the player is connected`() {
        assertNull(playerBarState(queue, PlaybackUiState(), null))
    }

    @Test
    fun `the line is empty while the length is unknown`() {
        assertEquals(0f, playerBarState(queue, playback.copy(durationMs = null), null)?.progress)
        assertEquals(0f, playerBarState(queue, playback.copy(durationMs = 0), null)?.progress)
    }

    @Test
    fun `the line never runs past the end`() {
        val pastTheEnd = playback.copy(positionMs = 3_700_000)
        assertEquals(1f, playerBarState(queue, pastTheEnd, null)?.progress)
    }
}
