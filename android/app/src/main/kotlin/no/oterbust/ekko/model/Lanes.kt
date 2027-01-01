package no.oterbust.ekko.model

import kotlin.time.Instant

/** The three ways to play (docs/product.md#lanes). Stored by name. */
enum class Lane { CHRONOLOGICAL, UNHEARD, DETOUR }

/** What the lane rules need to know about an episode. */
data class TimelineEntry(
    val id: String,
    val number: Int,
    val listenCount: Int,
    /** Null if never heard, or if no listen has a known date. */
    val lastHeardAt: Instant?
) {
    val isUnheard: Boolean
        get() = listenCount == 0
}

/** Where a lane was left. */
data class LaneState(
    val lane: Lane,
    val episodeId: String,
    /** The episode was heard to the end with nothing to move on to. */
    val finished: Boolean = false,
    /** The episode a detour started from. */
    val detourStartId: String? = null
)

/** What plays after the current episode, and the lane it plays in. */
data class Upcoming(val lane: Lane, val episodeId: String)

data class QueuedEpisode(val lane: Lane, val episode: Episode)

/** What the active lane is playing, and what follows. */
data class LaneQueue(
    val lane: Lane,
    val current: Episode,
    val next: QueuedEpisode?,
    val unheardCount: Int,
    /** The number the detour started from, while the detour is the active lane. */
    val detourStartNumber: Int?,
    val detourAvailable: Boolean
)

/** The current episode, as something a player can be given. */
val LaneQueue.queuedCurrent: QueuedEpisode get() = QueuedEpisode(lane, current)

/** What the player should hold: the current episode, then the next one if there is one. */
val LaneQueue.playlist: List<QueuedEpisode> get() = listOfNotNull(queuedCurrent, next)

/** What a lane has on the phone, or on the way: what it keeps, and what was asked for on top. */
data class LaneDownloads(val kept: List<Episode>, val extras: List<Episode>)

/** The wanted downloads by lane. */
data class DownloadGroups(
    /** The lanes with something to show, the active one first. */
    val lanes: Map<Lane, LaneDownloads>,
    /** Every extra still to keep, also those a lane has reached. */
    val extraCount: Int,
    /** Whether the active lane has more ahead than what is wanted already. */
    val canAddExtras: Boolean
)
