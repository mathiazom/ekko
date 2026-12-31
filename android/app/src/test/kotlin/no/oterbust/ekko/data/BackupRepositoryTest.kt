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

    @Test
    fun `backing up sends the snapshot with the token`() = runBlocking {
        test.signedIn()
        test.backups.import(snapshotV1())
        test.answer()

        test.backups.backUp()

        val request = test.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/collections/snapshots/records", request.url.encodedPath)
        assertEquals("token", request.headers["Authorization"])
        val body = ekkoJson.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals(snapshotV1().data(), decodeSnapshot(body.getValue("data").jsonObject)!!.data())
    }

    @Test
    fun `unchanged data is not uploaded again, even later`() = runBlocking {
        test.signedIn()
        test.addListen()
        test.answer()
        test.answer()

        test.backups.backUp()
        test.clock.now = Instant.parse("2026-12-25T12:00:00Z")
        test.backups.backUp()

        assertEquals(1, test.server.requestCount)
    }

    @Test
    fun `changed data is uploaded`() = runBlocking {
        test.signedIn()
        test.addListen()
        test.answer()
        test.answer()
        test.backups.backUp()

        test.addListen("listen-2")
        test.backups.backUp()

        assertEquals(2, test.server.requestCount)
    }

    @Test
    fun `a refused upload is tried again`() = runBlocking {
        test.signedIn()
        test.addListen()
        test.answer(500)
        test.answer()

        assertThrows(HttpException::class.java) { runBlocking { test.backups.backUp() } }
        test.backups.backUp()

        assertEquals(2, test.server.requestCount)
    }

    // An empty snapshot would push the real ones out of those the server keeps.
    @Test
    fun `an empty snapshot is never uploaded`() = runBlocking {
        test.signedIn()

        test.backups.backUp()

        assertEquals(0, test.server.requestCount)
    }

    @Test
    fun `backing up while signed out calls nobody`() = runBlocking {
        test.addListen()

        test.backups.backUp()

        assertEquals(0, test.server.requestCount)
    }

    private suspend fun lastSuccess() = test.store.lastSucceededAt.first()

    @Test
    fun `a run counts as a success whether or not it had something to send`() = runBlocking {
        test.signedIn()
        test.backups.backUp()
        assertEquals(test.clock.now, lastSuccess())

        test.addListen()
        test.answer()
        test.clock.now += 1.days
        test.backups.backUp()
        assertEquals(test.clock.now, lastSuccess())

        test.clock.now += 1.days
        test.backups.backUp()
        assertEquals(test.clock.now, lastSuccess())
    }

    @Test
    fun `a refused upload is not a success`() = runBlocking {
        test.signedIn()
        test.addListen()
        test.answer(500)

        assertThrows(HttpException::class.java) { runBlocking { test.backups.backUp() } }

        assertNull(lastSuccess())
    }

    @Test
    fun `a run while signed out is not a success`() = runBlocking {
        test.addListen()

        test.backups.backUp()

        assertNull(lastSuccess())
    }

    @Test
    fun `backups that have not succeeded for days are reported`() = runBlocking {
        val signedInAt = test.clock.now
        test.backups.onSignIn()
        assertNull(test.backups.overdue.first())

        test.clock.now += 4.days

        assertEquals(BackupOverdue(4, signedInAt), test.backups.overdue.first())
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
