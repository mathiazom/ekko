package no.oterbust.ekko.ui.main

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun LaneControl(queue: LaneQueue, onSwitch: (Lane) -> Unit, modifier: Modifier = Modifier) {
    // Each lane's circle or button is the same element before and after a switch.
    SharedTransitionLayout(modifier = modifier) {
        AnimatedContent(
            targetState = queue,
            contentKey = { it.lane },
            transitionSpec = { fadeIn(tween(300, delayMillis = 80)) togetherWith fadeOut() }
        ) { shownQueue ->
            val shared: @Composable (Lane) -> Modifier = { lane ->
                Modifier.sharedBounds(
                    rememberSharedContentState(lane),
                    animatedVisibilityScope = this@AnimatedContent
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ActiveLane(
                    queue = shownQueue,
                    iconModifier = shared(shownQueue.lane),
                    onReroll = { onSwitch(Lane.DETOUR) }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Lane.entries.filter { it != shownQueue.lane }.forEach { lane ->
                        LaneButton(
                            lane = lane,
                            queue = shownQueue,
                            onClick = { onSwitch(lane) },
                            modifier = shared(lane)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveLane(queue: LaneQueue, iconModifier: Modifier, onReroll: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = iconModifier
        ) {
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
                modifier = Modifier
                    .padding(start = 4.dp)
                    .size(32.dp)
                    .semantics { contentDescription = description }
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
private fun LaneButton(lane: Lane, queue: LaneQueue, onClick: () -> Unit, modifier: Modifier) {
    if (lane == Lane.UNHEARD) {
        val description = stringResource(R.string.lane_unheard_button, queue.unheardCount)
        FilledTonalButton(
            onClick = onClick,
            enabled = queue.unheardCount > 0,
            modifier = modifier.semantics { contentDescription = description }
        ) {
            LaneIcon(lane.icon())
            Text(text = " ${queue.unheardCount}")
        }
    } else {
        val description = stringResource(lane.nameRes())
        FilledTonalIconButton(
            onClick = onClick,
            enabled = lane != Lane.DETOUR || queue.detourAvailable,
            modifier = modifier.semantics { contentDescription = description }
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
