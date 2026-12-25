package no.oterbust.ekko.data.db

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import kotlin.time.Instant

@Entity
data class PlaybackPositionEntity(
    @PrimaryKey val episodeId: String,
    val positionMs: Long,
    val updatedAt: Instant
)
