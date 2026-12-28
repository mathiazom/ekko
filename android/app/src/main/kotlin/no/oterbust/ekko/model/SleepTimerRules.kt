package no.oterbust.ekko.model

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

// docs/product.md#sleep-timer. SleepTimerRulesTest spells out each rule.

private val fadeOutLength = 30.seconds

/** The player volume, from 0 to 1, when the timer stops playback in [left]. */
fun fadeVolume(left: Duration): Float = (left / fadeOutLength).coerceIn(0.0, 1.0).toFloat()

/** Whether playback may run on into the next episode when the current one ends. */
fun allowsNextEpisode(state: SleepTimerState): Boolean = state is SleepTimerState.Until

/**
 * The state when play is pressed, [pausedAt] being when playback last stopped (null if it
 * hasn't played). A timer that has run out starts again or turns off; a running one is kept.
 */
fun stateOnPlay(state: SleepTimerState, pausedAt: Instant?, now: Instant): SleepTimerState {
    val ranOutSetting = when (state) {
        is SleepTimerState.RanOut -> state.setting

        // The deadline can pass before anything has noticed, e.g. while the phone sleeps.
        is SleepTimerState.Until ->
            if (state.deadline <= now) SleepSetting.Minutes(state.length) else return state

        SleepTimerState.Off, SleepTimerState.AtEpisodeEnd -> return state
    }
    val restarts = pausedAt != null && now - pausedAt < stillAwakeWindow
    return if (restarts) ranOutSetting.startedAt(now) else SleepTimerState.Off
}
