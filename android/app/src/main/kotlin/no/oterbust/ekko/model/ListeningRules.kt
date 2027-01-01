package no.oterbust.ekko.model

import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Resuming sooner than this after a pause means the listener cannot have slept through much. */
val stillAwakeWindow = 5.minutes

/**
 * How far to jump back when resuming after a pause of [pausedFor]. [stoppedByTimer] is the
 * length of the sleep timer that caused the pause, if one did.
 */
fun rewindFor(pausedFor: Duration, stoppedByTimer: Duration? = null): Duration {
    val regularRewind = when {
        pausedFor < 5.minutes -> Duration.ZERO
        pausedFor < 1.hours -> 5.seconds
        pausedFor < 1.days -> 15.seconds
        else -> 30.seconds
    }
    return when {
        stoppedByTimer == null -> regularRewind
        pausedFor < stillAwakeWindow -> fadeOutLength
        else -> maxOf(regularRewind, stoppedByTimer / 4)
    }
}

/** Whether a position saved at [updatedAt] has faded away and should be ignored. */
fun isExpired(updatedAt: Instant, now: Instant, isCurrent: Boolean): Boolean =
    !isCurrent && now - updatedAt > 14.days

/** Whether [position] is close enough to the end of [duration] to count as a listen. */
fun isFinished(position: Duration, duration: Duration): Boolean = duration - position <= 2.seconds

/**
 * Whether playback at [position] is far enough back that reaching the end again is a new listen.
 */
fun startsNewPlaythrough(position: Duration, duration: Duration): Boolean =
    position < minOf(5.minutes, duration / 2)
