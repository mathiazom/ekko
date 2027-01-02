package no.oterbust.ekko.ui.episodes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Month
import java.time.YearMonth
import kotlin.math.abs
import kotlinx.coroutines.delay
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
import no.oterbust.ekko.ui.PageHeader
import no.oterbust.ekko.ui.isLowWindow
import no.oterbust.ekko.ui.main.icon
import no.oterbust.ekko.ui.theme.markerOnInk

private const val FADE_OUT_MS = 140
private const val FADE_IN_MS = 220
private const val FLASH_HOLD_MS = 560L
private const val FLASH_FADE_MS = 840

/** Every episode by month; tapping one plays it (docs/product.md#playing-from-the-list-tentative). */
@Composable
fun EpisodeListScreen(
    state: EpisodeListUiState?,
    onBack: () -> Unit,
    onPlay: (String) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenBackup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val header = @Composable {
        PageHeader(stringResource(R.string.list_title), onBack) {
            FilledTonalIconButton(onClick = onOpenBackup) {
                Icon(
                    painterResource(R.drawable.ic_cloud),
                    contentDescription = stringResource(R.string.backup_title),
                    modifier = Modifier.size(20.dp)
                )
            }
            FilledTonalIconButton(
                onClick = onOpenDownloads
            ) {
                Icon(
                    painterResource(R.drawable.ic_download),
                    contentDescription = stringResource(R.string.downloads_title),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
    Surface(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.safeDrawingPadding()) {
            if (state == null) header() else Episodes(state, header, onPlay)
        }
    }
}

@Composable
private fun Episodes(
    state: EpisodeListUiState,
    header: @Composable () -> Unit,
    onPlay: (String) -> Unit
) {
    var unheardOnly by rememberSaveable { mutableStateOf(false) }
    val list = remember(state.episodes, unheardOnly) {
        ListEntries(state.episodes.filter { !unheardOnly || it.listenCount == 0 })
    }
    val listState = rememberLazyListState()
    val markerId = state.laneMarks.entries.firstOrNull { it.value == Lane.CHRONOLOGICAL }?.key
    val marker = list.item(markerId)
    var flashedId by remember { mutableStateOf<String?>(null) }

    // Once per filter: coming back after rotating keeps where the list was scrolled to.
    var placedFilter by rememberSaveable { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(unheardOnly, list.entries.isEmpty()) {
        if (placedFilter == unheardOnly || list.entries.isEmpty()) return@LaunchedEffect
        val height = snapshotFlow { listState.layoutInfo.viewportSize.height }.first { it > 0 }
        listState.scrollToItem(list.indexOf(state.currentId) ?: 0, -height / 2)
        placedFilter = unheardOnly
    }

    val controls = @Composable {
        header()
        Filters(
            unheardOnly = unheardOnly,
            unheardCount = state.episodes.count { it.listenCount == 0 },
            onFilter = { unheardOnly = it }
        )
        MonthNavigation(list, listState, marker, isPlaced = placedFilter != null)
    }
    val episodes: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier = modifier) {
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
                                isFlashing = entry.item.id == flashedId,
                                onFlashed = { flashedId = null },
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
                    isPlaced = placedFilter == unheardOnly,
                    onJump = { flashedId = marker.id },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp)
                )
            }
        }
    }

    if (isLowWindow()) {
        Row {
            Column(modifier = Modifier.weight(1f)) { controls() }
            VerticalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            episodes(Modifier.weight(1f).fillMaxSize())
        }
    } else {
        Column {
            controls()
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            episodes(Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun Filters(unheardOnly: Boolean, unheardCount: Int, onFilter: (Boolean) -> Unit) {
    val colors = FilterChipDefaults.filterChipColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.primary,
        selectedLeadingIconColor = MaterialTheme.colorScheme.primary
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 4.dp)
    ) {
        FilterChip(
            selected = !unheardOnly,
            onClick = { onFilter(false) },
            label = { Text(stringResource(R.string.list_filter_all)) },
            shape = CircleShape,
            border = null,
            colors = colors
        )
        FilterChip(
            selected = unheardOnly,
            onClick = { onFilter(true) },
            label = { Text(stringResource(R.string.list_filter_unheard, unheardCount)) },
            leadingIcon = {
                Icon(
                    painterResource(Lane.UNHEARD.icon()),
                    contentDescription = null,
                    // Material gives a leading icon 8 dp less than the label gets at the other end.
                    modifier = Modifier.padding(start = 8.dp).size(14.dp)
                )
            },
            shape = CircleShape,
            border = null,
            colors = colors
        )
    }
}

/** A row of years and one of months, which follow the list and move it. */
@Composable
private fun MonthNavigation(
    list: ListEntries,
    listState: LazyListState,
    marker: EpisodeListItem?,
    /** Whether the list has been scrolled to where it opens. */
    isPlaced: Boolean
) {
    val shownMonth by remember(list) {
        derivedStateOf { list.entries.getOrNull(listState.firstVisibleItemIndex)?.month }
    }
    val month = shownMonth ?: return
    val markerMonth = marker?.let { YearMonth.from(it.airDate) }
    val scope = rememberCoroutineScope()
    fun scrollTo(index: Int?) {
        if (index != null) scope.launch { listState.scrollToItem(index) }
    }

    // Until the list is placed the month is the top one, so the rows only take up their space.
    // The key makes their scroll states anew then, to start where they belong without a glide.
    key(isPlaced) {
        Column(modifier = Modifier.alpha(if (isPlaced) 1f else 0f)) {
            val firstYearIndex = (list.years.indexOf(month.year) - 2).coerceAtLeast(0)
            val yearState = rememberLazyListState(firstYearIndex)
            LaunchedEffect(yearState, month.year) { yearState.animateScrollToItem(firstYearIndex) }
            LazyRow(
                state = yearState,
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
            ) {
                items(list.years) { year ->
                    NavButton(
                        text = year.toString(),
                        isSelected = year == month.year,
                        hasMarker = year == markerMonth?.year,
                        onClick = { scrollTo(list.indexOfYear(year)) }
                    )
                }
            }

            val firstMonthIndex = (month.monthValue - 3).coerceAtLeast(0)
            val monthState = rememberLazyListState(firstMonthIndex)
            LaunchedEffect(monthState, month.month) {
                monthState.animateScrollToItem(firstMonthIndex)
            }
            LazyRow(
                state = monthState,
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
            ) {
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
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .alpha(if (isEnabled) 1f else 0.3f)
            .height(34.dp)
            .background(if (isSelected) colors.inverseSurface else Color.Transparent, CircleShape)
            .clickable(enabled = isEnabled, onClick = onClick)
            .semantics {
                selected = isSelected
                if (hasMarker) contentDescription = markerDescription
            }
            .padding(horizontal = 11.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
            color = if (isSelected) colors.inverseOnSurface else colors.onSurfaceVariant
        )
        if (hasMarker) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (isSelected) 4.dp else 2.dp)
                    .size(5.dp)
                    .background(if (isSelected) markerOnInk else colors.primary, CircleShape)
            )
        }
    }
}

@Composable
private fun MonthHeading(month: YearMonth) {
    Text(
        text = month.monthYearText(),
        style = MaterialTheme.typography.titleLarge.copy(fontSize = 15.sp, lineHeight = 18.sp),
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
    isFlashing: Boolean,
    onFlashed: () -> Unit,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val flash = remember { Animatable(0f) }
    LaunchedEffect(isFlashing) {
        if (!isFlashing) return@LaunchedEffect
        flash.snapTo(1f)
        delay(FLASH_HOLD_MS)
        flash.animateTo(0f, tween(FLASH_FADE_MS))
        onFlashed()
    }
    // The flash and the touch highlight cover the same area: both come before the padding.
    Column(
        modifier = Modifier
            .clickable(onClick = onClick)
            .background(colors.primaryContainer.copy(alpha = flash.value))
            .padding(horizontal = 20.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp)
                .padding(vertical = 8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.airDate.dayMonthText(),
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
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
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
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
                    painterResource(R.drawable.ic_download_done),
                    contentDescription = stringResource(R.string.list_downloaded),
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        HorizontalDivider(color = colors.surfaceContainer)
    }
}

/** Shown while the chronological marker is out of sight (docs/ux.md). */
@Composable
private fun JumpToMarker(
    marker: EpisodeListItem,
    markerIndex: Int,
    listState: LazyListState,
    alpha: Animatable<Float, *>,
    /** Whether the list has been scrolled to where it opens. */
    isPlaced: Boolean,
    onJump: () -> Unit,
    modifier: Modifier = Modifier
) {
    // False also before the first layout, when no row is visible yet.
    val isMarkerOffScreen by remember(markerIndex) {
        derivedStateOf {
            val visibleRows = listState.layoutInfo.visibleItemsInfo
            visibleRows.isNotEmpty() && visibleRows.none { it.index == markerIndex }
        }
    }
    val isAbove by remember(markerIndex) {
        derivedStateOf { markerIndex < listState.firstVisibleItemIndex }
    }
    // Outside the pill, which goes away during the glide: the glide must carry on.
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val description = stringResource(R.string.list_jump, marker.airDate.dateText())

    AnimatedVisibility(
        visible = isPlaced && isMarkerOffScreen,
        enter = fadeIn() + slideInVertically { it / 4 },
        exit = fadeOut() + slideOutVertically { it / 4 },
        modifier = modifier
    ) {
        Surface(
            onClick = {
                onJump()
                scope.launch { listState.glideTo(markerIndex, alpha) }
            },
            shape = CircleShape,
            color = colors.primaryContainer,
            contentColor = colors.primary,
            shadowElevation = 6.dp,
            modifier = Modifier.semantics { contentDescription = description }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.height(44.dp).padding(start = 12.dp, end = 16.dp)
            ) {
                Icon(
                    painterResource(Lane.CHRONOLOGICAL.icon()),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = marker.airDate.dateText(),
                    style = MaterialTheme.typography.labelLarge
                )
                Icon(
                    painterResource(
                        if (isAbove) R.drawable.ic_arrow_up else R.drawable.ic_arrow_down
                    ),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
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
