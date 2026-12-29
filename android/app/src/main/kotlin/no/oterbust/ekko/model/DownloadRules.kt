package no.oterbust.ekko.model

import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/** How many episodes each lane keeps downloaded after the one it is on. */
const val EPISODES_AHEAD = 3

/**
 * The ids of the episodes to keep downloaded, in the order to fetch them.
 * DownloadRulesTest spells out the rule; the why is in docs/product.md#downloads.
 * [timeline] is as in LaneRules.kt.
 */
fun wantedDownloads(
    activeLane: Lane,
    laneStates: Map<Lane, LaneState>,
    timeline: List<TimelineEntry>,
    now: Instant
): List<String> = Lane.entries
    // Switching to a detour rolls a new one, so an inactive one can't be played again.
    .filter { it != Lane.DETOUR || activeLane == Lane.DETOUR }
    // The active lane first; the sort is stable, so the others keep their order.
    .sortedByDescending { it == activeLane }
    .flatMap { laneEpisodes(it, activeLane, laneStates, timeline, now) }
    .distinct()

/** The episodes [lane] keeps, in playing order: where it is, and what comes after. */
fun laneEpisodes(
    lane: Lane,
    activeLane: Lane,
    laneStates: Map<Lane, LaneState>,
    timeline: List<TimelineEntry>,
    now: Instant
): List<String> {
    val startId = startOf(lane, activeLane, laneStates[lane], timeline)
    // Each step carries its lane: one that runs out hands over to the chronological lane.
    return generateSequence(startId?.let { Upcoming(lane, it) }) {
        upcoming(it.lane, it.episodeId, laneStates, timeline, now)
    }
        .take(1 + EPISODES_AHEAD)
        .map { it.episodeId }
        .toList()
}

/** What [lane] plays now if it is active, or would play if it was switched to. */
private fun startOf(
    lane: Lane,
    activeLane: Lane,
    state: LaneState?,
    timeline: List<TimelineEntry>
): String? = if (lane == Lane.UNHEARD && activeLane != Lane.UNHEARD) {
    unheardResume(state, timeline)
} else {
    currentIn(lane, state, timeline)
}

enum class DownloadStatus { DOWNLOADED, PENDING, FAILED }

/** What to tell the listener about downloads; null is the normal state, with nothing shown. */
enum class DownloadWarning { FEW_LEFT, FAILED }

/** Less than this downloaded ahead in the active lane is few. */
val fewLeftLimit = 2.hours

data class EpisodeLength(val id: String, val duration: Duration)

/**
 * DownloadRulesTest spells out the rule; the why is in
 * docs/product.md#when-downloads-need-attention.
 *
 * [ahead] is what the active lane keeps, the current episode first, and [position] is how far
 * into that one playback is. [statuses] holds every download there is, by episode id.
 */
fun downloadWarning(
    ahead: List<EpisodeLength>,
    position: Duration,
    statuses: Map<String, DownloadStatus>,
    waitingForWifi: Boolean
): DownloadWarning? {
    if (DownloadStatus.FAILED in statuses.values) return DownloadWarning.FAILED
    if (!waitingForWifi) return null

    // What can be played from here without network.
    val ready = ahead.takeWhile { statuses[it.id] == DownloadStatus.DOWNLOADED }
    if (ready.size == ahead.size) return null

    val timeLeft = ready.fold(Duration.ZERO) { sum, episode -> sum + episode.duration } - position
    return DownloadWarning.FEW_LEFT.takeIf { timeLeft < fewLeftLimit }
}
