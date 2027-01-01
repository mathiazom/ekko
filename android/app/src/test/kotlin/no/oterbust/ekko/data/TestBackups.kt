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
import mockwebserver3.Dispatcher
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

private fun jsonResponse(code: Int, body: String) = MockResponse.Builder()
    .code(code)
    .addHeader("Content-Type", "application/json")
    .body(body)
    .build()

/**
 * The `snapshots` collection as the upload sees it. It answers by method, so that a test doesn't
 * depend on the order the calls come in.
 */
class FakeSnapshots : Dispatcher() {
    /** What the server holds, newest last. */
    val ids = mutableListOf<String>()
    var uploads = 0
        private set

    /** Answers every request with this instead, when set. */
    var errorCode: Int? = null

    /**
     * As after a password change. PocketBase's record API then treats the request as a guest's,
     * and only auth-refresh answers 401.
     */
    var tokenIsStale = false

    override fun dispatch(request: RecordedRequest): MockResponse {
        errorCode?.let { return jsonResponse(it, "{}") }
        if (request.url.encodedPath.endsWith("auth-refresh")) {
            return if (tokenIsStale) {
                jsonResponse(401, "{}")
            } else {
                jsonResponse(200, """{"token":"token"}""")
            }
        }
        if (tokenIsStale) {
            return if (request.method == "POST") {
                jsonResponse(400, "{}")
            } else {
                jsonResponse(200, """{"items":[]}""")
            }
        }
        if (request.method == "POST") {
            val id = "snapshot-${++uploads}"
            ids += id
            return jsonResponse(200, """{"id":"$id"}""")
        }
        val items = ids.lastOrNull()?.let { """[{"id":"$it"}]""" } ?: "[]"
        return jsonResponse(200, """{"page":1,"perPage":1,"items":$items}""")
    }
}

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
    val auth = AuthRepository(apiFactory, sessions, settings, backups)

    suspend fun signedIn() {
        settings.setAddress(address)
        sessions.save(Session("token", address))
    }

    suspend fun addListen(id: String = "listen-1") =
        database.listenEventDao().insert(ListenEventEntity(id, "rr:e1", clock.now()))

    /** The next request to the server. Fails, instead of waiting forever, if none was sent. */
    fun takeRequest(): RecordedRequest =
        checkNotNull(server.takeRequest(5, TimeUnit.SECONDS)) { "no request reached the server" }

    fun answer(code: Int = 200, body: String = "{}") = server.enqueue(jsonResponse(code, body))

    /** From now on the server answers like the `snapshots` collection. */
    fun serveSnapshots() = FakeSnapshots().also { server.dispatcher = it }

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
