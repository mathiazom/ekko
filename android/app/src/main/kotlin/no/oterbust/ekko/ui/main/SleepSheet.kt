package no.oterbust.ekko.ui.main

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.DurationUnit
import no.oterbust.ekko.R
import no.oterbust.ekko.model.SleepSetting
import no.oterbust.ekko.model.SleepTimerState
import no.oterbust.ekko.ui.theme.amberColors

private val presetMinutes = listOf(20, 40, 60)
private const val MAX_CUSTOM_MINUTES = 240
private val wheelRowHeight = 40.dp
private const val WHEEL_ROWS = 5

/** A moon that grows into a pill with the time left, and opens the sheet. */
@Composable
fun SleepButton(
    sleep: SleepUiState,
    episodeTimeLeft: Duration?,
    onSet: (SleepSetting?) -> Unit,
    onSetCustom: (Int) -> Unit
) {
    var open by rememberSaveable { mutableStateOf(false) }

    val label = sleepLabel(sleep)
    val description = label?.let { stringResource(R.string.sleep_on, it) }
        ?: stringResource(R.string.sleep_title)
    val colors = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        modifier = Modifier
            .clip(CircleShape)
            .background(if (label != null) colors.primaryContainer else colors.secondaryContainer)
            .clickable(role = Role.Button) { open = true }
            .clearAndSetSemantics {
                contentDescription = description
                onClick {
                    open = true
                    true
                }
            }
            .animateContentSize()
            .height(40.dp)
            .widthIn(min = 40.dp)
            .padding(horizontal = if (label != null) 14.dp else 11.dp)
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_sleep),
            contentDescription = null,
            tint = if (label != null) colors.primary else colors.onSurface,
            modifier = Modifier.size(18.dp)
        )
        if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = colors.primary,
                maxLines = 1
            )
        }
    }
    if (open) {
        SleepSheet(
            sleep = sleep,
            episodeTimeLeft = episodeTimeLeft,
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
    episodeTimeLeft: Duration?,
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
        ),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(bottom = 10.dp)
            ) {
                Icon(
                    painterResource(R.drawable.ic_sleep),
                    contentDescription = null,
                    tint = amberColors.content,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = stringResource(R.string.sleep_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(onClick = onDismiss) {
                    Text(stringResource(R.string.sleep_done))
                }
            }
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
                text = stringResource(R.string.sleep_custom),
                selected = customLength != null,
                hint = when {
                    customLength != null -> stringResource(
                        R.string.sleep_minutes,
                        customLength.inWholeMinutes.toInt()
                    )

                    wheelOpen -> null

                    else -> stringResource(R.string.sleep_custom_hint)
                },
                onClick = { wheelOpen = !wheelOpen }
            )
            if (wheelOpen) {
                CustomTime(initialMinutes = sleep.customMinutes, onStart = onSetCustom)
                HorizontalDivider()
            }
            SleepOption(
                text = stringResource(R.string.sleep_this_episode),
                selected = atEpisodeEnd,
                hint = episodeTimeLeft?.let {
                    stringResource(
                        R.string.sleep_time_left,
                        it.toDouble(DurationUnit.MINUTES)
                            .roundToInt()
                    )
                },
                onClick = { onSet(SleepSetting.EndOfEpisode) }
            )
            Text(
                text = stringResource(R.string.sleep_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 14.dp)
            )
        }
    }
}

@Composable
private fun SleepOption(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    hint: String? = null
) {
    val colors = MaterialTheme.colorScheme
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .height(52.dp)
                .padding(horizontal = 4.dp)
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.Bold else null,
                color = if (selected) colors.primary else colors.onSurface,
                modifier = Modifier.weight(1f)
            )
            hint?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            if (selected) {
                Icon(
                    painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        HorizontalDivider()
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
        Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(wheelRowHeight)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
            Text(
                text = stringResource(R.string.sleep_unit),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(start = 64.dp)
            )
            LazyColumn(
                state = listState,
                flingBehavior = rememberSnapFlingBehavior(lazyListState = listState),
                contentPadding = PaddingValues(vertical = wheelRowHeight * (WHEEL_ROWS / 2)),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(96.dp)
                    .fadingEdges()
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
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp),
                            fontWeight = if (minutes == selectedMinutes) FontWeight.Bold else null,
                            color = if (minutes == selectedMinutes) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.outline
                            }
                        )
                    }
                }
            }
        }
        Button(onClick = { onStart(selectedMinutes.coerceAtMost(MAX_CUSTOM_MINUTES)) }) {
            Text(stringResource(R.string.sleep_start))
        }
    }
}

private fun Modifier.fadingEdges() = this
    // DstIn has to mask the wheel alone, so it is drawn into a layer of its own.
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent,
                0.35f to Color.Black,
                0.65f to Color.Black,
                1f to Color.Transparent
            ),
            blendMode = BlendMode.DstIn
        )
    }
