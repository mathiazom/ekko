package no.oterbust.ekko.data.db

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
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
    fun `there is nothing to find while the table is empty`() = runBlocking {
        assertNull(dao.find("rr:e1"))
    }

    @Test
    fun `upserting an existing id updates the row instead of adding one`() = runBlocking {
        dao.upsertAll(listOf(episode(1), episode(2)))
        dao.upsertAll(listOf(episode(1, description = "changed")))

        assertEquals(2, dao.count())
        assertEquals("changed", dao.find("rr:e1")?.description)
    }

    @Test
    fun `all fields survive a round trip, including the date and a missing extra`() = runBlocking {
        val stored = episode(1).copy(extra = "live fra Hove")
        dao.upsertAll(listOf(stored, episode(2)))

        assertEquals(stored, dao.find("rr:e1"))
    }

    @Test
    fun `the timeline emits again when the table changes`() = runBlocking {
        val numbers = Channel<List<Int>>(Channel.UNLIMITED)
        val collector = launch(Dispatchers.Default) {
            dao.observeTimeline().collect { entries -> numbers.send(entries.map { it.number }) }
        }

        assertEquals(emptyList<Int>(), withTimeout(5.seconds) { numbers.receive() })
        dao.upsertAll(listOf(episode(5)))
        assertEquals(listOf(5), withTimeout(5.seconds) { numbers.receive() })

        collector.cancel()
    }
}
