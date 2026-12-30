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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

const val BACKUP_WORK_NAME = "backup"
const val BACKUP_NOW_WORK_NAME = "backup-now"

/** Where the run asked for with [backUpNow] is. */
enum class BackupNowState {
    /** None asked for, or the last one is over. */
    IDLE,

    /** Waiting for a network, or for another attempt. */
    WAITING,

    RUNNING
}

/** Asks WorkManager to run [BackupWorker] daily. Called at every launch. */
fun scheduleBackups(workManager: WorkManager) {
    val daily = PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS)
        // Any network, also mobile data: a snapshot is small, unlike the downloads.
        .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
        .build()
    // UPDATE keeps the schedule's timing and applies what this version of the app asks for.
    workManager.enqueueUniquePeriodicWork(
        BACKUP_WORK_NAME,
        ExistingPeriodicWorkPolicy.UPDATE,
        daily
    )
}

/** Asks for one run of [BackupWorker] as soon as possible, besides the daily one. */
fun backUpNow(workManager: WorkManager) {
    val once = OneTimeWorkRequestBuilder<BackupWorker>()
        .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
        .build()
    // REPLACE: a press means now, also when an earlier run is waiting hours for another attempt.
    workManager.enqueueUniqueWork(BACKUP_NOW_WORK_NAME, ExistingWorkPolicy.REPLACE, once)
}

/** The state of the run asked for with [backUpNow], and every change to it. */
fun backUpNowState(workManager: WorkManager): Flow<BackupNowState> =
    workManager.getWorkInfosForUniqueWorkFlow(BACKUP_NOW_WORK_NAME).map { workInfos ->
        // Unique work with REPLACE has at most one, and none until first asked for.
        when (workInfos.firstOrNull()?.state) {
            WorkInfo.State.ENQUEUED -> BackupNowState.WAITING
            WorkInfo.State.RUNNING -> BackupNowState.RUNNING
            else -> BackupNowState.IDLE
        }
    }
