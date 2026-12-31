package no.oterbust.ekko.data.db

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import kotlin.time.Instant
import no.oterbust.ekko.model.ExtraDownload

/** What has been asked for, not what is downloaded: that is in Media3's own index. */
@Entity
data class ExtraDownloadEntity(@PrimaryKey val episodeId: String, val addedAt: Instant)

fun ExtraDownloadEntity.toExtraDownload() = ExtraDownload(episodeId, addedAt)
