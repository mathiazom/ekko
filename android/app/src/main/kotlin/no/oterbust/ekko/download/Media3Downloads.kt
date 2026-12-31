package no.oterbust.ekko.download

import android.content.Context
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Requirements
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import no.oterbust.ekko.model.DownloadStatus
import no.oterbust.ekko.model.Episode

/**
 * The downloads as Media3 holds them. Reading goes to the manager's index; changes go through
 * [EkkoDownloadService], so that they carry on when the app is gone.
 */
@OptIn(UnstableApi::class)
class Media3Downloads @Inject constructor(
    @ApplicationContext private val context: Context,
    private val downloadManager: DownloadManager
) : Downloads {
    override val changes: Flow<Unit> = callbackFlow {
        val listener = object : DownloadManager.Listener {
            override fun onDownloadChanged(
                downloadManager: DownloadManager,
                download: Download,
                finalException: Exception?
            ) {
                trySend(Unit)
            }

            override fun onDownloadRemoved(downloadManager: DownloadManager, download: Download) {
                trySend(Unit)
            }

            override fun onWaitingForRequirementsChanged(
                downloadManager: DownloadManager,
                waitingForRequirements: Boolean
            ) {
                trySend(Unit)
            }
        }
        downloadManager.addListener(listener)
        trySend(Unit)
        awaitClose { downloadManager.removeListener(listener) }
    }

    override val isWaitingForWifi: Boolean
        get() = downloadManager.isWaitingForRequirements

    // The index is a database read that blocks its thread.
    override suspend fun stored(): List<StoredDownload> = withContext(Dispatchers.IO) {
        downloadManager.downloadIndex.getDownloads().use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val download = cursor.download
                    if (download.state == Download.STATE_REMOVING) continue
                    add(
                        StoredDownload(
                            download.request.id,
                            statusOf(download),
                            download.bytesDownloaded
                        )
                    )
                }
            }
        }
    }

    private fun statusOf(download: Download) = when (download.state) {
        Download.STATE_COMPLETED -> DownloadStatus.DOWNLOADED
        Download.STATE_FAILED -> DownloadStatus.FAILED
        else -> DownloadStatus.PENDING
    }

    override fun progress(): Map<String, Float> =
        downloadManager.currentDownloads.associate { it.request.id to percentOf(it) }

    // There is no percentage until the server has told the size.
    private fun percentOf(download: Download): Float =
        download.percentDownloaded.takeUnless { it == C.PERCENTAGE_UNSET.toFloat() } ?: 0f

    override fun add(episode: Episode) {
        val request = DownloadRequest.Builder(episode.id, episode.audioUrl.toUri())
            // Filed under the id, so the player finds the audio even if the address changes.
            .setCustomCacheKey(episode.id)
            .build()
        DownloadService.sendAddDownload(context, EkkoDownloadService::class.java, request, false)
    }

    override fun remove(episodeId: String) {
        DownloadService.sendRemoveDownload(
            context,
            EkkoDownloadService::class.java,
            episodeId,
            false
        )
    }

    override fun allowMobileData() {
        DownloadService.sendSetRequirements(
            context,
            EkkoDownloadService::class.java,
            // Any network. DownloadModule goes back to wifi only afterward.
            Requirements(Requirements.NETWORK),
            false
        )
    }
}
