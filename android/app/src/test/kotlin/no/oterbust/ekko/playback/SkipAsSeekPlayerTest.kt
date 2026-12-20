package no.oterbust.ekko.playback

import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.test.utils.StubPlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SkipAsSeekPlayerTest {
    // A one-item playlist: the real player reports no neighbouring items.
    @OptIn(UnstableApi::class)
    private class OneItemPlayer(var position: Long) : StubPlayer() {
        override fun getCurrentPosition() = position

        override fun getDuration() = 600_000L

        override fun getCurrentMediaItemIndex() = 0

        override fun getSeekBackIncrement() = SEEK_INCREMENT_MS

        override fun getSeekForwardIncrement() = SEEK_INCREMENT_MS

        override fun getAvailableCommands(): Player.Commands = Player.Commands.EMPTY

        override fun seekTo(
            mediaItemIndex: Int,
            positionMs: Long,
            seekCommand: Int,
            isRepeatingCurrentItem: Boolean
        ) {
            position = positionMs
        }
    }

    private val wrapped = OneItemPlayer(position = 100_000)
    private val player = SkipAsSeekPlayer(wrapped)

    @Test
    fun `previous moves 30 seconds back`() {
        player.seekToPrevious()
        assertEquals(70_000, wrapped.position)
        player.seekToPreviousMediaItem()
        assertEquals(40_000, wrapped.position)
    }

    @Test
    fun `next moves 30 seconds forward`() {
        player.seekToNext()
        assertEquals(130_000, wrapped.position)
        player.seekToNextMediaItem()
        assertEquals(160_000, wrapped.position)
    }

    @Test
    fun `previous does not go before the start`() {
        wrapped.position = 10_000
        player.seekToPrevious()
        assertEquals(0, wrapped.position)
    }

    @Test
    fun `previous and next are available even without neighbouring items`() {
        assertTrue(player.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS))
        assertTrue(player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT))
    }

    @Test
    fun `previous and next are listed in the available commands`() {
        assertTrue(player.availableCommands.contains(Player.COMMAND_SEEK_TO_PREVIOUS))
        assertTrue(player.availableCommands.contains(Player.COMMAND_SEEK_TO_NEXT))
    }
}
