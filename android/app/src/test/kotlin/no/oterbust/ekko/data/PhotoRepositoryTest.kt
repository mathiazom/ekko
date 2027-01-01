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
import no.oterbust.ekko.data.network.ServerApiFactory
import no.oterbust.ekko.data.settings.BackupStore
import no.oterbust.ekko.data.settings.PhotoSettings
import no.oterbust.ekko.data.settings.ServerSettings
import no.oterbust.ekko.data.settings.Session
import no.oterbust.ekko.data.settings.SessionStore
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
class PhotoRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var database: EkkoDatabase
    private lateinit var settings: ServerSettings
    private lateinit var sessions: SessionStore
    private lateinit var auth: AuthRepository
    private lateinit var repository: PhotoRepository
    private val prefetched = mutableListOf<List<String>>()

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
            backups
        )
        repository = PhotoRepository(
            database.photoDao(),
            ServerApiFactory(OkHttpClient()),
            settings,
            auth,
            PhotoSettings(dataStore),
            prefetched::add
        )
    }

    @After
    fun tearDown() {
        server.close()
        database.close()
        scope.cancel()
    }

    /** As PocketBase lists records, with the fields it adds to each. */
    private fun records(vararg files: Pair<String, String>): String {
        val items = files.joinToString { (id, file) ->
            """{"collectionId":"pbc_photos","collectionName":"photos","id":"$id","file":"$file"}"""
        }
        return """{"page":1,"perPage":500,"totalItems":-1,"totalPages":-1,"items":[$items]}"""
    }

    private fun answer(body: String, code: Int = 200) = server.enqueue(
        MockResponse.Builder()
            .code(code)
            .addHeader("Content-Type", "application/json")
            .body(body)
            .build()
    )

    /** The answers to one refresh: the token is still good, and then the list. */
    private fun serve(body: String) {
        answer("""{"token":"token"}""")
        answer(body)
    }

    private val address get() = server.url("/").toString()

    private fun fileAddress(id: String, file: String) = "${address}api/files/pbc_photos/$id/$file"

    private suspend fun signedIn() {
        settings.setAddress(address)
        sessions.save(Session("token", address))
    }

    private suspend fun artwork() = repository.artwork.first()

    @Test
    fun `there is no artwork before the first refresh`() = runBlocking {
        signedIn()

        assertNull(artwork())
    }

    @Test
    fun `after a refresh the first photo is shown`() = runBlocking {
        signedIn()
        serve(records("b" to "two.jpg", "a" to "one.jpg"))

        assertTrue(repository.refresh().isSuccess)

        assertEquals(fileAddress("a", "one.jpg"), artwork())
    }

    @Test
    fun `the whole list is asked for with the token`() = runBlocking {
        signedIn()
        serve(records())

        repository.refresh()

        // Checked first: takeRequest waits for a request that may never come.
        assertEquals(2, server.requestCount)
        assertEquals("/api/collections/users/auth-refresh", server.takeRequest().url.encodedPath)
        val request = server.takeRequest()
        assertEquals("/api/collections/photos/records", request.url.encodedPath)
        assertEquals("500", request.url.queryParameter("perPage"))
        assertEquals("token", request.headers["Authorization"])
    }

    @Test
    fun `every photo is fetched ahead`() = runBlocking {
        signedIn()
        serve(records("a" to "one.jpg", "b" to "two.jpg"))

        repository.refresh()

        assertEquals(
            setOf(fileAddress("a", "one.jpg"), fileAddress("b", "two.jpg")),
            prefetched.single().toSet()
        )
    }

    @Test
    fun `the next photo is remembered`() = runBlocking {
        signedIn()
        serve(records("a" to "one.jpg", "b" to "two.jpg"))
        repository.refresh()

        repository.showNext()

        assertEquals(fileAddress("b", "two.jpg"), artwork())
    }

    @Test
    fun `a photo removed on the server is no longer shown`() = runBlocking {
        signedIn()
        serve(records("a" to "one.jpg", "b" to "two.jpg"))
        serve(records("b" to "two.jpg"))

        repository.refresh()
        repository.refresh()

        assertEquals(fileAddress("b", "two.jpg"), artwork())
    }

    @Test
    fun `a new server address moves the photos with it`() = runBlocking {
        signedIn()
        serve(records("a" to "one.jpg"))
        repository.refresh()

        settings.setAddress("https://elsewhere.example.test")

        assertEquals("https://elsewhere.example.test/api/files/pbc_photos/a/one.jpg", artwork())
    }

    @Test
    fun `a failed refresh keeps the photos`() = runBlocking {
        signedIn()
        serve(records("a" to "one.jpg"))
        repository.refresh()
        answer("""{"token":"token"}""")
        answer("{}", code = 500)

        assertTrue(repository.refresh().isFailure)

        assertEquals(fileAddress("a", "one.jpg"), artwork())
    }

    // PocketBase would answer the list with 200 and nothing, which looks like no photos.
    @Test
    fun `a token the server no longer takes keeps the photos and signs out`() = runBlocking {
        signedIn()
        serve(records("a" to "one.jpg"))
        repository.refresh()
        answer("{}", code = 401)

        repository.refresh()

        assertNull(sessions.session.first())
        assertEquals(3, server.requestCount)
        assertEquals(fileAddress("a", "one.jpg"), artwork())
    }

    @Test
    fun `signed out, the photos are kept and nothing is asked`() = runBlocking {
        signedIn()
        serve(records("a" to "one.jpg"))
        repository.refresh()
        sessions.clear()

        repository.refresh()

        assertEquals(2, server.requestCount)
        assertEquals(fileAddress("a", "one.jpg"), artwork())
    }
}
