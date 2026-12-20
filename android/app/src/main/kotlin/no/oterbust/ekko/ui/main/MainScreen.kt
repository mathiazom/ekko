package no.oterbust.ekko.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import no.oterbust.ekko.R
import no.oterbust.ekko.playback.PlaybackUiState

@Composable
fun MainScreen(
    state: PlaybackUiState,
    onPlayPause: () -> Unit,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit
) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = "${formatTime(
                    state.positionMs
                )} / ${state.durationMs?.let(::formatTime) ?: "–"}",
                style = MaterialTheme.typography.displaySmall
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Button(onClick = onSeekBack, enabled = state.isConnected) {
                    Text(stringResource(R.string.main_seek_back))
                }
                Button(onClick = onPlayPause, enabled = state.isConnected) {
                    Text(
                        stringResource(
                            if (state.isPlaying) R.string.main_pause else R.string.main_play
                        )
                    )
                }
                Button(onClick = onSeekForward, enabled = state.isConnected) {
                    Text(stringResource(R.string.main_seek_forward))
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}
