package no.oterbust.ekko.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.getSelectedDate
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import no.oterbust.ekko.R
import no.oterbust.ekko.model.dateText

private const val FIRST_YEAR = 2006

/** The second step of the first launch: where Kronologisk starts, and what is heard. */
@Composable
fun HistoryScreen(
    state: HistoryUiState,
    onMarkerDate: (LocalDate) -> Unit,
    onFirstUnheardDate: (LocalDate) -> Unit,
    onConfirm: () -> Unit,
    onRetry: () -> Unit
) {
    when {
        state.ready -> SetupPage(title = stringResource(R.string.history_title)) {
            Text(stringResource(R.string.history_intro))
            DateField(
                label = stringResource(R.string.history_marker),
                choice = state.marker,
                noEpisodeText = stringResource(R.string.history_no_episode),
                noEpisodeIsError = true,
                onDate = onMarkerDate
            )
            DateField(
                label = stringResource(R.string.history_first_unheard),
                choice = state.firstUnheard,
                noEpisodeText = stringResource(R.string.history_all_heard),
                noEpisodeIsError = false,
                onDate = onFirstUnheardDate
            )
            Button(
                onClick = onConfirm,
                enabled = state.numbers != null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.history_confirm))
            }
        }

        // No title: it asks about fields that aren't there.
        state.loadFailed -> SetupPage {
            Text(stringResource(R.string.main_load_failed))
            Button(onClick = onRetry) { Text(stringResource(R.string.main_retry)) }
        }

        else -> LoadingPage()
    }
}

@Composable
private fun LoadingPage() {
    Surface(modifier = Modifier.fillMaxSize()) {
        Box(contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateField(
    label: String,
    choice: DateChoice,
    noEpisodeText: String,
    noEpisodeIsError: Boolean,
    onDate: (LocalDate) -> Unit
) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    // Outside the dialog, so that reopening shows what was picked.
    val pickerState = rememberDatePickerState(yearRange = FIRST_YEAR..LocalDate.now().year)

    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(text = label, style = MaterialTheme.typography.titleSmall)
        OutlinedButton(onClick = { isOpen = true }, modifier = Modifier.fillMaxWidth()) {
            Text(choice.date?.dateText() ?: stringResource(R.string.history_pick_date))
        }
        if (choice.date != null) {
            val episode = choice.episode
            Text(
                text = if (episode != null) {
                    stringResource(
                        R.string.history_episode,
                        episode.airDate.dateText(),
                        episode.number
                    )
                } else {
                    noEpisodeText
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (episode == null && noEpisodeIsError) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
    if (!isOpen) return

    DatePickerDialog(
        onDismissRequest = { isOpen = false },
        confirmButton = {
            TextButton(
                onClick = {
                    pickerState.getSelectedDate()?.let(onDate)
                    isOpen = false
                },
                enabled = pickerState.selectedDateMillis != null
            ) {
                Text(stringResource(R.string.date_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = { isOpen = false }) {
                Text(stringResource(R.string.date_cancel))
            }
        }
    ) {
        DatePicker(state = pickerState)
    }
}
