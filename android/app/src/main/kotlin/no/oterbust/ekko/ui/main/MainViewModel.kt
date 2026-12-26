package no.oterbust.ekko.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import no.oterbust.ekko.data.EpisodeRepository
import no.oterbust.ekko.data.ListeningRepository
import no.oterbust.ekko.data.settings.ServerSettings
import no.oterbust.ekko.model.Episode
import no.oterbust.ekko.model.ListenHistory
import no.oterbust.ekko.playback.PlaybackController
import no.oterbust.ekko.playback.PlaybackUiState

private val positionPollInterval = 500.milliseconds
private const val SUBSCRIPTION_GRACE_MS = 5_000L

data class MainUiState(
    val episode: Episode? = null,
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
    private val listening: ListeningRepository
) : ViewModel() {
    private val loadFailed = MutableStateFlow(false)

    private val history = repository.currentEpisode.flatMapLatest { episode ->
        if (episode == null) flowOf(null) else listening.history(episode.id)
    }

    val state: StateFlow<MainUiState> = combine(
        repository.currentEpisode,
        loadFailed,
        playback.state,
        settings.address,
        history
    ) { episode, failed, playbackState, address, heard ->
        MainUiState(episode, failed, playbackState, address, heard)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_GRACE_MS), MainUiState())

    init {
        playback.connect()
        // Not derived from `state`: that stops being collected shortly after the UI goes away,
        // while the session keeps playing in the background and must keep following the repository.
        viewModelScope.launch {
            repository.currentEpisode.filterNotNull().collect { episode ->
                val saved = listening.savedPosition(episode.id, isCurrent = true)
                playback.setEpisode(episode, saved?.position ?: Duration.ZERO)
            }
        }
        // The player doesn't announce position changes, so ask while it is playing.
        viewModelScope.launch {
            while (true) {
                delay(positionPollInterval)
                if (playback.state.value.isPlaying) playback.refresh()
            }
        }
        refresh()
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
