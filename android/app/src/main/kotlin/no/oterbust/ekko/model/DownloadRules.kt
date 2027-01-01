package no.oterbust.ekko.model

import kotlin.sequences.map
import kotlin.sequences.take
import kotlin.sequences.toList
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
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
    now: Instant,
    extraIds: List<String> = emptyList()
): List<String> = Lane.entries
    // Switching to a detour rolls a new one, so an inactive one can't be played again.
    .filter { it != Lane.DETOUR || activeLane == Lane.DETOUR }
    // The active lane first; the sort is stable, so the others keep their order.
    .sortedByDescending { it == activeLane }
    .flatMap { laneEpisodes(it, activeLane, laneStates, timeline, now) }
    .plus(extraIds)
    .distinct()

/** The episodes [lane] keeps, in playing order: where it is, and what comes after. */
fun laneEpisodes(
    lane: Lane,
    activeLane: Lane,
    laneStates: Map<Lane, LaneState>,
    timeline: List<TimelineEntry>,
    now: Instant
): List<String> = laneWalk(lane, activeLane, laneStates, timeline, now)
    .take(1 + EPISODES_AHEAD)
    .toList()

/** Every episode [lane] would come to, in playing order, worked out only as far as it is read. */
private fun laneWalk(
    lane: Lane,
    activeLane: Lane,
    laneStates: Map<Lane, LaneState>,
    timeline: List<TimelineEntry>,
    now: Instant
): Sequence<String> {
    val startId = startOf(lane, activeLane, laneStates[lane], timeline)
    // Each step carries its lane: one that runs out hands over to the chronological lane.
    return generateSequence(startId?.let { Upcoming(lane, it) }) {
        upcoming(it.lane, it.episodeId, laneStates, timeline, now)
    }
        .map { it.episodeId }
        // A detour can lead back to the marker, and then over what it has already played.
        .distinct()
}

/**
 * The extras still to keep, in playing order: those in [timeline] not heard since they were asked
 * for. DownloadRulesTest spells out the rule.
 */
fun unheardExtras(extras: List<ExtraDownload>, timeline: List<TimelineEntry>): List<String> {
    val askedAtById = extras.associate { it.episodeId to it.addedAt }
    return timeline.filter { entry ->
        val askedAt = askedAtById[entry.id] ?: return@filter false
        val lastHeardAt = entry.lastHeardAt
        lastHeardAt == null || lastHeardAt < askedAt
    }.map { it.id }
}

/**
 * The [count] episodes to add as extras: the next ones the active lane would come to that are not
 * in [alreadyWanted]. Fewer if the lane runs out. DownloadRulesTest spells out the rule.
 */
fun nextExtras(
    count: Int,
    activeLane: Lane,
    laneStates: Map<Lane, LaneState>,
    timeline: List<TimelineEntry>,
    alreadyWanted: Set<String>,
    now: Instant
): List<String> = laneWalk(activeLane, activeLane, laneStates, timeline, now)
    .filter { it !in alreadyWanted }
    .take(count)
    .toList()

/** As [LaneDownloads], by episode id. */
data class LaneDownloadIds(val kept: List<String>, val extras: List<String>)

/**
 * How the download center sorts the wanted episodes. DownloadGroupRulesTest spells out the rule.
 *
 * [keptByLane] holds the lanes in use, [extras] those still wanted, in playing order.
 */
fun groupDownloads(
    activeLane: Lane,
    keptByLane: Map<Lane, List<String>>,
    extras: List<ExtraDownload>
): Map<Lane, LaneDownloadIds> {
    val shownIds = mutableSetOf<String>()
    val shownKeptByLane = Lane.entries
        .sortedByDescending { it == activeLane }
        .associateWith { lane -> keptByLane[lane].orEmpty().filter { shownIds.add(it) } }
    // Only after every lane has claimed what it keeps: an episode that is kept is not an extra.
    val extraIdsByLane = extras
         .filter { it.episodeId !in shownIds }
        .groupBy({ it.lane }, { it.episodeId })
    return shownKeptByLane
        .mapValues { (lane, keptIds) -> LaneDownloadIds(keptIds, extraIdsByLane[lane].orEmpty()) }
        .filterValues { it.kept.isNotEmpty() || it.extras.isNotEmpty() }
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
