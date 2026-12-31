package no.oterbust.ekko.ui.main

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import no.oterbust.ekko.debug.DebugActions

/** [MainScreen] with its state and actions taken from [viewModel]. */
@Composable
fun MainRoute(
    viewModel: MainViewModel,
    onSetUpHistory: () -> Unit,
    onConnect: () -> Unit,
    onOpenList: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sleep by viewModel.sleep.collectAsStateWithLifecycle()
    val rewind by viewModel.rewind.collectAsStateWithLifecycle()
    MainScreen(
        state = state,
        sleep = sleep,
        onSetSleepTimer = viewModel::setSleepTimer,
        onSetCustomSleepTimer = viewModel::setCustomSleepTimer,
        onPlayPause = viewModel::togglePlayPause,
        onSeekBack = viewModel::seekBack,
        onSeekForward = viewModel::seekForward,
        rewind = rewind,
        onUndoRewind = viewModel::undoRewind,
        onSwitchLane = viewModel::switchLane,
        onSetUpHistory = onSetUpHistory,
        onConnect = onConnect,
        onRetryLoading = viewModel::retryLoading,
        onOpenList = onOpenList,
        backupHint = {
            val overdue by viewModel.backupOverdue.collectAsStateWithLifecycle()
            val run by viewModel.backupNow.collectAsStateWithLifecycle()
            BackupHint(overdue = overdue, run = run, onBackUpNow = viewModel::retryBackup)
        },
        downloadWarning = {
            val warning by viewModel.downloadWarning.collectAsStateWithLifecycle()
            DownloadWarningButton(
                warning = warning,
                onDownloadOverMobileData = viewModel::downloadOverMobileData,
                onRetry = viewModel::retryDownloads
            )
        },
        debugActions = { DebugActions() }
    )
}
