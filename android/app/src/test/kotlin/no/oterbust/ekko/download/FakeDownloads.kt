package no.oterbust.ekko.download

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import no.oterbust.ekko.model.DownloadStatus
import no.oterbust.ekko.model.Episode

class FakeDownloads : Downloads {
    val stored = mutableMapOf<String, DownloadStatus>()
    val added = mutableListOf<String>()
    val removed = mutableListOf<String>()
    var isMobileDataAllowed = false
    var currentProgress = emptyMap<String, Float>()
    var progressReads = 0
    override var isWaitingForWifi = false

    private val changeCount = MutableStateFlow(0)
    override val changes: Flow<Unit> = changeCount.map {}

    /** Tells collectors that [stored] or [isWaitingForWifi] has been changed. */
    fun announceChange() {
        changeCount.value++
    }

    override suspend fun stored() = stored.map { (id, status) -> StoredDownload(id, status) }

    override fun progress(): Map<String, Float> {
        progressReads++
        return currentProgress
    }

    override fun add(episode: Episode) {
        added += episode.id
        stored[episode.id] = DownloadStatus.PENDING
    }

    override fun remove(episodeId: String) {
        removed += episodeId
        stored -= episodeId
    }

    override fun allowMobileData() {
        isMobileDataAllowed = true
    }
}
