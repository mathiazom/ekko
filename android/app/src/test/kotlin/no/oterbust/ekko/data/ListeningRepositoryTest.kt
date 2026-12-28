package no.oterbust.ekko.data

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import no.oterbust.ekko.data.db.EkkoDatabase
import no.oterbust.ekko.data.db.LaneEntity
import no.oterbust.ekko.data.db.ListenEventEntity
import no.oterbust.ekko.model.Lane
import no.oterbust.ekko.model.ListenHistory
import no.oterbust.ekko.model.SavedPosition
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ListeningRepositoryTest {
    private val start = Instant.parse("2026-12-24T12:00:00Z")
    private val clock = TestClock(start)
    private val tenMinutes = 10.minutes
    private lateinit var database: EkkoDatabase
    private lateinit var repository: ListeningRepository

    @Before
    fun setUp() {
        database =
            Room.inMemoryDatabaseBuilder<EkkoDatabase>(
                ApplicationProvider.getApplicationContext<Context>()
            )
                .setDriver(AndroidSQLiteDriver())
                .build()
        repository = ListeningRepository(
            database,
            database.playbackPositionDao(),
            database.listenEventDao(),
            database.listeningSessionDao(),
            database.laneDao(),
            database.episodeDao(),
            clock
        )
    }

    @After
    fun tearDown() = database.close()

    private suspend fun saved(episodeId: String = "rr:e1") = repository.savedPosition(episodeId)

    @Test
    fun `there is no saved position before one is saved`() = runBlocking {
        assertNull(saved())
    }

    @Test
    fun `a saved position is stamped with the time it was saved`() = runBlocking {
        repository.savePosition("rr:e1", tenMinutes)
        clock.now = start + 60.seconds

        assertEquals(SavedPosition(tenMinutes, start), saved())
    }

    @Test
    fun `saving again moves both the position and the time`() = runBlocking {
        repository.savePosition("rr:e1", tenMinutes)
        clock.now = start + 60.seconds

        repository.savePosition("rr:e1", tenMinutes + 60.seconds)

        assertEquals(SavedPosition(tenMinutes + 60.seconds, start + 60.seconds), saved())
    }

    @Test
    fun `the sleep timer that stopped playback is kept until the next save`() = runBlocking {
        repository.savePosition("rr:e1", tenMinutes, stoppedByTimer = 20.minutes)
        assertEquals(SavedPosition(tenMinutes, start, 20.minutes), saved())

        repository.savePosition("rr:e1", tenMinutes)
        assertEquals(SavedPosition(tenMinutes, start), saved())
    }

    private suspend fun leftOn(lane: Lane, episodeId: String) = database.laneDao()
        .upsert(LaneEntity(lane, episodeId, null, false, start, start))

    @Test
    fun `an expired position is ignored, unless some lane is on that episode`() = runBlocking {
        database.episodeDao().upsertAll((1..4).map { episodeEntity(it) })
        database.listenEventDao().insert(ListenEventEntity("seeded", "rr:e1", start))
        leftOn(Lane.CHRONOLOGICAL, "rr:e2")
        leftOn(Lane.DETOUR, "rr:e3")
        leftOn(Lane.UNHEARD, "rr:e4")
        for (number in 1..4) repository.savePosition("rr:e$number", tenMinutes)

        clock.now = start + 15.days

        assertNull(saved("rr:e1"))
        for (number in 2..4) assertEquals(SavedPosition(tenMinutes, start), saved("rr:e$number"))
    }

    @Test
    fun `lanes never used still protect the episode they would play`() = runBlocking {
        database.episodeDao().upsertAll((1..3).map { episodeEntity(it) })
        database.listenEventDao().insert(ListenEventEntity("seeded", "rr:e1", start))
        for (number in 1..3) repository.savePosition("rr:e$number", tenMinutes)

        clock.now = start + 15.days

        // Chronological would play e1 and unheard e2.
        assertEquals(tenMinutes, saved("rr:e1")?.position)
        assertEquals(tenMinutes, saved("rr:e2")?.position)
        assertNull(saved("rr:e3"))
    }

    @Test
    fun `recording a listen adds an event and clears that episode's position`() = runBlocking {
        repository.savePosition("rr:e1", tenMinutes)
        repository.savePosition("rr:e2", tenMinutes)

        repository.recordListen("rr:e1")

        assertNull(saved("rr:e1"))
        assertEquals(tenMinutes, saved("rr:e2")?.position)
        assertEquals(ListenHistory(1, start), repository.history("rr:e1").first())
    }

    @Test
    fun `every listen is its own event`() = runBlocking {
        repository.recordListen("rr:e1")
        clock.now = start + 3_600.seconds
        repository.recordListen("rr:e1")

        assertEquals(
            ListenHistory(2, start + 3_600.seconds),
            repository.history("rr:e1").first()
        )
    }
}
