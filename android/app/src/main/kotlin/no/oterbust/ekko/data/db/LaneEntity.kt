package no.oterbust.ekko.data.db

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import kotlin.time.Instant
import no.oterbust.ekko.model.Lane
import no.oterbust.ekko.model.LaneState

/** One row per lane that has been used. */
@Entity
data class LaneEntity(
    @PrimaryKey val lane: Lane,
    val episodeId: String,
    val detourStartId: String?,
    val finished: Boolean,
    /** When the lane was last switched to; the latest one is the active lane. */
    val activatedAt: Instant,
    /** When the row was last written, for sync. */
    val updatedAt: Instant
)

fun LaneEntity.toState() = LaneState(lane, episodeId, finished, detourStartId)

/** The stored state of each lane that has one. */
fun List<LaneEntity>.toStates(): Map<Lane, LaneState> = associate { it.lane to it.toState() }

/** The entity of the active lane. Null before any is stored: the chronological lane is active. */
fun List<LaneEntity>.active(): LaneEntity? = maxByOrNull { it.activatedAt }
