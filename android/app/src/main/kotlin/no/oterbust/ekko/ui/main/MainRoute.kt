package no.oterbust.ekko.ui.main

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import no.oterbust.ekko.debug.DebugActions
import no.oterbust.ekko.debug.HAS_DEBUG_ACTIONS

/** [MainScreen] with its state and actions taken from [viewModel]. */
@Composable
fun MainRoute(
    viewModel: MainViewModel,
    onSignIn: () -> Unit,
    onOpenList: () -> Unit,
    onOpenDownloads: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sleep by viewModel.sleep.collectAsStateWithLifecycle()
    val rewind by viewModel.rewind.collectAsStateWithLifecycle()
    val artworkUrl by viewModel.artwork.collectAsStateWithLifecycle()
    AskForNotifications()
    MainScreen(
        state = state,
        artworkUrl = artworkUrl,
        onNextArtwork = viewModel::showNextPhoto,
        sleep = sleep,
        onSetSleepTimer = viewModel::setSleepTimer,
        onSetCustomSleepTimer = viewModel::setCustomSleepTimer,
        onPlayPause = viewModel::togglePlayPause,
        onSeekBack = viewModel::seekBack,
        onSeekForward = viewModel::seekForward,
        onSeekTo = viewModel::seekTo,
        rewind = rewind,
        onUndoRewind = viewModel::undoRewind,
        onSwitchLane = viewModel::switchLane,
        onSignIn = onSignIn,
        onRetryLoading = viewModel::retryLoading,
        onOpenList = onOpenList,
        signInHint = {
            val signedOut by viewModel.signedOut.collectAsStateWithLifecycle()
            if (signedOut) SignInHint(onClick = onSignIn)
        },
        backupHint = {
            val overdue by viewModel.backupOverdue.collectAsStateWithLifecycle()
            val run by viewModel.backupNow.collectAsStateWithLifecycle()
            BackupHint(overdue = overdue, run = run, onBackUpNow = viewModel::retryBackup)
        },
        downloadWarning = {
            val warning by viewModel.downloadWarning.collectAsStateWithLifecycle()
            DownloadWarningButton(warning = warning, onOpen = onOpenDownloads)
        },
        debugActions = if (HAS_DEBUG_ACTIONS) ({ DebugActions() }) else null
    )
}

/** Here and not at launch, where it would cover the first-launch steps. */
@Composable
private fun AskForNotifications() {
    val request =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    // Once, not again on every rotation or return from another screen.
    var asked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!asked) {
            asked = true
            request.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
