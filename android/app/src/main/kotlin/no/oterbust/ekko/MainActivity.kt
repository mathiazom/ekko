package no.oterbust.ekko

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import no.oterbust.ekko.debug.DebugActions
import no.oterbust.ekko.ui.main.BackupHint
import no.oterbust.ekko.ui.main.DownloadWarningButton
import no.oterbust.ekko.ui.main.MainScreen
import no.oterbust.ekko.ui.main.MainViewModel
import no.oterbust.ekko.ui.setup.ConnectDialog
import no.oterbust.ekko.ui.setup.ConnectViewModel
import no.oterbust.ekko.ui.setup.SeedHistoryDialog
import no.oterbust.ekko.ui.setup.SeedHistoryViewModel
import no.oterbust.ekko.ui.theme.EkkoTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    private val seedViewModel: SeedHistoryViewModel by viewModels()

    private val connectViewModel: ConnectViewModel by viewModels()

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            EkkoTheme {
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
                    onSetUpHistory = seedViewModel::open,
                    onConnect = connectViewModel::open,
                    onRetryLoading = viewModel::retryLoading,
                    backupHint = {
                        val overdue by viewModel.backupOverdue.collectAsStateWithLifecycle()
                        val run by viewModel.backupNow.collectAsStateWithLifecycle()
                        BackupHint(
                            overdue = overdue,
                            run = run,
                            onBackUpNow = viewModel::retryBackup
                        )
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
                val connectDialog by connectViewModel.state.collectAsStateWithLifecycle()
                ConnectDialog(
                    state = connectDialog,
                    onConnect = connectViewModel::connect,
                    onDismiss = connectViewModel::dismiss
                )
                val seedDialog by seedViewModel.state.collectAsStateWithLifecycle()
                SeedHistoryDialog(
                    state = seedDialog,
                    onConfirm = seedViewModel::confirm,
                    onDismiss = seedViewModel::dismiss
                )
            }
        }
    }
}
