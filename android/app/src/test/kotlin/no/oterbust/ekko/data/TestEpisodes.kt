package no.oterbust.ekko.data

import java.time.LocalDate
import no.oterbust.ekko.data.db.EpisodeEntity

fun episodeEntity(number: Int, compilation: Boolean = false) = EpisodeEntity(
    id = "rr:e$number",
    era = "rr",
    number = number,
    airDate = LocalDate.of(2012, 3, 19).plusDays(number.toLong()),
    extra = null,
    compilation = compilation,
    description = "episode $number",
    audioUrl = "https://audio.example.test/e$number.mp3",
    durationSeconds = 3600
)
