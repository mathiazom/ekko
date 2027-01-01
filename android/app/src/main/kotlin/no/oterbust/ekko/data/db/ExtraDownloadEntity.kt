package no.oterbust.ekko.data.db

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import kotlin.time.Instant
import no.oterbust.ekko.model.ExtraDownload
import no.oterbust.ekko.model.Lane

/** What has been asked for, not what is downloaded: that is in Media3's own index. */
@Entity
data class ExtraDownloadEntity(
    @PrimaryKey val episodeId: String,
    val addedAt: Instant,
    @ColumnInfo(defaultValue = "CHRONOLOGICAL") val lane: Lane
)

fun ExtraDownloadEntity.toExtraDownload() = ExtraDownload(episodeId, addedAt, lane)
