package no.oterbust.ekko.playback

import android.content.Context
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import com.google.common.util.concurrent.ListenableFuture
import java.time.LocalDate
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import no.oterbust.ekko.data.LaneRepository
import no.oterbust.ekko.data.ListeningRepository
import no.oterbust.ekko.data.TestClock
import no.oterbust.ekko.data.db.EkkoDatabase
import no.oterbust.ekko.data.db.EpisodeEntity
import no.oterbust.ekko.data.episodeEntity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ResumptionCallbackTest {
    private companion object {
        const val ARTWORK = "https://a.example.test/one.jpg"
    }

    private val dispatcher = StandardTestDispatcher()
    private val noon = Instant.parse("2026-12-24T12:00:00Z")
    private val clock = TestClock(noon)
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var database: EkkoDatabase
    private lateinit var listening: ListeningRepository
    private lateinit var session: MediaSession
    private lateinit var callback: ResumptionCallback

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder<EkkoDatabase>(context)
            .setDriver(AndroidSQLiteDriver())
            .setQueryCoroutineContext(dispatcher)
            .build()
        listening = ListeningRepository(
            database,
            database.playbackPositionDao(),
            database.listenEventDao(),
            database.listeningSessionDao(),
            database.laneDao(),
            database.episodeDao(),
            clock
        )
        val lanes = LaneRepository(
            database,
            database.laneDao(),
            database.episodeDao(),
            database.listenEventDao(),
            database.extraDownloadDao(),
            clock,
            Random(1)
        )
        session = MediaSession.Builder(context, TestPlayer().exo).build()
        // Like the application scope: a failed answer must not take the scope down with it.
        callback = ResumptionCallback(
            lanes,
            flowOf(ARTWORK),
            listening,
            CoroutineScope(SupervisorJob() + dispatcher)
        ) { episode, url -> episode.toMediaItem(episode.lane.name, url) }
    }

    @After
    fun tearDown() {
        session.player.release()
        session.release()
        database.close()
    }

    private suspend fun storeEpisode() = database.episodeDao().upsertAll(
        listOf(
            EpisodeEntity(
                id = "rr:e1",
                era = "rr",
                number = 1,
                airDate = LocalDate.of(2012, 3, 19),
                extra = null,
                compilation = false,
                description = "",
                audioUrl = "https://a.example.test/e1",
                durationSeconds = 3600
            )
        )
    )

    private suspend fun savedEarlier(position: Duration, ago: Duration) {
        clock.now = noon - ago
        listening.savePosition("rr:e1", position)
        clock.now = noon
    }

    private fun TestScope.resume(): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
        val controller = MediaSession.ControllerInfo.createTestOnlyControllerInfo(
            "com.android.bluetooth",
            0,
            0,
            0,
            0,
            false,
            Bundle.EMPTY,
            false
        )
        val answer = callback.onPlaybackResumption(session, controller, true)
        advanceUntilIdle()
        assertTrue("the future was never completed", answer.isDone)
        return answer
    }

    @Test
    fun `it resumes the current episode where it was left`() = runTest(dispatcher) {
        storeEpisode()
        savedEarlier(10.minutes, ago = 1.hours)

        val answer = resume().get()

        assertEquals(listOf("rr:e1"), answer.mediaItems.map { it.mediaId })
        assertEquals(
            "https://a.example.test/e1",
            answer.mediaItems.single().localConfiguration?.uri.toString()
        )
        assertEquals(ARTWORK, answer.mediaItems.single().mediaMetadata.artworkUri.toString())
        assertEquals(10.minutes.inWholeMilliseconds, answer.startPositionMs)
    }

    @Test
    fun `an episode with no saved position starts at the beginning`() = runTest(dispatcher) {
        storeEpisode()

        assertEquals(0L, resume().get().startPositionMs)
    }

    @Test
    fun `the current episode never expires`() = runTest(dispatcher) {
        storeEpisode()
        savedEarlier(10.minutes, ago = 30.days)

        assertEquals(10.minutes.inWholeMilliseconds, resume().get().startPositionMs)
    }

    @Test
    fun `with no episode there is nothing to resume`() = runTest(dispatcher) {
        val answer = resume()

        assertThrows(Exception::class.java) { answer.get() }
    }

    @Test
    fun `the next episode is loaded along with the current one`() = runTest(dispatcher) {
        storeEpisode()
        database.episodeDao().upsertAll(listOf(episodeEntity(2)))

        assertEquals(listOf("rr:e1", "rr:e2"), resume().get().mediaItems.map { it.mediaId })
    }
}
