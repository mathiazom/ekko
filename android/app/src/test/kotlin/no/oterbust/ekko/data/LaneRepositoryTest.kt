package no.oterbust.ekko.data

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import kotlin.random.Random
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import no.oterbust.ekko.data.db.EkkoDatabase
import no.oterbust.ekko.data.db.ListenEventEntity
import no.oterbust.ekko.model.Lane
import no.oterbust.ekko.model.QueuedEpisode
import no.oterbust.ekko.model.queuedCurrent
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LaneRepositoryTest {
    private val start = Instant.parse("2026-12-24T12:00:00Z")
    private val clock = TestClock(start)
    private lateinit var database: EkkoDatabase
    private lateinit var repository: LaneRepository

    @Before
    fun setUp() {
        database =
            Room.inMemoryDatabaseBuilder<EkkoDatabase>(
                ApplicationProvider.getApplicationContext<Context>()
            )
                .setDriver(AndroidSQLiteDriver())
                .build()
        repository =
            LaneRepository(
                database,
                database.laneDao(),
                database.episodeDao(),
                clock,
                Random(1)
            )
    }

    @After
    fun tearDown() = database.close()

    private suspend fun store(vararg numbers: Int) =
        database.episodeDao().upsertAll(numbers.map { episodeEntity(it) })

    private suspend fun heard(vararg numbers: Int, daysAgo: Int = 400) {
        for (number in numbers) {
            database.listenEventDao().insert(
                ListenEventEntity(Uuid.random().toString(), "rr:e$number", clock.now - daysAgo.days)
            )
        }
    }

    private suspend fun queue() = checkNotNull(repository.queue.first())

    private suspend fun current() = queue().current.id

    private suspend fun next() = queue().next?.let { it.lane to it.episode.id }

    /** What the player does when the current episode ends. */
    private suspend fun moveOn() = repository.advanceTo(checkNotNull(queue().next))

    /** What the player does when the last episode ends. */
    private suspend fun endCurrent() {
        val queue = queue()
        repository.finish(QueuedEpisode(queue.lane, queue.current))
    }

    /** Time passes between two taps, so that the latest one is the active lane. */
    private suspend fun switchTo(lane: Lane) {
        clock.now += 1.seconds
        repository.switchTo(lane)
    }

    @Test
    fun `there is no queue without episodes`() = runBlocking {
        assertNull(repository.queue.first())
    }

    @Test
    fun `at first the chronological lane is active, on the first episode`() = runBlocking {
        store(1, 2, 3)
        heard(1)

        val queue = queue()

        assertEquals(Lane.CHRONOLOGICAL, queue.lane)
        assertEquals("rr:e1", queue.current.id)
        assertEquals(Lane.CHRONOLOGICAL to "rr:e2", next())
        assertEquals(2, queue.unheardCount)
        assertNull(queue.detourStartNumber)
    }

    @Test
    fun `switching to unheard plays the first episode never heard`() = runBlocking {
        store(1, 2, 3)
        heard(1)

        switchTo(Lane.UNHEARD)

        assertEquals(Lane.UNHEARD, queue().lane)
        assertEquals("rr:e2", current())
        assertEquals(Lane.UNHEARD to "rr:e3", next())
    }

    @Test
    fun `switching to unheard does nothing when everything is heard`() = runBlocking {
        store(1, 2)
        heard(1, 2)

        switchTo(Lane.UNHEARD)

        assertEquals(Lane.CHRONOLOGICAL, queue().lane)
    }

    @Test
    fun `switching to a detour starts from a candidate`() = runBlocking {
        store(1, 2, 3, 4)
        heard(3, 4)
        heard(1, 2, daysAgo = 10)

        switchTo(Lane.DETOUR)

        val queue = queue()
        assertEquals(Lane.DETOUR, queue.lane)
        val started = queue.current.number
        assertEquals(started, queue.detourStartNumber)
        assertTrue(started == 3 || started == 4)
    }

    @Test
    fun `without candidates there is no detour`() = runBlocking {
        store(1, 2)

        switchTo(Lane.DETOUR)

        assertEquals(Lane.CHRONOLOGICAL, queue().lane)
        assertFalse(queue().detourAvailable)
    }

    @Test
    fun `without candidates an earlier detour is not taken up again`() = runBlocking {
        store(1, 2)
        heard(1)
        switchTo(Lane.DETOUR)
        switchTo(Lane.CHRONOLOGICAL)
        heard(1, daysAgo = 0)

        switchTo(Lane.DETOUR)

        assertEquals(Lane.CHRONOLOGICAL, queue().lane)
    }

    @Test
    fun `every new roll plays the episode it starts from`() = runBlocking {
        store(1, 2, 3, 4)
        heard(1, 2, 3, 4)

        repeat(10) {
            switchTo(Lane.DETOUR)
            assertEquals(queue().detourStartNumber, queue().current.number)
        }
    }

    @Test
    fun `switching back to unheard skips what has been heard since`() = runBlocking {
        store(1, 2)
        switchTo(Lane.UNHEARD)
        switchTo(Lane.CHRONOLOGICAL)
        heard(1, daysAgo = 0)

        switchTo(Lane.UNHEARD)

        assertEquals("rr:e2", current())
    }

    @Test
    fun `the detour keeps its starting number as it plays on`() = runBlocking {
        store(1, 2)
        heard(1)
        switchTo(Lane.DETOUR)
        heard(2)

        moveOn()

        assertEquals("rr:e2", current())
        assertEquals(1, queue().detourStartNumber)
    }

    @Test
    fun `a listen alone doesn't move the lane`() = runBlocking {
        store(1, 2, 3)
        switchTo(Lane.UNHEARD)

        heard(1, daysAgo = 0)

        assertEquals("rr:e1", current())
        assertEquals(Lane.UNHEARD to "rr:e2", next())
    }

    @Test
    fun `moving on to the next episode moves the lane, and only once`() = runBlocking {
        store(1, 2, 3)

        val next = checkNotNull(queue().next)

        repository.advanceTo(next)
        repository.advanceTo(next)

        assertEquals("rr:e2", current())
    }

    @Test
    fun `the move is stored even if the queue has changed since the player got it`() = runBlocking {
        store(1, 3)
        val next = checkNotNull(queue().next)
        store(2)

        repository.advanceTo(next)

        assertEquals("rr:e3", current())
    }

    @Test
    fun `when unheard runs out, moving on lands in the chronological lane`() = runBlocking {
        store(1, 2, 3)
        heard(1, 2)
        moveOn()
        switchTo(Lane.UNHEARD)
        heard(3, daysAgo = 0)

        clock.now += 1.seconds
        moveOn()

        assertEquals(Lane.CHRONOLOGICAL, queue().lane)
        assertEquals("rr:e2", current())
    }

    @Test
    fun `each lane keeps its place while another is active`() = runBlocking {
        store(1, 2, 3, 4)
        heard(1, 2)
        moveOn()
        switchTo(Lane.UNHEARD)
        moveOn()

        switchTo(Lane.CHRONOLOGICAL)
        assertEquals("rr:e2", current())

        switchTo(Lane.UNHEARD)
        assertEquals("rr:e4", current())
    }

    @Test
    fun `a chronological lane that has caught up moves on to a new episode`() = runBlocking {
        store(1)
        endCurrent()
        switchTo(Lane.CHRONOLOGICAL)
        assertEquals("rr:e1", current())

        store(2)

        assertEquals("rr:e2", current())
    }

    @Test
    fun `an episode ending just after a lane switch finishes its own lane`() = runBlocking {
        store(1)
        val ended = QueuedEpisode(Lane.CHRONOLOGICAL, queue().current)
        switchTo(Lane.UNHEARD)

        clock.now += 1.seconds

        repository.finish(ended)

        assertEquals(Lane.UNHEARD, queue().lane)
        switchTo(Lane.CHRONOLOGICAL)
        store(2)
        assertEquals("rr:e2", current())
    }

    @Test
    fun `catching up a second time moves on to the newest episode`() = runBlocking {
        store(1)
        endCurrent()
        store(2)
        assertEquals("rr:e2", current())

        endCurrent()
        store(3)

        assertEquals("rr:e3", current())
    }

    @Test
    fun `listening again keeps a caught up lane on the episode when a new one arrives`() =
        runBlocking {
            store(1)
            endCurrent()

            repository.listenAgain(queue().queuedCurrent)
            store(2)

            assertEquals("rr:e1", current())
            assertEquals(Lane.CHRONOLOGICAL to "rr:e2", next())
        }

    // Sync (slice 8) decides which write wins by when the device made it.
    @Test
    fun `finishing an episode counts as a write to its lane`() = runBlocking {
        store(1)
        switchTo(Lane.CHRONOLOGICAL)
        clock.now += 60.seconds

        endCurrent()

        assertEquals(clock.now, database.laneDao().observeAll().first().single().updatedAt)
    }

    @Test
    fun `the queue emits again when a lane is switched`() = runBlocking {
        store(1, 2)
        heard(1)
        val ids = Channel<String?>(Channel.UNLIMITED)
        val collector = launch(Dispatchers.Default) {
            repository.queue.collect { ids.send(it?.current?.id) }
        }
        assertEquals("rr:e1", withTimeout(5.seconds) { ids.receive() })

        switchTo(Lane.UNHEARD)

        assertEquals("rr:e2", withTimeout(5.seconds) { ids.receive() })
        collector.cancel()
    }
}
