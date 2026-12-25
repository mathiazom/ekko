package no.oterbust.ekko.playback

import android.content.Context
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import no.oterbust.ekko.data.ListeningRepository
import no.oterbust.ekko.data.TestClock
import no.oterbust.ekko.data.db.EkkoDatabase
import no.oterbust.ekko.model.SavedPosition
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

private const val EPISODE = "rr:e1"

// Two kinds of time: the clock says what time it is, and the test dispatcher's virtual time
// drives delays. Room runs its queries on the same dispatcher, so nothing happens on its own.
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PlaybackTrackerTest {
    private val dispatcher = StandardTestDispatcher()
    private val noon = Instant.parse("2026-12-24T12:00:00Z")
    private val clock = TestClock(noon)
    private lateinit var database: EkkoDatabase
    private lateinit var repository: ListeningRepository
    private lateinit var player: ScriptedPlayer
    private lateinit var tracker: PlaybackTracker

    @Before
    fun setUp() {
        database =
            Room.inMemoryDatabaseBuilder<EkkoDatabase>(
                ApplicationProvider.getApplicationContext<Context>()
            )
                .setDriver(AndroidSQLiteDriver())
                .setQueryCoroutineContext(dispatcher)
                .build()
        repository = ListeningRepository(
            database,
            database.playbackPositionDao(),
            database.listenEventDao(),
            clock
        )
    }

    @After
    fun tearDown() = database.close()

    private fun test(duration: Duration? = 1.hours, body: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            player = ScriptedPlayer(duration)
            tracker = PlaybackTracker(player, repository, clock, backgroundScope)
            player.addListener(tracker)
            body()
        }

    /** Lets the player deliver its callbacks and the tracker finish what they started. */
    private fun TestScope.settle() {
        shadowOf(Looper.getMainLooper()).idle()
        runCurrent()
    }

    private fun TestScope.load(at: Duration = Duration.ZERO) {
        val item = MediaItem.Builder().setMediaId(
            EPISODE
        ).setUri("https://a.example.test/e1").build()
        player.setMediaItem(item, at.inWholeMilliseconds)
        player.prepare()
        settle()
    }

    private fun TestScope.play() {
        player.play()
        settle()
    }

    private fun TestScope.pause() {
        player.pause()
        settle()
    }

    private fun TestScope.seek(to: Duration) {
        player.seekTo(to.inWholeMilliseconds)
        settle()
    }

    private fun TestScope.playTo(position: Duration) {
        player.reach(position)
        settle()
    }

    private fun TestScope.end() {
        player.end()
        settle()
    }

    private fun TestScope.wait(time: Duration) {
        advanceTimeBy(time)
        settle()
    }

    /** A position left at [position], [ago] before now. */
    private suspend fun savedEarlier(position: Duration, ago: Duration) {
        clock.now = noon - ago
        repository.savePosition(EPISODE, position)
        clock.now = noon
    }

    private suspend fun saved(): SavedPosition? =
        repository.savedPosition(EPISODE, isCurrent = true)

    private suspend fun listens(): Int = repository.history(EPISODE).first().count

    private fun position(): Duration = player.currentPosition.milliseconds

    @Test
    fun `loading an episode saves nothing`() = test {
        savedEarlier(10.minutes, ago = 2.hours)

        load(at = 10.minutes)

        assertEquals(SavedPosition(10.minutes, noon - 2.hours), saved())
    }

    @Test
    fun `pausing saves the position`() = test {
        load()
        play()
        playTo(3.minutes)

        pause()

        assertEquals(SavedPosition(3.minutes, noon), saved())
    }

    @Test
    fun `seeking while paused saves the position`() = test {
        load()

        seek(to = 7.minutes)

        assertEquals(7.minutes, saved()?.position)
    }

    @Test
    fun `while playing the position is saved every 10 seconds`() = test {
        load()
        play()

        playTo(1.minutes)
        wait(11.seconds)
        assertEquals(1.minutes, saved()?.position)

        playTo(2.minutes)
        wait(10.seconds)
        assertEquals(2.minutes, saved()?.position)
    }

    @Test
    fun `nothing is saved periodically once paused`() = test {
        load()
        play()
        playTo(1.minutes)
        pause()

        clock.now = noon + 1.hours
        wait(30.seconds)

        assertEquals(SavedPosition(1.minutes, noon), saved())
    }

    @Test
    fun `playing again after a while rewinds by how long it has been`() = test {
        savedEarlier(10.minutes, ago = 2.hours)
        load(at = 10.minutes)

        play()

        assertEquals(10.minutes - 15.seconds, position())
    }

    @Test
    fun `playing again at once does not rewind`() = test {
        load()
        play()
        playTo(3.minutes)
        pause()

        play()

        assertEquals(3.minutes, position())
    }

    @Test
    fun `it still rewinds when the player has to buffer first`() = test {
        savedEarlier(10.minutes, ago = 2.hours)
        load(at = 10.minutes)

        player.buffer()
        player.play()
        player.ready()
        settle()

        assertEquals(10.minutes - 15.seconds, position())
    }

    @Test
    fun `rewinding stops at the start of the episode`() = test {
        savedEarlier(10.seconds, ago = 2.days)
        load(at = 10.seconds)

        play()

        assertEquals(Duration.ZERO, position())
    }

    @Test
    fun `a position chosen by seeking is not rewound`() = test {
        savedEarlier(10.minutes, ago = 2.days)
        load(at = 10.minutes)
        seek(to = 20.minutes)

        play()

        assertEquals(20.minutes, position())
    }

    @Test
    fun `playing to the end records one listen and clears the position`() = test {
        load()
        play()

        end()
        wait(30.seconds)

        assertEquals(1, listens())
        assertNull(saved())
    }

    @Test
    fun `pausing within 2 seconds of the end records a listen`() = test {
        load()
        play()
        playTo(1.hours - 1.seconds)

        pause()

        assertEquals(1, listens())
        assertNull(saved())
    }

    @Test
    fun `skipping back near the end does not count the episode twice`() = test {
        load()
        play()
        end()

        seek(to = 1.hours - 30.seconds)
        play()
        end()

        assertEquals(1, listens())
    }

    @Test
    fun `it counts again after playback has been back at the start`() = test {
        load()
        play()
        end()

        seek(to = 4.minutes)
        play()
        end()

        assertEquals(2, listens())
    }

    @Test
    fun `an episode of unknown length is saved but never counted`() = test(duration = null) {
        load()
        play()
        playTo(3.minutes)

        pause()

        assertEquals(3.minutes, saved()?.position)
        assertEquals(0, listens())
    }

    @Test
    fun `releasing while playing saves the latest position`() = test {
        load()
        play()
        playTo(3.minutes)

        tracker.release()
        settle()

        assertEquals(3.minutes, saved()?.position)
    }

    @Test
    fun `releasing while paused keeps the time of the pause`() = test {
        load()
        play()
        playTo(3.minutes)
        pause()
        clock.now = noon + 1.hours

        tracker.release()
        settle()

        assertEquals(SavedPosition(3.minutes, noon), saved())
    }
}
