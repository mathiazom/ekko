package no.oterbust.ekko.download

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import no.oterbust.ekko.model.DownloadStatus
import no.oterbust.ekko.model.Episode

/** Keeps the downloads equal to the wanted episodes. DownloadSyncTest spells out the behavior. */
class DownloadSync(
    private val downloads: Downloads,
    private val wanted: Flow<List<Episode>>,
    private val scope: CoroutineScope
) {
    private var following: Job? = null

    private var hasApplied = false

    fun start() {
        following = scope.launch { wanted.collect(::apply) }
    }

    fun release() {
        following?.cancel()
    }

    internal suspend fun apply(episodes: List<Episode>) {
        val stored = downloads.stored()

        val wantedIds = episodes.map { it.id }.toSet()
        stored.filter { it.episodeId !in wantedIds }.forEach { downloads.remove(it.episodeId) }

        // A failed download is tried again the first time only, so that a broken one is not
        // retried on every lane change.
        val handledIds = stored.filter {
            hasApplied || it.status != DownloadStatus.FAILED
        }.map { it.episodeId }.toSet()
        episodes.filter { it.id !in handledIds }.forEach(downloads::add)

        hasApplied = true
    }
}
