package no.oterbust.ekko.data.db

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

// runBlocking, not runTest: Room runs queries on real threads, and runTest's virtual time
// would make a timeout fire before they answer.
@RunWith(RobolectricTestRunner::class)
class EpisodeDaoTest {
    private lateinit var database: EkkoDatabase
    private lateinit var dao: EpisodeDao

    @Before
    fun createDatabase() {
        database =
            Room.inMemoryDatabaseBuilder<EkkoDatabase>(
                ApplicationProvider.getApplicationContext<Context>()
            )
                .setDriver(AndroidSQLiteDriver())
                .build()
        dao = database.episodeDao()
    }

    @After
    fun closeDatabase() = database.close()

    private fun episode(
        number: Int,
        description: String = "episode $number",
        compilation: Boolean = false
    ) = EpisodeEntity(
        id = "rr:e$number",
        era = "rr",
        number = number,
        airDate = LocalDate.of(2012, 3, 19).plusDays(number.toLong()),
        extra = null,
        compilation = compilation,
        description = description,
        audioUrl = "https://audio.example.test/e$number.mp3",
        durationSeconds = 3600
    )

    @Test
    fun `there is no current episode while the table is empty`() = runBlocking {
        assertNull(dao.observeCurrent().first())
    }

    @Test
    fun `the current episode is the one with the lowest number`() = runBlocking {
        dao.upsertAll(listOf(episode(3), episode(1), episode(2)))

        assertEquals("rr:e1", dao.observeCurrent().first()?.id)
    }

    @Test
    fun `upserting an existing id updates the row instead of adding one`() = runBlocking {
        dao.upsertAll(listOf(episode(1), episode(2)))
        dao.upsertAll(listOf(episode(1, description = "changed")))

        assertEquals(2, dao.count())
        assertEquals("changed", dao.observeCurrent().first()?.description)
    }

    @Test
    fun `all fields survive a round trip, including the date and a missing extra`() = runBlocking {
        val stored = episode(1).copy(extra = "live fra Hove")
        dao.upsertAll(listOf(stored, episode(2)))

        assertEquals(stored, dao.observeCurrent().first())
    }

    @Test
    fun `a compilation is stored but never the current episode`() = runBlocking {
        dao.upsertAll(listOf(episode(1, compilation = true), episode(2)))

        assertEquals(2, dao.count())
        assertEquals("rr:e2", dao.observeCurrent().first()?.id)
    }

    @Test
    fun `there is no current episode when only compilations are stored`() = runBlocking {
        dao.upsertAll(listOf(episode(1, compilation = true)))

        assertNull(dao.observeCurrent().first())
    }

    @Test
    fun `the flow emits again when the table changes`() = runBlocking {
        val numbers = Channel<Int?>(Channel.UNLIMITED)
        val collector = launch(Dispatchers.Default) {
            dao.observeCurrent().collect { numbers.send(it?.number) }
        }

        assertNull(withTimeout(5.seconds) { numbers.receive() })
        dao.upsertAll(listOf(episode(5)))
        assertEquals(5, withTimeout(5.seconds) { numbers.receive() })
        dao.upsertAll(listOf(episode(2)))
        assertEquals(2, withTimeout(5.seconds) { numbers.receive() })

        collector.cancel()
    }

    @Test
    fun `episodes with the same number are ordered by id, so the current one is stable`() =
        runBlocking {
            dao.upsertAll(listOf(episode(1).copy(id = "rr:b"), episode(1).copy(id = "rr:a")))

            assertEquals("rr:a", dao.observeCurrent().first()?.id)
        }
}
