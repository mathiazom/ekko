package no.oterbust.ekko.ui.downloads

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import no.oterbust.ekko.R
import no.oterbust.ekko.model.DownloadGroups
import no.oterbust.ekko.model.DownloadStatus
import no.oterbust.ekko.model.DownloadWarning
import no.oterbust.ekko.model.Episode
import no.oterbust.ekko.model.Lane
import no.oterbust.ekko.model.LaneDownloads
import no.oterbust.ekko.model.dateText
import no.oterbust.ekko.model.fewLeftLimit
import no.oterbust.ekko.playback.nameRes
import no.oterbust.ekko.ui.PageHeader
import no.oterbust.ekko.ui.main.icon
import no.oterbust.ekko.ui.theme.WarningColors
import no.oterbust.ekko.ui.theme.amberColors
import no.oterbust.ekko.ui.theme.redColors

private val extraSteps = listOf(5, 10, 20)
private val cardShape = RoundedCornerShape(20.dp)
private val norwegian = Locale.forLanguageTag("nb-NO")

/** What is on the phone, and fetching more before a trip (docs/product.md#downloads). */
@Composable
fun DownloadsScreen(
    state: DownloadsUiState?,
    onBack: () -> Unit,
    onAddExtras: (Int) -> Unit,
    onRemoveExtras: () -> Unit,
    onDownloadOverMobileData: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.safeDrawingPadding()) {
            PageHeader(stringResource(R.string.downloads_title), onBack)
            if (state == null) return@Column
            LazyColumn(
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp)
            ) {
                item { WarningCard(state, onDownloadOverMobileData, onRetry) }
                item { OnPhoneCard(state) }
                item { SectionTitle(stringResource(R.string.downloads_offline)) }
                item { ExtrasCard(state.groups, onAddExtras, onRemoveExtras) }
                state.groups.lanes.forEach { (lane, downloads) -> group(lane, downloads, state) }
            }
        }
    }
}

private fun LazyListScope.group(lane: Lane, downloads: LaneDownloads, state: DownloadsUiState) {
    item { GroupTitle(lane) }
    items(downloads.kept, key = { it.id }) { EpisodeRow(it, state) }
    items(downloads.extras, key = { it.id }) { EpisodeRow(it, state, extra = true) }
}

@Composable
private fun GroupTitle(lane: Lane) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(top = 22.dp, bottom = 4.dp)
    ) {
        Icon(
            painterResource(lane.icon()),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = stringResource(lane.nameRes()),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Why something is not on the phone, if there is anything to say. */
@Composable
private fun WarningCard(
    state: DownloadsUiState,
    onDownloadOverMobileData: () -> Unit,
    onRetry: () -> Unit
) {
    val queued = state.downloads.values.count { it.status == DownloadStatus.PENDING }
    when {
        state.warning == DownloadWarning.FAILED -> MessageCard(
            title = stringResource(R.string.download_failed_title),
            text = stringResource(R.string.download_failed_text),
            colors = redColors,
            action = stringResource(R.string.download_retry),
            onAction = onRetry
        )

        state.warning == DownloadWarning.FEW_LEFT -> MessageCard(
            title = stringResource(R.string.download_few_title),
            text = stringResource(R.string.download_few_text, fewLeftLimit.inWholeHours),
            colors = amberColors,
            action = stringResource(R.string.download_over_mobile),
            onAction = onDownloadOverMobileData
        )

        state.waitingForWifi && queued > 0 -> MessageCard(
            title = stringResource(R.string.downloads_waiting_title),
            text = pluralStringResource(R.plurals.downloads_queued, queued, queued),
            action = stringResource(R.string.download_over_mobile),
            onAction = onDownloadOverMobileData
        )
    }
}

@Composable
private fun DownloadCard(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(color = color, shape = cardShape, modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), content = content)
    }
}

@Composable
private fun CardTitle(text: String, color: Color = MaterialTheme.colorScheme.onSurface) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = color
    )
}

@Composable
private fun CardText(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
        color = color,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun MessageCard(
    title: String,
    text: String,
    action: String,
    onAction: () -> Unit,
    colors: WarningColors? = null
) {
    DownloadCard(
        color = colors?.container ?: MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.padding(bottom = 10.dp)
    ) {
        val titleColor = colors?.content ?: MaterialTheme.colorScheme.onSurface
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                painterResource(R.drawable.ic_download),
                contentDescription = null,
                tint = titleColor,
                modifier = Modifier.size(18.dp)
            )
            CardTitle(title, titleColor)
        }
        CardText(text)
        FilledTonalButton(onClick = onAction, modifier = Modifier.padding(top = 10.dp)) {
            Text(action)
        }
    }
}

@Composable
private fun OnPhoneCard(state: DownloadsUiState) {
    val downloaded = state.downloads.values.filter { it.status == DownloadStatus.DOWNLOADED }
    val pending = state.downloads.values.count { it.status == DownloadStatus.PENDING }
    val size = android.text.format.Formatter.formatShortFileSize(
        LocalContext.current,
        downloaded.sumOf { it.bytes }
    )
    DownloadCard {
        Text(
            text = String.format(norwegian, "%d", downloaded.size),
            style = MaterialTheme.typography.displaySmall.copy(fontSize = 34.sp)
        )
        CardText(pluralStringResource(R.plurals.downloads_on_phone, downloaded.size, size))
        if (pending > 0 && !state.waitingForWifi) {
            CardText(
                stringResource(R.string.downloads_fetching, pending),
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun ExtrasCard(groups: DownloadGroups, onAdd: (Int) -> Unit, onRemove: () -> Unit) {
    val extraCount = groups.extraCount
    DownloadCard {
        CardTitle(stringResource(R.string.downloads_more))
        CardText(
            if (extraCount == 0) {
                stringResource(R.string.downloads_more_text)
            } else {
                pluralStringResource(R.plurals.downloads_extra_count, extraCount, extraCount)
            }
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 10.dp)
        ) {
            extraSteps.forEach { step ->
                FilledTonalButton(onClick = { onAdd(step) }, enabled = groups.canAddExtras) {
                    Text("+$step")
                }
            }
            if (extraCount > 0) {
                TextButton(onClick = onRemove) {
                    Text(
                        text = stringResource(R.string.downloads_remove_extras),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (!groups.canAddExtras) CardText(stringResource(R.string.downloads_nothing_more))
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text.uppercase(norwegian),
        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.7.sp),
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 22.dp, bottom = 8.dp)
    )
}

@Composable
private fun EpisodeRow(episode: Episode, state: DownloadsUiState, extra: Boolean = false) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(vertical = 8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = episode.airDate.dateText(),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (extra) {
                    stringResource(R.string.downloads_extra_number, episode.number)
                } else {
                    "#${episode.number}"
                },
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        when (state.downloads[episode.id]?.status) {
            DownloadStatus.DOWNLOADED -> Icon(
                painterResource(R.drawable.ic_download_done),
                contentDescription = stringResource(R.string.list_downloaded),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )

            DownloadStatus.FAILED -> Text(
                text = stringResource(R.string.downloads_failed_row),
                style = MaterialTheme.typography.bodySmall,
                color = redColors.content
            )

            DownloadStatus.PENDING, null -> LinearProgressIndicator(
                progress = { (state.progress[episode.id] ?: 0f) / 100 },
                modifier = Modifier.width(56.dp)
            )
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainer)
}
