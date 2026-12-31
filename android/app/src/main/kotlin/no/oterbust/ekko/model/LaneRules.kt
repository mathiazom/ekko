package no.oterbust.ekko.model

import kotlin.random.Random
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

// In all of these, `timeline` is in playing order and holds no compilations.
// LaneRulesTest spells out each rule; the why is in docs/product.md#lanes.

val detourCooldown = 183.days

/**
 * The episode [lane] is on. [state] is null for a lane that has never been used. Null if the lane
 * has no episode.
 *
 * A stored episode stays put even once it has been heard: the lane only moves when the player
 * does. The exception is a chronological marker that is [LaneState.finished].
 */
fun currentIn(lane: Lane, state: LaneState?, timeline: List<TimelineEntry>): String? = when (lane) {
    Lane.CHRONOLOGICAL -> when {
        state == null -> timeline.firstOrNull()?.id

        state.finished ->
            timeline.after(state.episodeId).firstOrNull()?.id ?: state.episodeId

        else -> state.episodeId
    }

    Lane.UNHEARD -> state?.episodeId ?: timeline.firstOrNull { it.isUnheard }?.id

    Lane.DETOUR -> state?.episodeId
}

/**
 * The lane to switch to when [episodeId] is tapped in the list, or null if it is what the active
 * lane is on already. LaneRulesTest spells out the rule; the why is in
 * docs/product.md#playing-from-the-list-tentative.
 */
fun laneToSwitchTo(
    episodeId: String,
    activeLane: Lane,
    laneStates: Map<Lane, LaneState>,
    timeline: List<TimelineEntry>
): Lane? {
    if (currentIn(activeLane, laneStates[activeLane], timeline) == episodeId) {
        return null
    }
    if (currentIn(Lane.CHRONOLOGICAL, laneStates[Lane.CHRONOLOGICAL], timeline) == episodeId) {
        return Lane.CHRONOLOGICAL
    }
    if (timeline.firstOrNull { it.id == episodeId }?.isUnheard == true) {
        return Lane.UNHEARD
    }
    return Lane.DETOUR
}

/** What [lane] plays now if it is active, or would play if it was switched to. */
fun startOf(
    lane: Lane,
    activeLane: Lane,
    state: LaneState?,
    timeline: List<TimelineEntry>
): String? = if (lane == Lane.UNHEARD && activeLane != Lane.UNHEARD) {
    unheardResume(state, timeline)
} else {
    currentIn(lane, state, timeline)
}

/** The entries following [id]: none if it is last or not in the list. */
private fun List<TimelineEntry>.after(id: String) = dropWhile { it.id != id }.drop(1)

/** Where the unheard lane picks up when it is switched to, or null if everything is heard. */
fun unheardResume(state: LaneState?, timeline: List<TimelineEntry>): String? {
    // Empty when there is no stored episode, or it has left the timeline.
    val fromLeftOff = timeline.dropWhile { it.id != state?.episodeId }
    val resumeEntry =
        fromLeftOff.firstOrNull { it.isUnheard } ?: timeline.firstOrNull { it.isUnheard }
    return resumeEntry?.id
}

/**
 * What plays after [episodeId] in [lane]. A lane that runs out hands over to the chronological
 * marker. Null if there is nothing to play.
 */
fun upcoming(
    lane: Lane,
    episodeId: String,
    laneStates: Map<Lane, LaneState>,
    timeline: List<TimelineEntry>,
    now: Instant
): Upcoming? {
    val laterEntries = timeline.after(episodeId)
    val nextEntry = when (lane) {
        Lane.CHRONOLOGICAL -> laterEntries.firstOrNull()
        Lane.UNHEARD -> laterEntries.firstOrNull { it.isUnheard }
        Lane.DETOUR -> laterEntries.firstOrNull { isDetourCandidate(it, now) }
    }
    return when {
        nextEntry != null -> Upcoming(lane, nextEntry.id)
        lane == Lane.CHRONOLOGICAL -> null
        else -> backToMarker(episodeId, laneStates, timeline)
    }
}

/** Where a lane that ran out lands: on the chronological marker, or past it if that just played. */
private fun backToMarker(
    episodeId: String,
    laneStates: Map<Lane, LaneState>,
    timeline: List<TimelineEntry>
): Upcoming? {
    val markerId = currentIn(Lane.CHRONOLOGICAL, laneStates[Lane.CHRONOLOGICAL], timeline)
    val markerJustPlayed = markerId == episodeId
    val targetId = if (markerJustPlayed) timeline.after(episodeId).firstOrNull()?.id else markerId
    return targetId?.let { Upcoming(Lane.CHRONOLOGICAL, it) }
}

/**
 * Whether a detour may play [entry]: heard before, but not within [detourCooldown]. A listen with
 * no date is from before ekko, and so long enough ago.
 */
fun isDetourCandidate(entry: TimelineEntry, now: Instant): Boolean {
    val lastHeardAt = entry.lastHeardAt ?: return !entry.isUnheard
    return now - lastHeardAt > detourCooldown
}

/**
 * A random candidate to start a detour from, or null if there is none. The chance of each one is
 * proportional to the time since it was last heard. One with no date counts as heard as long ago
 * as the longest ago of the others.
 */
fun pickDetourStart(timeline: List<TimelineEntry>, now: Instant, random: Random): String? {
    val candidates = timeline.filter { isDetourCandidate(it, now) }
    if (candidates.isEmpty()) return null

    val ageById = candidates.associate { candidate ->
        candidate.id to candidate.lastHeardAt?.let { (now - it).inWholeSeconds }
    }
    // With no dates at all, any positive number does: they all get the same.
    val longestAge = ageById.values.filterNotNull().maxOrNull() ?: 1
    val weightById = ageById.mapValues { (_, age) -> age ?: longestAge }

    // The candidates lie end to end on a line, each as long as its weight; the one under a random
    // point is picked.
    var point = random.nextLong(weightById.values.sum())
    return weightById.entries.first { (_, weight) ->
        point -= weight
        point < 0
    }.key
}
