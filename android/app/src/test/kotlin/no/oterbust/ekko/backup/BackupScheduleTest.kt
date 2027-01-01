package no.oterbust.ekko.backup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackupScheduleTest {
    private lateinit var workManager: WorkManager

    private val context = ApplicationProvider.getApplicationContext<Context>()

    /** What a run does, in place of the real worker. By default it runs until canceled. */
    private var outcome: suspend () -> ListenableWorker.Result = { awaitCancellation() }

    /** Replaces [BackupWorker] only: null leaves the other workers to the default factory. */
    private val fakeRuns = object : WorkerFactory() {
        override fun createWorker(
            appContext: Context,
            workerClassName: String,
            workerParameters: WorkerParameters
        ): ListenableWorker? {
            if (workerClassName != BackupWorker::class.java.name) return null
            return object : CoroutineWorker(appContext, workerParameters) {
                override suspend fun doWork(): Result = outcome()
            }
        }
    }

    @Before
    fun setUp() {
        val configuration = Configuration.Builder()
            .setExecutor(SynchronousExecutor())
            .setWorkerFactory(fakeRuns)
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, configuration)
        workManager = WorkManager.getInstance(context)
    }

    /** Waits for [T], and fails instead of hanging if it never comes. */
    private suspend inline fun <reified T : BackupRunState> awaitState(): T =
        withTimeout(5.seconds) { backupRunState(workManager).filterIsInstance<T>().first() }

    private fun runs(): List<WorkInfo> =
        workManager.getWorkInfosForUniqueWork(BACKUP_RUN_WORK_NAME).get()

    private fun scheduled(): List<WorkInfo> =
        workManager.getWorkInfosForUniqueWork(BACKUP_WORK_NAME).get()

    private fun meetConstraints() = WorkManagerTestInitHelper.getTestDriver(context)!!
        .setAllConstraintsMet(runs().single().id)

    @Test
    fun `with no run asked for, nothing is going on`() = runBlocking<Unit> {
        awaitState<BackupRunState.Idle>()
    }

    @Test
    fun `a run that has not started is waiting for a network`() = runBlocking<Unit> {
        backUpNow(workManager)

        awaitState<BackupRunState.WaitingForNetwork>()
    }

    @Test
    fun `a run is running, and then over`() = runBlocking<Unit> {
        backUpNow(workManager)

        meetConstraints()
        awaitState<BackupRunState.Running>()

        workManager.cancelUniqueWork(BACKUP_RUN_WORK_NAME).result.get()
        awaitState<BackupRunState.Idle>()
    }

    @Test
    fun `a run that succeeded leaves nothing going on`() = runBlocking<Unit> {
        outcome = { ListenableWorker.Result.success() }
        backUpNow(workManager)

        meetConstraints()

        awaitState<BackupRunState.Idle>()
    }

    @Test
    fun `a run to be tried again says when`() = runBlocking {
        outcome = { ListenableWorker.Result.retry() }
        backUpNow(workManager)

        meetConstraints()
        val retrying = awaitState<BackupRunState.Retrying>()

        assertEquals(runs().single().nextScheduleTimeMillis, retrying.at.toEpochMilliseconds())
    }

    @Test
    fun `a run that will not be tried again has failed`() = runBlocking<Unit> {
        outcome = { ListenableWorker.Result.failure() }
        backUpNow(workManager)

        meetConstraints()

        awaitState<BackupRunState.Failed>()
    }

    @Test
    fun `backing up now asks for one run, however often it is pressed`() {
        backUpNow(workManager)
        backUpNow(workManager)

        val work = runs().single()
        assertEquals(WorkInfo.State.ENQUEUED, work.state)
        assertEquals(NetworkType.CONNECTED, work.constraints.requiredNetworkType)
        assertNull(work.periodicityInfo)
    }

    @Test
    fun `backing up now does not wait for a pending run`() {
        backUpNow(workManager)
        val pending = runs().single().id

        backUpNow(workManager)

        assertNotEquals(pending, runs().single().id)
    }

    @Test
    fun `the day asks for the same kind of run`() {
        askForDailyBackup(workManager)

        val work = runs().single()
        assertEquals(WorkInfo.State.ENQUEUED, work.state)
        assertEquals(NetworkType.CONNECTED, work.constraints.requiredNetworkType)
        assertNull(work.periodicityInfo)
    }

    // Replacing it would start the backoff over every day.
    @Test
    fun `the day leaves a pending run alone`() {
        backUpNow(workManager)
        val pending = runs().single().id

        askForDailyBackup(workManager)

        assertEquals(listOf(pending), runs().map { it.id })
    }

    @Test
    fun `the day asks again once the last run is over`() = runBlocking {
        outcome = { ListenableWorker.Result.failure() }
        backUpNow(workManager)
        val failed = runs().single().id
        meetConstraints()
        awaitState<BackupRunState.Failed>()

        askForDailyBackup(workManager)

        assertNotEquals(failed, runs().single().id)
    }

    @Test
    fun `the daily worker asks for a run`() = runBlocking {
        val worker = TestListenableWorkerBuilder<DailyBackupWorker>(context).build()

        assertEquals(ListenableWorker.Result.success(), worker.doWork())

        assertEquals(1, runs().size)
    }

    // It needs no network: the run it asks for waits for that.
    @Test
    fun `the schedule is daily`() {
        scheduleBackups(workManager)

        val work = scheduled().single()
        assertEquals(DailyBackupWorker::class.java.name, work.workerClassName)
        assertEquals(NetworkType.NOT_REQUIRED, work.constraints.requiredNetworkType)
        assertEquals(1.days.inWholeMilliseconds, work.periodicityInfo?.repeatIntervalMillis)
    }

    @Test
    fun `a schedule from an earlier version gets the new worker`() {
        val earlier = PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            .build()
        workManager.enqueueUniquePeriodicWork(
            BACKUP_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            earlier
        ).result.get()

        scheduleBackups(workManager)

        assertEquals(DailyBackupWorker::class.java.name, scheduled().single().workerClassName)
    }

    @Test
    fun `launching again keeps one schedule`() {
        scheduleBackups(workManager)
        val first = scheduled().single().id

        scheduleBackups(workManager)

        assertEquals(listOf(first), scheduled().map { it.id })
    }
}
