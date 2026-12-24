package no.oterbust.ekko.data.network

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// The JSON contract, by example: server/testdata/catalogue.example.json.

@Serializable
data class CatalogueDto(val episodes: List<EpisodeDto>)

@Serializable
data class EpisodeDto(
    val id: String,
    val era: String,
    val number: Int,
    val airDate: String,
    val extra: String? = null,
    val compilation: Boolean = false,
    val description: String,
    val audioUrl: String,
    val durationSeconds: Int
)

val ekkoJson = Json {
    ignoreUnknownKeys = true
}
