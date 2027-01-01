package no.oterbust.ekko.data

import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonObject
import no.oterbust.ekko.data.backup.Snapshot
import no.oterbust.ekko.data.backup.decodeSnapshot
import no.oterbust.ekko.data.backup.isEmpty
import no.oterbust.ekko.data.network.ekkoJson
import no.oterbust.ekko.model.Lane
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import retrofit2.HttpException

@RunWith(RobolectricTestRunner::class)
class BackupRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var test: TestBackups

    @Before
    fun setUp() {
        test = TestBackups(folder.root)
    }

    @After
    fun tearDown() = test.close()

    /** The data in a snapshot, whatever order its lists are in. */
    private fun Snapshot.data() =
        listOf(listenEvents.toSet(), positions.toSet(), lanes.toSet(), listeningSessions.toSet())

    @Test
    fun `an empty database exports an empty snapshot`() = runBlocking {
        val snapshot = test.backups.export()

        assertTrue(snapshot.isEmpty)
        assertEquals(1, snapshot.formatVersion)
        assertEquals(Instant.parse("2026-12-24T12:00:00Z"), snapshot.createdAt)
    }

    @Test
    fun `what is imported is exported again`() = runBlocking {
        test.backups.import(snapshotV1())

        assertEquals(snapshotV1().data(), test.backups.export().data())
    }

    private suspend fun lastSuccess() = test.store.lastSucceededAt.first()

    /** Signed in with one listen, against a server that holds no snapshots. */
    private suspend fun readyToBackUp(): FakeSnapshots {
        test.signedIn()
        test.addListen()
        return test.serveSnapshots()
    }

    private fun assertBackUpThrows() {
        assertThrows(HttpException::class.java) { runBlocking { test.backups.backUp() } }
    }

    @Test
    fun `backing up sends the snapshot with the token`() = runBlocking {
        test.signedIn()
        test.backups.import(snapshotV1())
        test.serveSnapshots()

        test.backups.backUp()

        val requests = List(test.server.requestCount) { test.takeRequest() }
        val upload = requests.single { it.method == "POST" }
        assertEquals("/api/collections/snapshots/records", upload.url.encodedPath)
        assertEquals("token", upload.headers["Authorization"])
        val body = ekkoJson.parseToJsonElement(upload.body!!.utf8()).jsonObject
        assertEquals(snapshotV1().data(), decodeSnapshot(body.getValue("data").jsonObject)!!.data())
    }

    @Test
    fun `unchanged data the server has is not uploaded again, even later`() = runBlocking {
        val server = readyToBackUp()

        test.backups.backUp()
        test.clock.now += 1.days
        test.backups.backUp()

        assertEquals(1, server.uploads)
        assertEquals(test.clock.now, lastSuccess())
    }

    @Test
    fun `asking what the server has fetches only the id of the newest`() = runBlocking {
        readyToBackUp()
        test.backups.backUp()
        repeat(test.server.requestCount) { test.takeRequest() }

        test.backups.backUp()

        val request = test.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("token", request.headers["Authorization"])
        assertEquals("-created", request.url.queryParameter("sort"))
        assertEquals("1", request.url.queryParameter("perPage"))
        assertEquals("id", request.url.queryParameter("fields"))
    }

    @Test
    fun `changed data is uploaded, once`() = runBlocking {
        val server = readyToBackUp()
        test.backups.backUp()

        test.addListen("listen-2")
        test.backups.backUp()
        test.backups.backUp()

        assertEquals(2, server.uploads)
    }

    // A rebuilt server, or a snapshot removed in the dashboard.
    @Test
    fun `unchanged data the server has lost is uploaded again`() = runBlocking {
        val server = readyToBackUp()
        test.backups.backUp()

        server.ids.clear()
        test.backups.backUp()

        assertEquals(2, server.uploads)
    }

    @Test
    fun `unchanged data is uploaded again when the newest snapshot is another one`() = runBlocking {
        val server = readyToBackUp()
        test.backups.backUp()

        server.ids += "someone-elses"
        test.backups.backUp()

        assertEquals(2, server.uploads)
    }

    @Test
    fun `without an answer, unchanged data is not a success`() = runBlocking {
        val server = readyToBackUp()
        test.backups.backUp()
        val succeededAt = lastSuccess()

        server.errorCode = 500
        test.clock.now += 1.days

        assertBackUpThrows()
        assertEquals(succeededAt, lastSuccess())
    }

    @Test
    fun `a refused upload is not a success, and is tried again`() = runBlocking {
        val server = readyToBackUp()
        server.errorCode = 500

        assertBackUpThrows()
        assertNull(lastSuccess())

        server.errorCode = null
        test.backups.backUp()

        assertEquals(1, server.uploads)
        assertEquals(test.clock.now, lastSuccess())
    }

    // An empty snapshot would push the real ones out of those the server keeps.
    @Test
    fun `an empty snapshot is never uploaded, and is no success`() = runBlocking {
        test.signedIn()

        test.backups.backUp()

        assertEquals(0, test.server.requestCount)
        assertNull(lastSuccess())
    }

    @Test
    fun `backing up while signed out calls nobody`() = runBlocking {
        test.addListen()

        test.backups.backUp()

        assertEquals(0, test.server.requestCount)
        assertNull(lastSuccess())
    }

    @Test
    fun `signing in is not a backup, and forgets the last one`() = runBlocking {
        readyToBackUp()
        test.backups.backUp()

        // This may be another server, which has nothing.
        test.backups.onSignIn()

        assertNull(lastSuccess())
    }

    @Test
    fun `backups that never succeed are overdue counting from sign-in`() = runBlocking {
        test.backups.onSignIn()
        assertNull(test.backups.overdueDays.first())

        test.clock.now += 4.days

        assertEquals(4, test.backups.overdueDays.first())
    }

    @Test
    fun `overdue counts from the last success, or else from sign-in`() = runBlocking {
        readyToBackUp()
        test.backups.onSignIn()
        test.clock.now += 2.days
        test.backups.backUp()

        test.clock.now += 5.days
        assertEquals(5, test.backups.overdueDays.first())

        test.backups.onSignIn()
        assertNull(test.backups.overdueDays.first())
    }

    @Test
    fun `an empty app restores the newest snapshot`() = runBlocking {
        test.answerWithSnapshot(snapshotV1Json())

        assertEquals(RestoreResult.DONE, test.backups.restore(test.api))

        assertEquals(snapshotV1().data(), test.backups.export().data())
        val url = test.takeRequest().url
        assertEquals("-created", url.queryParameter("sort"))
        assertEquals("1", url.queryParameter("perPage"))
    }

    // How a wrong marker is fixed: docs/server.md#backup
    @Test
    fun `a snapshot with the marker removed restores everything else`() = runBlocking {
        val withoutMarker = snapshotV1().let { snapshot ->
            snapshot.copy(lanes = snapshot.lanes.filter { it.lane != Lane.CHRONOLOGICAL })
        }
        test.answerWithSnapshot(ekkoJson.encodeToString(withoutMarker))

        test.backups.restore(test.api)

        assertEquals(withoutMarker.data(), test.backups.export().data())
    }

    @Test
    fun `an app with data of its own keeps it and asks nothing`() = runBlocking {
        test.addListen()

        assertEquals(RestoreResult.DONE, test.backups.restore(test.api))

        assertEquals(0, test.server.requestCount)
        assertEquals(listOf("listen-1"), test.backups.export().listenEvents.map { it.id })
    }

    @Test
    fun `there may be nothing to restore`() = runBlocking {
        test.answerWithSnapshot(null)

        assertEquals(RestoreResult.DONE, test.backups.restore(test.api))

        assertTrue(test.backups.export().isEmpty)
    }

    @Test
    fun `a snapshot in a newer format is left alone`() = runBlocking {
        test.answerWithSnapshot("""{"formatVersion":2,"somethingElse":true}""")

        assertEquals(RestoreResult.NEWER_FORMAT, test.backups.restore(test.api))

        assertTrue(test.backups.export().isEmpty)
    }

    @Test
    fun `not getting an answer is not the same as having no backup`() {
        test.answer(500)

        assertThrows(HttpException::class.java) {
            runBlocking { test.backups.restore(test.api) }
        }
    }
}
