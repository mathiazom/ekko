package no.oterbust.ekko.download

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import no.oterbust.ekko.data.LaneRepository
import no.oterbust.ekko.data.ListeningRepository
import no.oterbust.ekko.data.TestClock
import no.oterbust.ekko.data.db.EkkoDatabase
import no.oterbust.ekko.data.episodeEntity
import no.oterbust.ekko.model.DownloadStatus
import no.oterbust.ekko.model.DownloadWarning
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DownloadRepositoryTest {
    private val clock = TestClock(Instant.parse("2026-12-24T12:00:00Z"))
    private val downloads = FakeDownloads()
    private lateinit var database: EkkoDatabase
    private lateinit var listening: ListeningRepository
    private lateinit var repository: DownloadRepository

    @Before
    fun setUp() {
        database =
            Room.inMemoryDatabaseBuilder<EkkoDatabase>(
                ApplicationProvider.getApplicationContext<Context>()
            )
                .setDriver(AndroidSQLiteDriver())
                .build()
        val lanes = LaneRepository(
            database,
            database.laneDao(),
            database.episodeDao(),
            database.listenEventDao(),
            database.extraDownloadDao(),
            clock,
            Random(1)
        )
        listening = ListeningRepository(
            database,
            database.playbackPositionDao(),
            database.listenEventDao(),
            database.listeningSessionDao(),
            database.laneDao(),
            database.episodeDao(),
            clock
        )
        repository = DownloadRepository(lanes, listening, downloads)
    }

    @After
    fun tearDown() = database.close()

    // Each lasts an hour. With nothing heard, the chronological lane is on the first.
    private suspend fun storeEpisodes() =
        database.episodeDao().upsertAll((1..6).map { episodeEntity(it) })

    private fun download(vararg numbers: Int, status: DownloadStatus = DownloadStatus.DOWNLOADED) {
        for (number in numbers) downloads.stored["rr:e$number"] = status
    }

    private suspend fun warning() = repository.warning.first()

    @Test
    fun `there is no warning without episodes`() = runBlocking {
        assertNull(warning())
    }

    @Test
    fun `little downloaded while waiting for wifi is a warning`() = runBlocking {
        storeEpisodes()
        download(1)
        download(2, 3, 4, status = DownloadStatus.PENDING)
        downloads.isWaitingForWifi = true

        assertEquals(DownloadWarning.FEW_LEFT, warning())
    }

    @Test
    fun `the warning follows the position and the downloads`() = runBlocking {
        storeEpisodes()
        download(1, 2)
        download(3, 4, status = DownloadStatus.PENDING)
        downloads.isWaitingForWifi = true
        val warnings = Channel<DownloadWarning?>(Channel.UNLIMITED)
        val collecting = launch { repository.warning.collect { warnings.send(it) } }

        withTimeout(5_000.milliseconds) {
            // Exactly two hours ready.
            assertNull(warnings.receive())

            listening.savePosition("rr:e1", 1.minutes)
            assertEquals(DownloadWarning.FEW_LEFT, warnings.receive())

            download(3)
            downloads.announceChange()
            assertNull(warnings.receive())
        }
        collecting.cancel()
    }

    @Test
    fun `retrying adds the failed downloads that are still wanted`() = runBlocking {
        storeEpisodes()
        download(1)
        download(2, 99, status = DownloadStatus.FAILED)

        repository.retryFailed()

        assertEquals(listOf("rr:e2"), downloads.added)
    }

    @Test
    fun `asking for mobile data is passed on to the downloader`() {
        repository.downloadOverMobileData()

        assertTrue(downloads.isMobileDataAllowed)
    }

    @Test
    fun `progress is read again every second, and only changes are passed on`() = runTest {
        val seen = mutableListOf<Map<String, Float>>()
        downloads.currentProgress = mapOf("rr:e1" to 10f)
        backgroundScope.launch { repository.progress.collect { seen += it } }
        runCurrent()

        advanceTimeBy(3.seconds)
        downloads.currentProgress = mapOf("rr:e1" to 20f)
        advanceTimeBy(1.seconds)
        runCurrent()

        assertEquals(listOf(mapOf("rr:e1" to 10f), mapOf("rr:e1" to 20f)), seen)
    }

    @Test
    fun `progress is not read while nobody collects it`() = runTest {
        val collecting = launch { repository.progress.collect {} }
        advanceTimeBy(2.seconds)
        collecting.cancel()
        val readsWhenCanceled = downloads.progressReads

        advanceTimeBy(5.seconds)

        assertTrue(readsWhenCanceled > 1)
        assertEquals(readsWhenCanceled, downloads.progressReads)
    }
}
