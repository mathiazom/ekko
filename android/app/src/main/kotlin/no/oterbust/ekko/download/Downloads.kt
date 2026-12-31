package no.oterbust.ekko.download

import kotlinx.coroutines.flow.Flow
import no.oterbust.ekko.model.DownloadStatus
import no.oterbust.ekko.model.Episode

data class StoredDownload(val episodeId: String, val status: DownloadStatus, val bytes: Long = 0)

/** What [DownloadSync] needs from the downloader. */
interface Downloads {
    /** Emits once at the start, and then whenever the downloads or what they wait for change. */
    val changes: Flow<Unit>

    /** Whether downloads are waiting because the network they need is not there. */
    val isWaitingForWifi: Boolean

    /**
     * Every download there is: finished, under way, waiting or failed. One that is being removed
     * is not listed, so that it is added again if it is wanted again.
     */
    suspend fun stored(): List<StoredDownload>

    /**
     * How far each download under way has got, in percent, by episode id. [changes] does not
     * report this. Call on the main thread.
     */
    fun progress(): Map<String, Float>

    /** Downloads [episode]. For a failed download this tries again. */
    fun add(episode: Episode)

    fun remove(episodeId: String)

    /** Lets the downloads that are waiting use mobile data, until there are none left. */
    fun allowMobileData()
}
