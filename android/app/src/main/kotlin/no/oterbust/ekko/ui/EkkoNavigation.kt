package no.oterbust.ekko.ui

import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import kotlinx.serialization.Serializable
import no.oterbust.ekko.ui.backup.BackupSheet
import no.oterbust.ekko.ui.downloads.DownloadsScreen
import no.oterbust.ekko.ui.downloads.DownloadsViewModel
import no.oterbust.ekko.ui.episodes.EpisodeListScreen
import no.oterbust.ekko.ui.episodes.EpisodeListViewModel
import no.oterbust.ekko.ui.main.MainRoute
import no.oterbust.ekko.ui.main.MainViewModel
import no.oterbust.ekko.ui.playerbar.PlayerBar
import no.oterbust.ekko.ui.playerbar.PlayerBarSceneDecoratorStrategy
import no.oterbust.ekko.ui.playerbar.withPlayerBar
import no.oterbust.ekko.ui.setup.SignInScreen
import no.oterbust.ekko.ui.setup.SignInViewModel

// Serializable, so that the back stack survives the process being killed.
@Serializable
private data object MainKey : NavKey

@Serializable
private data object EpisodeListKey : NavKey

@Serializable
private data object DownloadsKey : NavKey

@Serializable
private data object SignInKey : NavKey

/** The screens and the back stack between them. */
@Composable
fun EkkoNavigation(mainViewModel: MainViewModel) {
    val backStack = rememberNavBackStack(MainKey)

    // Not twice, if tapped again before the screen has changed.
    fun open(key: NavKey) {
        if (key !in backStack) backStack.add(key)
    }
    // Kept as State and read inside the bar, so that a position tick redraws only the bar.
    val playerBar = mainViewModel.playerBar.collectAsStateWithLifecycle()
    val isPlayerBarShown = remember { derivedStateOf { playerBar.value != null } }

    SharedTransitionLayout {
        val playerBarStrategy = remember {
            PlayerBarSceneDecoratorStrategy<NavKey>(this, isPlayerBarShown) {
                playerBar.value?.let { state ->
                    PlayerBar(
                        state = state,
                        onOpen = { backStack.removeAll { it != MainKey } },
                        onPlayPause = mainViewModel::togglePlayPause
                    )
                }
            }
        }
        NavDisplay(
            backStack = backStack,
            sceneDecoratorStrategies = listOf(playerBarStrategy),
            sharedTransitionScope = this,
            onBack = { backStack.removeLastOrNull() },
            // Shows through where the back gesture has faded both screens out.
            modifier = Modifier.background(MaterialTheme.colorScheme.background),
            transitionSpec = { forwardTransition },
            popTransitionSpec = { backTransition },
            predictivePopTransitionSpec = { predictiveBackTransition },
            // The second one gives each screen ViewModels that are cleared when it is popped.
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator()
            ),
            entryProvider = entryProvider {
                entry<MainKey> {
                    MainRoute(
                        viewModel = mainViewModel,
                        onSignIn = { open(SignInKey) },
                        onOpenList = { open(EpisodeListKey) },
                        onOpenDownloads = { open(DownloadsKey) }
                    )
                }
                entry<EpisodeListKey>(metadata = withPlayerBar) {
                    val viewModel: EpisodeListViewModel = hiltViewModel()
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    var isBackupOpen by rememberSaveable { mutableStateOf(false) }
                    EpisodeListScreen(
                        state = state,
                        onOpenBackup = { isBackupOpen = true },
                        onBack = { backStack.remove(EpisodeListKey) },
                        onOpenDownloads = { open(DownloadsKey) },
                        onPlay = { episodeId ->
                            // False for a second tap while the list is on its way out.
                            if (backStack.remove(EpisodeListKey)) {
                                mainViewModel.playFromList(episodeId)
                            }
                        }
                    )
                    if (isBackupOpen) {
                        BackupSheet(
                            onSignIn = { open(SignInKey) },
                            onDismiss = { isBackupOpen = false }
                        )
                    }
                }
                entry<SignInKey> {
                    val viewModel: SignInViewModel = hiltViewModel()
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    // Fetching is left to MainViewModel: this one is cleared as the screen closes.
                    LaunchedEffect(state.signedIn) {
                        if (state.signedIn &&
                            backStack.remove(SignInKey)
                        ) {
                            mainViewModel.retryLoading()
                        }
                    }
                    SignInScreen(
                        state = state,
                        onSignIn = viewModel::signIn,
                        onClose = { backStack.remove(SignInKey) }
                    )
                }
                entry<DownloadsKey>(metadata = withPlayerBar) {
                    val viewModel: DownloadsViewModel = hiltViewModel()
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    DownloadsScreen(
                        state = state,
                        onBack = { backStack.remove(DownloadsKey) },
                        onAddExtras = viewModel::addExtras,
                        onRemoveExtras = viewModel::removeExtras,
                        onDownloadOverMobileData = viewModel::downloadOverMobileData,
                        onRetry = viewModel::retryFailed
                    )
                }
            }
        )
    }
}
