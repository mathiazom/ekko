package no.oterbust.ekko.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import no.oterbust.ekko.data.db.EkkoDatabase
import no.oterbust.ekko.data.network.CatalogueApiFactory
import no.oterbust.ekko.data.settings.ServerSettings
import no.oterbust.ekko.model.Era
import okhttp3.Cache
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EpisodeRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var database: EkkoDatabase
    private lateinit var settings: ServerSettings
    private lateinit var repository: EpisodeRepository

    private val exampleCatalogue = File("../../server/testdata/catalogue.example.json").readText()

    @Before
    fun setUp() {
        server.start()
        database =
            Room.inMemoryDatabaseBuilder<EkkoDatabase>(
                ApplicationProvider.getApplicationContext<Context>()
            )
                .setDriver(AndroidSQLiteDriver())
                .build()
        settings = ServerSettings(
            PreferenceDataStoreFactory.create(scope = scope) {
                File(folder.root, "settings.preferences_pb")
            }
        )
        repository = EpisodeRepository(
            database.episodeDao(),
            CatalogueApiFactory(OkHttpClient()),
            settings
        )
    }

    @After
    fun tearDown() {
        server.close()
        database.close()
        scope.cancel()
    }

    private fun serveCatalogue(body: String = exampleCatalogue) = server.enqueue(
        MockResponse.Builder()
            .addHeader("Content-Type", "application/json")
            .body(body)
            .build()
    )

    @Test
    fun `refresh stores the catalogue and the first episode becomes current`() = runBlocking {
        settings.setAddress(server.url("/").toString())
        serveCatalogue()

        val result = repository.refresh()

        assertTrue(result.isSuccess)
        val current = repository.currentEpisode.first()
        assertEquals("rr:r-2012-03-19", current?.id)
        assertEquals(Era.RR, current?.era)
        assertEquals(1, current?.number)
        assertEquals(2012, current?.airDate?.year)
        assertNull(current?.extra)
        assertEquals("/api/catalogue", server.takeRequest().url.encodedPath)
    }

    @Test
    fun `an address without a trailing slash works too`() = runBlocking {
        settings.setAddress(server.url("/").toString().trimEnd('/'))
        serveCatalogue()

        assertTrue(repository.refresh().isSuccess)
        assertEquals("/api/catalogue", server.takeRequest().url.encodedPath)
    }

    @Test
    fun `refreshing twice does not duplicate or lose episodes`() = runBlocking {
        settings.setAddress(server.url("/").toString())
        serveCatalogue()
        serveCatalogue()

        repository.refresh()
        repository.refresh()

        assertEquals(11, database.episodeDao().count())
    }

    @Test
    fun `no address fails without calling the server`() = runBlocking {
        settings.setAddress("")

        assertTrue(repository.refresh().isFailure)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `an address that is not a url fails instead of crashing`() = runBlocking {
        settings.setAddress("not a url")

        assertTrue(repository.refresh().isFailure)
    }

    @Test
    fun `a failed refresh keeps what is already stored`() = runBlocking {
        settings.setAddress(server.url("/").toString())
        serveCatalogue()
        repository.refresh()

        server.enqueue(MockResponse.Builder().code(500).build())
        assertTrue(repository.refresh().isFailure)

        serveCatalogue("<html>not the catalogue</html>")
        assertTrue(repository.refresh().isFailure)

        server.close()
        assertTrue(repository.refresh().isFailure)

        assertEquals(11, database.episodeDao().count())
    }

    @Test
    fun `one malformed date fails the whole refresh and stores nothing`() = runBlocking {
        settings.setAddress(server.url("/").toString())
        serveCatalogue(exampleCatalogue.replace("\"2012-03-19\"", "\"2012-3-19\""))

        assertTrue(repository.refresh().isFailure)
        assertEquals(0, database.episodeDao().count())
    }

    @Test
    fun `an unchanged catalogue is revalidated with its ETag and still stored`() = runBlocking {
        val cache = Cache(folder.newFolder("http"), 1_000_000)
        val client = OkHttpClient.Builder().cache(cache).build()
        val cachedRepository =
            EpisodeRepository(database.episodeDao(), CatalogueApiFactory(client), settings)
        settings.setAddress(server.url("/").toString())
        server.enqueue(
            MockResponse.Builder()
                .addHeader("Content-Type", "application/json")
                .addHeader("ETag", "\"v1\"")
                .addHeader("Cache-Control", "private, no-cache")
                .body(exampleCatalogue)
                .build()
        )
        server.enqueue(MockResponse.Builder().code(304).addHeader("ETag", "\"v1\"").build())

        assertTrue(cachedRepository.refresh().isSuccess)
        assertTrue(cachedRepository.refresh().isSuccess)

        server.takeRequest()
        assertEquals("\"v1\"", server.takeRequest().headers["If-None-Match"])
        assertEquals(11, database.episodeDao().count())
    }
}
