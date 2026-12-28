package no.oterbust.ekko.ui.main

import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import no.oterbust.ekko.R
import no.oterbust.ekko.model.SleepSetting
import no.oterbust.ekko.model.SleepTimerState

private val presetMinutes = listOf(20, 40, 60)
private const val MAX_CUSTOM_MINUTES = 240
private val wheelRowHeight = 40.dp
private const val WHEEL_ROWS = 5

@Composable
fun SleepButton(sleep: SleepUiState, onSet: (SleepSetting?) -> Unit, onSetCustom: (Int) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }

    TextButton(onClick = { open = true }) {
        Icon(
            painter = painterResource(R.drawable.ic_sleep),
            contentDescription = stringResource(R.string.sleep_title)
        )
        sleepLabel(sleep)?.let { Text(text = it, modifier = Modifier.padding(start = 8.dp)) }
    }
    if (open) {
        SleepSheet(
            sleep = sleep,
            onSet = {
                onSet(it)
                open = false
            },
            onSetCustom = {
                onSetCustom(it)
                open = false
            },
            onDismiss = { open = false }
        )
    }
}

/** What the button says next to the moon, or null when no timer is running. */
@Composable
private fun sleepLabel(sleep: SleepUiState): String? = when (val timer = sleep.timer) {
    is SleepTimerState.Until -> sleep.timeLeft?.let(::countdownText)
    SleepTimerState.AtEpisodeEnd -> stringResource(R.string.sleep_this_short)
    SleepTimerState.Off, is SleepTimerState.RanOut -> null
}

private fun countdownText(timeLeft: Duration): String {
    val totalSeconds = timeLeft.inWholeSeconds
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SleepSheet(
    sleep: SleepUiState,
    onSet: (SleepSetting?) -> Unit,
    onSetCustom: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var wheelOpen by rememberSaveable { mutableStateOf(false) }
    val timer = sleep.timer
    val length = (timer as? SleepTimerState.Until)?.length
    val atEpisodeEnd = timer == SleepTimerState.AtEpisodeEnd
    val customLength = length?.takeIf { it.inWholeMinutes.toInt() !in presetMinutes }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
        )
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Text(
                text = stringResource(R.string.sleep_title),
                style = MaterialTheme.typography.titleLarge
            )
            SleepOption(
                text = stringResource(R.string.sleep_off),
                selected = length == null && !atEpisodeEnd,
                onClick = { onSet(null) }
            )
            for (minutes in presetMinutes) {
                SleepOption(
                    text = stringResource(R.string.sleep_minutes, minutes),
                    selected = length == minutes.minutes,
                    onClick = { onSet(SleepSetting.Minutes(minutes.minutes)) }
                )
            }
            SleepOption(
                text = customLength
                    ?.let { stringResource(R.string.sleep_custom_set, it.inWholeMinutes.toInt()) }
                    ?: stringResource(R.string.sleep_custom),
                selected = customLength != null,
                onClick = { wheelOpen = !wheelOpen }
            )
            if (wheelOpen) {
                CustomTime(initialMinutes = sleep.customMinutes, onStart = onSetCustom)
            }
            SleepOption(
                text = stringResource(R.string.sleep_this_episode),
                selected = atEpisodeEnd,
                onClick = { onSet(SleepSetting.EndOfEpisode) }
            )
            Text(
                text = stringResource(R.string.sleep_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp)
            )
        }
    }
}

@Composable
private fun SleepOption(text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .height(52.dp)
    ) {
        Text(text = text, style = MaterialTheme.typography.bodyLarge)
        if (selected) Text(text = "✓", color = MaterialTheme.colorScheme.primary)
    }
}

/** A wheel of minutes that keeps the momentum of a flick and settles on a whole minute. */
@Composable
private fun CustomTime(initialMinutes: Int, onStart: (Int) -> Unit) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialMinutes - 1)
    val rowHeightPx = with(LocalDensity.current) { wheelRowHeight.toPx() }
    // The padding puts the first visible item in the middle of the wheel.
    val selectedMinutes by remember {
        derivedStateOf {
            val pastHalf = listState.firstVisibleItemScrollOffset > rowHeightPx / 2
            listState.firstVisibleItemIndex + if (pastHalf) 2 else 1
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
        modifier = Modifier.fillMaxWidth()
    ) {
        LazyColumn(
            state = listState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = listState),
            contentPadding = PaddingValues(vertical = wheelRowHeight * (WHEEL_ROWS / 2)),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .width(96.dp)
                .height(wheelRowHeight * WHEEL_ROWS)
        ) {
            items(MAX_CUSTOM_MINUTES) { index ->
                val minutes = index + 1
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.height(wheelRowHeight)
                ) {
                    Text(
                        text = minutes.toString(),
                        style = MaterialTheme.typography.titleLarge,
                        color = if (minutes == selectedMinutes) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.outline
                        }
                    )
                }
            }
        }
        Text(text = stringResource(R.string.sleep_unit))
        Button(onClick = { onStart(selectedMinutes.coerceAtMost(MAX_CUSTOM_MINUTES)) }) {
            Text(stringResource(R.string.sleep_start))
        }
    }
}
