package no.oterbust.ekko.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.test.utils.FakeClock
import androidx.media3.test.utils.FakeMediaSource
import androidx.media3.test.utils.FakeMediaSourceFactory
import androidx.media3.test.utils.FakeTimeline
import androidx.media3.test.utils.FakeTimeline.TimelineWindowDefinition
import androidx.media3.test.utils.TestExoPlayerBuilder
import androidx.media3.test.utils.robolectric.TestPlayerRunHelper.advance
import androidx.test.core.app.ApplicationProvider
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * A real ExoPlayer on fake media: every item lasts [duration], or has no known length if null.
 * Fake media of unknown length runs out after a second of playing, so only seek in it.
 * Its clock stands still until the test moves it, so nothing plays or finishes buffering
 * behind the test's back.
 */
@OptIn(UnstableApi::class)
class TestPlayer(duration: Duration? = 1.hours) {
    private val clock = FakeClock(false)

    val exo: ExoPlayer = TestExoPlayerBuilder(ApplicationProvider.getApplicationContext<Context>())
        .setClock(clock)
        .setMediaSourceFactory(FakeEpisodeSourceFactory(duration))
        .build()
        // As PlaybackService sets it up.
        .apply { pauseAtEndOfMediaItems = true }

    /** Waits for the playback thread and delivers its callbacks to the listeners. */
    fun handlePending() {
        advance(exo).untilPendingCommandsAreFullyHandled()
    }

    /** Lets [time] pass for the player, which moves on by as much if it is playing. */
    fun advanceTime(time: Duration) {
        clock.advanceTime(time.inWholeMilliseconds)
        handlePending()
    }

    /** A prepared player buffers after being loaded or sought, until a little time has passed. */
    fun finishBuffering() {
        handlePending()
        var attempts = 0
        while (exo.playbackState == Player.STATE_BUFFERING) {
            check(attempts++ < 100) { "still buffering" }
            advanceTime(10.milliseconds)
        }
    }

    /** Plays until the current item has ended, however the player is set to continue. */
    fun playOut() {
        finishBuffering()
        check(exo.isPlaying) { "only a playing player can play out" }
        val index = exo.currentMediaItemIndex
        while (exo.currentMediaItemIndex == index && exo.isPlaying) {
            val left = (exo.duration - exo.currentPosition).milliseconds
            advanceTime(left.coerceIn(1.seconds, 10.seconds))
        }
    }
}

/** FakeMediaSourceFactory, but for keeping an item's source when only its details change. */
@OptIn(UnstableApi::class)
private class FakeEpisodeSourceFactory(private val duration: Duration?) :
    MediaSource.Factory by FakeMediaSourceFactory() {
    override fun createMediaSource(mediaItem: MediaItem): FakeMediaSource {
        val window = TimelineWindowDefinition.Builder()
            .setDurationUs(duration?.inWholeMicroseconds ?: C.TIME_UNSET)
            .setDynamic(duration == null)
            .setMediaItem(mediaItem)
            .build()
        return object : FakeMediaSource(FakeTimeline(window)) {
            // DefaultMediaSourceFactory's sources answer the same way. Without this the episode
            // is reloaded, and loses its position, when QueueSync relabels it.
            override fun canUpdateMediaItem(mediaItem: MediaItem) =
                mediaItem.localConfiguration?.uri == getMediaItem().localConfiguration?.uri
        }.apply { setCanUpdateMediaItems(true) }
    }
}
