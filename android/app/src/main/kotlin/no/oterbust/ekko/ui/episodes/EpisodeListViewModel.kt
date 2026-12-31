package no.oterbust.ekko.ui.episodes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import no.oterbust.ekko.data.EpisodeRepository
import no.oterbust.ekko.data.LaneRepository
import no.oterbust.ekko.download.DownloadRepository
import no.oterbust.ekko.model.EpisodeListItem
import no.oterbust.ekko.model.Lane

private const val SUBSCRIPTION_GRACE_MS = 5_000L

data class EpisodeListUiState(
    val episodes: List<EpisodeListItem>,
    val laneMarks: Map<String, Lane>,
    /** The episode the active lane is on. */
    val currentId: String?,
    val downloadedIds: Set<String>
)

@HiltViewModel
class EpisodeListViewModel @Inject constructor(
    episodes: EpisodeRepository,
    lanes: LaneRepository,
    downloads: DownloadRepository
) : ViewModel() {
    /** Null until read, so that the screen doesn't place the list before it has one. */
    val state: StateFlow<EpisodeListUiState?> = combine(
        episodes.episodeList,
        lanes.laneMarks,
        lanes.queue,
        downloads.downloadedIds
    ) { items, laneMarks, queue, downloadedIds ->
        EpisodeListUiState(items, laneMarks, queue?.current?.id, downloadedIds)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_GRACE_MS), null)
}
