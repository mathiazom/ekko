package no.oterbust.ekko.ui.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import no.oterbust.ekko.data.AuthRepository
import no.oterbust.ekko.data.LaneRepository
import no.oterbust.ekko.model.SetupStep
import no.oterbust.ekko.model.setupStep

private const val SUBSCRIPTION_GRACE_MS = 5_000L

/** Decides between the first-launch steps and the app itself. */
@HiltViewModel
class SetupViewModel @Inject constructor(auth: AuthRepository, lanes: LaneRepository) :
    ViewModel() {
    // Not combine: signing in restores a backup first, so markerChosen is read anew for each
    // login, never pairing one from before the restore with it.
    @OptIn(ExperimentalCoroutinesApi::class)
    val step: StateFlow<SetupStep> = auth.signedIn
        .flatMapLatest { signedIn ->
            lanes.markerChosen.map { markerChosen -> setupStep(markerChosen, signedIn) }
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(SUBSCRIPTION_GRACE_MS),
            SetupStep.LOADING
        )
}
