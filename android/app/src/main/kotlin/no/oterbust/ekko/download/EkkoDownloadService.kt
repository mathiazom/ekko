package no.oterbust.ekko.download

import android.app.Notification
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.PlatformScheduler
import androidx.media3.exoplayer.scheduler.Scheduler
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import no.oterbust.ekko.R

private const val NOTIFICATION_ID = 2000
private const val SCHEDULER_JOB_ID = 3000
private const val CHANNEL_ID = "downloads"

/**
 * Keeps the process alive while there is something to download, and shows that it does.
 * https://developer.android.com/media/media3/exoplayer/downloading-media#creating-downloadservice
 */
@AndroidEntryPoint
@OptIn(UnstableApi::class)
class EkkoDownloadService :
    DownloadService(
        NOTIFICATION_ID,
        DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL,
        CHANNEL_ID,
        R.string.download_channel_name,
        0
    ) {
    // Not named downloadManager: its getter would clash with getDownloadManager().
    @Inject lateinit var manager: DownloadManager

    // Made on first use: a service has no context yet while its properties are initialized.
    private val notificationHelper by lazy { DownloadNotificationHelper(this, CHANNEL_ID) }

    override fun getDownloadManager(): DownloadManager = manager

    override fun getScheduler(): Scheduler = PlatformScheduler(this, SCHEDULER_JOB_ID)

    override fun getForegroundNotification(
        downloads: List<Download>,
        notMetRequirements: Int
    ): Notification = notificationHelper.buildProgressNotification(
        this,
        R.drawable.ic_download,
        // Nothing opens on tap, and there is no text besides the progress.
        null,
        null,
        downloads,
        notMetRequirements
    )
}
