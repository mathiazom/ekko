package no.oterbust.ekko.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import no.oterbust.ekko.data.EpisodeRepository
import no.oterbust.ekko.data.settings.ServerSettings
import no.oterbust.ekko.model.Episode
import no.oterbust.ekko.playback.PlaybackController
import no.oterbust.ekko.playback.PlaybackUiState

private val positionPollInterval = 500.milliseconds
private const val SUBSCRIPTION_GRACE_MS = 5_000L

data class MainUiState(
    val episode: Episode? = null,
    val loadFailed: Boolean = false,
    val playback: PlaybackUiState = PlaybackUiState(),
    val serverAddress: String = ""
)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val playback: PlaybackController,
    private val repository: EpisodeRepository,
    private val settings: ServerSettings
) : ViewModel() {
    private val loadFailed = MutableStateFlow(false)

    val state: StateFlow<MainUiState> = combine(
        repository.currentEpisode,
        loadFailed,
        playback.state,
        settings.address
    ) { episode, failed, playbackState, address ->
        MainUiState(episode, failed, playbackState, address)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_GRACE_MS), MainUiState())

    init {
        playback.connect()
        // Not derived from `state`: that stops being collected shortly after the UI goes away,
        // while the session keeps playing in the background and must keep following the repository.
        viewModelScope.launch {
            repository.currentEpisode.filterNotNull().collect(playback::setEpisode)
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
