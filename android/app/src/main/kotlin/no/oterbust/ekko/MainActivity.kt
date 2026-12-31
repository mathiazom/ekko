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
import no.oterbust.ekko.ui.EkkoNavigation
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
                EkkoNavigation(
                    mainViewModel = viewModel,
                    onSetUpHistory = seedViewModel::open,
                    onConnect = connectViewModel::open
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
