package no.oterbust.ekko.model

import kotlin.time.Instant

/** An episode asked for beyond what the lanes keep (docs/product.md#extra-episodes-for-trips). */
data class ExtraDownload(val episodeId: String, val addedAt: Instant, val lane: Lane)
