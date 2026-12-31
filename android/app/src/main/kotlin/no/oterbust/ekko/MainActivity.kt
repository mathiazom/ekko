package no.oterbust.ekko

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import no.oterbust.ekko.model.SetupStep
import no.oterbust.ekko.ui.EkkoNavigation
import no.oterbust.ekko.ui.main.MainViewModel
import no.oterbust.ekko.ui.setup.HistoryScreen
import no.oterbust.ekko.ui.setup.HistoryViewModel
import no.oterbust.ekko.ui.setup.SetupViewModel
import no.oterbust.ekko.ui.setup.SignInScreen
import no.oterbust.ekko.ui.setup.SignInViewModel
import no.oterbust.ekko.ui.theme.EkkoTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val setupViewModel: SetupViewModel by viewModels()

    // The ones below are created when first used. The main one connects to the playback service,
    // which starts downloading, so it must not exist before the marker is chosen.
    private val mainViewModel: MainViewModel by viewModels()

    private val signInViewModel: SignInViewModel by viewModels()

    private val historyViewModel: HistoryViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        splashScreen.setKeepOnScreenCondition { setupViewModel.step.value == SetupStep.LOADING }
        // The app is dark whatever the phone is set to, so the bars always need light icons.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            EkkoTheme {
                val step by setupViewModel.step.collectAsStateWithLifecycle()
                when (step) {
                    SetupStep.LOADING -> Unit

                    SetupStep.SIGN_IN -> {
                        val state by signInViewModel.state.collectAsStateWithLifecycle()
                        SignInScreen(state = state, onSignIn = signInViewModel::signIn)
                    }

                    SetupStep.HISTORY -> {
                        val state by historyViewModel.state.collectAsStateWithLifecycle()
                        HistoryScreen(
                            state = state,
                            onMarkerDate = historyViewModel::setMarkerDate,
                            onFirstUnheardDate = historyViewModel::setFirstUnheardDate,
                            onConfirm = historyViewModel::confirm,
                            onRetry = historyViewModel::load
                        )
                    }

                    SetupStep.DONE -> EkkoNavigation(mainViewModel)
                }
            }
        }
    }
}
