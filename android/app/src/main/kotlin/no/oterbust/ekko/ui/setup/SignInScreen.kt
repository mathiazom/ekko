package no.oterbust.ekko.ui.setup

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import no.oterbust.ekko.R
import no.oterbust.ekko.data.SignInResult

/** The first step of the first launch, and where to go when the login has expired. */
@Composable
fun SignInScreen(
    state: SignInUiState,
    onSignIn: (address: String, username: String, password: String) -> Unit,
    /** Null during the first launch, where there is nothing to go back to. */
    onClose: (() -> Unit)? = null
) {
    // Starts over when the stored address has been read.
    val address = rememberSaveable(state.address, saver = TextFieldState.Saver) {
        TextFieldState(state.address)
    }
    val username = rememberTextFieldState()
    // Not rememberTextFieldState, which would write the password into the saved instance state.
    val password = remember { TextFieldState() }

    SetupPage(title = stringResource(R.string.sign_in_title)) {
        SignInField(
            state = address,
            label = stringResource(R.string.sign_in_address),
            keyboardType = KeyboardType.Uri
        )
        SignInField(
            state = username,
            label = stringResource(R.string.sign_in_username),
            modifier = Modifier.semantics { contentType = ContentType.Username }
        )
        OutlinedSecureTextField(
            state = password,
            label = { Text(stringResource(R.string.sign_in_password)) },
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentType = ContentType.Password }
        )
        state.failure?.let {
            Text(text = stringResource(it.messageRes()), color = MaterialTheme.colorScheme.error)
        }
        Button(
            onClick = {
                onSignIn(
                    address.text.toString(),
                    username.text.toString(),
                    password.text.toString()
                )
            },
            enabled = !state.busy &&
                address.text.isNotBlank() &&
                username.text.isNotBlank() &&
                password.text.isNotEmpty(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.sign_in_confirm))
        }
        onClose?.let {
            TextButton(onClick = it, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.sign_in_close))
            }
        }
    }
}

@Composable
private fun SignInField(
    state: TextFieldState,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    OutlinedTextField(
        state = state,
        label = { Text(label) },
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            autoCorrectEnabled = false
        ),
        modifier = modifier.fillMaxWidth()
    )
}

private fun SignInResult.messageRes() = when (this) {
    SignInResult.REJECTED -> R.string.sign_in_rejected
    SignInResult.NEEDS_UPDATE -> R.string.sign_in_needs_update
    else -> R.string.sign_in_unreachable
}
