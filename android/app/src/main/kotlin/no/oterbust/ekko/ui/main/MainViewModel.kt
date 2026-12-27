package no.oterbust.ekko.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import no.oterbust.ekko.data.EpisodeRepository
import no.oterbust.ekko.data.LaneRepository
import no.oterbust.ekko.data.ListeningRepository
import no.oterbust.ekko.data.settings.ServerSettings
import no.oterbust.ekko.model.Lane
import no.oterbust.ekko.model.LaneQueue
import no.oterbust.ekko.model.ListenHistory
import no.oterbust.ekko.playback.PlaybackController
import no.oterbust.ekko.playback.PlaybackUiState

private val positionPollInterval = 500.milliseconds
private const val SUBSCRIPTION_GRACE_MS = 5_000L

data class MainUiState(
    val queue: LaneQueue? = null,
    val loadFailed: Boolean = false,
    val playback: PlaybackUiState = PlaybackUiState(),
    val serverAddress: String = "",
    val history: ListenHistory? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MainViewModel @Inject constructor(
    private val playback: PlaybackController,
    private val repository: EpisodeRepository,
    private val settings: ServerSettings,
    private val lanes: LaneRepository,
    listening: ListeningRepository
) : ViewModel() {
    private val loadFailed = MutableStateFlow(false)

    private val queue = lanes.queue.shareIn(viewModelScope, SharingStarted.WhileSubscribed(), 1)

    private val history = queue.flatMapLatest { queue ->
        if (queue == null) flowOf(null) else listening.history(queue.current.id)
    }

    val state: StateFlow<MainUiState> = combine(
        queue,
        loadFailed,
        playback.state,
        settings.address,
        history
    ) { laneQueue, failed, playbackState, address, heard ->
        MainUiState(laneQueue, failed, playbackState, address, heard)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_GRACE_MS), MainUiState())

    init {
        // Connecting starts the service, which loads the active lane into the player.
        playback.connect()
        // The player doesn't announce position changes, so ask while it is playing.
        viewModelScope.launch {
            while (true) {
                delay(positionPollInterval)
                if (playback.state.value.isPlaying) playback.refresh()
            }
        }
        refresh()
    }

    fun switchLane(lane: Lane) {
        viewModelScope.launch { lanes.switchTo(lane) }
    }

    fun saveAddress(address: String) {
        viewModelScope.launch {
            settings.setAddress(address.trim())
            refresh()
        }
    }

    private fun refresh() {
        viewModelScope.launch { loadFailed.value = repository.refresh().isFailure }
    }

    fun togglePlayPause() = playback.togglePlayPause()

    fun seekBack() = playback.seekBack()

    fun seekForward() = playback.seekForward()

    override fun onCleared() {
        playback.release()
    }
}
