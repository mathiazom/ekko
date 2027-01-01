package no.oterbust.ekko.ui.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import no.oterbust.ekko.backup.backUpNow
import no.oterbust.ekko.data.AuthRepository
import no.oterbust.ekko.data.SignInResult
import no.oterbust.ekko.data.settings.ServerSettings

private const val SUBSCRIPTION_GRACE_MS = 5_000L

data class SignInUiState(
    /** The address already in use, to start the field with. */
    val address: String = "",
    val busy: Boolean = false,
    val failure: SignInResult? = null,
    val signedIn: Boolean = false
)

private data class Attempt(val busy: Boolean = false, val failure: SignInResult? = null)

@HiltViewModel
class SignInViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val workManager: WorkManager,
    settings: ServerSettings
) : ViewModel() {
    private val attempt = MutableStateFlow(Attempt())

    val state: StateFlow<SignInUiState> =
        combine(auth.signedIn, settings.address, attempt) { signedIn, address, last ->
            SignInUiState(address, last.busy, last.failure, signedIn)
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(SUBSCRIPTION_GRACE_MS),
            SignInUiState()
        )

    fun signIn(address: String, username: String, password: String) {
        attempt.value = Attempt(busy = true)
        viewModelScope.launch {
            val result = auth.signIn(address.trim(), username.trim(), password)
            // Right away, rather than up to a day from now.
            if (result == SignInResult.SIGNED_IN) backUpNow(workManager)
            attempt.value = Attempt(failure = result.takeIf { it != SignInResult.SIGNED_IN })
        }
    }
}
