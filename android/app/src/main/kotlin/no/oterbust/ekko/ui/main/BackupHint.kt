package no.oterbust.ekko.ui.main

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import no.oterbust.ekko.R
import no.oterbust.ekko.ui.theme.amberColors

/** Nothing while backups are fine; else a pill with the number of days that opens more. */
@Composable
fun BackupHint(overdueDays: Int?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    if (overdueDays == null) return

    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = amberColors.container,
            contentColor = amberColors.content
        ),
        contentPadding = PaddingValues(start = 10.dp, end = 12.dp),
        modifier = modifier
    ) {
        Icon(
            painterResource(R.drawable.ic_cloud_off),
            contentDescription = stringResource(R.string.backup_overdue_title)
        )
        Text(
            text = pluralStringResource(R.plurals.backup_overdue_days, overdueDays, overdueDays),
            modifier = Modifier.padding(start = 6.dp)
        )
    }
}
