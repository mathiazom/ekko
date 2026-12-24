package no.oterbust.ekko.model

import java.time.LocalDate

enum class Era(val wireName: String) {
    RR("rr"),
    PAPAYA("papaya");

    companion object {
        fun fromWireName(name: String): Era = entries.first { it.wireName == name }
    }
}

data class Episode(
    val id: String,
    val era: Era,
    val number: Int,
    val airDate: LocalDate,
    val extra: String?,
    val description: String,
    val audioUrl: String,
    val durationSeconds: Int
)
