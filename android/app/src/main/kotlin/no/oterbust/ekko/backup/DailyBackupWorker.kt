package no.oterbust.ekko.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkManager
import androidx.work.WorkerParameters

/**
 * Asks for a backup once a day. The run itself is the same unique work as the button's, so that
 * there is one state to show.
 */
class DailyBackupWorker(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        askForDailyBackup(WorkManager.getInstance(applicationContext))
        return Result.success()
    }
}
