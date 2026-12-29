package no.oterbust.ekko.ui.main

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.time.Duration.Companion.minutes
import no.oterbust.ekko.R
import no.oterbust.ekko.model.Episode
import no.oterbust.ekko.model.Era
import no.oterbust.ekko.model.Lane
import no.oterbust.ekko.model.ListenHistory
import no.oterbust.ekko.model.SleepSetting
import no.oterbust.ekko.model.dateText
import no.oterbust.ekko.model.monthText
import no.oterbust.ekko.model.weekdayText
import no.oterbust.ekko.playback.PlaybackUiState
import no.oterbust.ekko.playback.Rewind

private const val DESCRIPTION_MAX_LINES = 6
private const val REWIND_ANIMATION_MS = 600

@Composable
fun MainScreen(
    state: MainUiState,
    sleep: SleepUiState,
    onSetSleepTimer: (SleepSetting?) -> Unit,
    onSetCustomSleepTimer: (Int) -> Unit,
    onPlayPause: () -> Unit,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    rewind: Rewind?,
    onUndoRewind: () -> Unit,
    onSwitchLane: (Lane) -> Unit,
    onSetUpHistory: () -> Unit,
    onSaveAddress: (String) -> Unit,
    downloadWarning: @Composable () -> Unit = {},
    debugActions: @Composable () -> Unit = {}
) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
            modifier = Modifier.padding(16.dp)
        ) {
            if (state.queue != null) {
                LaneControl(
                    state.queue,
                    onSwitch = onSwitchLane,
                    onSetUpHistory = onSetUpHistory
                )
                EpisodeHeader(state.queue.current, state.history)
            } else {
                NoEpisode(
                    loadFailed = state.loadFailed,
                    serverAddress = state.serverAddress,
                    onSaveAddress = onSaveAddress
                )
            }
            Controls(
                state = state.playback,
                rewind = rewind,
                onUndoRewind = onUndoRewind,
                onPlayPause = onPlayPause,
                onSeekBack = onSeekBack,
                onSeekForward = onSeekForward
            )
            SleepButton(
                sleep = sleep,
                onSet = onSetSleepTimer,
                onSetCustom = onSetCustomSleepTimer
            )
            debugActions()
        }
        // Over the column, so that nothing moves when a warning appears.
        Box(
            contentAlignment = Alignment.TopEnd,
            modifier = Modifier.fillMaxSize().statusBarsPadding().padding(16.dp)
        ) {
            downloadWarning()
        }
    }
}

@Composable
private fun EpisodeHeader(episode: Episode, history: ListenHistory?) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = episode.airDate.weekdayText(),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(text = episode.airDate.dateText(), style = MaterialTheme.typography.displaySmall)
        Text(
            text = stringResource(
                R.string.main_episode_meta,
                episode.number,
                stringResource(episode.era.labelRes())
            ),
            style = MaterialTheme.typography.titleMedium
        )
        episode.extra?.let { Text(text = it, style = MaterialTheme.typography.titleSmall) }
        history?.let { HistoryLine(it) }
        Text(
            text = episode.description,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = DESCRIPTION_MAX_LINES,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HistoryLine(history: ListenHistory) {
    val last = history.lastFinishedAt
    Text(
        text = when {
            history.count == 0 -> stringResource(R.string.main_history_none)
            last == null -> stringResource(R.string.main_history_undated, history.count)
            else -> stringResource(R.string.main_history, history.count, last.monthText())
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun NoEpisode(loadFailed: Boolean, serverAddress: String, onSaveAddress: (String) -> Unit) {
    if (loadFailed) {
        var address by rememberSaveable(serverAddress) { mutableStateOf(serverAddress) }
        Text(
            text = stringResource(R.string.main_load_failed),
            style = MaterialTheme.typography.titleMedium
        )
        OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            label = { Text(stringResource(R.string.main_server_address)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { onSaveAddress(address) }),
            modifier = Modifier.fillMaxWidth()
        )
        Button(onClick = { onSaveAddress(address) }) {
            Text(stringResource(R.string.main_save_and_retry))
        }
    } else {
        Text(
            text = stringResource(R.string.main_loading),
            style = MaterialTheme.typography.titleMedium
        )
    }
}

@Composable
private fun Controls(
    state: PlaybackUiState,
    rewind: Rewind?,
    onUndoRewind: () -> Unit,
    onPlayPause: () -> Unit,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val position = formatTime(rewindingPosition(state.positionMs, rewind))
        Text(
            text = "$position / ${state.durationMs?.let(::formatTime) ?: "–"}",
            style = MaterialTheme.typography.headlineMedium
        )
        // Always takes its place, so that nothing moves when a notice appears.
        Box(contentAlignment = Alignment.Center, modifier = Modifier.height(48.dp)) {
            rewind?.let { RewindLine(it, onUndoRewind) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Button(onClick = onSeekBack, enabled = state.isConnected) {
            Text(stringResource(R.string.main_seek_back))
        }
        Button(onClick = onPlayPause, enabled = state.isConnected) {
            Text(stringResource(if (state.isPlaying) R.string.main_pause else R.string.main_play))
        }
        Button(onClick = onSeekForward, enabled = state.isConnected) {
            Text(stringResource(R.string.main_seek_forward))
        }
    }
}

/** [positionMs], but counting down from where playback had stopped when a rewind appears. */
@Composable
private fun rewindingPosition(positionMs: Long, rewind: Rewind?): Long {
    // A new one for each rewind, so that not even the first frame shows the new position.
    val progress = remember(rewind) { Animatable(0f) }
    LaunchedEffect(progress) { progress.animateTo(1f, tween(REWIND_ANIMATION_MS)) }
    val from = rewind?.from?.inWholeMilliseconds ?: return positionMs
    return from + ((positionMs - from) * progress.value).toLong()
}

@Composable
private fun RewindLine(rewind: Rewind, onUndo: () -> Unit) {
    val distance = rewind.from - rewind.to
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = if (distance < 1.minutes) {
                stringResource(R.string.main_rewound_seconds, distance.inWholeSeconds)
            } else {
                stringResource(R.string.main_rewound_minutes, distance.inWholeMinutes)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        TextButton(onClick = onUndo) { Text(stringResource(R.string.main_rewind_undo)) }
    }
}

private fun Era.labelRes() = when (this) {
    Era.RR -> R.string.era_rr
    Era.PAPAYA -> R.string.era_papaya
}

private fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}
