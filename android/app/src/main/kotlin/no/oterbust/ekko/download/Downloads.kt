package no.oterbust.ekko.download

import no.oterbust.ekko.model.Episode

data class StoredDownload(val episodeId: String, val failed: Boolean)

/** What [DownloadSync] needs from the downloader. */
interface Downloads {
    /**
     * Every download there is: finished, under way, waiting or failed. One that is being removed
     * is not listed, so that it is added again if it is wanted again.
     */
    suspend fun stored(): List<StoredDownload>

    /** Downloads [episode]. For a failed download this tries again. */
    fun add(episode: Episode)

    fun remove(episodeId: String)
}
