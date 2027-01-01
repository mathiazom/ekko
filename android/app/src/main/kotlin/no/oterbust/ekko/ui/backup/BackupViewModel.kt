package no.oterbust.ekko.ui.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.time.Instant
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import no.oterbust.ekko.backup.BackupRunState
import no.oterbust.ekko.backup.backUpNow
import no.oterbust.ekko.backup.backupRunState
import no.oterbust.ekko.data.AuthRepository
import no.oterbust.ekko.data.BackupRepository

private const val SUBSCRIPTION_GRACE_MS = 5_000L

data class BackupUiState(
    val lastSucceededAt: Instant?,
    /** For the hint on the main screen, else null. */
    val overdueDays: Int?,
    val run: BackupRunState,
    val signedOut: Boolean
)

/** For the backup sheet, and the hint that opens it. */
@HiltViewModel
class BackupViewModel @Inject constructor(
    backups: BackupRepository,
    auth: AuthRepository,
    private val workManager: WorkManager
) : ViewModel() {
    /** Null until read: "never backed up" must not flash by before that. */
    val state: StateFlow<BackupUiState?> = combine(
        backups.lastSucceededAt,
        backups.overdueDays,
        backupRunState(workManager),
        auth.signedIn
    ) { lastSucceededAt, overdueDays, run, signedIn ->
        BackupUiState(lastSucceededAt, overdueDays, run, !signedIn)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_GRACE_MS), null)

    fun backUpNow() = backUpNow(workManager)
}
