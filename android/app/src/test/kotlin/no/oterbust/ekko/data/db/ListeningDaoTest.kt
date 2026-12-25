package no.oterbust.ekko.data.db

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import no.oterbust.ekko.model.ListenHistory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ListeningDaoTest {
    private lateinit var database: EkkoDatabase
    private lateinit var positions: PlaybackPositionDao
    private lateinit var events: ListenEventDao

    private val noon = Instant.parse("2026-12-24T12:00:00.250Z")

    @Before
    fun createDatabase() {
        database =
            Room.inMemoryDatabaseBuilder<EkkoDatabase>(
                ApplicationProvider.getApplicationContext<Context>()
            )
                .setDriver(AndroidSQLiteDriver())
                .build()
        positions = database.playbackPositionDao()
        events = database.listenEventDao()
    }

    @After
    fun closeDatabase() = database.close()

    private fun position(episodeId: String, positionMs: Long = 1_000) =
        PlaybackPositionEntity(episodeId = episodeId, positionMs = positionMs, updatedAt = noon)

    private fun event(id: String, episodeId: String, finishedAt: Instant = noon) =
        ListenEventEntity(id = id, episodeId = episodeId, finishedAt = finishedAt)

    @Test
    fun `an episode without a saved position has none`() = runBlocking {
        assertNull(positions.find("rr:e1"))
    }

    @Test
    fun `a saved position survives a round trip, down to the millisecond`() = runBlocking {
        positions.upsert(position("rr:e1", positionMs = 754_321))

        assertEquals(position("rr:e1", positionMs = 754_321), positions.find("rr:e1"))
    }

    @Test
    fun `saving again replaces the position of that episode only`() = runBlocking {
        positions.upsert(position("rr:e1"))
        positions.upsert(position("rr:e2"))

        positions.upsert(position("rr:e1", positionMs = 2_000))

        assertEquals(2_000L, positions.find("rr:e1")?.positionMs)
        assertEquals(1_000L, positions.find("rr:e2")?.positionMs)
    }

    @Test
    fun `deleting removes the position of that episode only`() = runBlocking {
        positions.upsert(position("rr:e1"))
        positions.upsert(position("rr:e2"))

        positions.delete("rr:e1")

        assertNull(positions.find("rr:e1"))
        assertEquals(position("rr:e2"), positions.find("rr:e2"))
    }

    @Test
    fun `an episode never finished has an empty history`() = runBlocking {
        assertEquals(ListenHistory(0, null), events.observeHistory("rr:e1").first())
    }

    @Test
    fun `history counts the episode's own events and keeps the latest time`() = runBlocking {
        val later = noon + 1.hours
        events.insert(event("a", "rr:e1", finishedAt = later))
        events.insert(event("b", "rr:e1", finishedAt = noon))
        events.insert(event("c", "rr:e2", finishedAt = later + 1.seconds))

        assertEquals(ListenHistory(2, later), events.observeHistory("rr:e1").first())
    }

    @Test
    fun `history emits again when an event is added`() = runBlocking {
        val counts = Channel<Int>(Channel.UNLIMITED)
        val collector = launch(Dispatchers.Default) {
            events.observeHistory("rr:e1").collect { counts.send(it.count) }
        }

        assertEquals(0, withTimeout(5.seconds) { counts.receive() })
        events.insert(event("a", "rr:e1"))
        assertEquals(1, withTimeout(5.seconds) { counts.receive() })

        collector.cancel()
    }
}
