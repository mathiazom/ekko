package no.oterbust.ekko.ui.downloads

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import no.oterbust.ekko.R
import no.oterbust.ekko.model.DownloadGroups
import no.oterbust.ekko.model.DownloadStatus
import no.oterbust.ekko.model.DownloadWarning
import no.oterbust.ekko.model.Episode
import no.oterbust.ekko.model.dateText
import no.oterbust.ekko.model.fewLeftLimit
import no.oterbust.ekko.playback.nameRes
import no.oterbust.ekko.ui.theme.WarningColors
import no.oterbust.ekko.ui.theme.amberColors
import no.oterbust.ekko.ui.theme.redColors

private val extraSteps = listOf(5, 10, 20)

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
                    text = stringResource(R.string.downloads_title),
                    style = MaterialTheme.typography.headlineSmall
                )
            }
            if (state == null) return@Column
            LazyColumn(
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item { WarningCard(state, onDownloadOverMobileData, onRetry) }
                item { OnPhoneCard(state) }
                item { SectionTitle(stringResource(R.string.downloads_offline)) }
                item { ExtrasCard(state.groups, onAddExtras, onRemoveExtras) }
                state.groups.lanes.forEach { (lane, episodes) ->
                    group(lane.nameRes(), episodes, state)
                }
                group(R.string.downloads_extras, state.groups.extras, state)
            }
        }
    }
}

private fun LazyListScope.group(titleRes: Int, episodes: List<Episode>, state: DownloadsUiState) {
    if (episodes.isEmpty()) return
    item { SectionTitle(stringResource(titleRes)) }
    items(episodes, key = { it.id }) { EpisodeRow(it, state) }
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
private fun MessageCard(
    title: String,
    text: String,
    action: String,
    onAction: () -> Unit,
    colors: WarningColors? = null
) {
    Card(
        colors = colors?.let { CardDefaults.cardColors(containerColor = it.container) }
            ?: CardDefaults.cardColors(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors?.content ?: MaterialTheme.colorScheme.onSurface
            )
            Text(text = text, style = MaterialTheme.typography.bodyMedium)
            FilledTonalButton(onClick = onAction) { Text(action) }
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
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = "${downloaded.size}", style = MaterialTheme.typography.displaySmall)
            Text(
                text = pluralStringResource(R.plurals.downloads_on_phone, downloaded.size, size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (pending > 0 && !state.waitingForWifi) {
                Text(
                    text = stringResource(R.string.downloads_fetching, pending),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun ExtrasCard(groups: DownloadGroups, onAdd: (Int) -> Unit, onRemove: () -> Unit) {
    val extraCount = groups.extraCount
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = stringResource(R.string.downloads_more),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = if (extraCount == 0) {
                    stringResource(R.string.downloads_more_text)
                } else {
                    pluralStringResource(R.plurals.downloads_extra_count, extraCount, extraCount)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                extraSteps.forEach { step ->
                    Button(onClick = {
                        onAdd(step)
                    }, enabled = groups.canAddExtras) { Text("+$step") }
                }
            }
            if (!groups.canAddExtras) {
                Text(
                    text = stringResource(R.string.downloads_nothing_more),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (extraCount > 0) {
                TextButton(onClick = onRemove) {
                    Text(stringResource(R.string.downloads_remove_extras))
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp)
    )
}

@Composable
private fun EpisodeRow(episode: Episode, state: DownloadsUiState) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = episode.airDate.dateText(), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = "#${episode.number}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        when (state.downloads[episode.id]?.status) {
            DownloadStatus.DOWNLOADED -> Icon(
                painterResource(R.drawable.ic_downloaded),
                contentDescription = stringResource(R.string.list_downloaded),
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
}
