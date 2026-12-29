package no.oterbust.ekko.playback

import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How long a rewind can be seen and undone. */
val rewindNoticeDuration = 10.seconds

/** A jump back made on resume: [from] is where playback had stopped. */
data class Rewind(val from: Duration, val to: Duration)

/**
 * The latest rewind, shared in-process: [PlaybackTracker] in the playback service shows and
 * clears it, and the screen reads it.
 */
@Singleton
class RewindNotice @Inject constructor() {
    private val _rewind = MutableStateFlow<Rewind?>(null)
    val rewind: StateFlow<Rewind?> = _rewind.asStateFlow()

    fun show(rewind: Rewind) {
        _rewind.value = rewind
    }

    fun clear() {
        _rewind.value = null
    }
}
