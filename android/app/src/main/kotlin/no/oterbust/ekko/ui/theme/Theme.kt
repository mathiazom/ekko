package no.oterbust.ekko.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

/** Dark only, whatever the phone is set to (docs/ux.md). */
@Composable
fun EkkoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ekkoColorScheme,
        typography = ekkoTypography,
        content = content
    )
}
