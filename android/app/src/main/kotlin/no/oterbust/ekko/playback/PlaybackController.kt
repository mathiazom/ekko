package no.oterbust.ekko.playback

import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import javax.inject.Inject
import kotlin.time.Duration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "PlaybackController"

private val stateEvents = intArrayOf(
    Player.EVENT_IS_PLAYING_CHANGED,
    Player.EVENT_PLAYBACK_STATE_CHANGED,
    Player.EVENT_POSITION_DISCONTINUITY,
    Player.EVENT_MEDIA_ITEM_TRANSITION
)

class PlaybackController @Inject constructor(@ApplicationContext private val context: Context) {
    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null

    private var pendingPlay: PlayWhenLoaded? = null

    fun connect() {
        val future = MediaController.Builder(
            context,
            SessionToken(context, ComponentName(context, PlaybackService::class.java))
        ).buildAsync()
        future.addListener({
            val connected = try {
                future.get()
            } catch (_: CancellationException) {
                return@addListener // release() canceled the connection before it finished
            } catch (e: ExecutionException) {
                Log.w(TAG, "Could not connect to PlaybackService", e)
                return@addListener
            }
            connected.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) {
                    if (events.containsAny(*stateEvents)) refresh()
                }
            })
            onConnected(connected)
        }, ContextCompat.getMainExecutor(context))
        controllerFuture = future
    }

    private fun onConnected(connected: MediaController) {
        controller = connected
        refresh()
    }

    fun togglePlayPause() {
        controller?.let { if (it.isPlaying) it.pause() else it.play() }
    }

    /** Plays [episodeId] once the session has loaded it. A new call replaces the one before. */
    fun playWhenLoaded(episodeId: String) {
        val connected = controller ?: return
        pendingPlay?.cancel()
        pendingPlay = PlayWhenLoaded(connected, episodeId).also { it.start() }
    }

    fun seekBack() {
        controller?.seekBack()
    }

    fun seekForward() {
        controller?.seekForward()
    }

    fun seekTo(position: Duration) {
        controller?.seekTo(position.inWholeMilliseconds)
    }

    fun refresh() {
        controller?.let { _state.value = it.toUiState() }
    }

    fun release() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller = null
        pendingPlay = null
        _state.value = PlaybackUiState()
    }
}
