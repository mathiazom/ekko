package no.oterbust.ekko.download

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import no.oterbust.ekko.data.db.toEpisode
import no.oterbust.ekko.data.episodeEntity
import no.oterbust.ekko.model.DownloadStatus
import no.oterbust.ekko.model.Episode
import org.junit.Assert.assertEquals
import org.junit.Test

private fun episodes(vararg numbers: Int) = numbers.map { episodeEntity(it).toEpisode() }

class DownloadSyncTest {
    private val downloads = FakeDownloads()

    private fun sync(scope: CoroutineScope) = DownloadSync(downloads, emptyFlow(), scope)

    @Test
    fun `it adds what is missing, in the wanted order`() = runBlocking {
        downloads.stored["rr:e2"] = DownloadStatus.PENDING

        sync(this).apply(episodes(3, 2, 1))

        assertEquals(listOf("rr:e3", "rr:e1"), downloads.added)
        assertEquals(emptyList<String>(), downloads.removed)
    }

    @Test
    fun `it removes what is no longer wanted, failed or not`() = runBlocking {
        downloads.stored["rr:e1"] = DownloadStatus.PENDING
        downloads.stored["rr:e2"] = DownloadStatus.FAILED
        downloads.stored["rr:e3"] = DownloadStatus.PENDING

        sync(this).apply(episodes(3))

        assertEquals(listOf("rr:e1", "rr:e2"), downloads.removed)
        assertEquals(emptyList<String>(), downloads.added)
    }

    @Test
    fun `it tries a failed download again the first time`() = runBlocking {
        downloads.stored["rr:e1"] = DownloadStatus.FAILED

        sync(this).apply(episodes(1))

        assertEquals(listOf("rr:e1"), downloads.added)
    }

    @Test
    fun `after that it leaves a failed download alone`() = runBlocking {
        val sync = sync(this)
        sync.apply(episodes(1))
        downloads.stored["rr:e1"] = DownloadStatus.FAILED
        downloads.added.clear()

        sync.apply(episodes(1, 2))

        assertEquals(listOf("rr:e2"), downloads.added)
    }
}
