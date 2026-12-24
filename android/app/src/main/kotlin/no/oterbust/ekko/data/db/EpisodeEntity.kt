package no.oterbust.ekko.data.db

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import java.time.LocalDate
import no.oterbust.ekko.model.Episode
import no.oterbust.ekko.model.Era

@Entity(indices = [Index(value = ["airDate"]), Index(value = ["number"])])
data class EpisodeEntity(
    @PrimaryKey val id: String,
    val era: String,
    val number: Int,
    val airDate: LocalDate,
    val extra: String?,
    val compilation: Boolean,
    val description: String,
    val audioUrl: String,
    val durationSeconds: Int
)

fun EpisodeEntity.toEpisode() = Episode(
    id = id,
    era = Era.fromWireName(era),
    number = number,
    airDate = airDate,
    extra = extra,
    description = description,
    audioUrl = audioUrl,
    durationSeconds = durationSeconds
)
