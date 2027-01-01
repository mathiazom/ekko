package no.oterbust.ekko.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import no.oterbust.ekko.backup.BackupNowState
import no.oterbust.ekko.backup.backUpNow
import no.oterbust.ekko.backup.backUpNowState
import no.oterbust.ekko.data.AuthRepository
import no.oterbust.ekko.data.BackupOverdue
import no.oterbust.ekko.data.BackupRepository
import no.oterbust.ekko.data.EpisodeRepository
import no.oterbust.ekko.data.LaneRepository
import no.oterbust.ekko.data.ListeningRepository
import no.oterbust.ekko.data.PhotoRepository
import no.oterbust.ekko.data.settings.DEFAULT_CUSTOM_SLEEP_MINUTES
import no.oterbust.ekko.data.settings.SleepSettings
import no.oterbust.ekko.download.DownloadRepository
import no.oterbust.ekko.model.DownloadWarning
import no.oterbust.ekko.model.Lane
import no.oterbust.ekko.model.LaneQueue
import no.oterbust.ekko.model.ListenHistory
import no.oterbust.ekko.model.SleepSetting
import no.oterbust.ekko.model.SleepTimerState
import no.oterbust.ekko.playback.PlaybackController
import no.oterbust.ekko.playback.PlaybackUiState
import no.oterbust.ekko.playback.Rewind
import no.oterbust.ekko.playback.RewindNotice
import no.oterbust.ekko.playback.SleepTimer

private val positionPollInterval = 500.milliseconds
private const val SUBSCRIPTION_GRACE_MS = 5_000L

data class MainUiState(
    val queue: LaneQueue? = null,
    val loadFailed: Boolean = false,
    val playback: PlaybackUiState = PlaybackUiState(),
    val history: ListenHistory? = null
)

data class SleepUiState(
    val timer: SleepTimerState = SleepTimerState.Off,
    /** What is left of a minute timer, else null. */
    val timeLeft: Duration? = null,
    val customMinutes: Int = DEFAULT_CUSTOM_SLEEP_MINUTES
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MainViewModel @Inject constructor(
    private val playback: PlaybackController,
    private val repository: EpisodeRepository,
    private val auth: AuthRepository,
    private val lanes: LaneRepository,
    private val photos: PhotoRepository,
    listening: ListeningRepository,
    private val sleepTimer: SleepTimer,
    private val sleepSettings: SleepSettings,
    downloads: DownloadRepository,
    backups: BackupRepository,
    private val workManager: WorkManager,
    private val clock: Clock,
    rewindNotice: RewindNotice
) : ViewModel() {
    private val loadFailed = MutableStateFlow(false)

    private val queue = lanes.queue.shareIn(viewModelScope, SharingStarted.WhileSubscribed(), 1)

    private val history = queue.flatMapLatest { queue ->
        if (queue == null) flowOf(null) else listening.history(queue.current.id)
    }

    val state: StateFlow<MainUiState> = combine(
        queue,
        loadFailed,
        playback.state,
        history
    ) { laneQueue, failed, playbackState, heard ->
        MainUiState(laneQueue, failed, playbackState, heard)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_GRACE_MS), MainUiState())

    // The countdown goes on while paused, so it can't follow the player's position.
    private val countdown = sleepTimer.state.flatMapLatest { timer ->
        if (timer !is SleepTimerState.Until) {
            flowOf<Pair<SleepTimerState, Duration?>>(timer to null)
        } else {
            flow {
                while (true) {
                    emit(timer to (timer.deadline - clock.now()).coerceAtLeast(Duration.ZERO))
                    delay(1.seconds)
                }
            }
        }
    }

    val sleep: StateFlow<SleepUiState> =
        combine(countdown, sleepSettings.customMinutes) { (timer, timeLeft), customMinutes ->
            SleepUiState(timer, timeLeft, customMinutes)
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(SUBSCRIPTION_GRACE_MS),
            SleepUiState()
        )

    val downloadWarning: StateFlow<DownloadWarning?> = downloads.warning.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(SUBSCRIPTION_GRACE_MS),
        null
    )

    val backupOverdue: StateFlow<BackupOverdue?> = backups.overdue.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(SUBSCRIPTION_GRACE_MS),
        null
    )

    val backupNow: StateFlow<BackupNowState> = backUpNowState(workManager).stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(SUBSCRIPTION_GRACE_MS),
        BackupNowState.IDLE
    )

    /** Signing in again is offered, not forced: what is on the phone plays without it. */
    val signedOut: StateFlow<Boolean> = auth.signedIn.map { !it }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(SUBSCRIPTION_GRACE_MS),
        false
    )

    val artwork: StateFlow<String?> = photos.artwork.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(SUBSCRIPTION_GRACE_MS),
        null
    )

    val rewind: StateFlow<Rewind?> = rewindNotice.rewind

    init {
        // Connecting starts the service, which loads the active lane into the player.
        playback.connect()
        // The player doesn't announce position changes, so ask while it is playing.
        viewModelScope.launch {
            while (true) {
                delay(positionPollInterval)
                if (playback.state.value.isPlaying) playback.refresh()
            }
        }
        refresh()
    }

    fun retryBackup() = backUpNow(workManager)

    fun switchLane(lane: Lane) {
        viewModelScope.launch { lanes.switchTo(lane) }
    }

    // Here and not with the list, which is gone before the episode has loaded.
    fun playFromList(episodeId: String) {
        playback.playWhenLoaded(episodeId)
        viewModelScope.launch { lanes.playFromList(episodeId) }
    }

    fun setSleepTimer(setting: SleepSetting?) {
        if (setting == null) sleepTimer.cancel() else sleepTimer.set(setting)
    }

    fun setCustomSleepTimer(minutes: Int) {
        setSleepTimer(SleepSetting.Minutes(minutes.minutes))
        viewModelScope.launch { sleepSettings.setCustomMinutes(minutes) }
    }

    fun showNextPhoto() {
        viewModelScope.launch { photos.showNext() }
    }

    fun retryLoading() = refresh()

    private fun refresh() {
        // Side by side, so that an unreachable server costs one timeout and not two. The old token
        // stays valid when a new one is issued, so the catalog can use either.
        // Each launch pushes the expiry of the login further ahead.
        viewModelScope.launch { auth.refresh() }
        viewModelScope.launch { loadFailed.value = repository.refresh().isFailure }
        // A failure keeps the photos there are, so there is nothing to show for it.
        viewModelScope.launch { photos.refresh() }
    }

    fun togglePlayPause() = playback.togglePlayPause()

    fun seekBack() = playback.seekBack()

    fun seekForward() = playback.seekForward()

    fun seekTo(position: Duration) = playback.seekTo(position)

    fun undoRewind() {
        rewind.value?.let { playback.seekTo(it.from) }
    }

    override fun onCleared() {
        playback.release()
    }
}
