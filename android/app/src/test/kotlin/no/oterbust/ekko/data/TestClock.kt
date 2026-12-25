package no.oterbust.ekko.data

import kotlin.time.Clock
import kotlin.time.Instant

/** A clock that only moves when a test sets [now]. */
class TestClock(var now: Instant) : Clock {
    override fun now(): Instant = now
}
