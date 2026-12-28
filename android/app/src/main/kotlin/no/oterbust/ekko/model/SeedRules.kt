package no.oterbust.ekko.model

// Listening history from before ekko (docs/product.md#seeded-history). SeedRulesTest spells out
// the rule.

/** Tells seeded listen events apart from the ones ekko recorded itself. */
const val SEEDED_ID_PREFIX = "seed:"

/** A listen from before ekko. When it happened is not known. */
data class SeededListen(val id: String, val episodeId: String)

/** The listens to assume: one for each episode in [timeline] numbered below [firstUnheard]. */
fun seededListens(timeline: List<TimelineEntry>, firstUnheard: Int): List<SeededListen> = timeline
    .filter { it.number < firstUnheard }
    .map { SeededListen(id = SEEDED_ID_PREFIX + it.id, episodeId = it.id) }
