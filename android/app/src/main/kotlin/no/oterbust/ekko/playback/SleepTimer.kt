package no.oterbust.ekko.playback

import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import no.oterbust.ekko.model.SleepSetting
import no.oterbust.ekko.model.SleepTimerState
import no.oterbust.ekko.model.startedAt
import no.oterbust.ekko.model.stateOnPlay

/**
 * The sleep timer's state, shared in-process: the screen sets it, and [SleepTimerController]
 * in the playback service acts on it. It is gone if the process is killed.
 */
@Singleton
class SleepTimer @Inject constructor(private val clock: Clock) {
    private val _state = MutableStateFlow<SleepTimerState>(SleepTimerState.Off)
    val state: StateFlow<SleepTimerState> = _state.asStateFlow()

    /** The length of the minute timer that has just stopped playback, if one has. */
    val stoppedPlaybackAfter: Duration?
        get() {
            val ranOut = _state.value as? SleepTimerState.RanOut ?: return null
            if (!ranOut.stoppedPlayback) return null
            return (ranOut.setting as? SleepSetting.Minutes)?.length
        }

    fun set(setting: SleepSetting) {
        _state.value = setting.startedAt(clock.now())
    }

    fun cancel() {
        _state.value = SleepTimerState.Off
    }

    fun runOut(setting: SleepSetting, stoppedPlayback: Boolean) {
        _state.value = SleepTimerState.RanOut(setting, stoppedPlayback)
    }

    fun onPlay(pausedAt: Instant?) {
        _state.value = stateOnPlay(_state.value, pausedAt, clock.now())
    }
}
