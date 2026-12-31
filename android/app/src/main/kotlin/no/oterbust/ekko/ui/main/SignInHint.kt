package no.oterbust.ekko.ui.main

import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import no.oterbust.ekko.R

/** Shown in the header while signed out. */
@Composable
fun SignInHint(onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick) { Text(stringResource(R.string.main_sign_in)) }
}
