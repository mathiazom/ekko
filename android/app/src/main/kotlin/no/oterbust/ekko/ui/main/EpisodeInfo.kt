package no.oterbust.ekko.ui.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import no.oterbust.ekko.R
import no.oterbust.ekko.model.Episode
import no.oterbust.ekko.model.Era
import no.oterbust.ekko.model.Lane
import no.oterbust.ekko.model.LaneQueue
import no.oterbust.ekko.model.ListenHistory
import no.oterbust.ekko.model.dateText
import no.oterbust.ekko.model.monthText
import no.oterbust.ekko.model.weekdayText
import no.oterbust.ekko.ui.theme.bodyInk

private const val SUMMARY_MAX_LINES = 2
private val moreButtonGap = 6.dp

/** Date, number and the start of the description; a new episode fades in. */
@Composable
fun EpisodeSummary(
    episode: Episode,
    history: ListenHistory?,
    isLow: Boolean,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedContent(
        targetState = episode to history,
        contentKey = { (shownEpisode, _) -> shownEpisode.id },
        transitionSpec = {
            fadeIn(tween(320, delayMillis = 60)) +
                slideInVertically(tween(320, delayMillis = 60)) { it / 20 } togetherWith
                fadeOut(tween(90))
        },
        modifier = modifier.fillMaxWidth()
    ) { (shownEpisode, shownHistory) ->
        Column {
            Weekday(shownEpisode)
            // One line, however long the month is.
            Text(
                text = shownEpisode.airDate.dateText(),
                style = MaterialTheme.typography.displayMedium.copy(letterSpacing = (-0.03).sp),
                autoSize = TextAutoSize.StepBased(
                    minFontSize = 24.sp,
                    maxFontSize = if (isLow) 32.sp else 42.sp
                ),
                maxLines = 1,
                modifier = Modifier.padding(top = if (isLow) 4.dp else 8.dp)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Meta(shownEpisode, shownHistory, Modifier.weight(1f))
                if (isLow) MoreButton(R.string.main_more, onExpand, Modifier.padding(top = 4.dp))
            }
            if (!isLow) {
                // An empty Text would still take up a line above "Les mer".
                if (shownEpisode.description.isNotBlank()) {
                    Text(
                        text = shownEpisode.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = bodyInk,
                        maxLines = SUMMARY_MAX_LINES,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }
                MoreButton(R.string.main_more, onExpand, Modifier.padding(top = moreButtonGap))
            }
        }
    }
}

/** The whole description, scrolling under a compact header. */
@Composable
fun ExpandedEpisode(
    queue: LaneQueue,
    artworkUrl: String?,
    history: ListenHistory?,
    showThumbnail: Boolean,
    onSwitchLane: (Lane) -> Unit,
    onClose: () -> Unit
) {
    val episode = queue.current
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 14.dp)
        ) {
            if (showThumbnail) {
                Artwork(
                    artworkUrl,
                    Modifier.size(64.dp).clickable(onClick = onClose),
                    cornerRadius = 14
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = episode.airDate.weekdayText(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = episode.airDate.dateText(),
                    style = MaterialTheme.typography.headlineSmall,
                    autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = 24.sp),
                    maxLines = 1
                )
                Meta(episode, history)
            }
            FilledTonalIconButton(onClick = onClose) {
                Icon(
                    painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.main_less),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        HorizontalDivider()
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 28.dp)
        ) {
            LaneControl(queue, onSwitch = onSwitchLane)
            history?.let { HistoryLine(it, Modifier.padding(top = 16.dp)) }
            episode.extra?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            if (episode.description.isNotBlank()) {
                Text(
                    text = episode.description,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 15.sp,
                        lineHeight = 23.sp
                    ),
                    color = bodyInk,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            MoreButton(R.string.main_less, onClose, Modifier.padding(top = moreButtonGap))
        }
    }
}

/** The weekday, with what makes a special episode special. */
@Composable
private fun Weekday(episode: Episode) {
    val weekday = episode.airDate.weekdayText()
    Text(
        text = episode.extra?.let { "$weekday · $it" } ?: weekday,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

/** Number, era and how often it has been heard. */
@Composable
private fun Meta(episode: Episode, history: ListenHistory?, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.padding(top = 8.dp)
    ) {
        Text(text = "#${episode.number}", style = style)
        Text(
            text = stringResource(episode.era.labelRes()),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = bodyInk,
            modifier = Modifier
                .clip(RoundedCornerShape(5.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 6.dp, vertical = 1.dp)
        )
        val count = history?.count ?: 0
        if (count > 0) {
            val description = pluralStringResource(R.plurals.main_heard_times, count, count)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.clearAndSetSemantics { contentDescription = description }
            ) {
                Icon(
                    painterResource(R.drawable.ic_headphones),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = stringResource(R.string.main_heard_count, count),
                    style = style,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun HistoryLine(history: ListenHistory, modifier: Modifier = Modifier) {
    val last = history.lastFinishedAt
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
    ) {
        Icon(
            painterResource(R.drawable.ic_headphones),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp)
        )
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
}

@Composable
private fun MoreButton(textRes: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .clickable(onClick = onClick)
            .heightIn(min = 32.dp)
            .padding(top = 6.dp)
    )
}

private fun Era.labelRes() = when (this) {
    Era.RR -> R.string.era_rr
    Era.PAPAYA -> R.string.era_papaya
}
