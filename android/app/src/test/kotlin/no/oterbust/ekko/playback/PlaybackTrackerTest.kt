package no.oterbust.ekko.playback

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.room3.Room
import androidx.room3.useReaderConnection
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
import no.oterbust.ekko.model.SleepSetting
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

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
    private lateinit var testPlayer: TestPlayer
    private val player get() = testPlayer.exo
    private lateinit var tracker: PlaybackTracker
    private val sleepTimer = SleepTimer(clock)
    private val rewindNotice = RewindNotice()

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
            database.listeningSessionDao(),
            database.laneDao(),
            database.episodeDao(),
            clock
        )
    }

    @After
    fun tearDown() = database.close()

    private fun test(duration: Duration? = 1.hours, body: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            testPlayer = TestPlayer(duration)
            tracker = PlaybackTracker(
                player,
                repository,
                clock,
                backgroundScope,
                sleepTimer,
                rewindNotice
            )
            player.addListener(tracker)
            body()
            player.release()
        }

    /** Lets the player deliver its callbacks and the tracker finish what they started. */
    private fun TestScope.settle() {
        repeat(3) {
            testPlayer.handlePending()
            runCurrent()
        }
    }

    private fun TestScope.finishBuffering() {
        testPlayer.finishBuffering()
        settle()
    }

    private fun item(number: Int) = MediaItem.Builder()
        .setMediaId("rr:e$number")
        .setUri("https://a.example.test/e$number")
        .build()

    private fun TestScope.load(at: Duration = Duration.ZERO) {
        player.setMediaItem(item(1), at.inWholeMilliseconds)
        player.prepare()
        finishBuffering()
    }

    /** The episode and the one after it, as the service loads them. */
    private fun TestScope.loadTwo() {
        player.setMediaItems(listOf(item(1), item(2)))
        player.prepare()
        finishBuffering()
    }

    private fun TestScope.play() {
        player.play()
        settle()
        finishBuffering()
    }

    private fun TestScope.pause() {
        player.pause()
        settle()
    }

    private fun TestScope.seek(to: Duration) {
        player.seekTo(to.inWholeMilliseconds)
        settle()
        finishBuffering()
    }

    private fun TestScope.playOut() {
        testPlayer.playOut()
        // Running on into the next episode buffers for a moment.
        finishBuffering()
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

    private suspend fun saved(): SavedPosition? = repository.savedPosition(EPISODE)

    private suspend fun listens(): Int = repository.history(EPISODE).first().count

    private fun shownRewind(): Rewind? = rewindNotice.rewind.value

    /** Ten minutes in, resumed after two hours: a rewind of 15 seconds. */
    private suspend fun TestScope.resumeWithRewind() {
        savedEarlier(10.minutes, ago = 2.hours)
        load(at = 10.minutes)
        play()
    }

    private fun position(): Duration = player.currentPosition.milliseconds

    /** The wall clock, the player and the dispatcher move together, as they do on a device. */
    private fun TestScope.listenFor(time: Duration) {
        repeat(time.inWholeSeconds.toInt()) {
            clock.now += 1.seconds
            testPlayer.advanceTime(1.seconds)
            wait(1.seconds)
        }
    }

    /** Time passes for the app, while the player gets no further. */
    private fun TestScope.stallFor(time: Duration) {
        clock.now += time
        advanceTimeBy(time)
        runCurrent()
    }

    private suspend fun listeningTime(): Duration = repository.listeningTime().first()

    private suspend fun heardRanges() = database.useReaderConnection {
        it.usePrepared(
            "SELECT startPositionMs, endPositionMs FROM ListeningSessionEntity ORDER BY startedAt"
        ) { row ->
            buildList {
                while (row.step()) add(row.getLong(0).milliseconds to row.getLong(1).milliseconds)
            }
        }
    }.filter { (start, end) -> start != end }

    private suspend fun sessionEpisodes(): List<String> = database.useReaderConnection {
        it.usePrepared(
            // Resuming with a rewind leaves a session of no length behind, which says nothing.
            "SELECT episodeId FROM ListeningSessionEntity " +
                "WHERE endedAt > startedAt ORDER BY startedAt"
        ) { row ->
            buildList { while (row.step()) add(row.getText(0)) }
        }
    }

    @Test
    fun `running on into the next episode counts the one that ended`() = test {
        loadTwo()
        play()

        player.pauseAtEndOfMediaItems = false
        playOut()

        assertEquals("rr:e2", player.currentEpisodeId)
        assertEquals(1, listens())
    }

    // The periodic save or a seek can see the episode as finished before the player runs on.
    @Test
    fun `an episode already counted near its end is not counted again on running on`() = test {
        loadTwo()
        play()
        player.pauseAtEndOfMediaItems = false
        seek(to = 1.hours - 1.seconds)

        playOut()

        assertEquals("rr:e2", player.currentEpisodeId)
        assertEquals(1, listens())
    }

    @Test
    fun `running on keeps the two episodes' listening apart`() = test {
        loadTwo()
        play()

        player.pauseAtEndOfMediaItems = false
        // A session needs wall-clock time to show up in sessionEpisodes().
        clock.now += 1.hours
        playOut()
        listenFor(20.seconds)
        pause()

        assertEquals(listOf(EPISODE, "rr:e2"), sessionEpisodes())
        assertEquals(1.hours, heardRanges().first().second)
    }

    @Test
    fun `a pause made by the sleep timer is stored with its length`() = test {
        load()
        play()
        listenFor(3.minutes)

        sleepTimer.runOut(SleepSetting.Minutes(20.minutes), stoppedPlayback = true)
        pause()

        assertEquals(20.minutes, saved()?.stoppedByTimer)
    }

    @Test
    fun `after a sleep timer and hours away, play goes back a quarter of its length`() = test {
        clock.now = noon - 8.hours
        repository.savePosition(EPISODE, 30.minutes, stoppedByTimer = 20.minutes)
        clock.now = noon
        load(at = 30.minutes)

        play()

        assertEquals(25.minutes, position())
    }

    @Test
    fun `play right after a sleep timer goes back over the fade, and says so`() = test {
        load()
        play()
        listenFor(3.minutes)
        sleepTimer.runOut(SleepSetting.Minutes(20.minutes), stoppedPlayback = true)
        pause()
        val stoppedAt = position()

        play()

        assertEquals(stoppedAt - 10.seconds, position())
        assertEquals(Rewind(from = stoppedAt, to = stoppedAt - 10.seconds), shownRewind())
    }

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
        listenFor(3.minutes)

        pause()

        assertEquals(SavedPosition(3.minutes, noon + 3.minutes), saved())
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

        listenFor(11.seconds)
        assertEquals(10.seconds, saved()?.position)

        listenFor(10.seconds)
        assertEquals(20.seconds, saved()?.position)
    }

    @Test
    fun `nothing is saved periodically once paused`() = test {
        load()
        play()
        listenFor(1.minutes)
        pause()

        clock.now += 1.hours
        wait(30.seconds)

        assertEquals(SavedPosition(1.minutes, noon + 1.minutes), saved())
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
        listenFor(3.minutes)
        pause()

        play()

        assertEquals(3.minutes, position())
    }

    @Test
    fun `it still rewinds when the player has to buffer first`() = test {
        savedEarlier(10.minutes, ago = 2.hours)
        player.setMediaItem(item(1), 10.minutes.inWholeMilliseconds)
        player.prepare()
        assertEquals(Player.STATE_BUFFERING, player.playbackState)

        play()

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
    fun `a rewind is shown with where it came from and went to`() = test {
        resumeWithRewind()

        assertEquals(Rewind(from = 10.minutes, to = 10.minutes - 15.seconds), shownRewind())
    }

    @Test
    fun `a rewind after a sleep timer is shown too`() = test {
        clock.now = noon - 8.hours
        repository.savePosition(EPISODE, 30.minutes, stoppedByTimer = 20.minutes)
        clock.now = noon
        load(at = 30.minutes)

        play()

        assertEquals(Rewind(from = 30.minutes, to = 25.minutes), shownRewind())
    }

    @Test
    fun `nothing is shown when a short pause does not rewind`() = test {
        load()
        play()
        listenFor(3.minutes)
        pause()

        play()

        assertNull(shownRewind())
    }

    @Test
    fun `nothing is shown when the position was already at the start`() = test {
        savedEarlier(Duration.ZERO, ago = 2.days)
        load()

        play()

        assertNull(shownRewind())
    }

    @Test
    fun `a shown rewind goes away after 10 seconds`() = test {
        resumeWithRewind()

        wait(9.seconds)
        assertNotNull(shownRewind())

        wait(2.seconds)
        assertNull(shownRewind())
    }

    @Test
    fun `a newer rewind gets its own 10 seconds`() = test {
        resumeWithRewind()
        wait(8.seconds)
        pause()
        clock.now += 10.minutes

        play()
        wait(8.seconds)

        assertNotNull(shownRewind())
    }

    @Test
    fun `seeking takes the shown rewind away`() = test {
        resumeWithRewind()

        seek(to = 20.minutes)

        assertNull(shownRewind())
    }

    @Test
    fun `changing episode takes the shown rewind away`() = test {
        resumeWithRewind()

        player.setMediaItem(item(2))
        settle()

        assertNull(shownRewind())
    }

    @Test
    fun `releasing takes the shown rewind away`() = test {
        resumeWithRewind()

        tracker.release()
        settle()

        assertNull(shownRewind())
    }

    // Undo is an ordinary seek to where the rewind came from.
    @Test
    fun `an undone rewind stays undone`() = test {
        resumeWithRewind()

        seek(to = 10.minutes)
        pause()
        play()

        assertEquals(10.minutes, position())
        assertEquals(10.minutes, saved()?.position)
    }

    @Test
    fun `playing to the end records one listen and clears the position`() = test {
        load()
        play()

        playOut()
        wait(30.seconds)

        assertEquals(1, listens())
        assertNull(saved())
    }

    @Test
    fun `pausing within 2 seconds of the end records a listen`() = test {
        load(at = 1.hours - 1.minutes)
        play()
        listenFor(59.seconds)

        pause()

        assertEquals(1, listens())
        assertNull(saved())
    }

    @Test
    fun `skipping back near the end does not count the episode twice`() = test {
        load()
        play()
        playOut()

        seek(to = 1.hours - 30.seconds)
        play()
        playOut()

        assertEquals(1, listens())
    }

    @Test
    fun `it counts again after playback has been back at the start`() = test {
        load()
        play()
        playOut()

        seek(to = 4.minutes)
        play()
        playOut()

        assertEquals(2, listens())
    }

    @Test
    fun `an episode of unknown length is saved but never counted`() = test(duration = null) {
        load()

        seek(to = 3.minutes)

        assertEquals(C.TIME_UNSET, player.duration)
        assertEquals(3.minutes, saved()?.position)
        assertEquals(0, listens())
    }

    @Test
    fun `releasing while playing saves the latest position`() = test {
        load()
        play()
        listenFor(3.minutes + 5.seconds)

        tracker.release()
        settle()

        assertEquals(3.minutes + 5.seconds, saved()?.position)
    }

    @Test
    fun `releasing while paused keeps the time of the pause`() = test {
        load()
        play()
        listenFor(3.minutes)
        pause()
        clock.now += 1.hours

        tracker.release()
        settle()

        assertEquals(SavedPosition(3.minutes, noon + 3.minutes), saved())
    }

    @Test
    fun `nothing is heard by loading and seeking`() = test {
        load()
        seek(to = 5.minutes)
        listenFor(1.minutes)

        assertEquals(emptyList<String>(), sessionEpisodes())
    }

    @Test
    fun `a stretch of playback is one session`() = test {
        load()
        play()
        listenFor(3.minutes)
        pause()

        assertEquals(listOf(EPISODE), sessionEpisodes())
        assertEquals(3.minutes, listeningTime())
    }

    @Test
    fun `a session is stored while it is still going`() = test {
        load()
        play()

        listenFor(11.seconds)
        assertEquals(10.seconds, listeningTime())

        listenFor(10.seconds)
        assertEquals(20.seconds, listeningTime())
    }

    @Test
    fun `pauses are not listening time`() = test {
        load()
        play()
        listenFor(65.seconds)
        pause()
        listenFor(1.hours)
        play()
        listenFor(2.minutes)
        pause()

        assertEquals(3.minutes + 5.seconds, listeningTime())
        assertEquals(2, sessionEpisodes().size)
    }

    @Test
    fun `buffering is not listening time`() = test {
        load()
        play()
        listenFor(1.minutes)
        // Not waiting for the playback thread leaves the seek buffering.
        player.seekTo(30.minutes.inWholeMilliseconds)
        runCurrent()
        assertEquals(Player.STATE_BUFFERING, player.playbackState)
        stallFor(1.minutes)
        finishBuffering()
        listenFor(1.minutes)
        pause()

        assertEquals(2.minutes, listeningTime())
    }

    @Test
    fun `skipping ahead does not add the skipped audio`() = test {
        load()
        play()
        seek(to = 30.minutes)
        listenFor(1.minutes)
        pause()

        assertEquals(1.minutes, listeningTime())
    }

    @Test
    fun `the session ends with the episode`() = test {
        load(at = 59.minutes)
        play()
        listenFor(1.minutes)
        listenFor(1.hours)

        assertEquals(1.minutes, listeningTime())
        assertEquals(listOf(59.minutes to 1.hours), heardRanges())
    }

    @Test
    fun `releasing while playing ends the session`() = test {
        load()
        play()
        listenFor(15.seconds)

        tracker.release()
        settle()

        assertEquals(15.seconds, listeningTime())
    }

    @Test
    fun `changing episode while playing starts a new session`() = test {
        load()
        play()
        listenFor(1.minutes)

        player.setMediaItem(item(2))
        settle()
        finishBuffering()
        listenFor(2.minutes)
        pause()

        assertEquals(listOf(EPISODE, "rr:e2"), sessionEpisodes())
        assertEquals(3.minutes, listeningTime())
        assertEquals(Duration.ZERO to 1.minutes, heardRanges().first())
    }

    @Test
    fun `a session records which part of the episode was heard`() = test {
        load(at = 10.minutes)
        play()
        listenFor(3.minutes)
        pause()

        assertEquals(listOf(10.minutes to 13.minutes), heardRanges())
    }

    @Test
    fun `a seek ends one part and starts another`() = test {
        load()
        play()
        listenFor(1.minutes)

        seek(to = 30.minutes)
        listenFor(1.minutes)
        pause()

        assertEquals(
            listOf(Duration.ZERO to 1.minutes, 30.minutes to 31.minutes),
            heardRanges()
        )
    }

    @Test
    fun `a rewind that is overtaken by another episode leaves that one alone`() = test {
        savedEarlier(10.minutes, ago = 2.days)
        load(at = 10.minutes)

        // Swapped before the saved position of the first episode has been read.
        player.play()
        player.setMediaItem(item(2))
        settle()

        assertEquals(Duration.ZERO, position())
    }

    @Test
    fun `switching episode while playing saves where the old one was`() = test {
        load()
        play()
        listenFor(3.minutes + 5.seconds)

        player.setMediaItem(item(2))
        settle()

        assertEquals(3.minutes + 5.seconds, saved()?.position)
    }

    @Test
    fun `switching episode while paused keeps the time of the pause`() = test {
        load()
        play()
        listenFor(3.minutes)
        pause()
        clock.now += 1.hours

        player.setMediaItem(item(2))
        settle()

        assertEquals(SavedPosition(3.minutes, noon + 3.minutes), saved())
    }

    @Test
    fun `moving on to the next item writes no position for either`() = test {
        clock.now = noon - 2.hours
        repository.savePosition("rr:e2", 10.minutes)
        clock.now = noon
        loadTwo()
        play()
        playOut()

        player.seekTo(1, 10.minutes.inWholeMilliseconds)
        settle()

        assertEquals(
            SavedPosition(10.minutes, noon - 2.hours),
            repository.savedPosition("rr:e2")
        )
        assertNull(saved())
        assertEquals(1, listens())
    }

    @Test
    fun `jumping to another item while playing ends one session and starts one`() = test {
        loadTwo()
        play()
        listenFor(1.minutes)

        player.seekTo(1, 0)
        settle()
        finishBuffering()
        listenFor(2.minutes)
        pause()

        assertEquals(listOf(EPISODE, "rr:e2"), sessionEpisodes())
        assertEquals(3.minutes, listeningTime())
    }
}
