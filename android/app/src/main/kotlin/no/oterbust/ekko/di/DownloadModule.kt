package no.oterbust.ekko.di

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.DatabaseProvider
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.scheduler.Requirements
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.lang.Exception
import javax.inject.Singleton
import no.oterbust.ekko.download.Downloads
import no.oterbust.ekko.download.Media3Downloads

private const val DOWNLOAD_DIRECTORY = "downloads"

/** One cache and one manager per process: the downloader writes what the player reads. */
@Module
@InstallIn(SingletonComponent::class)
@OptIn(UnstableApi::class)
object DownloadModule {
    // A metered wifi, such as a phone hotspot, does not count as wifi.
    private val wifiOnly = Requirements(Requirements.NETWORK_UNMETERED)

    @Provides
    @Singleton
    fun databaseProvider(@ApplicationContext context: Context): DatabaseProvider =
        StandaloneDatabaseProvider(context)

    // In filesDir because the system may empty cacheDir when storage runs low. SimpleCache
    // deletes files it doesn't know, so nothing else may use the directory.
    @Provides
    @Singleton
    fun downloadCache(
        @ApplicationContext context: Context,
        databaseProvider: DatabaseProvider
    ): Cache = SimpleCache(
        File(context.filesDir, DOWNLOAD_DIRECTORY),
        NoOpCacheEvictor(),
        databaseProvider
    )

    @Provides
    @Singleton
    fun downloadManager(
        @ApplicationContext context: Context,
        cache: Cache,
        databaseProvider: DatabaseProvider
    ): DownloadManager = DownloadManager(
        context,
        databaseProvider,
        cache,
        DefaultHttpDataSource.Factory(),
        // Runs each download on the thread the manager already starts for it.
        Runnable::run
    ).apply {
        requirements = wifiOnly
        returnToWifiWhenDone(this)
    }

    @Provides
    fun downloads(media3Downloads: Media3Downloads): Downloads = media3Downloads

    // Mobile data is allowed for one batch (Media3Downloads.allowMobileData).
    private fun returnToWifiWhenDone(manager: DownloadManager) {
        manager.addListener(object : DownloadManager.Listener {
            // Idle also when downloads wait for a network, so check that none are left.
            override fun onIdle(downloadManager: DownloadManager) {
                if (downloadManager.currentDownloads.isEmpty()) {
                    downloadManager.requirements = wifiOnly
                }
            }
        })
    }
}
