package no.oterbust.ekko.ui.episodes

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Month
import java.time.YearMonth
import kotlin.math.abs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import no.oterbust.ekko.R
import no.oterbust.ekko.model.EpisodeListItem
import no.oterbust.ekko.model.Lane
import no.oterbust.ekko.model.dateText
import no.oterbust.ekko.model.dayMonthText
import no.oterbust.ekko.model.monthYearText
import no.oterbust.ekko.model.shortText
import no.oterbust.ekko.model.weekdayText
import no.oterbust.ekko.playback.nameRes
import no.oterbust.ekko.ui.main.icon

private const val FADE_OUT_MS = 140
private const val FADE_IN_MS = 220

/** Every episode by month; tapping one plays it (docs/product.md#playing-from-the-list-tentative). */
@Composable
fun EpisodeListScreen(
    state: EpisodeListUiState?,
    onBack: () -> Unit,
    onPlay: (String) -> Unit,
    onOpenDownloads: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.safeDrawingPadding()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        painterResource(R.drawable.ic_back),
                        contentDescription = stringResource(R.string.list_back)
                    )
                }
                Text(
                    text = stringResource(R.string.list_title),
                    style = MaterialTheme.typography.headlineSmall
                )
                Spacer(modifier = Modifier.weight(1f))
                FilledTonalIconButton(onClick = onOpenDownloads) {
                    Icon(
                        painterResource(R.drawable.ic_download),
                        contentDescription = stringResource(R.string.downloads_title)
                    )
                }
            }
            if (state != null) Episodes(state, onPlay)
        }
    }
}

@Composable
private fun Episodes(state: EpisodeListUiState, onPlay: (String) -> Unit) {
    var unheardOnly by rememberSaveable { mutableStateOf(false) }
    val list = remember(state.episodes, unheardOnly) {
        ListEntries(state.episodes.filter { !unheardOnly || it.listenCount == 0 })
    }
    val listState = rememberLazyListState()
    val markerId = state.laneMarks.entries.firstOrNull { it.value == Lane.CHRONOLOGICAL }?.key
    val marker = list.item(markerId)

    // Once per filter: coming back after rotating keeps where the list was scrolled to.
    var placedFilter by rememberSaveable { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(unheardOnly, list.entries.isEmpty()) {
        if (placedFilter == unheardOnly || list.entries.isEmpty()) return@LaunchedEffect
        val height = snapshotFlow { listState.layoutInfo.viewportSize.height }.first { it > 0 }
        listState.scrollToItem(list.indexOf(state.currentId) ?: 0, -height / 2)
        placedFilter = unheardOnly
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 20.dp)
    ) {
        FilterChip(
            selected = !unheardOnly,
            onClick = { unheardOnly = false },
            label = { Text(stringResource(R.string.list_filter_all)) }
        )
        FilterChip(
            selected = unheardOnly,
            onClick = { unheardOnly = true },
            label = {
                val unheardCount = state.episodes.count { it.listenCount == 0 }
                Text(stringResource(R.string.list_filter_unheard, unheardCount))
            },
            leadingIcon = {
                Icon(
                    painterResource(Lane.UNHEARD.icon()),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        )
    }
    MonthNavigation(list, listState, marker)
    HorizontalDivider()
    Box(modifier = Modifier.fillMaxSize()) {
        val alpha = remember { Animatable(1f) }
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize().alpha(alpha.value)) {
            list.entries.forEach { entry ->
                when (entry) {
                    is ListEntry.Heading -> stickyHeader(key = entry.month.toString()) {
                        MonthHeading(entry.month)
                    }

                    is ListEntry.Episode -> item(key = entry.item.id) {
                        EpisodeRow(
                            item = entry.item,
                            lane = state.laneMarks[entry.item.id],
                            isCurrent = entry.item.id == state.currentId,
                            isDownloaded = entry.item.id in state.downloadedIds,
                            onClick = { onPlay(entry.item.id) }
                        )
                    }
                }
            }
        }
        val markerIndex = list.indexOf(markerId)
        if (marker != null && markerIndex != null) {
            JumpToMarker(
                marker = marker,
                markerIndex = markerIndex,
                listState = listState,
                alpha = alpha,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp)
            )
        }
    }
}

/** A row of years and one of months, which follow the list and move it. */
@Composable
private fun MonthNavigation(list: ListEntries, listState: LazyListState, marker: EpisodeListItem?) {
    val shownMonth by remember(list) {
        derivedStateOf { list.entries.getOrNull(listState.firstVisibleItemIndex)?.month }
    }
    val month = shownMonth ?: return
    val markerMonth = marker?.let { YearMonth.from(it.airDate) }
    val scope = rememberCoroutineScope()
    fun scrollTo(index: Int?) {
        if (index != null) scope.launch { listState.scrollToItem(index) }
    }

    val yearState = rememberLazyListState()
    LaunchedEffect(month.year) {
        yearState.animateScrollToItem((list.years.indexOf(month.year) - 2).coerceAtLeast(0))
    }
    LazyRow(state = yearState, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        items(list.years) { year ->
            NavButton(
                text = year.toString(),
                isSelected = year == month.year,
                hasMarker = year == markerMonth?.year,
                onClick = { scrollTo(list.indexOfYear(year)) }
            )
        }
    }

    val monthState = rememberLazyListState()
    LaunchedEffect(month.month) {
        monthState.animateScrollToItem((month.monthValue - 3).coerceAtLeast(0))
    }
    LazyRow(state = monthState, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        items(Month.entries) { otherMonth ->
            val index = list.indexOf(month.withMonth(otherMonth.value))
            NavButton(
                text = otherMonth.shortText(),
                isSelected = otherMonth == month.month,
                isEnabled = index != null,
                hasMarker = month.withMonth(otherMonth.value) == markerMonth,
                onClick = { scrollTo(index) }
            )
        }
    }
}

@Composable
private fun NavButton(
    text: String,
    isSelected: Boolean,
    hasMarker: Boolean,
    onClick: () -> Unit,
    isEnabled: Boolean = true
) {
    val colors = MaterialTheme.colorScheme
    val markerDescription = stringResource(R.string.list_has_marker, text)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .alpha(if (isEnabled) 1f else 0.3f)
            .background(if (isSelected) colors.inverseSurface else colors.surface, CircleShape)
            .clickable(enabled = isEnabled, onClick = onClick)
            .semantics {
                selected = isSelected
                if (hasMarker) contentDescription = markerDescription
            }
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (isSelected) colors.inverseOnSurface else colors.onSurfaceVariant
        )
        Box(
            modifier = Modifier
                .size(5.dp)
                .background(
                    if (hasMarker) colors.primary else colors.surface.copy(alpha = 0f),
                    CircleShape
                )
        )
    }
}

@Composable
private fun MonthHeading(month: YearMonth) {
    Text(
        text = month.monthYearText(),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp)
    )
}

@Composable
private fun EpisodeRow(
    item: EpisodeListItem,
    lane: Lane?,
    isCurrent: Boolean,
    isDownloaded: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 58.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.airDate.dayMonthText(),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (isCurrent) colors.primary else colors.onSurface
            )
            val weekday = item.airDate.weekdayText()
            Text(
                text = if (item.listenCount == 0) {
                    stringResource(R.string.list_row_meta, weekday, item.number)
                } else {
                    stringResource(
                        R.string.list_row_meta_heard,
                        weekday,
                        item.number,
                        item.listenCount
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
        if (lane != null) {
            val isHighlighted = isCurrent || lane == Lane.CHRONOLOGICAL
            Icon(
                painterResource(lane.icon()),
                contentDescription = stringResource(lane.nameRes()),
                tint = if (isHighlighted) colors.primary else colors.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
        if (isDownloaded) {
            Icon(
                painterResource(R.drawable.ic_downloaded),
                contentDescription = stringResource(R.string.list_downloaded),
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/** Shown while the chronological marker is out of sight (docs/ux.md). */
@Composable
private fun JumpToMarker(
    marker: EpisodeListItem,
    markerIndex: Int,
    listState: LazyListState,
    alpha: Animatable<Float, *>,
    modifier: Modifier = Modifier
) {
    val isVisible by remember(markerIndex) {
        derivedStateOf { listState.layoutInfo.visibleItemsInfo.any { it.index == markerIndex } }
    }
    // Before the return: the pill goes away during the glide, which must carry on.
    val scope = rememberCoroutineScope()
    if (isVisible) return

    val isAbove by remember(markerIndex) {
        derivedStateOf { markerIndex < listState.firstVisibleItemIndex }
    }
    val description = stringResource(R.string.list_jump, marker.airDate.dateText())
    ExtendedFloatingActionButton(
        onClick = {
            scope.launch { listState.glideTo(markerIndex, alpha) }
        },
        modifier = modifier.semantics { contentDescription = description }
    ) {
        Icon(painterResource(Lane.CHRONOLOGICAL.icon()), contentDescription = null)
        Text(text = marker.airDate.dateText(), modifier = Modifier.padding(horizontal = 8.dp))
        Icon(
            painterResource(if (isAbove) R.drawable.ic_arrow_up else R.drawable.ic_arrow_down),
            contentDescription = null,
            modifier = Modifier.size(16.dp)
        )
    }
}

/** Scrolls to [index] in the middle. From far away it fades, jumps close and glides the rest. */
private suspend fun LazyListState.glideTo(index: Int, alpha: Animatable<Float, *>) {
    val rowsOnScreen = layoutInfo.visibleItemsInfo.size
    val offset = -layoutInfo.viewportSize.height / 2
    if (abs(index - firstVisibleItemIndex) > rowsOnScreen) {
        val before = if (index > firstVisibleItemIndex) -rowsOnScreen / 2 else rowsOnScreen / 2
        alpha.animateTo(0f, tween(FADE_OUT_MS))
        scrollToItem((index + before).coerceAtLeast(0), offset)
        alpha.animateTo(1f, tween(FADE_IN_MS))
    }
    animateScrollToItem(index, offset)
}
