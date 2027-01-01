package no.oterbust.ekko.backup

import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The daily [DailyBackupWorker]. */
const val BACKUP_WORK_NAME = "backup"

/** The run of [BackupWorker], whether the button or the day asked for it. */
const val BACKUP_RUN_WORK_NAME = "backup-now"

/** Where the run of [BackupWorker] is. */
sealed interface BackupRunState {
    /** None asked for, or the last one succeeded. */
    data object Idle : BackupRunState

    data object Running : BackupRunState

    /** Not tried yet: there is no network. */
    data object WaitingForNetwork : BackupRunState

    /** An attempt didn't get through. The next is at [at] at the earliest. */
    data class Retrying(val at: Instant) : BackupRunState

    /** The last run failed in a way that isn't tried again. */
    data object Failed : BackupRunState
}

/** Asks WorkManager to run [DailyBackupWorker] daily. Called at every launch. */
fun scheduleBackups(workManager: WorkManager) {
    val daily = PeriodicWorkRequestBuilder<DailyBackupWorker>(1, TimeUnit.DAYS).build()
    // UPDATE keeps the schedule's timing and applies what this version of the app asks for.
    workManager.enqueueUniquePeriodicWork(
        BACKUP_WORK_NAME,
        ExistingPeriodicWorkPolicy.UPDATE,
        daily
    )
}

private fun backupRunRequest() = OneTimeWorkRequestBuilder<BackupWorker>()
    // Any network, also mobile data: a snapshot is small, unlike the downloads.
    .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
    .build()

/** Asks for a run of [BackupWorker] as soon as possible. */
fun backUpNow(workManager: WorkManager) {
    // REPLACE: a press means now, also when an earlier run is waiting hours for another attempt.
    workManager.enqueueUniqueWork(
        BACKUP_RUN_WORK_NAME,
        ExistingWorkPolicy.REPLACE,
        backupRunRequest()
    )
}

/** What the day asks for: a run, without disturbing one that is not over. */
fun askForDailyBackup(workManager: WorkManager) {
    // KEEP: replacing a run that is waiting for another attempt would start its backoff over.
    workManager.enqueueUniqueWork(
        BACKUP_RUN_WORK_NAME,
        ExistingWorkPolicy.KEEP,
        backupRunRequest()
    )
}

/** The state of the run of [BackupWorker], and every change to it. */
fun backupRunState(workManager: WorkManager): Flow<BackupRunState> =
    // Unique work that is replaced or kept has at most one, and none until first asked for.
    workManager.getWorkInfosForUniqueWorkFlow(BACKUP_RUN_WORK_NAME).map { workInfos ->
        workInfos.firstOrNull().toRunState()
    }

private fun WorkInfo?.toRunState(): BackupRunState = when (this?.state) {
    // A run waiting for its first attempt and one waiting for another are both enqueued.
    WorkInfo.State.ENQUEUED -> if (runAttemptCount == 0) {
        BackupRunState.WaitingForNetwork
    } else {
        BackupRunState.Retrying(Instant.fromEpochMilliseconds(nextScheduleTimeMillis))
    }

    WorkInfo.State.RUNNING -> BackupRunState.Running

    WorkInfo.State.FAILED -> BackupRunState.Failed

    // Blocked is for chained work, and nothing is chained here.
    null,
    WorkInfo.State.SUCCEEDED,
    WorkInfo.State.CANCELLED,
    WorkInfo.State.BLOCKED -> BackupRunState.Idle
}
