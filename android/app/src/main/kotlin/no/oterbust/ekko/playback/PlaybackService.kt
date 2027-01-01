package no.oterbust.ekko.playback

import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C.AUDIO_CONTENT_TYPE_SPEECH
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import coil3.ImageLoader
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import no.oterbust.ekko.R
import no.oterbust.ekko.data.LaneRepository
import no.oterbust.ekko.data.ListeningRepository
import no.oterbust.ekko.data.PhotoRepository
import no.oterbust.ekko.di.ApplicationScope
import no.oterbust.ekko.download.DownloadSync
import no.oterbust.ekko.download.Downloads

const val SEEK_INCREMENT_MS = 30_000L

@AndroidEntryPoint
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    @Inject lateinit var lanes: LaneRepository

    @Inject lateinit var listening: ListeningRepository

    @Inject lateinit var photos: PhotoRepository

    @Inject lateinit var imageLoader: ImageLoader

    @Inject lateinit var clock: Clock

    @Inject lateinit var sleepTimer: SleepTimer

    @Inject lateinit var rewindNotice: RewindNotice

    @Inject lateinit var downloads: Downloads

    @Inject lateinit var downloadCache: Cache

    @Inject
    @ApplicationScope
    lateinit var scope: CoroutineScope

    private var mediaSession: MediaSession? = null
    private var tracker: PlaybackTracker? = null
    private var queueSync: QueueSync? = null
    private var sleepTimerController: SleepTimerController? = null
    private var downloadSync: DownloadSync? = null

    override fun onCreate() {
        super.onCreate()
        mediaSession = createSession()
        // Here because the lanes only move while this service runs.
        downloadSync = DownloadSync(downloads, lanes.wantedEpisodes, scope)
            .also(DownloadSync::start)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onDestroy() {
        downloadSync?.release()
        downloadSync = null
        sleepTimerController?.release()
        sleepTimerController = null
        queueSync?.release()
        queueSync = null
        tracker?.release()
        tracker = null
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    private fun createSession(): MediaSession {
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(cachedMediaSources())
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AUDIO_CONTENT_TYPE_SPEECH)
                    .build(),
                true
            )
            .setSeekBackIncrementMs(SEEK_INCREMENT_MS)
            .setSeekForwardIncrementMs(SEEK_INCREMENT_MS)
            .setHandleAudioBecomingNoisy(true)
            // The next episode is queued paused (docs/product.md#continue-only-with-a-sleep-timer).
            // SleepTimerController lifts this while a timer is running.
            .setPauseAtEndOfMediaItems(true)
            .build()
        // The tracker listens first: it must read where an episode ended before QueueSync
        // moves the player on.
        tracker =
            PlaybackTracker(player, listening, clock, scope, sleepTimer, rewindNotice)
                .also(player::addListener)
        sleepTimerController = SleepTimerController(player, sleepTimer, clock, scope)
            .also(SleepTimerController::start)
        queueSync =
            QueueSync(player, lanes, photos.artwork, listening, clock, scope) { episode, url ->
                episode.toMediaItem(this, url)
            }
                .also(QueueSync::start)
        return MediaSession.Builder(this, SkipAsSeekPlayer(player))
            .setCallback(
                ResumptionCallback(lanes, photos.artwork, listening, scope) { episode, url ->
                    episode.toMediaItem(this, url)
                }
            )
            // Loads the artwork for the notification and the lock screen. The cache keeps the
            // last bitmap, so an updated notification does not load it again.
            .setBitmapLoader(CacheBitmapLoader(CoilBitmapLoader(this, imageLoader, scope)))
            .setMediaButtonPreferences(skipButtons())
            .build()
    }

    // Plays downloaded audio from the cache and streams the rest. Streaming writes nothing:
    // the cache never evicts, and only downloads are ever removed from it.
    private fun cachedMediaSources(): MediaSource.Factory {
        val dataSources = CacheDataSource.Factory()
            .setCache(downloadCache)
            .setUpstreamDataSourceFactory(DefaultHttpDataSource.Factory())
            .setCacheWriteDataSinkFactory(null)
        return DefaultMediaSourceFactory(this).setDataSourceFactory(dataSources)
    }

    private fun skipButtons(): List<CommandButton> = listOf(
        CommandButton.Builder(CommandButton.ICON_SKIP_BACK_30)
            .setPlayerCommand(Player.COMMAND_SEEK_BACK)
            .setDisplayName(resources.getString(R.string.playback_skip_back))
            .build(),
        CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_30)
            .setPlayerCommand(Player.COMMAND_SEEK_FORWARD)
            .setDisplayName(resources.getString(R.string.playback_skip_forward))
            .build()
    )
}
