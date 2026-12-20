package no.oterbust.ekko.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import no.oterbust.ekko.playback.PlaybackController

private val positionPollInterval = 500.milliseconds

@HiltViewModel
class MainViewModel @Inject constructor(private val playback: PlaybackController) : ViewModel() {
    val state = playback.state

    init {
        playback.connect()
        // The player doesn't announce position changes, so ask while it is playing.
        viewModelScope.launch {
            while (true) {
                delay(positionPollInterval)
                if (state.value.isPlaying) playback.refresh()
            }
        }
    }

    fun togglePlayPause() = playback.togglePlayPause()

    fun seekBack() = playback.seekBack()

    fun seekForward() = playback.seekForward()

    override fun onCleared() {
        playback.release()
    }
}
