package no.oterbust.ekko.model

import java.time.LocalDate

/** An episode as the list shows it. */
data class EpisodeListItem(
    val id: String,
    val number: Int,
    val airDate: LocalDate,
    val listenCount: Int
)
