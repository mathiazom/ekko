package no.oterbust.ekko.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.serialization.json.JsonObject
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import no.oterbust.ekko.data.backup.Snapshot
import no.oterbust.ekko.data.backup.decodeSnapshot
import no.oterbust.ekko.data.db.EkkoDatabase
import no.oterbust.ekko.data.db.ListenEventEntity
import no.oterbust.ekko.data.network.ServerApiFactory
import no.oterbust.ekko.data.network.ekkoJson
import no.oterbust.ekko.data.settings.BackupStore
import no.oterbust.ekko.data.settings.ServerSettings
import no.oterbust.ekko.data.settings.Session
import no.oterbust.ekko.data.settings.SessionStore
import okhttp3.OkHttpClient

/** The committed version 1 snapshot, as the server would hand it back. */
fun snapshotV1Json(): String = TestBackups::class.java.getResource("/snapshot-v1.json")!!.readText()

fun snapshotV1(): Snapshot =
    decodeSnapshot(ekkoJson.decodeFromString<JsonObject>(snapshotV1Json()))!!

/** The repositories around backup, on an empty database and a fake server. */
class TestBackups(directory: File) {
    val server = MockWebServer().apply { start() }
    val address = server.url("/").toString()
    val clock = TestClock(Instant.parse("2026-12-24T12:00:00Z"))
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dataStore = PreferenceDataStoreFactory.create(scope = scope) {
        File(directory, "settings.preferences_pb")
    }
    val database = Room.inMemoryDatabaseBuilder<EkkoDatabase>(
        ApplicationProvider.getApplicationContext<Context>()
    )
        .setDriver(AndroidSQLiteDriver())
        .build()
    private val apiFactory = ServerApiFactory(OkHttpClient())
    val api = apiFactory.backup(address, "token")
    val sessions = SessionStore(dataStore)
    val settings = ServerSettings(dataStore)
    val store = BackupStore(dataStore)
    val backups = BackupRepository(
        database,
        database.listenEventDao(),
        database.playbackPositionDao(),
        database.listeningSessionDao(),
        database.laneDao(),
        apiFactory,
        sessions,
        store,
        clock
    )
    val auth = AuthRepository(apiFactory, sessions, settings, backups, store)

    suspend fun signedIn() {
        settings.setAddress(address)
        sessions.save(Session("token", address))
    }

    suspend fun addListen(id: String = "listen-1") =
        database.listenEventDao().insert(ListenEventEntity(id, "rr:e1", clock.now()))

    /** The next request to the server. Fails, instead of waiting forever, if none was sent. */
    fun takeRequest(): RecordedRequest =
        checkNotNull(server.takeRequest(5, TimeUnit.SECONDS)) { "no request reached the server" }

    fun answer(code: Int = 200, body: String = "{}") = server.enqueue(
        MockResponse.Builder()
            .code(code)
            .addHeader("Content-Type", "application/json")
            .body(body)
            .build()
    )

    /** PocketBase's list of records, holding the given snapshot or nothing. */
    fun answerWithSnapshot(data: String? = null) {
        val items = data?.let { """[{"id":"abc","data":$it}]""" } ?: "[]"
        answer(body = """{"page":1,"perPage":1,"items":$items}""")
    }

    fun close() {
        server.close()
        database.close()
        scope.cancel()
    }
}
