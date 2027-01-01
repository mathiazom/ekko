package no.oterbust.ekko.backup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import no.oterbust.ekko.data.TestBackups
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackupWorkerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var test: TestBackups

    @Before
    fun setUp() {
        test = TestBackups(folder.root)
    }

    @After
    fun tearDown() = test.close()

    private suspend fun run(): Result {
        val factory = object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters
            ): ListenableWorker =
                BackupWorker(appContext, workerParameters, test.backups, test.auth)
        }
        return TestListenableWorkerBuilder<BackupWorker>(
            ApplicationProvider.getApplicationContext<Context>()
        )
            .setWorkerFactory(factory)
            .build()
            .doWork()
    }

    private suspend fun signedInWithAListen() {
        test.signedIn()
        test.addListen()
    }

    private suspend fun session() = test.sessions.session.first()

    @Test
    fun `a backup that goes through succeeds`() = runBlocking {
        signedInWithAListen()
        val server = test.serveSnapshots()

        assertEquals(Result.success(), run())
        assertEquals(1, server.uploads)
    }

    @Test
    fun `signed out, there is nothing to do`() = runBlocking {
        test.addListen()

        assertEquals(Result.success(), run())
    }

    @Test
    fun `a server error is tried again`() = runBlocking {
        signedInWithAListen()
        test.serveSnapshots().errorCode = 503

        assertEquals(Result.retry(), run())
    }

    @Test
    fun `no answer is tried again`() = runBlocking {
        signedInWithAListen()
        test.server.close()

        assertEquals(Result.retry(), run())
        assertNotNull(session())
    }

    @Test
    fun `a token the server no longer takes signs out before anything is sent`() = runBlocking {
        signedInWithAListen()
        val server = test.serveSnapshots()
        server.tokenIsStale = true

        // Nothing failed that the login can't fix, and the sheet offers that.
        assertEquals(Result.success(), run())
        assertNull(session())
        assertEquals(1, test.server.requestCount)
        assertNull(test.store.lastSucceededAt.first())
    }

    @Test
    fun `a refused upload is not retried and keeps the login`() = runBlocking {
        signedInWithAListen()
        test.serveSnapshots().errorCode = 400

        assertEquals(Result.failure(), run())
        assertNotNull(session())
    }
}
