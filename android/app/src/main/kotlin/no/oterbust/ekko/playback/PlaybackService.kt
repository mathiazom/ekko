package no.oterbust.ekko.playback

import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C.AUDIO_CONTENT_TYPE_SPEECH
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import no.oterbust.ekko.R
import no.oterbust.ekko.data.EpisodeRepository
import no.oterbust.ekko.data.ListeningRepository
import no.oterbust.ekko.di.ApplicationScope

const val SEEK_INCREMENT_MS = 30_000L

@AndroidEntryPoint
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    @Inject lateinit var episodes: EpisodeRepository

    @Inject lateinit var listening: ListeningRepository

    @Inject lateinit var clock: Clock

    @Inject
    @ApplicationScope
    lateinit var scope: CoroutineScope

    private var mediaSession: MediaSession? = null
    private var tracker: PlaybackTracker? = null

    override fun onCreate() {
        super.onCreate()
        mediaSession = createSession()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onDestroy() {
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
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AUDIO_CONTENT_TYPE_SPEECH)
                    .build(),
                true
            )
            .setSeekBackIncrementMs(SEEK_INCREMENT_MS)
            .setSeekForwardIncrementMs(SEEK_INCREMENT_MS)
            .setHandleAudioBecomingNoisy(true)
            .build()
        tracker = PlaybackTracker(player, listening, clock, scope).also(player::addListener)
        return MediaSession.Builder(this, SkipAsSeekPlayer(player))
            .setCallback(ResumptionCallback(episodes, listening, scope))
            .setMediaButtonPreferences(skipButtons())
            .build()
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
