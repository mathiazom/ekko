package no.oterbust.ekko.backup

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.IOException
import java.net.HttpURLConnection.HTTP_INTERNAL_ERROR
import kotlinx.coroutines.CancellationException
import no.oterbust.ekko.data.AuthRepository
import no.oterbust.ekko.data.BackupRepository
import retrofit2.HttpException

/** Runs one backup. WorkManager creates it, with the repositories from Hilt. */
@HiltWorker
class BackupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted parameters: WorkerParameters,
    private val backups: BackupRepository,
    private val auth: AuthRepository
) : CoroutineWorker(context, parameters) {
    // A retry comes soon, with backoff. A failure waits for the next time one is asked for.
    override suspend fun doWork(): Result = try {
        // The upload would not get a 401 for a stale token (docs/server.md#auth). This signs out,
        // and then there is nothing to back up to.
        auth.refresh()
        backups.backUp()
        Result.success()
    } catch (e: CancellationException) {
        throw e
    } catch (_: IOException) {
        // No answer from the server.
        Result.retry()
    } catch (e: Exception) {
        auth.signOutIfRejected(e)
        val serverError = e is HttpException && e.code() >= HTTP_INTERNAL_ERROR
        if (serverError) Result.retry() else Result.failure()
    }
}
