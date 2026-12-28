package no.oterbust.ekko.model

import kotlin.time.Duration
import kotlin.time.Instant

data class SavedPosition(
    val position: Duration,
    val updatedAt: Instant,
    /** The length of the sleep timer that stopped playback here, if one did. */
    val stoppedByTimer: Duration? = null
)

/** [lastFinishedAt] is null if there is no listen with a known date. */
data class ListenHistory(val count: Int, val lastFinishedAt: Instant?)

/** One unbroken stretch of actual playback: when it happened and what part of the episode. */
data class ListeningSession(
    val id: String,
    val episodeId: String,
    val startPosition: Duration,
    val endPosition: Duration,
    val startedAt: Instant,
    val endedAt: Instant
)
