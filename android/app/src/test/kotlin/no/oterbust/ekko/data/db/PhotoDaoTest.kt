package no.oterbust.ekko.data.db

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PhotoDaoTest {
    private lateinit var database: EkkoDatabase
    private val photos get() = database.photoDao()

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

    private fun photo(id: String, path: String = "files/$id.jpg") = PhotoEntity(id, path)

    private suspend fun stored() = photos.observeAll().first()

    @Test
    fun `photos come ordered by id`() = runBlocking {
        photos.replaceAll(listOf(photo("b"), photo("a"), photo("c")))

        assertEquals(listOf(photo("a"), photo("b"), photo("c")), stored())
    }

    @Test
    fun `replacing drops the photos that are no longer listed`() = runBlocking {
        photos.replaceAll(listOf(photo("a"), photo("b")))

        photos.replaceAll(listOf(photo("b", "files/new.jpg"), photo("c")))

        assertEquals(listOf(photo("b", "files/new.jpg"), photo("c")), stored())
    }

    @Test
    fun `replacing with nothing empties the table`() = runBlocking {
        photos.replaceAll(listOf(photo("a")))

        photos.replaceAll(emptyList())

        assertEquals(emptyList<PhotoEntity>(), stored())
    }
}
