package no.oterbust.ekko.ui.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import no.oterbust.ekko.data.LaneRepository
import no.oterbust.ekko.download.DownloadRepository
import no.oterbust.ekko.download.StoredDownload
import no.oterbust.ekko.model.DownloadGroups
import no.oterbust.ekko.model.DownloadWarning

private const val SUBSCRIPTION_GRACE_MS = 5_000L

data class DownloadsUiState(
    val groups: DownloadGroups,
    /** Every download there is, by episode id. */
    val downloads: Map<String, StoredDownload>,
    val waitingForWifi: Boolean,
    /** Percent done of those under way, by episode id. */
    val progress: Map<String, Float>,
    val warning: DownloadWarning?
)

@HiltViewModel
class DownloadsViewModel @Inject constructor(
    private val lanes: LaneRepository,
    private val repository: DownloadRepository
) : ViewModel() {
    /** Null until read. */
    val state: StateFlow<DownloadsUiState?> = combine(
        lanes.downloadGroups,
        repository.snapshot,
        repository.progress,
        repository.warning
    ) { groups, snapshot, progress, warning ->
        DownloadsUiState(
            groups,
            snapshot.stored.associateBy { it.episodeId },
            snapshot.waitingForWifi,
            progress,
            warning
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_GRACE_MS), null)

    fun addExtras(count: Int) {
        viewModelScope.launch { lanes.addExtras(count) }
    }

    fun removeExtras() {
        viewModelScope.launch { lanes.removeExtras() }
    }

    fun downloadOverMobileData() = repository.downloadOverMobileData()

    fun retryFailed() {
        viewModelScope.launch { repository.retryFailed() }
    }
}
