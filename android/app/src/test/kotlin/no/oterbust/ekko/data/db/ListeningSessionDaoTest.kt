package no.oterbust.ekko.data.db

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ListeningSessionDaoTest {
    private lateinit var database: EkkoDatabase
    private lateinit var sessions: ListeningSessionDao

    private val noon = Instant.parse("2026-12-24T12:00:00Z")

    @Before
    fun createDatabase() {
        database =
            Room.inMemoryDatabaseBuilder<EkkoDatabase>(
                ApplicationProvider.getApplicationContext<Context>()
            )
                .setDriver(AndroidSQLiteDriver())
                .build()
        sessions = database.listeningSessionDao()
    }

    @After
    fun closeDatabase() = database.close()

    private fun session(id: String, endedAt: Instant) = ListeningSessionEntity(
        id = id,
        episodeId = "rr:e1",
        startPositionMs = 0,
        endPositionMs = 0,
        startedAt = noon,
        endedAt = endedAt
    )

    private suspend fun total(): Long = sessions.observeTotalMs().first()

    @Test
    fun `no sessions add up to nothing`() = runBlocking {
        assertEquals(0L, total())
    }

    @Test
    fun `the total is the sum of the lengths`() = runBlocking {
        sessions.upsert(session("a", endedAt = noon + 1.minutes))
        sessions.upsert(session("b", endedAt = noon + 2.minutes))

        assertEquals(3.minutes.inWholeMilliseconds, total())
    }

    @Test
    fun `saving a session again moves its end instead of adding one`() = runBlocking {
        sessions.upsert(session("a", endedAt = noon + 1.minutes))
        sessions.upsert(session("a", endedAt = noon + 2.minutes))

        assertEquals(2.minutes.inWholeMilliseconds, total())
    }

    @Test
    fun `a session that ends before it starts counts as nothing`() = runBlocking {
        sessions.upsert(session("a", endedAt = noon - 1.minutes))
        sessions.upsert(session("b", endedAt = noon + 2.minutes))

        assertEquals(2.minutes.inWholeMilliseconds, total())
    }

    @Test
    fun `the total emits again when a session grows`() = runBlocking {
        val totals = Channel<Long>(Channel.UNLIMITED)
        val collector = launch(Dispatchers.Default) {
            sessions.observeTotalMs().collect { totals.send(it) }
        }

        assertEquals(0L, withTimeout(5.seconds) { totals.receive() })
        sessions.upsert(session("a", endedAt = noon + 1.seconds))
        assertEquals(1_000L, withTimeout(5.seconds) { totals.receive() })

        collector.cancel()
    }
}
