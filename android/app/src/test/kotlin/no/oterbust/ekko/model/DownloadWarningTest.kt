package no.oterbust.ekko.model

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import no.oterbust.ekko.model.DownloadStatus.DOWNLOADED
import no.oterbust.ekko.model.DownloadStatus.FAILED
import no.oterbust.ekko.model.DownloadStatus.PENDING
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Four one-hour episodes, e1 the current one. */
private val ahead = (1..4).map { EpisodeLength("e$it", 60.minutes) }

private fun statuses(vararg statuses: DownloadStatus) =
    statuses.withIndex().associate { (index, status) -> "e${index + 1}" to status }

class DownloadWarningTest {
    private fun warning(
        statuses: Map<String, DownloadStatus>,
        position: Duration = Duration.ZERO,
        waitingForWifi: Boolean = true
    ) = downloadWarning(ahead, position, statuses, waitingForWifi)

    @Test
    fun `under two hours downloaded ahead is few`() {
        assertEquals(DownloadWarning.FEW_LEFT, warning(statuses(DOWNLOADED, PENDING)))
    }

    @Test
    fun `two hours downloaded ahead is enough to wait for wifi quietly`() {
        assertNull(warning(statuses(DOWNLOADED, DOWNLOADED, PENDING)))
    }

    @Test
    fun `what has been played of the current episode does not count`() {
        assertEquals(
            DownloadWarning.FEW_LEFT,
            warning(statuses(DOWNLOADED, DOWNLOADED, PENDING), position = 1.minutes)
        )
    }

    @Test
    fun `only an unbroken run from the current episode counts`() {
        val gap = statuses(DOWNLOADED, PENDING, DOWNLOADED, DOWNLOADED)

        assertEquals(DownloadWarning.FEW_LEFT, warning(gap))
    }

    @Test
    fun `nothing downloaded is few, wherever playback is`() {
        assertEquals(DownloadWarning.FEW_LEFT, warning(emptyMap(), position = 30.minutes))
    }

    @Test
    fun `few is not worth saying while it is being fetched`() {
        assertNull(warning(statuses(DOWNLOADED, PENDING), waitingForWifi = false))
    }

    @Test
    fun `the last episodes there are do not count as few`() {
        val lastOne = listOf(EpisodeLength("e1", 60.minutes))

        assertNull(
            downloadWarning(lastOne, Duration.ZERO, statuses(DOWNLOADED), waitingForWifi = true)
        )
    }

    @Test
    fun `something missing is few, also when there is little left in all`() {
        val lastTwo = listOf(EpisodeLength("e1", 60.minutes), EpisodeLength("e2", 30.minutes))
        val statuses = statuses(DOWNLOADED, PENDING)

        assertEquals(
            DownloadWarning.FEW_LEFT,
            downloadWarning(lastTwo, Duration.ZERO, statuses, waitingForWifi = true)
        )
    }

    @Test
    fun `a failed download is reported, also one further off and on wifi`() {
        val failedElsewhere = statuses(DOWNLOADED, DOWNLOADED, DOWNLOADED, DOWNLOADED) +
            ("other" to FAILED)

        assertEquals(DownloadWarning.FAILED, warning(failedElsewhere, waitingForWifi = false))
    }

    @Test
    fun `failed is worse than few`() {
        assertEquals(DownloadWarning.FAILED, warning(statuses(DOWNLOADED, FAILED)))
    }
}
