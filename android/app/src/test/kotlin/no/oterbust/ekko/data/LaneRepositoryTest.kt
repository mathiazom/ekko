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
import no.oterbust.ekko.data.db.PlaybackPositionEntity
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
                database.listenEventDao(),
                database.extraDownloadDao(),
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

    private suspend fun wantedIds() = repository.wantedEpisodes.first().map { it.id }

    @Test
    fun `the wanted episodes follow the active lane, without compilations`() = runBlocking {
        store(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)
        database.episodeDao().upsertAll(listOf(episodeEntity(2, compilation = true)))
        heard(1, 3, 4, 5)

        val chronologicalFirst = listOf(1, 3, 4, 5, 6, 7, 8, 9).map { "rr:e$it" }
        assertEquals(chronologicalFirst, wantedIds())

        switchTo(Lane.UNHEARD)

        val unheardFirst = listOf(6, 7, 8, 9, 1, 3, 4, 5).map { "rr:e$it" }
        assertEquals(unheardFirst, wantedIds())
    }

    @Test
    fun `the active lane's episodes start with the current one`() = runBlocking {
        store(1, 2, 3, 4, 5, 6)
        heard(1)
        switchTo(Lane.UNHEARD)

        val ids = repository.activeLaneEpisodes.first().map { it.id }

        assertEquals(listOf("rr:e2", "rr:e3", "rr:e4", "rr:e5"), ids)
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

    private suspend fun listenCount(id: String) =
        database.listenEventDao().observeHistory(id).first().count

    private suspend fun seed(marker: Int = 1, firstUnheard: Int = 1): Boolean {
        clock.now += 1.seconds
        return repository.setMarkerAndSeedHistory(marker, firstUnheard)
    }

    @Test
    fun `seeding counts one listen for everything below the first unheard`() = runBlocking {
        store(1, 2, 3)

        seed(firstUnheard = 3)

        assertEquals(1, listenCount("rr:e1"))
        assertEquals(1, listenCount("rr:e2"))
        assertEquals(0, listenCount("rr:e3"))
    }

    @Test
    fun `seeding again replaces what was seeded before`() = runBlocking {
        store(1, 2, 3)
        seed(firstUnheard = 4)

        seed(firstUnheard = 3)

        assertEquals(1, listenCount("rr:e1"))
        assertEquals(1, listenCount("rr:e2"))
        assertEquals(0, listenCount("rr:e3"))
    }

    @Test
    fun `seeding adds to the listens ekko has recorded`() = runBlocking {
        store(1)
        heard(1, daysAgo = 0)

        seed(firstUnheard = 2)
        seed(firstUnheard = 2)

        assertEquals(2, listenCount("rr:e1"))
    }

    @Test
    fun `a seeded listen has no date, and a detour can start from it`() = runBlocking {
        store(1, 2)

        seed(firstUnheard = 2)

        assertNull(database.listenEventDao().observeHistory("rr:e1").first().lastFinishedAt)
        assertTrue(queue().detourAvailable)
    }

    @Test
    fun `seeding leaves saved positions alone`() = runBlocking {
        store(1)
        val position =
            PlaybackPositionEntity("rr:e1", 90_000, clock.now, stoppedByTimerMs = null)
        database.playbackPositionDao().upsert(position)

        seed(firstUnheard = 2)

        assertEquals(position, database.playbackPositionDao().find("rr:e1"))
    }

    @Test
    fun `setting the marker moves the chronological lane`() = runBlocking {
        store(1, 2, 3, 4)

        assertTrue(seed(marker = 3))

        assertEquals("rr:e3", current())
        assertEquals(Lane.CHRONOLOGICAL to "rr:e4", next())
    }

    @Test
    fun `setting the marker does not change the active lane`() = runBlocking {
        store(1, 2, 3, 4)
        switchTo(Lane.CHRONOLOGICAL)
        switchTo(Lane.UNHEARD)

        seed(marker = 3)

        assertEquals(Lane.UNHEARD, queue().lane)
        switchTo(Lane.CHRONOLOGICAL)
        assertEquals("rr:e3", current())
    }

    @Test
    fun `a chronological lane never used before does not become the active one`() = runBlocking {
        store(1, 2, 3)
        switchTo(Lane.UNHEARD)

        seed(marker = 3)

        assertEquals(Lane.UNHEARD, queue().lane)
    }

    @Test
    fun `a marker on a compilation goes to the episode after it`() = runBlocking {
        store(1, 3)
        database.episodeDao().upsertAll(listOf(episodeEntity(2, compilation = true)))

        seed(marker = 2)

        assertEquals("rr:e3", current())
    }

    @Test
    fun `a marker past the last episode changes nothing`() = runBlocking {
        store(1, 2)

        assertFalse(seed(marker = 3, firstUnheard = 3))

        assertEquals("rr:e1", current())
        assertEquals(0, listenCount("rr:e1"))
    }

    @Test
    fun `a chronological lane that had caught up can be set back`() = runBlocking {
        store(1, 2)
        moveOn()
        endCurrent()

        seed(marker = 1)

        assertEquals("rr:e1", current())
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

    // Time passes between two taps, as with switchTo.
    private suspend fun tap(number: Int) {
        clock.now += 1.seconds
        repository.playFromList("rr:e$number")
    }

    @Test
    fun `playing an unheard episode from the list moves the unheard lane there`() = runBlocking {
        store(1, 2, 3, 4)

        tap(3)

        assertEquals(Lane.UNHEARD, queue().lane)
        assertEquals("rr:e3", current())
        assertEquals(Lane.UNHEARD to "rr:e4", next())
    }

    @Test
    fun `playing a heard episode from the list starts a detour there`() = runBlocking {
        store(1, 2, 3)
        heard(2, 3)

        tap(2)

        assertEquals(Lane.DETOUR, queue().lane)
        assertEquals("rr:e2", current())
        assertEquals(2, queue().detourStartNumber)
    }

    @Test
    fun `playing from the list never moves the marker`() = runBlocking {
        store(1, 2, 3, 4)
        heard(1)
        moveOn()
        tap(4)
        tap(1)

        switchTo(Lane.CHRONOLOGICAL)

        assertEquals("rr:e2", current())
    }

    @Test
    fun `playing the marker from the list switches back to the chronological lane`() = runBlocking {
        store(1, 2, 3)
        switchTo(Lane.CHRONOLOGICAL)
        tap(3)

        tap(1)

        assertEquals(Lane.CHRONOLOGICAL, queue().lane)
        assertEquals("rr:e1", current())
    }

    @Test
    fun `playing the current episode of a detour keeps where it started`() = runBlocking {
        store(1, 2, 3)
        heard(1, 2, 3)
        tap(2)
        moveOn()

        tap(3)

        assertEquals("rr:e3", current())
        assertEquals(2, queue().detourStartNumber)
    }

    @Test
    fun `playing a finished marker from the list keeps it caught up`() = runBlocking {
        store(1, 2)
        heard(2)
        moveOn()
        endCurrent()
        tap(1)

        tap(2)
        store(3)

        assertEquals("rr:e3", current())
    }

    @Test
    fun `each lane in use marks its episode, but not a detour that was left`() = runBlocking {
        store(1, 2, 3, 4)
        heard(1, 2)
        tap(2)

        assertEquals(
            mapOf("rr:e1" to Lane.CHRONOLOGICAL, "rr:e2" to Lane.DETOUR, "rr:e3" to Lane.UNHEARD),
            repository.laneMarks.first()
        )

        switchTo(Lane.CHRONOLOGICAL)

        assertEquals(
            mapOf("rr:e1" to Lane.CHRONOLOGICAL, "rr:e3" to Lane.UNHEARD),
            repository.laneMarks.first()
        )
    }

    // --- Extras ---

    private suspend fun markerChosen() = repository.markerChosen.first()

    @Test
    fun `no marker is chosen in an empty app`() = runBlocking {
        store(1, 2, 3)

        assertFalse(markerChosen())
    }

    @Test
    fun `seeding chooses the marker`() = runBlocking {
        store(1, 2, 3)

        seed(marker = 2, firstUnheard = 3)

        assertTrue(markerChosen())
    }

    @Test
    fun `using another lane does not choose a marker`() = runBlocking {
        store(1, 2, 3)

        switchTo(Lane.UNHEARD)

        assertFalse(markerChosen())
    }

    private fun episodeIds(vararg numbers: Int) = numbers.map { "rr:e$it" }

    private suspend fun addExtras(count: Int) {
        clock.now += 1.seconds
        repository.addExtras(count)
    }

    @Test
    fun `extras are wanted after what the lanes keep, and asking again adds more`() = runBlocking {
        store(*(1..12).toList().toIntArray())
        heard(*(1..12).toList().toIntArray())

        addExtras(2)
        addExtras(2)

        assertEquals(episodeIds(1, 2, 3, 4, 5, 6, 7, 8), wantedIds())
    }

    @Test
    fun `an extra remembers the lane it was asked from`() = runBlocking {
        store(*(1..8).toList().toIntArray())
        switchTo(Lane.UNHEARD)

        addExtras(2)

        assertEquals(
            listOf(Lane.UNHEARD, Lane.UNHEARD),
            database.extraDownloadDao().all().map { it.lane }
        )
    }

    @Test
    fun `an extra heard since is no longer wanted`() = runBlocking {
        store(1, 2, 3, 4, 5, 6)
        heard(1, 2, 3, 4, 5, 6)
        addExtras(2)

        clock.now += 1.seconds
        heard(5, daysAgo = 0)

        assertEquals(episodeIds(1, 2, 3, 4, 6), wantedIds())
    }

    @Test
    fun `extras stay when the lane is switched`() = runBlocking {
        store(*(1..9).toList().toIntArray())
        heard(*(1..9).toList().toIntArray())
        switchTo(Lane.DETOUR)
        switchTo(Lane.CHRONOLOGICAL)
        addExtras(2)

        switchTo(Lane.DETOUR)

        assertTrue(wantedIds().containsAll(episodeIds(5, 6)))
    }

    @Test
    fun `removing the extras leaves what the lanes keep`() = runBlocking {
        store(1, 2, 3, 4, 5, 6)
        heard(1, 2, 3, 4, 5, 6)
        addExtras(2)

        repository.removeExtras()

        assertEquals(episodeIds(1, 2, 3, 4), wantedIds())
    }

    @Test
    fun `the download groups show each episode once, the extras in their lane`() = runBlocking {
        store(*(1..8).toList().toIntArray())
        heard(1, 2)
        addExtras(2)

        val groups = repository.downloadGroups.first()

        assertEquals(
            mapOf(
                Lane.CHRONOLOGICAL to (episodeIds(1, 2, 3, 4) to episodeIds(7, 8)),
                Lane.UNHEARD to (episodeIds(5, 6) to emptyList())
            ),
            groups.lanes.mapValues { (_, downloads) ->
                downloads.kept.map { it.id } to downloads.extras.map { it.id }
            }
        )
        assertEquals(2, groups.extraCount)
    }

    @Test
    fun `there are no more extras to add once everything ahead is wanted`() = runBlocking {
        store(1, 2, 3, 4, 5, 6)
        heard(1, 2, 3, 4, 5, 6)
        assertTrue(repository.downloadGroups.first().canAddExtras)

        addExtras(5)

        assertFalse(repository.downloadGroups.first().canAddExtras)
    }
}
