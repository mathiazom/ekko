package no.oterbust.ekko.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.ZoneId
import kotlin.time.toJavaInstant
import no.oterbust.ekko.R
import no.oterbust.ekko.backup.BackupNowState
import no.oterbust.ekko.data.BackupOverdue
import no.oterbust.ekko.model.dayMonthText
import no.oterbust.ekko.model.weekdayText
import no.oterbust.ekko.ui.theme.amberColors

/** Nothing while backups are fine; else a pill with the number of days that opens more. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupHint(
    overdue: BackupOverdue?,
    run: BackupNowState,
    onBackUpNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    // A hint that clears takes its sheet with it, so the next one doesn't open by itself.
    LaunchedEffect(overdue == null) {
        if (overdue == null) isOpen = false
    }
    if (overdue == null) return

    val title = stringResource(R.string.backup_overdue_title)
    Button(
        onClick = { isOpen = true },
        colors = ButtonDefaults.buttonColors(
            containerColor = amberColors.container,
            contentColor = amberColors.content
        ),
        contentPadding = PaddingValues(start = 10.dp, end = 12.dp),
        modifier = modifier
    ) {
        Icon(painterResource(R.drawable.ic_cloud_off), contentDescription = title)
        Text(
            text = pluralStringResource(R.plurals.backup_overdue_days, overdue.days, overdue.days),
            modifier = Modifier.padding(start = 6.dp)
        )
    }
    if (!isOpen) return

    val since = overdue.lastSuccess.toJavaInstant().atZone(ZoneId.systemDefault()).toLocalDate()
    ModalBottomSheet(
        onDismissRequest = { isOpen = false },
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
        )
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(
                    R.string.backup_overdue_since,
                    // No-break spaces: the date moves to the next line as a whole.
                    "${since.weekdayText()} ${since.dayMonthText()}".replace(' ', '\u00A0')
                )
            )
            Text(
                text = stringResource(R.string.backup_overdue_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (run == BackupNowState.WAITING) {
                Text(
                    text = stringResource(R.string.backup_waiting),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            // Stays open: the button shows the run, and success takes the whole hint away.
            // Enabled while waiting, since the wait for another attempt can be hours.
            Button(
                onClick = onBackUpNow,
                enabled = run != BackupNowState.RUNNING,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    stringResource(
                        if (run == BackupNowState.RUNNING) {
                            R.string.backup_running
                        } else {
                            R.string.backup_now
                        }
                    )
                )
            }
        }
    }
}
