package no.oterbust.ekko.playback

import android.content.Context
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import no.oterbust.ekko.data.LaneRepository
import no.oterbust.ekko.data.ListeningRepository
import no.oterbust.ekko.data.TestClock
import no.oterbust.ekko.data.db.EkkoDatabase
import no.oterbust.ekko.data.db.ListenEventEntity
import no.oterbust.ekko.data.episodeEntity
import no.oterbust.ekko.model.Lane
import no.oterbust.ekko.model.QueuedEpisode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class QueueSyncTest {
    private val dispatcher = StandardTestDispatcher()
    private val noon = Instant.parse("2026-12-24T12:00:00Z")
    private val clock = TestClock(noon)
    private val artwork = MutableStateFlow<String?>(null)
    private lateinit var testPlayer: TestPlayer
    private val player get() = testPlayer.exo
    private lateinit var database: EkkoDatabase
    private lateinit var lanes: LaneRepository
    private lateinit var listening: ListeningRepository
    private lateinit var sync: QueueSync

    @Before
    fun setUp() {
        testPlayer = TestPlayer()
        database =
            Room.inMemoryDatabaseBuilder<EkkoDatabase>(
                ApplicationProvider.getApplicationContext<Context>()
            )
                .setDriver(AndroidSQLiteDriver())
                .setQueryCoroutineContext(dispatcher)
                .build()
        lanes = LaneRepository(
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
    }

    @After
    fun tearDown() {
        player.release()
        database.close()
    }

    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) {
        sync =
            QueueSync(player, lanes, artwork, listening, clock, backgroundScope) { episode, url ->
                episode.item(url)
            }
        body()
    }

    private fun QueuedEpisode.item(artworkUrl: String?): MediaItem =
        toMediaItem(lane.name, artworkUrl)

    private fun artworkUrls() = List(player.mediaItemCount) {
        player.getMediaItemAt(it).mediaMetadata.artworkUri?.toString()
    }

    private fun TestScope.settle() {
        // A player callback can start a coroutine, and that can change the player again.
        repeat(5) {
            testPlayer.finishBuffering()
            runCurrent()
        }
    }

    private suspend fun TestScope.start() {
        sync.start()
        settle()
    }

    private suspend fun store(vararg numbers: Int) =
        database.episodeDao().upsertAll(numbers.map { episodeEntity(it) })

    private suspend fun heard(number: Int) = database.listenEventDao().insert(
        ListenEventEntity("seed-$number", "rr:e$number", noon - 400.days)
    )

    private suspend fun savedEarlier(number: Int, position: Duration, ago: Duration) {
        val now = clock.now
        clock.now = now - ago
        listening.savePosition("rr:e$number", position)
        clock.now = now
    }

    private suspend fun TestScope.switchTo(lane: Lane) {
        clock.now += 1.seconds
        lanes.switchTo(lane)
        settle()
    }

    private fun TestScope.act(action: Player.() -> Unit) {
        player.action()
        settle()
    }

    private fun TestScope.listenFor(time: Duration) {
        testPlayer.advanceTime(time)
        settle()
    }

    private fun TestScope.playOut() {
        testPlayer.playOut()
        settle()
    }

    private fun playlist() = List(player.mediaItemCount) { player.getMediaItemAt(it).mediaId }

    private fun position() = player.currentPosition.milliseconds

    private suspend fun laneCurrent() = lanes.queue.first()?.current?.id

    @Test
    fun `it loads the current and next episode, ready and paused`() = test {
        store(1, 2, 3)

        start()

        assertEquals(listOf("rr:e1", "rr:e2"), playlist())
        assertEquals("rr:e1", player.currentEpisodeId)
        assertEquals(Player.STATE_READY, player.playbackState)
        assertFalse(player.playWhenReady)
    }

    @Test
    fun `an episode is loaded at its saved position`() = test {
        store(1, 2)
        savedEarlier(1, 10.minutes, ago = 2.days)

        start()

        assertEquals(10.minutes, position())
    }

    @Test
    fun `the newest episode has nothing after it`() = test {
        store(1)

        start()

        assertEquals(listOf("rr:e1"), playlist())
    }

    @Test
    fun `switching lanes loads that lane's episode`() = test {
        store(1, 2, 3)
        heard(1)
        start()

        switchTo(Lane.UNHEARD)

        assertEquals(listOf("rr:e2", "rr:e3"), playlist())
        assertEquals("rr:e2", player.currentEpisodeId)
        assertEquals("rr:e2", laneCurrent())
    }

    @Test
    fun `switching while playing keeps playing, rewound by the age of the position`() = test {
        store(1, 2, 3)
        heard(1)
        savedEarlier(2, 10.minutes, ago = 2.hours)
        start()
        act { play() }

        switchTo(Lane.UNHEARD)

        assertTrue(player.playWhenReady)
        assertEquals(10.minutes - 15.seconds, position())
    }

    @Test
    fun `the same episode in another lane is relabeled without being reloaded`() = test {
        store(1, 2)
        savedEarlier(1, 2.minutes, ago = 1.days)
        start()
        act { seekTo(5.minutes.inWholeMilliseconds) }

        switchTo(Lane.UNHEARD)

        assertEquals(Lane.UNHEARD.name, player.mediaMetadata.artist.toString().substringAfter("· "))
        assertEquals(5.minutes, position())
    }

    @Test
    fun `a new next episode is added without disturbing the current one`() = test {
        store(1)
        start()
        act { play() }
        listenFor(3.minutes)

        store(2)
        settle()

        assertEquals(listOf("rr:e1", "rr:e2"), playlist())
        assertEquals(3.minutes, position())
        assertTrue(player.playWhenReady)
    }

    @Test
    fun `at the end of an episode the next is queued paused, at its saved position`() = test {
        store(1, 2, 3)
        savedEarlier(2, 10.minutes, ago = 2.hours)
        start()
        act { play() }

        playOut()

        assertEquals("rr:e2", player.currentEpisodeId)
        assertFalse(player.playWhenReady)
        assertEquals(10.minutes, position())
    }

    private fun strayItem(id: String) =
        MediaItem.Builder().setMediaId(id).setUri("https://a.example.test/$id").build()

    @Test
    fun `a playlist replaced while moving on is left where it is`() = test {
        store(1, 2)
        start()
        act { play() }

        // Replaced before the saved position of the next episode has been read.
        testPlayer.playOut()
        player.setMediaItems(listOf("x", "y").map(::strayItem))
        settle()

        assertEquals("x", player.currentEpisodeId)
    }

    @Test
    fun `moving on moves the lane and queues the episode after`() = test {
        store(1, 2, 3)
        start()
        act { play() }

        playOut()

        assertEquals("rr:e2", laneCurrent())
        assertEquals(listOf("rr:e2", "rr:e3"), playlist())
    }

    @Test
    fun `running on into the next episode moves the lane too`() = test {
        store(1, 2, 3)
        start()
        act { play() }

        player.pauseAtEndOfMediaItems = false
        playOut()

        assertEquals("rr:e2", laneCurrent())
    }

    @Test
    fun `running on starts at the saved position, rewound by its age`() = test {
        store(1, 2, 3)
        savedEarlier(2, 10.minutes, ago = 2.hours)
        start()
        act { play() }

        player.pauseAtEndOfMediaItems = false
        playOut()

        assertTrue(player.playWhenReady)
        assertEquals(10.minutes - 15.seconds, position())
    }

    @Test
    fun `a queue that still names the episode just left doesn't pull the player back`() = test {
        store(1, 2, 3)
        val before = checkNotNull(lanes.queue.first())
        player.addListener(sync)
        sync.apply(before, null)

        // The player is on the next episode, and the lanes have not heard yet.
        player.seekTo(1, 0)
        sync.apply(before.copy(unheardCount = 0), null)

        assertEquals("rr:e2", player.currentEpisodeId)
    }

    @Test
    fun `when the last episode ends, its lane is caught up`() = test {
        store(1)
        start()
        act { play() }
        playOut()

        store(2)
        settle()

        assertEquals("rr:e2", laneCurrent())
        assertEquals("rr:e2", player.currentEpisodeId)
        assertFalse(player.playWhenReady)
    }

    /** The only episode has ended, and the lane is caught up. */
    private suspend fun TestScope.endTheOnlyEpisode() {
        store(1)
        start()
        act { play() }
        playOut()
    }

    private suspend fun TestScope.newEpisodeArrives() {
        store(2)
        settle()
    }

    @Test
    fun `playing an ended episode again keeps a new one from replacing it`() = test {
        endTheOnlyEpisode()
        act { seekTo(0) }
        act { play() }

        newEpisodeArrives()

        assertEquals("rr:e1", player.currentEpisodeId)
        assertEquals(listOf("rr:e1", "rr:e2"), playlist())
        assertTrue(player.playWhenReady)
    }

    @Test
    fun `seeking back without playing keeps it too`() = test {
        endTheOnlyEpisode()
        act { seekTo(10.minutes.inWholeMilliseconds) }

        newEpisodeArrives()

        assertEquals("rr:e1", player.currentEpisodeId)
        assertEquals(10.minutes, position())
    }

    @Test
    fun `playing it again after a restart keeps it too`() = test {
        endTheOnlyEpisode()
        sync.release()
        player.clearMediaItems()
        sync =
            QueueSync(player, lanes, artwork, listening, clock, backgroundScope) { episode, url ->
                episode.item(url)
            }
        start()
        act { play() }

        newEpisodeArrives()

        assertEquals("rr:e1", player.currentEpisodeId)
    }

    @Test
    fun `skipping on at the end does not count as listening again`() = test {
        endTheOnlyEpisode()
        act { seekTo(1.hours.inWholeMilliseconds) }

        newEpisodeArrives()

        assertEquals("rr:e2", player.currentEpisodeId)
    }

    @Test
    fun `both episodes carry the shown photo`() = test {
        artwork.value = "https://a.example.test/one.jpg"
        store(1, 2)

        start()

        assertEquals(List(2) { "https://a.example.test/one.jpg" }, artworkUrls())
    }

    @Test
    fun `another photo neither moves nor pauses playback`() = test {
        artwork.value = "https://a.example.test/one.jpg"
        store(1, 2)
        start()
        act { play() }
        listenFor(3.minutes)

        artwork.value = "https://a.example.test/two.jpg"
        settle()

        assertEquals(List(2) { "https://a.example.test/two.jpg" }, artworkUrls())
        assertEquals(3.minutes, position())
        assertTrue(player.playWhenReady)
        assertEquals(Player.STATE_READY, player.playbackState)
    }

    @Test
    fun `after release the player is left alone`() = test {
        store(1, 2, 3)
        heard(1)
        start()

        sync.release()
        switchTo(Lane.UNHEARD)

        assertEquals(listOf("rr:e1", "rr:e2"), playlist())
    }
}
