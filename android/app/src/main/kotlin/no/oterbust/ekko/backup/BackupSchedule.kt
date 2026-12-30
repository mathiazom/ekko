package no.oterbust.ekko.backup

import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

const val BACKUP_WORK_NAME = "backup"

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
