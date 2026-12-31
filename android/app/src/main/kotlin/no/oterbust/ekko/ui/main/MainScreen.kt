package no.oterbust.ekko.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import kotlin.time.Duration
import no.oterbust.ekko.R
import no.oterbust.ekko.model.Lane
import no.oterbust.ekko.model.SleepSetting
import no.oterbust.ekko.playback.Rewind

private val maxArtworkHeight = 376.dp

/**
 * The playing episode and its controls, which never scroll (docs/ux.md). Only the expanded
 * description does. A low window puts the artwork beside the rest instead of above it.
 */
@Composable
fun MainScreen(
    state: MainUiState,
    sleep: SleepUiState,
    onSetSleepTimer: (SleepSetting?) -> Unit,
    onSetCustomSleepTimer: (Int) -> Unit,
    onPlayPause: () -> Unit,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    onSeekTo: (Duration) -> Unit,
    rewind: Rewind?,
    onUndoRewind: () -> Unit,
    onSwitchLane: (Lane) -> Unit,
    onSignIn: () -> Unit,
    onRetryLoading: () -> Unit,
    onOpenList: () -> Unit,
    signInHint: @Composable () -> Unit = {},
    backupHint: @Composable () -> Unit = {},
    downloadWarning: @Composable () -> Unit = {},
    debugActions: (@Composable () -> Unit)? = null
) {
    val isLow = !currentWindowAdaptiveInfo().windowSizeClass
        .isHeightAtLeastBreakpoint(WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND)
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = isExpanded) { isExpanded = false }

    val header = @Composable {
        Header(onOpenList, debugActions) {
            signInHint()
            backupHint()
            downloadWarning()
        }
    }
    val episode: @Composable (Modifier) -> Unit = { modifier ->
        // A soft crossfade: growing and shrinking the parts one by one felt disjointed.
        AnimatedContent(
            targetState = isExpanded && state.queue != null,
            transitionSpec = {
                val direction = if (targetState) 1 else -1
                fadeIn(tween(260, delayMillis = 130)) +
                    slideInVertically(tween(260, delayMillis = 130)) {
                        direction * it / 60
                    } togetherWith
                    fadeOut(tween(130)) + slideOutVertically(tween(130)) { -direction * it / 90 }
            },
            modifier = modifier
        ) { expanded ->
            when {
                state.queue == null -> NoEpisode(state.loadFailed, onSignIn, onRetryLoading)

                expanded -> ExpandedEpisode(
                    queue = state.queue,
                    history = state.history,
                    showThumbnail = !isLow,
                    onSwitchLane = onSwitchLane,
                    onClose = { isExpanded = false }
                )

                else -> Column {
                    if (!isLow) {
                        // Takes the height the rest leaves over.
                        Artwork(
                            Modifier
                                .weight(1f, fill = false)
                                .heightIn(max = maxArtworkHeight)
                                .fillMaxHeight()
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 20.dp, top = 4.dp)
                        )
                    }
                    LaneControl(
                        queue = state.queue,
                        onSwitch = onSwitchLane,
                        modifier = Modifier.padding(
                            start = 20.dp,
                            end = 20.dp,
                            top = if (isLow) 4.dp else 14.dp
                        )
                    )
                    EpisodeSummary(
                        episode = state.queue.current,
                        history = state.history,
                        isLow = isLow,
                        onExpand = { isExpanded = true },
                        modifier = Modifier.padding(
                            start = 20.dp,
                            end = 20.dp,
                            top = if (isLow) 8.dp else 18.dp
                        )
                    )
                }
            }
        }
    }
    val panel = @Composable {
        PlaybackPanel(
            state = state.playback,
            sleep = sleep,
            rewind = rewind,
            isLow = isLow,
            onSetSleepTimer = onSetSleepTimer,
            onSetCustomSleepTimer = onSetCustomSleepTimer,
            onPlayPause = onPlayPause,
            onSeekBack = onSeekBack,
            onSeekForward = onSeekForward,
            onSeekTo = onSeekTo,
            onUndoRewind = onUndoRewind
        )
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        if (isLow) {
            Row(modifier = Modifier.safeDrawingPadding()) {
                Column(modifier = Modifier.weight(1f)) {
                    header()
                    Artwork(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 4.dp, bottom = 12.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    episode(Modifier.weight(1f).fillMaxWidth())
                    panel()
                }
            }
        } else {
            Column(modifier = Modifier.safeDrawingPadding()) {
                header()
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    episode(Modifier.fillMaxSize())
                    // Text scrolling under the panel fades out.
                    if (isExpanded) {
                        val background = MaterialTheme.colorScheme.background
                        Box(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(28.dp)
                                .background(
                                    Brush.verticalGradient(listOf(Color.Transparent, background))
                                )
                        )
                    }
                }
                panel()
            }
        }
    }
}

@Composable
private fun Header(
    onOpenList: () -> Unit,
    debugActions: (@Composable () -> Unit)?,
    hints: @Composable () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 20.dp)
    ) {
        var isDebugOpen by remember { mutableStateOf(false) }
        Box {
            Icon(
                painterResource(R.drawable.ic_logo),
                contentDescription = null,
                tint = Color.Unspecified,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(enabled = debugActions != null) { isDebugOpen = true }
                    .size(34.dp)
            )
            DropdownMenu(expanded = isDebugOpen, onDismissRequest = { isDebugOpen = false }) {
                debugActions?.invoke()
            }
        }
        Spacer(modifier = Modifier.weight(1f))
        hints()
        FilledTonalIconButton(onClick = onOpenList) {
            Icon(
                painterResource(R.drawable.ic_list),
                contentDescription = stringResource(R.string.list_open),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** A placeholder until the photos from the server are in place. */
@Composable
fun Artwork(modifier: Modifier = Modifier) {
    Box(modifier = modifier) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
        ) {
            Icon(
                painterResource(R.drawable.ic_logo),
                contentDescription = null,
                tint = Color.Unspecified,
                modifier = Modifier.fillMaxSize(0.4f).alpha(0.4f)
            )
        }
    }
}

@Composable
private fun NoEpisode(loadFailed: Boolean, onSignIn: () -> Unit, onRetry: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)
    ) {
        if (loadFailed) {
            Text(
                text = stringResource(R.string.main_load_failed),
                style = MaterialTheme.typography.titleMedium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Button(onClick = onRetry) { Text(stringResource(R.string.main_retry)) }
                TextButton(onClick = onSignIn) { Text(stringResource(R.string.main_sign_in)) }
            }
        } else {
            Text(
                text = stringResource(R.string.main_loading),
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}
