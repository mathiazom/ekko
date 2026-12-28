package no.oterbust.ekko.data.db

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import kotlin.time.Instant

@Entity(indices = [Index(value = ["episodeId"])])
data class ListenEventEntity(
    @PrimaryKey val id: String,
    val episodeId: String,
    /** Null for a listen from before ekko, whose date is not known. */
    val finishedAt: Instant?
)
