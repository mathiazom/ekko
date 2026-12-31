package no.oterbust.ekko.data.db

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import java.time.LocalDate
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import no.oterbust.ekko.data.episodeEntity
import no.oterbust.ekko.model.EpisodeListItem
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EpisodeListDaoTest {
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

    private suspend fun list() = database.episodeDao().observeList().first()

    @Test
    fun `episodes are listed in playing order, without compilations`() = runBlocking {
        database.episodeDao().upsertAll(
            listOf(episodeEntity(10), episodeEntity(2), episodeEntity(3, compilation = true))
        )

        assertEquals(listOf("rr:e2", "rr:e10"), list().map { it.id })
    }

    @Test
    fun `each item has its date and listen count, also when never heard`() = runBlocking {
        database.episodeDao().upsertAll(listOf(episodeEntity(1), episodeEntity(2)))
        database.listenEventDao().insertAll(
            listOf(
                ListenEventEntity("a", "rr:e1", noon),
                ListenEventEntity("seeded", "rr:e1", finishedAt = null)
            )
        )

        assertEquals(
            listOf(
                EpisodeListItem("rr:e1", 1, LocalDate.of(2012, 3, 20), listenCount = 2),
                EpisodeListItem("rr:e2", 2, LocalDate.of(2012, 3, 21), listenCount = 0)
            ),
            list()
        )
    }
}
