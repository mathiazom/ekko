package no.oterbust.ekko.model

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
    .flatMap { lane ->
        val startId = startOf(lane, activeLane, laneStates[lane], timeline)
        // Each step carries its lane: one that runs out hands over to the chronological lane.
        generateSequence(startId?.let { Upcoming(lane, it) }) {
            upcoming(it.lane, it.episodeId, laneStates, timeline, now)
        }
            .take(1 + EPISODES_AHEAD)
            .map { it.episodeId }
            .toList()
    }
    .distinct()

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
