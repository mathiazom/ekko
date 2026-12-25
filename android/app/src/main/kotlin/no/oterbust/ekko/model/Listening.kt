package no.oterbust.ekko.model

import kotlin.time.Duration
import kotlin.time.Instant

data class SavedPosition(val position: Duration, val updatedAt: Instant)

data class ListenHistory(val count: Int, val lastFinishedAt: Instant?)
