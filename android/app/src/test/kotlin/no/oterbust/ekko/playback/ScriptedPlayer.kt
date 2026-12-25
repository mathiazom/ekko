package no.oterbust.ekko.playback

import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlin.time.Duration

/**
 * A player with no audio that a test moves around by hand. [SimpleBasePlayer] turns each change
 * of state into the same listener callbacks a real player sends. [duration] is null while unknown.
 */
@OptIn(UnstableApi::class)
class ScriptedPlayer(private val duration: Duration?) : SimpleBasePlayer(Looper.getMainLooper()) {
    private var current = State.Builder()
        .setAvailableCommands(Player.Commands.Builder().addAllCommands().build())
        .build()

    override fun getState(): State = current

    private fun change(edit: State.Builder.() -> Unit): ListenableFuture<*> {
        current = current.buildUpon().apply(edit).build()
        return Futures.immediateVoidFuture()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean) = change {
        setPlayWhenReady(playWhenReady, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
    }

    override fun handlePrepare() = change { setPlaybackState(Player.STATE_READY) }

    override fun handleSetMediaItems(
        mediaItems: List<MediaItem>,
        startIndex: Int,
        startPositionMs: Long
    ) = change {
        setPlaylist(
            mediaItems.map { item ->
                MediaItemData.Builder(item.mediaId)
                    .setMediaItem(item)
                    .apply { duration?.let { setDurationUs(it.inWholeMicroseconds) } }
                    .build()
            }
        )
        setContentPositionMs(startPositionMs)
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int) = change {
        setContentPositionMs(positionMs)
        if (current.playbackState == Player.STATE_ENDED) setPlaybackState(Player.STATE_READY)
    }

    /** Playback has got to [position] by itself, without anyone seeking. */
    fun reach(position: Duration) {
        change { setContentPositionMs(position.inWholeMilliseconds) }
        invalidateState()
    }

    fun buffer() {
        change { setPlaybackState(Player.STATE_BUFFERING) }
        invalidateState()
    }

    fun ready() {
        change { setPlaybackState(Player.STATE_READY) }
        invalidateState()
    }

    fun end() {
        change {
            setPlaybackState(Player.STATE_ENDED)
            duration?.let { setContentPositionMs(it.inWholeMilliseconds) }
        }
        invalidateState()
    }
}
