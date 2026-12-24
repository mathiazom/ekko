package no.oterbust.ekko.model

import java.time.Duration
import java.time.Instant

/** How far to jump back when resuming after a pause of [pausedFor]. */
fun rewindFor(pausedFor: Duration): Duration = when {
    pausedFor < Duration.ofMinutes(1) -> Duration.ZERO
    pausedFor < Duration.ofHours(1) -> Duration.ofSeconds(5)
    pausedFor < Duration.ofDays(1) -> Duration.ofSeconds(15)
    else -> Duration.ofSeconds(30)
}

/** Whether a position saved at [updatedAt] has faded away and should be ignored. */
fun isExpired(updatedAt: Instant, now: Instant, isCurrent: Boolean): Boolean =
    !isCurrent && Duration.between(updatedAt, now) > Duration.ofDays(14)

/** Whether [position] is close enough to the end of [duration] to count as a listen. */
fun isFinished(position: Duration, duration: Duration): Boolean =
    duration - position <= Duration.ofSeconds(2)
