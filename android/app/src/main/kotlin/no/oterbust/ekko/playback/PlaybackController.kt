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
import no.oterbust.ekko.model.Episode

private const val TAG = "PlaybackController"

private val stateEvents = intArrayOf(
    Player.EVENT_IS_PLAYING_CHANGED,
    Player.EVENT_PLAYBACK_STATE_CHANGED,
    Player.EVENT_POSITION_DISCONTINUITY
)

class PlaybackController @Inject constructor(@ApplicationContext private val context: Context) {
    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var episode: Episode? = null
    private var startPosition = Duration.ZERO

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
        episode?.let { load(connected, it, startPosition) }
        refresh()
    }

    fun setEpisode(episode: Episode, startPosition: Duration) {
        this.episode = episode
        this.startPosition = startPosition
        controller?.let { load(it, episode, startPosition) }
    }

    private fun load(controller: MediaController, episode: Episode, startPosition: Duration) {
        // A new connection after rotation or process restart finds the service still holding this
        // episode, perhaps playing it. Loading it again would restart it.
        if (controller.currentEpisodeId == episode.id) return
        // "Current" is only a placeholder until lanes exist (slice 4), and a
        // refresh can change it. Never swap the episode under a listener.
        if (controller.isPlaying) return
        controller.setMediaItem(episode.toMediaItem(), startPosition.inWholeMilliseconds)
        controller.prepare()
    }

    fun togglePlayPause() {
        controller?.let { if (it.isPlaying) it.pause() else it.play() }
    }

    fun seekBack() {
        controller?.seekBack()
    }

    fun seekForward() {
        controller?.seekForward()
    }

    fun refresh() {
        controller?.let { _state.value = it.toUiState() }
    }

    fun release() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller = null
        episode = null
        _state.value = PlaybackUiState()
    }
}
