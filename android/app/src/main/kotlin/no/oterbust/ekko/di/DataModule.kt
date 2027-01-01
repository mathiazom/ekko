package no.oterbust.ekko.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.work.WorkManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlin.random.Random
import kotlin.time.Clock
import no.oterbust.ekko.data.db.EkkoDatabase
import no.oterbust.ekko.data.db.EpisodeDao
import no.oterbust.ekko.data.db.ExtraDownloadDao
import no.oterbust.ekko.data.db.LaneDao
import no.oterbust.ekko.data.db.ListenEventDao
import no.oterbust.ekko.data.db.ListeningSessionDao
import no.oterbust.ekko.data.db.PhotoDao
import no.oterbust.ekko.data.db.PlaybackPositionDao
import okhttp3.Cache
import okhttp3.OkHttpClient

private const val HTTP_CACHE_BYTES = 20L * 1024 * 1024

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): EkkoDatabase =
        Room.databaseBuilder<EkkoDatabase>(context, "ekko.db")
            .setDriver(AndroidSQLiteDriver())
            .build()

    @Provides
    fun episodeDao(database: EkkoDatabase): EpisodeDao = database.episodeDao()

    @Provides
    fun playbackPositionDao(database: EkkoDatabase): PlaybackPositionDao =
        database.playbackPositionDao()

    @Provides
    fun listenEventDao(database: EkkoDatabase): ListenEventDao = database.listenEventDao()

    @Provides
    fun listeningSessionDao(database: EkkoDatabase): ListeningSessionDao =
        database.listeningSessionDao()

    @Provides
    fun clock(): Clock = Clock.System

    @Provides
    fun random(): Random = Random.Default

    @Provides
    fun laneDao(database: EkkoDatabase): LaneDao = database.laneDao()

    @Provides
    fun extraDownloadDao(database: EkkoDatabase): ExtraDownloadDao = database.extraDownloadDao()

    @Provides
    fun photoDao(database: EkkoDatabase): PhotoDao = database.photoDao()

    @Provides
    @Singleton
    fun settingsDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }

    @Provides
    fun workManager(@ApplicationContext context: Context): WorkManager =
        WorkManager.getInstance(context)

    // The cache lets OkHttp revalidate the catalog with its ETag: an unchanged catalog
    // comes back as a 304 and is served from disk (docs/server.md#episode-catalog).
    @Provides
    @Singleton
    fun okHttpClient(@ApplicationContext context: Context): OkHttpClient = OkHttpClient.Builder()
        .cache(Cache(context.cacheDir.resolve("http"), HTTP_CACHE_BYTES))
        .build()
}
