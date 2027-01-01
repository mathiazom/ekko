package no.oterbust.ekko.data.db

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import no.oterbust.ekko.model.Lane
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ExtraDownloadDaoTest {
    private val noon = Instant.parse("2026-12-24T12:00:00Z")
    private lateinit var database: EkkoDatabase
    private val extras get() = database.extraDownloadDao()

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

    private fun extra(episodeId: String, addedAt: Instant) =
        ExtraDownloadEntity(episodeId, addedAt, Lane.CHRONOLOGICAL)

    private suspend fun stored() = extras.observeAll().first().toSet()

    @Test
    fun `what is added is stored`() = runBlocking {
        val added = listOf(extra("rr:e1", noon), extra("rr:e2", noon))

        extras.addAll(added)

        assertEquals(added.toSet(), stored())
    }

    @Test
    fun `asking again replaces when it was asked for`() = runBlocking {
        extras.addAll(listOf(extra("rr:e1", noon - 1.days)))

        extras.addAll(listOf(extra("rr:e1", noon)))

        assertEquals(setOf(extra("rr:e1", noon)), stored())
    }

    @Test
    fun `deleting removes them all`() = runBlocking {
        extras.addAll(listOf(extra("rr:e1", noon)))

        extras.deleteAll()

        assertEquals(emptySet<ExtraDownloadEntity>(), stored())
    }
}
