package no.oterbust.ekko.data

import androidx.room3.withWriteTransaction
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import no.oterbust.ekko.data.db.EkkoDatabase
import no.oterbust.ekko.data.db.EpisodeDao
import no.oterbust.ekko.data.db.ExtraDownloadDao
import no.oterbust.ekko.data.db.ExtraDownloadEntity
import no.oterbust.ekko.data.db.LaneDao
import no.oterbust.ekko.data.db.LaneEntity
import no.oterbust.ekko.data.db.ListenEventDao
import no.oterbust.ekko.data.db.ListenEventEntity
import no.oterbust.ekko.data.db.active
import no.oterbust.ekko.data.db.toEpisode
import no.oterbust.ekko.data.db.toExtraDownload
import no.oterbust.ekko.data.db.toState
import no.oterbust.ekko.data.db.toStates
import no.oterbust.ekko.model.DownloadGroups
import no.oterbust.ekko.model.Episode
import no.oterbust.ekko.model.Lane
import no.oterbust.ekko.model.LaneDownloads
import no.oterbust.ekko.model.LaneQueue
import no.oterbust.ekko.model.QueuedEpisode
import no.oterbust.ekko.model.TimelineEntry
import no.oterbust.ekko.model.currentIn
import no.oterbust.ekko.model.groupDownloads
import no.oterbust.ekko.model.isDetourCandidate
import no.oterbust.ekko.model.laneEpisodes
import no.oterbust.ekko.model.laneToSwitchTo
import no.oterbust.ekko.model.nextExtras
import no.oterbust.ekko.model.pickDetourStart
import no.oterbust.ekko.model.seededListens
import no.oterbust.ekko.model.startOf
import no.oterbust.ekko.model.unheardExtras
import no.oterbust.ekko.model.unheardResume
import no.oterbust.ekko.model.upcoming
import no.oterbust.ekko.model.wantedDownloads

// For a lane stored without having been switched to: any real switch is later.
private val neverActivated = Instant.fromEpochMilliseconds(0)

/**
 * The lanes: which one is active, where each one is, and what follows. The rules are in
 * model/LaneRules.kt; this reads what they need from Room and writes down what they decide.
 */
@Singleton
class LaneRepository @Inject constructor(
    private val database: EkkoDatabase,
    private val lanes: LaneDao,
    private val episodes: EpisodeDao,
    private val listenEvents: ListenEventDao,
    private val extraDownloads: ExtraDownloadDao,
    private val clock: Clock,
    private val random: Random
) {
    /** The active lane's queue, or null while there is no episode to play. */
    val queue: Flow<LaneQueue?> =
        combine(episodes.observeTimeline(), lanes.observeAll(), ::queueFor)
            // Room emits on any write to a table it reads, also when the queue is the same.
            .distinctUntilChanged()

    /** Whether the chronological lane has been put somewhere, which ends the first launch. */
    val markerChosen: Flow<Boolean> = lanes.observeAll()
        .map { laneEntities -> laneEntities.any { it.lane == Lane.CHRONOLOGICAL } }
        .distinctUntilChanged()

    /** The episodes to have downloaded, in the order to fetch them (model/DownloadRules.kt). */
    val wantedEpisodes: Flow<List<Episode>> =
        combine(
            episodes.observeTimeline(),
            lanes.observeAll(),
            extraDownloads.observeAll()
        ) { timeline, laneEntities, extraEntities ->
            wantedIds(timeline, laneEntities, extraEntities).mapNotNull { episode(it) }
        }.distinctUntilChanged()

    /** What is downloaded and why, for the download center. */
    val downloadGroups: Flow<DownloadGroups> =
        combine(
            episodes.observeTimeline(),
            lanes.observeAll(),
            extraDownloads.observeAll()
        ) { timeline, laneEntities, extraEntities ->
            downloadGroups(timeline, laneEntities, extraEntities)
        }.distinctUntilChanged()

    /** What the active lane keeps downloaded, the current episode first. */
    val activeLaneEpisodes: Flow<List<Episode>> =
        combine(episodes.observeTimeline(), lanes.observeAll()) { timeline, laneEntities ->
            val activeLane = laneEntities.activeLane()
            val laneStates = laneEntities.toStates()
            laneEpisodes(activeLane, activeLane, laneStates, timeline, clock.now())
                .mapNotNull { episode(it) }
        }.distinctUntilChanged()

    /** The episode each lane in use is on, by episode id. A detour that was left is not. */
    val laneMarks: Flow<Map<String, Lane>> =
        combine(episodes.observeTimeline(), lanes.observeAll()) { timeline, laneEntities ->
            val activeLane = laneEntities.activeLane()
            val laneStates = laneEntities.toStates()
            // Reversed, so that the first lane in the order keeps a shared episode.
            Lane.entries
                .filter { it != Lane.DETOUR || activeLane == Lane.DETOUR }
                .reversed()
                .mapNotNull { lane ->
                    startOf(lane, activeLane, laneStates[lane], timeline)?.let { it to lane }
                }
                .toMap()
        }.distinctUntilChanged()

    /** Makes [lane] the active one. A detour is rolled anew every time, also when active. */
    suspend fun switchTo(lane: Lane) {
        database.withWriteTransaction {
            val now = clock.now()
            val timeline = episodes.timeline()
            val previousLaneEntity = lanes.all().find { it.lane == lane }

            val episodeId = when (lane) {
                Lane.CHRONOLOGICAL -> currentIn(lane, previousLaneEntity?.toState(), timeline)
                Lane.UNHEARD -> unheardResume(previousLaneEntity?.toState(), timeline)
                Lane.DETOUR -> pickDetourStart(timeline, now, random)
            } ?: return@withWriteTransaction

            activate(lane, episodeId, previousLaneEntity, now)
        }
    }

    /**
     * [episodeId] was tapped in the list: makes the lane that plays it active, on that episode.
     * The chronological marker never moves. The rule for which lane is laneToSwitchTo.
     */
    suspend fun playFromList(episodeId: String) {
        database.withWriteTransaction {
            val laneEntities = lanes.all()
            val timeline = episodes.timeline()
            val lane = laneToSwitchTo(
                episodeId,
                laneEntities.activeLane(),
                laneEntities.toStates(),
                timeline
            ) ?: return@withWriteTransaction
            val previousLaneEntity = laneEntities.find { it.lane == lane }

            activate(lane, episodeId, previousLaneEntity, clock.now())
        }
    }

    /**
     * Replaces the seeded listens (model/SeedRules.kt) and puts the chronological lane on the
     * first episode numbered [marker] or higher. Which lane is active stays as is. Returns false,
     * having changed nothing, if there is no such episode.
     */
    suspend fun setMarkerAndSeedHistory(marker: Int, firstUnheard: Int): Boolean =
        database.withWriteTransaction {
            val timeline = episodes.timeline()
            val markerEntry = timeline.firstOrNull { it.number >= marker }
                ?: return@withWriteTransaction false

            listenEvents.deleteSeeded()
            val seededEvents = seededListens(timeline, firstUnheard)
                .map { ListenEventEntity(it.id, it.episodeId, finishedAt = null) }
            listenEvents.insertAll(seededEvents)

            val previousLaneEntity = lanes.all().find { it.lane == Lane.CHRONOLOGICAL }
            lanes.upsert(
                LaneEntity(
                    lane = Lane.CHRONOLOGICAL,
                    episodeId = markerEntry.id,
                    detourStartId = null,
                    finished = false,
                    activatedAt = previousLaneEntity?.activatedAt ?: neverActivated,
                    updatedAt = clock.now()
                )
            )
            true
        }

    /**
     * The player has moved on to [nextEpisode], what it was given to play after the current one.
     * Its lane becomes the active one. Reporting the same move twice is harmless.
     */
    suspend fun advanceTo(nextEpisode: QueuedEpisode) {
        database.withWriteTransaction {
            val laneEntities = lanes.all()
            val previousLaneEntity = laneEntities.find { it.lane == nextEpisode.lane }
            saveLane(
                nextEpisode,
                previousLaneEntity,
                finished = false,
                // A move into another lane is a switch to it.
                activatedAt = previousLaneEntity
                    ?.takeIf { it == laneEntities.active() }
                    ?.activatedAt
                    ?: clock.now()
            )
        }
    }

    /**
     * [episode] is being listened to again. A lane that was caught up on it stays there, so
     * that a new episode is queued after it instead of replacing it.
     */
    suspend fun listenAgain(episode: QueuedEpisode) {
        database.withWriteTransaction {
            val caughtUpLaneEntity = lanes.all().find {
                it.lane == episode.lane && it.episodeId == episode.episode.id && it.finished
            } ?: return@withWriteTransaction
            lanes.upsert(caughtUpLaneEntity.copy(finished = false, updatedAt = clock.now()))
        }
    }

    /** [endedEpisode] ended with nothing queued after it. Which lane is active stays as is. */
    suspend fun finish(endedEpisode: QueuedEpisode) {
        database.withWriteTransaction {
            val previousLaneEntity = lanes.all().find { it.lane == endedEpisode.lane }
            saveLane(
                endedEpisode,
                previousLaneEntity,
                finished = true,
                activatedAt = previousLaneEntity?.activatedAt ?: neverActivated
            )
        }
    }

    /** Makes [lane] the active one, on [episodeId]. A detour starts there. */
    private suspend fun activate(
        lane: Lane,
        episodeId: String,
        previousLaneEntity: LaneEntity?,
        now: Instant
    ) {
        lanes.upsert(
            LaneEntity(
                lane = lane,
                episodeId = episodeId,
                detourStartId = episodeId.takeIf { lane == Lane.DETOUR },
                // Still caught up only if the lane hasn't moved.
                finished =
                    previousLaneEntity?.episodeId == episodeId && previousLaneEntity.finished,
                activatedAt = now,
                updatedAt = now
            )
        )
    }

    /** Asks for the next [count] episodes of the active lane to be downloaded as well. */
    suspend fun addExtras(count: Int) {
        database.withWriteTransaction {
            val now = clock.now()
            val timeline = episodes.timeline()
            val laneEntities = lanes.all()
            val activeLane = laneEntities.activeLane()
            val addedIds = nextExtras(
                count,
                activeLane,
                laneEntities.toStates(),
                timeline,
                alreadyWanted = wantedIds(timeline, laneEntities, extraDownloads.all()).toSet(),
                now
            )
            extraDownloads.addAll(addedIds.map { ExtraDownloadEntity(it, now, activeLane) })
        }
    }

    suspend fun removeExtras() = extraDownloads.deleteAll()

    private fun wantedIds(
        timeline: List<TimelineEntry>,
        laneEntities: List<LaneEntity>,
        extraEntities: List<ExtraDownloadEntity>
    ): List<String> = wantedDownloads(
        laneEntities.activeLane(),
        laneEntities.toStates(),
        timeline,
        clock.now(),
        unheardExtras(extraEntities.map { it.toExtraDownload() }, timeline)
    )

    private suspend fun downloadGroups(
        timeline: List<TimelineEntry>,
        laneEntities: List<LaneEntity>,
        extraEntities: List<ExtraDownloadEntity>
    ): DownloadGroups {
        val activeLane = laneEntities.activeLane()
        val laneStates = laneEntities.toStates()
        val extraIds = unheardExtras(extraEntities.map { it.toExtraDownload() }, timeline)
        val keptByLane = Lane.entries
            .filter { it != Lane.DETOUR || activeLane == Lane.DETOUR }
            .associateWith { laneEpisodes(it, activeLane, laneStates, timeline, clock.now()) }
        val extrasById = extraEntities.associate { it.episodeId to it.toExtraDownload() }
        val grouped = groupDownloads(activeLane, keptByLane, extraIds.map(extrasById::getValue))
        return DownloadGroups(
            lanes = grouped.mapValues { (_, ids) ->
                LaneDownloads(
                    kept = ids.kept.mapNotNull { episode(it) },
                    extras = ids.extras.mapNotNull { episode(it) }
                )
            },
            extraCount = extraIds.size,
            canAddExtras = nextExtras(
                count = 1,
                activeLane,
                laneStates,
                timeline,
                alreadyWanted = wantedIds(timeline, laneEntities, extraEntities).toSet(),
                clock.now()
            ).isNotEmpty()
        )
    }

    private suspend fun saveLane(
        queuedEpisode: QueuedEpisode,
        previousLaneEntity: LaneEntity?,
        finished: Boolean,
        activatedAt: Instant
    ) {
        lanes.upsert(
            LaneEntity(
                lane = queuedEpisode.lane,
                episodeId = queuedEpisode.episode.id,
                detourStartId = previousLaneEntity?.detourStartId,
                finished = finished,
                activatedAt = activatedAt,
                updatedAt = clock.now()
            )
        )
    }

    private suspend fun queueFor(
        timeline: List<TimelineEntry>,
        laneEntities: List<LaneEntity>
    ): LaneQueue? {
        val now = clock.now()
        val laneStates = laneEntities.toStates()
        val lane = laneEntities.activeLane()
        val currentEpisodeId = currentIn(lane, laneStates[lane], timeline) ?: return null
        val currentEpisode = episode(currentEpisodeId) ?: return null

        val nextEpisode = upcoming(lane, currentEpisodeId, laneStates, timeline, now)
            ?.let { (nextLane, id) -> episode(id)?.let { QueuedEpisode(nextLane, it) } }
        // Only a detour's entity has a start, so this is null in the other lanes.
        val detourStartId = laneStates[lane]?.detourStartId

        return LaneQueue(
            lane = lane,
            current = currentEpisode,
            next = nextEpisode,
            unheardCount = timeline.count { it.isUnheard },
            detourStartNumber = timeline.find { it.id == detourStartId }?.number,
            detourAvailable = timeline.any { isDetourCandidate(it, now) }
        )
    }

    private suspend fun episode(id: String): Episode? = episodes.find(id)?.toEpisode()

    private fun List<LaneEntity>.activeLane(): Lane = active()?.lane ?: Lane.CHRONOLOGICAL
}
