package no.oterbust.ekko.playback

import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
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
    private var items = listOf<MediaItem>()
    private var index = 0
    private var current = State.Builder()
        .setAvailableCommands(Player.Commands.Builder().addAllCommands().build())
        .build()

    override fun getState(): State = current

    private fun change(edit: State.Builder.() -> Unit): ListenableFuture<*> {
        current = current.buildUpon().apply(edit).build()
        return Futures.immediateVoidFuture()
    }

    /**
     * Items are identified by media id, so a replaced item with the same id keeps playing. The
     * same episode can be in the playlist twice, as in ExoPlayer, so repeats are numbered.
     */
    private fun State.Builder.show(newItems: List<MediaItem>, newIndex: Int) {
        items = newItems
        index = newIndex
        setPlaylist(
            newItems.mapIndexed { position, item ->
                val earlier = newItems.take(position).count { it.mediaId == item.mediaId }
                MediaItemData.Builder(item.mediaId to earlier)
                    .setMediaItem(item)
                    .apply { duration?.let { setDurationUs(it.inWholeMicroseconds) } }
                    .build()
            }
        )
        setCurrentMediaItemIndex(newIndex)
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean) = change {
        setPlayWhenReady(playWhenReady, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
    }

    override fun handlePrepare() = change {
        if (current.playbackState == Player.STATE_IDLE) setPlaybackState(Player.STATE_READY)
    }

    override fun handleSetMediaItems(
        mediaItems: List<MediaItem>,
        startIndex: Int,
        startPositionMs: Long
    ) = change {
        show(mediaItems, if (startIndex == C.INDEX_UNSET) 0 else startIndex)
        setContentPositionMs(if (startPositionMs == C.TIME_UNSET) 0 else startPositionMs)
        // Like ExoPlayer, a prepared player has to buffer what it was just given.
        if (current.playbackState != Player.STATE_IDLE) setPlaybackState(Player.STATE_BUFFERING)
    }

    override fun handleAddMediaItems(index: Int, mediaItems: List<MediaItem>) = change {
        val at = minOf(index, items.size)
        val moved = if (at <= this@ScriptedPlayer.index &&
            items.isNotEmpty()
        ) {
            mediaItems.size
        } else {
            0
        }
        show(items.take(at) + mediaItems + items.drop(at), this@ScriptedPlayer.index + moved)
    }

    override fun handleRemoveMediaItems(fromIndex: Int, toIndex: Int) =
        replace(fromIndex, toIndex, emptyList())

    override fun handleReplaceMediaItems(
        fromIndex: Int,
        toIndex: Int,
        mediaItems: List<MediaItem>
    ) = replace(fromIndex, toIndex, mediaItems)

    private fun replace(from: Int, to: Int, added: List<MediaItem>) = change {
        val end = minOf(to, items.size)
        val playing = items.getOrNull(index)?.mediaId
        val result = items.take(from) + added + items.drop(end)
        // An item outside the replaced range stays current, wherever it moves to.
        val stillThere = when {
            index < from -> index
            index >= end && index < items.size -> index - (end - from) + added.size
            else -> result.indexOfFirst { it.mediaId == playing }
        }
        show(result, if (stillThere >= 0) stillThere else from.coerceAtMost(result.lastIndex))
        if (stillThere < 0) setContentPositionMs(0)
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int) = change {
        if (mediaItemIndex != C.INDEX_UNSET) show(items, mediaItemIndex)
        setContentPositionMs(if (positionMs == C.TIME_UNSET) 0 else positionMs)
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

    /** An item plays out and the player runs on into the one after it. */
    fun playOn() {
        change {
            show(items, index + 1)
            setContentPositionMs(0)
            setPositionDiscontinuity(Player.DISCONTINUITY_REASON_AUTO_TRANSITION, 0)
        }
        invalidateState()
    }

    /** The last item plays out, on a player that does not pause at the end of items. */
    fun end() {
        change {
            setPlaybackState(Player.STATE_ENDED)
            duration?.let { setContentPositionMs(it.inWholeMilliseconds) }
        }
        invalidateState()
    }

    /** An item with another after it plays out, on a player that pauses at the end of each. */
    fun endItem() {
        change {
            duration?.let { setContentPositionMs(it.inWholeMilliseconds) }
            setPlayWhenReady(false, Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM)
        }
        invalidateState()
    }
}
