package no.oterbust.ekko.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import no.oterbust.ekko.R
import no.oterbust.ekko.data.AuthRepository
import no.oterbust.ekko.data.EpisodeRepository
import no.oterbust.ekko.data.SignInResult
import no.oterbust.ekko.data.settings.ServerSettings

// Stands in for the first-launch flow (slice 10), which replaces this whole file.

private const val SUBSCRIPTION_GRACE_MS = 5_000L

data class ConnectUiState(
    val visible: Boolean = false,
    /** The address already in use, to start the field with. */
    val address: String = "",
    val busy: Boolean = false,
    val failure: SignInResult? = null
)

private data class Attempt(val busy: Boolean = false, val failure: SignInResult? = null)

@HiltViewModel
class ConnectViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val episodes: EpisodeRepository,
    settings: ServerSettings
) : ViewModel() {
    /** What the user chose: opened or dismissed. Null shows the dialog when signed out. */
    private val chosen = MutableStateFlow<Boolean?>(null)

    private val attempt = MutableStateFlow(Attempt())

    val state: StateFlow<ConnectUiState> =
        combine(auth.signedIn, settings.address, chosen, attempt) { signedIn, address, open, last ->
            ConnectUiState(open ?: !signedIn, address, last.busy, last.failure)
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(SUBSCRIPTION_GRACE_MS),
            ConnectUiState()
        )

    fun open() {
        chosen.value = true
    }

    fun dismiss() {
        chosen.value = false
        attempt.value = Attempt()
    }

    fun connect(address: String, username: String, password: String) {
        attempt.value = Attempt(busy = true)
        viewModelScope.launch {
            val result = auth.signIn(address.trim(), username.trim(), password)
            if (result == SignInResult.SIGNED_IN) {
                chosen.value = null
                attempt.value = Attempt()
                episodes.refresh()
            } else {
                attempt.value = Attempt(failure = result)
            }
        }
    }
}

@Composable
fun ConnectDialog(
    state: ConnectUiState,
    onConnect: (address: String, username: String, password: String) -> Unit,
    onDismiss: () -> Unit
) {
    if (!state.visible) return
    var address by rememberSaveable(state.address) { mutableStateOf(state.address) }
    var username by rememberSaveable { mutableStateOf("") }
    // Not saveable: that would write the password into the saved instance state.
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        // The keyboard moves the dialog, so a tap meant for a field can land outside and lose
        // what was typed.
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.connect_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                ConnectField(
                    value = address,
                    onValueChange = { address = it },
                    label = stringResource(R.string.connect_address),
                    keyboardType = KeyboardType.Uri
                )
                ConnectField(
                    value = username,
                    onValueChange = { username = it },
                    label = stringResource(R.string.connect_username),
                    modifier = Modifier.semantics { contentType = ContentType.Username }
                )
                ConnectField(
                    value = password,
                    onValueChange = { password = it },
                    label = stringResource(R.string.connect_password),
                    keyboardType = KeyboardType.Password,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.semantics { contentType = ContentType.Password }
                )
                state.failure?.let {
                    Text(
                        text = stringResource(it.messageRes()),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConnect(address, username, password) },
                enabled = !state.busy &&
                    address.isNotBlank() &&
                    username.isNotBlank() &&
                    password.isNotEmpty()
            ) {
                Text(stringResource(R.string.connect_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.connect_dismiss)) }
        }
    )
}

@Composable
private fun ConnectField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            autoCorrectEnabled = false
        ),
        visualTransformation = visualTransformation,
        modifier = modifier
    )
}

private fun SignInResult.messageRes() = when (this) {
    SignInResult.REJECTED -> R.string.connect_rejected
    SignInResult.NEEDS_UPDATE -> R.string.connect_needs_update
    else -> R.string.connect_unreachable
}
