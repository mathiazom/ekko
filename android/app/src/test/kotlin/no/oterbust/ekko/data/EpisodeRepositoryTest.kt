package no.oterbust.ekko.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import no.oterbust.ekko.data.db.EkkoDatabase
import no.oterbust.ekko.data.db.toEpisode
import no.oterbust.ekko.data.network.ServerApiFactory
import no.oterbust.ekko.data.settings.BackupStore
import no.oterbust.ekko.data.settings.ServerSettings
import no.oterbust.ekko.data.settings.Session
import no.oterbust.ekko.data.settings.SessionStore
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
    private lateinit var sessions: SessionStore
    private lateinit var auth: AuthRepository
    private lateinit var repository: EpisodeRepository

    private val exampleCatalog = File("../../server/testdata/catalog.example.json").readText()

    @Before
    fun setUp() {
        server.start()
        database =
            Room.inMemoryDatabaseBuilder<EkkoDatabase>(
                ApplicationProvider.getApplicationContext<Context>()
            )
                .setDriver(AndroidSQLiteDriver())
                .build()
        val dataStore = PreferenceDataStoreFactory.create(scope = scope) {
            File(folder.root, "settings.preferences_pb")
        }
        settings = ServerSettings(dataStore)
        sessions = SessionStore(dataStore)
        val backupStore = BackupStore(dataStore)
        val backups = BackupRepository(
            database,
            database.listenEventDao(),
            database.playbackPositionDao(),
            database.listeningSessionDao(),
            database.laneDao(),
            ServerApiFactory(OkHttpClient()),
            sessions,
            backupStore,
            Clock.System
        )
        auth = AuthRepository(
            ServerApiFactory(OkHttpClient()),
            sessions,
            settings,
            backups,
            backupStore
        )
        repository = EpisodeRepository(
            database.episodeDao(),
            ServerApiFactory(OkHttpClient()),
            settings,
            auth
        )
    }

    @After
    fun tearDown() {
        server.close()
        database.close()
        scope.cancel()
    }

    private fun serveCatalog(body: String = exampleCatalog) = server.enqueue(
        MockResponse.Builder()
            .addHeader("Content-Type", "application/json")
            .body(body)
            .build()
    )

    @Test
    fun `refresh stores the catalog`() = runBlocking {
        settings.setAddress(server.url("/").toString())
        serveCatalog()

        val result = repository.refresh()

        assertTrue(result.isSuccess)
        val current = database.episodeDao().find("rr:r-2012-03-19")?.toEpisode()
        assertEquals("rr:r-2012-03-19", current?.id)
        assertEquals(Era.RR, current?.era)
        assertEquals(1, current?.number)
        assertEquals(2012, current?.airDate?.year)
        assertNull(current?.extra)
        assertEquals("/api/catalog", server.takeRequest().url.encodedPath)
    }

    @Test
    fun `an address without a trailing slash works too`() = runBlocking {
        settings.setAddress(server.url("/").toString().trimEnd('/'))
        serveCatalog()

        assertTrue(repository.refresh().isSuccess)
        assertEquals("/api/catalog", server.takeRequest().url.encodedPath)
    }

    @Test
    fun `refreshing twice does not duplicate or lose episodes`() = runBlocking {
        settings.setAddress(server.url("/").toString())
        serveCatalog()
        serveCatalog()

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
        serveCatalog()
        repository.refresh()

        server.enqueue(MockResponse.Builder().code(500).build())
        assertTrue(repository.refresh().isFailure)

        serveCatalog("<html>not the catalog</html>")
        assertTrue(repository.refresh().isFailure)

        server.close()
        assertTrue(repository.refresh().isFailure)

        assertEquals(11, database.episodeDao().count())
    }

    @Test
    fun `one malformed date fails the whole refresh and stores nothing`() = runBlocking {
        settings.setAddress(server.url("/").toString())
        serveCatalog(exampleCatalog.replace("\"2012-03-19\"", "\"2012-3-19\""))

        assertTrue(repository.refresh().isFailure)
        assertEquals(0, database.episodeDao().count())
    }

    @Test
    fun `an unchanged catalog is revalidated with its ETag and still stored`() = runBlocking {
        val cache = Cache(folder.newFolder("http"), 1_000_000)
        val client = OkHttpClient.Builder().cache(cache).build()
        val cachedRepository =
            EpisodeRepository(database.episodeDao(), ServerApiFactory(client), settings, auth)
        settings.setAddress(server.url("/").toString())
        server.enqueue(
            MockResponse.Builder()
                .addHeader("Content-Type", "application/json")
                .addHeader("ETag", "\"v1\"")
                .addHeader("Cache-Control", "private, no-cache")
                .body(exampleCatalog)
                .build()
        )
        server.enqueue(MockResponse.Builder().code(304).addHeader("ETag", "\"v1\"").build())

        assertTrue(cachedRepository.refresh().isSuccess)
        assertTrue(cachedRepository.refresh().isSuccess)

        server.takeRequest()
        assertEquals("\"v1\"", server.takeRequest().headers["If-None-Match"])
        assertEquals(11, database.episodeDao().count())
    }

    private suspend fun signedIn() {
        val address = server.url("/").toString()
        settings.setAddress(address)
        sessions.save(Session("token", address))
    }

    private fun takeToken() = server.takeRequest().headers["Authorization"]?.removePrefix("Bearer ")

    @Test
    fun `the catalog is fetched with the token`() = runBlocking {
        signedIn()
        serveCatalog()

        repository.refresh()

        assertEquals("token", takeToken())
    }

    @Test
    fun `the token is not sent to another server`() = runBlocking {
        sessions.save(Session("token", "https://elsewhere.example.test"))
        settings.setAddress(server.url("/").toString())
        serveCatalog()

        repository.refresh()

        assertNull(takeToken())
    }

    @Test
    fun `a catalog refused with 401 signs out and keeps the episodes`() = runBlocking {
        signedIn()
        serveCatalog()
        repository.refresh()
        server.enqueue(MockResponse.Builder().code(401).build())

        assertTrue(repository.refresh().isFailure)

        assertNull(sessions.session.first())
        assertEquals(11, database.episodeDao().count())
    }

    @Test
    fun `a server error does not sign out`() = runBlocking {
        signedIn()
        server.enqueue(MockResponse.Builder().code(500).build())

        repository.refresh()

        assertEquals("token", sessions.session.first()?.token)
    }
}
