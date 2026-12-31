package no.oterbust.ekko.playback

import androidx.media3.common.MediaItem
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlayWhenLoadedTest {
    private val testPlayer = TestPlayer()
    private val player = testPlayer.exo

    @After
    fun tearDown() = player.release()

    /** What QueueSync does when the lanes change. */
    private fun load(episodeId: String) {
        player.setMediaItem(
            MediaItem.Builder()
                .setMediaId(episodeId)
                .setUri("https://audio.example.test/$episodeId.mp3")
                .build()
        )
        player.prepare()
        testPlayer.handlePending()
    }

    private fun playWhenLoaded(episodeId: String) = PlayWhenLoaded(player, episodeId).also {
        it.start()
        testPlayer.handlePending()
    }

    @Test
    fun `an episode already loaded plays at once`() {
        load("rr:e1")

        playWhenLoaded("rr:e1")

        assertTrue(player.playWhenReady)
    }

    @Test
    fun `nothing plays until the episode is loaded`() {
        load("rr:e1")

        playWhenLoaded("rr:e2")
        assertFalse(player.playWhenReady)

        load("rr:e2")
        assertTrue(player.playWhenReady)
    }

    @Test
    fun `another episode being loaded does not play`() {
        playWhenLoaded("rr:e2")

        load("rr:e1")

        assertFalse(player.playWhenReady)
    }

    @Test
    fun `it plays only the first time the episode is loaded`() {
        playWhenLoaded("rr:e2")
        load("rr:e2")
        player.pause()

        load("rr:e1")
        load("rr:e2")

        assertFalse(player.playWhenReady)
    }

    @Test
    fun `it plays only once, also when the episode was loaded already`() {
        load("rr:e1")
        playWhenLoaded("rr:e1")
        player.pause()

        load("rr:e2")
        load("rr:e1")

        assertFalse(player.playWhenReady)
    }

    @Test
    fun `a canceled wait plays nothing`() {
        playWhenLoaded("rr:e2").cancel()

        load("rr:e2")

        assertFalse(player.playWhenReady)
    }
}
