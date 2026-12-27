package no.oterbust.ekko.data.db

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import no.oterbust.ekko.data.episodeEntity
import no.oterbust.ekko.model.TimelineEntry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TimelineDaoTest {
    private val noon = Instant.parse("2026-12-24T12:00:00Z")
    private lateinit var database: EkkoDatabase

    @Before
    fun setUp() {
        database =
            Room.inMemoryDatabaseBuilder<EkkoDatabase>(
                ApplicationProvider.getApplicationContext<Context>()
            )
                .setDriver(AndroidSQLiteDriver())
                .build()
    }

    @After
    fun tearDown() = database.close()

    private suspend fun timeline() = database.episodeDao().observeTimeline().first()

    private suspend fun listen(id: String, episodeId: String, at: Instant) =
        database.listenEventDao().insert(ListenEventEntity(id, episodeId, at))

    @Test
    fun `episodes are in playing order, without compilations`() = runBlocking {
        database.episodeDao().upsertAll(
            listOf(episodeEntity(10), episodeEntity(2), episodeEntity(3, compilation = true))
        )

        // As text, "rr:e10" sorts before "rr:e2".
        assertEquals(listOf("rr:e2", "rr:e10"), timeline().map { it.id })
    }

    @Test
    fun `each episode has its listen count and latest listen, also when never heard`() =
        runBlocking {
            database.episodeDao().upsertAll(listOf(episodeEntity(1), episodeEntity(2)))
            listen("a", "rr:e1", noon - 10.days)
            listen("b", "rr:e1", noon)
            listen("c", "rr:e1", noon - 20.days)

            assertEquals(
                listOf(
                    TimelineEntry("rr:e1", 1, 3, noon),
                    TimelineEntry("rr:e2", 2, 0, null)
                ),
                timeline()
            )
        }
}
