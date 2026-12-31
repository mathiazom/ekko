package no.oterbust.ekko.ui.setup

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import no.oterbust.ekko.data.EpisodeRepository
import no.oterbust.ekko.data.LaneRepository
import no.oterbust.ekko.model.EpisodeListItem
import no.oterbust.ekko.model.SeedNumbers
import no.oterbust.ekko.model.firstAiredFrom
import no.oterbust.ekko.model.seedNumbers

private const val SUBSCRIPTION_GRACE_MS = 5_000L

/** A chosen date, and the episode it stands for. */
data class DateChoice(val date: LocalDate? = null, val episode: EpisodeListItem? = null)

data class HistoryUiState(
    /** There are episodes to choose among. */
    val ready: Boolean = false,
    /** There are none, and fetching them failed. */
    val loadFailed: Boolean = false,
    val marker: DateChoice = DateChoice(),
    val firstUnheard: DateChoice = DateChoice(),
    /** Null until both dates are chosen and there is an episode for the marker. */
    val numbers: SeedNumbers? = null
)

@HiltViewModel
class HistoryViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val episodes: EpisodeRepository,
    private val lanes: LaneRepository
) : ViewModel() {
    // Saved state, so that the choices survive the process being killed.
    private val markerDate =
        savedStateHandle.getMutableStateFlow<LocalDate?>("markerDate", null)
    private val firstUnheardDate =
        savedStateHandle.getMutableStateFlow<LocalDate?>("firstUnheardDate", null)

    fun setMarkerDate(date: LocalDate) {
        markerDate.value = date
    }

    fun setFirstUnheardDate(date: LocalDate) {
        firstUnheardDate.value = date
    }

    private val loadFailed = MutableStateFlow(false)

    val state: StateFlow<HistoryUiState> = combine(
        episodes.episodeList,
        loadFailed,
        markerDate,
        firstUnheardDate
    ) { list, failed, marker, firstUnheard ->
        HistoryUiState(
            ready = list.isNotEmpty(),
            loadFailed = failed && list.isEmpty(),
            marker = choice(marker, list),
            firstUnheard = choice(firstUnheard, list),
            numbers = if (marker != null && firstUnheard != null) {
                seedNumbers(marker, firstUnheard, list)
            } else {
                null
            }
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(SUBSCRIPTION_GRACE_MS),
        HistoryUiState()
    )

    init {
        load()
    }

    fun load() {
        loadFailed.value = false
        viewModelScope.launch { loadFailed.value = episodes.refresh().isFailure }
    }

    /** Stores the marker and the history, which ends the first launch. */
    fun confirm() {
        val numbers = state.value.numbers ?: return
        viewModelScope.launch {
            lanes.setMarkerAndSeedHistory(numbers.marker, numbers.firstUnheard)
        }
    }

    private fun choice(date: LocalDate?, list: List<EpisodeListItem>) =
        DateChoice(date, date?.let { firstAiredFrom(it, list) })
}
