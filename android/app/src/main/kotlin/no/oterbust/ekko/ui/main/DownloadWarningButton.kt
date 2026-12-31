package no.oterbust.ekko.ui.main

import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import no.oterbust.ekko.R
import no.oterbust.ekko.model.DownloadWarning
import no.oterbust.ekko.ui.theme.amberColors
import no.oterbust.ekko.ui.theme.redColors

/** Nothing while downloads are fine; else an icon that opens the download center. */
@Composable
fun DownloadWarningButton(
    warning: DownloadWarning?,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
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
            onClick = onOpen,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = colors.container,
                contentColor = colors.content
            )
        ) {
            Icon(painterResource(R.drawable.ic_download), contentDescription = title)
        }
    }
}
