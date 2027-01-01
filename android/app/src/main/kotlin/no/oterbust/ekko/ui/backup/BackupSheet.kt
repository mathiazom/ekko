package no.oterbust.ekko.ui.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.time.toJavaInstant
import no.oterbust.ekko.R
import no.oterbust.ekko.backup.BackupRunState
import no.oterbust.ekko.model.dayMonthText
import no.oterbust.ekko.model.weekdayText

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")

private fun Instant.local() = toJavaInstant().atZone(ZoneId.systemDefault())

/** When the server last had everything, and a button to see to it now. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupSheet(
    onSignIn: () -> Unit,
    onDismiss: () -> Unit,
    viewModel: BackupViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
        )
    ) {
        state?.let {
            BackupContent(
                state = it,
                onBackUpNow = viewModel::backUpNow,
                onSignIn = {
                    onDismiss()
                    onSignIn()
                }
            )
        }
    }
}

@Composable
private fun BackupContent(state: BackupUiState, onBackUpNow: () -> Unit, onSignIn: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Text(
            text = stringResource(R.string.backup_title),
            style = MaterialTheme.typography.titleLarge
        )
        Text(stringResource(R.string.backup_last, lastSuccessText(state.lastSucceededAt)))
        if (state.overdueDays != null) {
            Text(
                text = stringResource(R.string.backup_overdue_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (state.signedOut) {
            Button(onClick = onSignIn, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.main_sign_in))
            }
            return@Column
        }
        RunText(state.run)
        // Enabled while waiting, since the wait for another attempt can be hours.
        val isRunning = state.run == BackupRunState.Running
        Button(onClick = onBackUpNow, enabled = !isRunning, modifier = Modifier.fillMaxWidth()) {
            Text(
                stringResource(if (isRunning) R.string.backup_running else R.string.backup_now)
            )
        }
    }
}

@Composable
private fun RunText(run: BackupRunState) {
    val text = when (run) {
        BackupRunState.Idle, BackupRunState.Running -> return

        BackupRunState.WaitingForNetwork -> stringResource(R.string.backup_waiting)

        // The time is the earliest possible: no network or a busy system makes it later.
        is BackupRunState.Retrying -> if (run.at > Clock.System.now()) {
            stringResource(R.string.backup_retrying, run.at.local().format(timeFormat))
        } else {
            stringResource(R.string.backup_retrying_soon)
        }

        BackupRunState.Failed -> stringResource(R.string.backup_failed)
    }
    Text(text = text, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun lastSuccessText(lastSuccess: Instant?): String {
    if (lastSuccess == null) return stringResource(R.string.backup_never)
    val moment = lastSuccess.local()
    val date = moment.toLocalDate()
    val day = if (date == LocalDate.now()) {
        stringResource(R.string.backup_today)
    } else {
        "${date.weekdayText()} ${date.dayMonthText()}"
    }
    // No-break spaces: the date and time move to the next line as a whole.
    return stringResource(R.string.backup_day_time, day, moment.format(timeFormat))
        .replace(' ', '\u00A0')
}
