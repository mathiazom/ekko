package no.oterbust.ekko.download

import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import no.oterbust.ekko.data.LaneRepository
import no.oterbust.ekko.data.ListeningRepository
import no.oterbust.ekko.model.DownloadStatus
import no.oterbust.ekko.model.DownloadWarning
import no.oterbust.ekko.model.EpisodeLength
import no.oterbust.ekko.model.downloadWarning

/** Every download there is, and whether the waiting ones wait for wifi. */
data class DownloadsSnapshot(val stored: List<StoredDownload>, val waitingForWifi: Boolean) {
    val statuses: Map<String, DownloadStatus> = stored.associate { it.episodeId to it.status }
}

/** The downloads as the screen needs them: whether to warn, and what can be done about it. */
@Singleton
class DownloadRepository @Inject constructor(
    private val lanes: LaneRepository,
    private val listening: ListeningRepository,
    private val downloads: Downloads
) {
    val snapshot: Flow<DownloadsSnapshot> = downloads.changes.conflate().map {
        DownloadsSnapshot(
            stored = downloads.stored(),
            waitingForWifi = downloads.isWaitingForWifi
        )
    }

    // Percent per download under way. Polled: DownloadManager.Listener is not told about progress.
    val progress: Flow<Map<String, Float>> = flow {
        while (true) {
            emit(downloads.progress())
            delay(1.seconds)
        }
    }.distinctUntilChanged()

    /** The episodes that can be played without network. */
    val downloadedIds: Flow<Set<String>> = snapshot
        .map { it.statuses.filterValues { status -> status == DownloadStatus.DOWNLOADED }.keys }
        .distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    val warning: Flow<DownloadWarning?> = lanes.activeLaneEpisodes
        .flatMapLatest { episodes ->
            val current = episodes.firstOrNull() ?: return@flatMapLatest flowOf(null)
            val ahead = episodes.map { EpisodeLength(it.id, it.durationSeconds.seconds) }
            combine(listening.position(current.id), snapshot) { position, downloads ->
                downloadWarning(ahead, position, downloads.statuses, downloads.waitingForWifi)
            }
        }
        .distinctUntilChanged()

    fun downloadOverMobileData() = downloads.allowMobileData()

    suspend fun retryFailed() {
        val failedIds = downloads.stored()
            .filter { it.status == DownloadStatus.FAILED }
            .map { it.episodeId }
            .toSet()
        lanes.wantedEpisodes.first().filter { it.id in failedIds }.forEach(downloads::add)
    }
}
