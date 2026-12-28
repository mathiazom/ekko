package no.oterbust.ekko.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import no.oterbust.ekko.R
import no.oterbust.ekko.data.LaneRepository

// Stands in for the first-launch flow (slice 10), which replaces this whole file.

enum class SeedDialogState { CLOSED, OPEN, MARKER_NOT_FOUND }

@HiltViewModel
class SeedHistoryViewModel @Inject constructor(private val lanes: LaneRepository) : ViewModel() {
    private val mutableState = MutableStateFlow(SeedDialogState.CLOSED)
    val state: StateFlow<SeedDialogState> = mutableState.asStateFlow()

    fun open() {
        mutableState.value = SeedDialogState.OPEN
    }

    fun dismiss() {
        mutableState.value = SeedDialogState.CLOSED
    }

    fun confirm(marker: Int, firstUnheard: Int) {
        viewModelScope.launch {
            val markerSet = lanes.setMarkerAndSeedHistory(marker, firstUnheard)
            mutableState.value =
                if (markerSet) SeedDialogState.CLOSED else SeedDialogState.MARKER_NOT_FOUND
        }
    }
}

@Composable
fun SeedHistoryDialog(
    state: SeedDialogState,
    onConfirm: (marker: Int, firstUnheard: Int) -> Unit,
    onDismiss: () -> Unit
) {
    if (state == SeedDialogState.CLOSED) return
    var markerText by rememberSaveable { mutableStateOf("") }
    var firstUnheardText by rememberSaveable { mutableStateOf("") }
    val marker = markerText.toIntOrNull()
    val firstUnheard = firstUnheardText.toIntOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.seed_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(
                    value = markerText,
                    onValueChange = { markerText = it },
                    label = stringResource(R.string.seed_marker),
                    error = stringResource(R.string.seed_marker_not_found)
                        .takeIf { state == SeedDialogState.MARKER_NOT_FOUND }
                )
                NumberField(
                    value = firstUnheardText,
                    onValueChange = { firstUnheardText = it },
                    label = stringResource(R.string.seed_first_unheard)
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(checkNotNull(marker), checkNotNull(firstUnheard)) },
                enabled = marker != null && firstUnheard != null
            ) {
                Text(stringResource(R.string.seed_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.seed_cancel)) }
        }
    )
}

@Composable
private fun NumberField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    error: String? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
    )
}
