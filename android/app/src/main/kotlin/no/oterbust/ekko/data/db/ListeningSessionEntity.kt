package no.oterbust.ekko.data.db

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import kotlin.time.Instant

@Entity
data class ListeningSessionEntity(
    @PrimaryKey val id: String,
    val episodeId: String,
    val startPositionMs: Long,
    val endPositionMs: Long,
    val startedAt: Instant,
    val endedAt: Instant
)
