package no.oterbust.ekko.download

import android.content.Context
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
    // The index is a database read that blocks its thread.
    override suspend fun stored(): List<StoredDownload> = withContext(Dispatchers.IO) {
        downloadManager.downloadIndex.getDownloads().use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val download = cursor.download
                    if (download.state == Download.STATE_REMOVING) continue
                    val failed = download.state == Download.STATE_FAILED
                    add(StoredDownload(download.request.id, failed))
                }
            }
        }
    }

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
}
