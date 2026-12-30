package no.oterbust.ekko.backup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.CoroutineWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackupScheduleTest {
    private lateinit var workManager: WorkManager

    private val context = ApplicationProvider.getApplicationContext<Context>()

    /** Runs until canceled, in place of the real worker, so that a run can be seen running. */
    private val endlessWorkers = object : WorkerFactory() {
        override fun createWorker(
            appContext: Context,
            workerClassName: String,
            workerParameters: WorkerParameters
        ) = object : CoroutineWorker(appContext, workerParameters) {
            override suspend fun doWork(): Result = awaitCancellation()
        }
    }

    @Before
    fun setUp() {
        val configuration = Configuration.Builder()
            .setExecutor(SynchronousExecutor())
            .setWorkerFactory(endlessWorkers)
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, configuration)
        workManager = WorkManager.getInstance(context)
    }

    /** Waits for [expected], and fails instead of hanging if it never comes. */
    private suspend fun awaitState(expected: BackupNowState) {
        withTimeout(5.seconds) { backUpNowState(workManager).first { it == expected } }
    }

    @Test
    fun `with no run asked for, nothing is going on`() = runBlocking {
        scheduleBackups(workManager)

        awaitState(BackupNowState.IDLE)
    }

    @Test
    fun `a run that has not started is waiting`() = runBlocking {
        backUpNow(workManager)

        awaitState(BackupNowState.WAITING)
    }

    @Test
    fun `a run is running, and then over`() = runBlocking {
        backUpNow(workManager)
        val id = workManager.getWorkInfosForUniqueWork(BACKUP_NOW_WORK_NAME).get().single().id

        WorkManagerTestInitHelper.getTestDriver(context)!!.setAllConstraintsMet(id)
        awaitState(BackupNowState.RUNNING)

        workManager.cancelUniqueWork(BACKUP_NOW_WORK_NAME).result.get()
        awaitState(BackupNowState.IDLE)
    }

    private fun scheduled(): List<WorkInfo> =
        workManager.getWorkInfosForUniqueWork(BACKUP_WORK_NAME).get()

    @Test
    fun `a backup is scheduled daily, when there is a network`() {
        scheduleBackups(workManager)

        val work = scheduled().single()
        assertEquals(WorkInfo.State.ENQUEUED, work.state)
        assertEquals(NetworkType.CONNECTED, work.constraints.requiredNetworkType)
        assertEquals(1.days.inWholeMilliseconds, work.periodicityInfo?.repeatIntervalMillis)
    }

    @Test
    fun `backing up now asks for one run, however often it is pressed`() {
        scheduleBackups(workManager)

        backUpNow(workManager)
        backUpNow(workManager)

        val work = workManager.getWorkInfosForUniqueWork(BACKUP_NOW_WORK_NAME).get().single()
        assertEquals(WorkInfo.State.ENQUEUED, work.state)
        assertEquals(NetworkType.CONNECTED, work.constraints.requiredNetworkType)
        assertNull(work.periodicityInfo)
        assertEquals(1, scheduled().size)
    }

    @Test
    fun `launching again keeps one schedule`() {
        scheduleBackups(workManager)
        val first = scheduled().single().id

        scheduleBackups(workManager)

        assertEquals(listOf(first), scheduled().map { it.id })
    }
}
