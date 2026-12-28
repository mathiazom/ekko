package no.oterbust.ekko.playback

import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.Player.COMMAND_SEEK_TO_NEXT
import androidx.media3.common.Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM
import androidx.media3.common.Player.COMMAND_SEEK_TO_PREVIOUS
import androidx.media3.common.Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM
import androidx.media3.common.Player.Commands
import androidx.media3.common.util.UnstableApi

private val skipCommands = intArrayOf(
    COMMAND_SEEK_TO_NEXT,
    COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
    COMMAND_SEEK_TO_PREVIOUS,
    COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM
)

@OptIn(UnstableApi::class)
class SkipAsSeekPlayer(player: Player) : ForwardingPlayer(player) {
    // With a one-item playlist the wrapped player reports next/previous as unavailable, and
    // controllers then hide the buttons or ignore the key presses. Both overrides are needed:
    // ForwardingPlayer's isCommandAvailable does not read getAvailableCommands.
    override fun isCommandAvailable(command: Int) =
        command in skipCommands || super.isCommandAvailable(command)

    override fun getAvailableCommands(): Commands = Commands.Builder()
        .addAll(super.availableCommands)
        .addAll(*skipCommands)
        .build()

    override fun seekToPrevious() = seekBack()

    override fun seekToPreviousMediaItem() = seekBack()

    override fun seekToNext() = seekForward()

    override fun seekToNextMediaItem() = seekForward()
}
