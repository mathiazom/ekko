package no.oterbust.ekko.ui.main

import androidx.annotation.DrawableRes
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import no.oterbust.ekko.R
import no.oterbust.ekko.model.Lane
import no.oterbust.ekko.model.LaneQueue
import no.oterbust.ekko.playback.nameRes

/** The active lane with a label, and the other two as buttons (docs/ux.md). */
@Composable
fun LaneControl(
    queue: LaneQueue,
    onSwitch: (Lane) -> Unit,
    onSetUpHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        ActiveLane(queue, onReroll = { onSwitch(Lane.DETOUR) }, onSetUpHistory)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Lane.entries.filter { it != queue.lane }.forEach { lane ->
                LaneButton(lane, queue, onClick = { onSwitch(lane) })
            }
        }
    }
}

@Composable
private fun ActiveLane(queue: LaneQueue, onReroll: () -> Unit, onSetUpHistory: () -> Unit) {
    // A hidden way in to the temporary setup dialog (ui/setup/SeedHistoryDialog.kt).
    val setUp = if (queue.lane == Lane.CHRONOLOGICAL) {
        Modifier.combinedClickable(
            onClick = {},
            onLongClickLabel = stringResource(R.string.seed_title),
            onLongClick = onSetUpHistory
        )
    } else {
        Modifier
    }
    Row(
        modifier = setUp,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(
                modifier = Modifier.size(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                LaneIcon(queue.lane.icon(), tint = MaterialTheme.colorScheme.primary)
            }
        }
        Column {
            Text(
                text = stringResource(queue.lane.nameRes()),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle(queue),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (queue.lane == Lane.DETOUR) {
            val description = stringResource(R.string.lane_reroll)
            FilledTonalIconButton(
                onClick = onReroll,
                enabled = queue.detourAvailable,
                modifier = Modifier.semantics { contentDescription = description }
            ) {
                LaneIcon(R.drawable.ic_lane_detour)
            }
        }
    }
}

@Composable
private fun subtitle(queue: LaneQueue): String = when (queue.lane) {
    Lane.CHRONOLOGICAL -> stringResource(R.string.lane_chronological_subtitle)

    Lane.UNHEARD -> stringResource(R.string.lane_unheard_subtitle, queue.unheardCount)

    Lane.DETOUR ->
        queue.detourStartNumber?.let { stringResource(R.string.lane_detour_subtitle, it) }.orEmpty()
}

@Composable
private fun LaneButton(lane: Lane, queue: LaneQueue, onClick: () -> Unit) {
    if (lane == Lane.UNHEARD) {
        val description = stringResource(R.string.lane_unheard_button, queue.unheardCount)
        FilledTonalButton(
            onClick = onClick,
            enabled = queue.unheardCount > 0,
            modifier = Modifier.semantics { contentDescription = description }
        ) {
            LaneIcon(lane.icon())
            Text(text = " ${queue.unheardCount}")
        }
    } else {
        val description = stringResource(lane.nameRes())
        FilledTonalIconButton(
            onClick = onClick,
            enabled = lane != Lane.DETOUR || queue.detourAvailable,
            modifier = Modifier.semantics { contentDescription = description }
        ) {
            LaneIcon(lane.icon())
        }
    }
}

@Composable
private fun LaneIcon(@DrawableRes icon: Int, tint: Color = LocalContentColor.current) {
    // Described by the button or the label around it.
    Icon(painterResource(icon), contentDescription = null, Modifier.size(18.dp), tint = tint)
}

@DrawableRes
internal fun Lane.icon(): Int = when (this) {
    Lane.CHRONOLOGICAL -> R.drawable.ic_lane_chronological
    Lane.UNHEARD -> R.drawable.ic_lane_unheard
    Lane.DETOUR -> R.drawable.ic_lane_detour
}
