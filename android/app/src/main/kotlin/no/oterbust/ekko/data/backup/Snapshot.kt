package no.oterbust.ekko.data.backup

import java.security.MessageDigest
import kotlin.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import no.oterbust.ekko.data.db.LaneEntity
import no.oterbust.ekko.data.db.ListenEventEntity
import no.oterbust.ekko.data.db.ListeningSessionEntity
import no.oterbust.ekko.data.db.PlaybackPositionEntity
import no.oterbust.ekko.data.network.ekkoJson
import no.oterbust.ekko.model.Lane

/**
 * Raised only for a change an older app cannot read. A new field gets a default instead, so that
 * snapshots from before it still decode.
 */
const val SNAPSHOT_FORMAT_VERSION = 1

// The format of a backup. Separate from the database entities, so that the schema can change
// while old snapshots stay readable. SnapshotFormatTest holds a version 1 snapshot.

@Serializable
data class Snapshot(
    val formatVersion: Int,
    val createdAt: Instant,
    val listenEvents: List<SnapshotListenEvent>,
    val positions: List<SnapshotPosition>,
    val lanes: List<SnapshotLane>,
    val listeningSessions: List<SnapshotListeningSession>
)

@Serializable
data class SnapshotListenEvent(
    val id: String,
    val episodeId: String,
    val finishedAt: Instant? = null
)

@Serializable
data class SnapshotPosition(
    val episodeId: String,
    val positionMs: Long,
    val updatedAt: Instant,
    val stoppedByTimerMs: Long? = null
)

@Serializable
data class SnapshotLane(
    val lane: Lane,
    val episodeId: String,
    val detourStartId: String? = null,
    val finished: Boolean,
    val activatedAt: Instant,
    val updatedAt: Instant
)

@Serializable
data class SnapshotListeningSession(
    val id: String,
    val episodeId: String,
    val startPositionMs: Long,
    val endPositionMs: Long,
    val startedAt: Instant,
    val endedAt: Instant
)

/** Whether there is no listening data in it. */
val Snapshot.isEmpty: Boolean
    get() = listenEvents.isEmpty() && positions.isEmpty() && lanes.isEmpty() &&
        listeningSessions.isEmpty()

/** The same for two snapshots of the same data, whenever they were made. */
val Snapshot.contentHash: String
    get() {
        val content = copy(createdAt = Instant.fromEpochMilliseconds(0))
        return MessageDigest.getInstance("SHA-256")
            .digest(ekkoJson.encodeToString(content).encodeToByteArray())
            .toHexString()
    }

/** Null if [data] is in a format newer than this app can read. */
fun decodeSnapshot(data: JsonObject): Snapshot? {
    val version = data.getValue("formatVersion").jsonPrimitive.int
    if (version > SNAPSHOT_FORMAT_VERSION) return null
    return ekkoJson.decodeFromJsonElement<Snapshot>(data)
}

fun ListenEventEntity.toSnapshot() = SnapshotListenEvent(id, episodeId, finishedAt)

fun SnapshotListenEvent.toEntity() = ListenEventEntity(id, episodeId, finishedAt)

fun PlaybackPositionEntity.toSnapshot() =
    SnapshotPosition(episodeId, positionMs, updatedAt, stoppedByTimerMs)

fun SnapshotPosition.toEntity() =
    PlaybackPositionEntity(episodeId, positionMs, updatedAt, stoppedByTimerMs)

fun LaneEntity.toSnapshot() =
    SnapshotLane(lane, episodeId, detourStartId, finished, activatedAt, updatedAt)

fun SnapshotLane.toEntity() =
    LaneEntity(lane, episodeId, detourStartId, finished, activatedAt, updatedAt)

fun ListeningSessionEntity.toSnapshot() =
    SnapshotListeningSession(id, episodeId, startPositionMs, endPositionMs, startedAt, endedAt)

fun SnapshotListeningSession.toEntity() =
    ListeningSessionEntity(id, episodeId, startPositionMs, endPositionMs, startedAt, endedAt)
