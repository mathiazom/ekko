package no.oterbust.ekko.ui.playerbar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import no.oterbust.ekko.R
import no.oterbust.ekko.model.dateText
import no.oterbust.ekko.model.weekdayText
import no.oterbust.ekko.playback.nameRes
import no.oterbust.ekko.ui.main.Artwork

/** The edges of the window the bar sits against, and pads itself away from. */
internal val playerBarInsets: WindowInsets
    @Composable get() = WindowInsets.systemBars.union(WindowInsets.displayCutout)

/** What is playing, on the screens behind the main one. Tapping it goes there. */
@Composable
fun PlayerBar(
    state: PlayerBarState,
    onOpen: () -> Unit,
    onPlayPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    // No rounded corners or shadow: it must not read as a sheet to be pulled up (docs/ux.md).
    // A Surface, and not just a background, so that text and icons get the color that goes on it.
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.player_bar_open), onClick = onOpen)
    ) {
        Column(
            modifier = Modifier.windowInsetsPadding(
                playerBarInsets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            )
        ) {
            ProgressLine(state.progress)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().height(60.dp).padding(start = 16.dp, end = 8.dp)
            ) {
                Artwork(state.artworkUrl, Modifier.size(44.dp), cornerRadius = 8)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${state.airDate.weekdayText()} ${state.airDate.dateText()}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = stringResource(
                            R.string.player_bar_meta,
                            state.number,
                            stringResource(state.lane.nameRes())
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                IconButton(onClick = onPlayPause) {
                    Icon(
                        painterResource(
                            if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play
                        ),
                        contentDescription = stringResource(
                            if (state.isPlaying) R.string.main_pause else R.string.main_play
                        ),
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ProgressLine(progress: Float) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(2.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Box(
            Modifier
                .fillMaxWidth(progress)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.primary)
        )
    }
}
