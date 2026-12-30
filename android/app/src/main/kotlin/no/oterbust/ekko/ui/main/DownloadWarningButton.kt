package no.oterbust.ekko.ui.main

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import no.oterbust.ekko.R
import no.oterbust.ekko.model.DownloadWarning
import no.oterbust.ekko.model.fewLeftLimit

internal data class WarningColors(val content: Color, val container: Color)

// From the prototype; the theme doesn't have them yet (slice 11).
internal val amberColors = WarningColors(Color(0xFFE8B062), Color(0xFF3B2E1F))
private val redColors = WarningColors(Color(0xFFE07A5F), Color(0xFF3E2620))

/** Nothing while downloads are fine; else an icon that opens what can be done. */
@Composable
fun DownloadWarningButton(
    warning: DownloadWarning?,
    onDownloadOverMobileData: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    // A warning that clears takes its dialog with it, so the next one doesn't open by itself.
    LaunchedEffect(warning == null) {
        if (warning == null) isOpen = false
    }
    if (warning == null) return

    val failed = warning == DownloadWarning.FAILED
    val colors = if (failed) redColors else amberColors
    val title = stringResource(
        if (failed) R.string.download_failed_title else R.string.download_few_title
    )

    BadgedBox(
        modifier = modifier,
        badge = {
            Badge(containerColor = colors.content, contentColor = colors.container) { Text("!") }
        }
    ) {
        FilledIconButton(
            onClick = { isOpen = true },
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = colors.container,
                contentColor = colors.content
            )
        ) {
            Icon(painterResource(R.drawable.ic_download), contentDescription = title)
        }
    }
    if (isOpen) {
        AlertDialog(
            onDismissRequest = { isOpen = false },
            title = { Text(title) },
            text = {
                Text(
                    if (failed) {
                        stringResource(R.string.download_failed_text)
                    } else {
                        stringResource(R.string.download_few_text, fewLeftLimit.inWholeHours)
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (failed) onRetry() else onDownloadOverMobileData()
                        isOpen = false
                    }
                ) {
                    Text(
                        stringResource(
                            if (failed) R.string.download_retry else R.string.download_over_mobile
                        )
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { isOpen = false }) {
                    Text(stringResource(R.string.download_close))
                }
            }
        )
    }
}
