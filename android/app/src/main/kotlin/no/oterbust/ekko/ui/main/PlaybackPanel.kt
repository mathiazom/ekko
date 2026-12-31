package no.oterbust.ekko.ui.main

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import no.oterbust.ekko.R
import no.oterbust.ekko.model.SleepSetting
import no.oterbust.ekko.playback.PlaybackUiState
import no.oterbust.ekko.playback.Rewind

private const val REWIND_ANIMATION_MS = 600
private val thumbSize = 22.dp

/** Sleep timer, progress and transport, tighter in a low window. */
@Composable
fun PlaybackPanel(
    state: PlaybackUiState,
    sleep: SleepUiState,
    rewind: Rewind?,
    isLow: Boolean,
    onSetSleepTimer: (SleepSetting?) -> Unit,
    onSetCustomSleepTimer: (Int) -> Unit,
    onPlayPause: () -> Unit,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    onSeekTo: (Duration) -> Unit,
    onUndoRewind: () -> Unit,
    modifier: Modifier = Modifier
) {
    val duration = state.durationMs
    val position = rewindingPosition(state.positionMs, rewind)
    // Where the thumb is being dragged to; the player is moved when it is let go.
    var draggedTo by remember { mutableStateOf<Float?>(null) }
    val fraction = draggedTo
        ?: if (duration != null && duration > 0) position.toFloat() / duration else 0f
    val shownPosition = draggedTo?.let { (it * (duration ?: 0)).toLong() } ?: position
    val timeLeft = duration?.let { (it - state.positionMs).coerceAtLeast(0).milliseconds }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = if (isLow) 4.dp else 16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            // The same height with and without a notice, so that nothing moves.
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            SleepButton(sleep, timeLeft, onSetSleepTimer, onSetCustomSleepTimer)
            rewind?.let { RewindLine(it, onUndoRewind) }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = if (isLow) 0.dp else 8.dp)
                .height(20.dp)
        ) {
            TimeText(formatTime(shownPosition), isProminent = true)
            TimeText(duration?.let { "−" + formatTime(it - shownPosition) } ?: "–")
        }
        ProgressBar(
            fraction = fraction.coerceIn(0f, 1f),
            enabled = state.isConnected && duration != null,
            valueText = stringResource(
                R.string.main_position_value,
                formatTime(shownPosition),
                duration?.let(::formatTime) ?: "–"
            ),
            onDrag = { draggedTo = it },
            onDragEnd = {
                val target = draggedTo
                if (target != null && duration != null) {
                    onSeekTo((target * duration).toLong().milliseconds)
                }
                draggedTo = null
            }
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
        ) {
            Transport(
                isPlaying = state.isPlaying,
                enabled = state.isConnected,
                isLow = isLow,
                onPlayPause = onPlayPause,
                onSeekBack = onSeekBack,
                onSeekForward = onSeekForward
            )
        }
    }
}

@Composable
private fun TimeText(text: String, isProminent: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
        color = if (isProminent) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProgressBar(
    fraction: Float,
    enabled: Boolean,
    valueText: String,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit
) {
    val description = stringResource(R.string.main_position)
    val sliderState = rememberSliderState()
    SideEffect { sliderState.value = fraction }
    val colors = MaterialTheme.colorScheme
    Slider(
        state = sliderState,
        onValueChange = onDrag,
        onValueChangeFinished = onDragEnd,
        enabled = enabled,
        thumb = {
            Box(
                Modifier
                    .size(thumbSize)
                    .shadow(4.dp, CircleShape)
                    .background(colors.onSurface, CircleShape)
            )
        },
        track = {
            // Material keeps the track half a thumb inside each end; the rail is drawn past
            // that, to the edges.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .drawBehind {
                        val overhang = thumbSize.toPx() / 2
                        val corner = CornerRadius(size.height / 2)
                        val start = Offset(-overhang, 0f)
                        drawRoundRect(
                            color = colors.surfaceVariant,
                            topLeft = start,
                            size = Size(size.width + 2 * overhang, size.height),
                            cornerRadius = corner
                        )
                        drawRoundRect(
                            color = colors.primary,
                            topLeft = start,
                            size = Size(overhang + fraction * size.width, size.height),
                            cornerRadius = corner
                        )
                    }
            )
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .semantics {
                contentDescription = description
                stateDescription = valueText
            }
    )
}

@Composable
private fun Transport(
    isPlaying: Boolean,
    enabled: Boolean,
    isLow: Boolean,
    onPlayPause: () -> Unit,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (isLow) 16.dp else 40.dp)
    ) {
        SkipButton(R.drawable.ic_skip_back, R.string.playback_skip_back, enabled, onSeekBack)
        FilledIconButton(
            onClick = onPlayPause,
            enabled = enabled,
            modifier = Modifier.size(if (isLow) 64.dp else 84.dp)
        ) {
            Icon(
                painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                contentDescription = stringResource(
                    if (isPlaying) R.string.main_pause else R.string.main_play
                ),
                modifier = Modifier.size(if (isPlaying) 40.dp else 48.dp)
            )
        }
        SkipButton(
            R.drawable.ic_skip_forward,
            R.string.playback_skip_forward,
            enabled,
            onSeekForward
        )
    }
}

@Composable
private fun SkipButton(icon: Int, description: Int, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(64.dp)) {
        Icon(
            painterResource(icon),
            contentDescription = stringResource(description),
            modifier = Modifier.size(36.dp)
        )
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

private fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}
