package no.oterbust.ekko.model

import kotlin.time.Duration
import kotlin.time.Instant

/** What the user chooses. */
sealed interface SleepSetting {
    data class Minutes(val length: Duration) : SleepSetting

    data object EndOfEpisode : SleepSetting
}

sealed interface SleepTimerState {
    data object Off : SleepTimerState

    data class Until(val deadline: Instant, val length: Duration) : SleepTimerState

    data object AtEpisodeEnd : SleepTimerState

    /** Shown as off, but remembered so that pressing play soon can start it again. */
    data class RanOut(val setting: SleepSetting, val stoppedPlayback: Boolean) : SleepTimerState
}

/** The state right after [this] setting is chosen, or chosen anew. */
fun SleepSetting.startedAt(now: Instant): SleepTimerState = when (this) {
    is SleepSetting.Minutes -> SleepTimerState.Until(now + length, length)
    SleepSetting.EndOfEpisode -> SleepTimerState.AtEpisodeEnd
}
