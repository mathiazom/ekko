package no.oterbust.ekko.data

import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import no.oterbust.ekko.data.db.EpisodeDao
import no.oterbust.ekko.data.db.EpisodeEntity
import no.oterbust.ekko.data.db.toEpisode
import no.oterbust.ekko.data.network.CatalogueApiFactory
import no.oterbust.ekko.data.network.EpisodeDto
import no.oterbust.ekko.data.settings.ServerSettings
import no.oterbust.ekko.model.Episode

// Room is the source of truth: the UI only reads from it, and refresh() writes to it.
@Singleton
class EpisodeRepository @Inject constructor(
    private val dao: EpisodeDao,
    private val apiFactory: CatalogueApiFactory,
    private val settings: ServerSettings
) {
    val currentEpisode: Flow<Episode?> = dao.observeCurrent().map { it?.toEpisode() }

    /**
     * Fetches the catalogue and stores it. Any failure (no address, no network, a bad response)
     * leaves what is already stored untouched. Episodes the server no longer lists stay stored:
     * positions and listen events refer to their ids.
     */
    suspend fun refresh(): Result<Unit> = try {
        val api = apiFactory.create(settings.address.first())
        dao.upsertAll(api.catalogue().episodes.map { it.toEntity() })
        Result.success(Unit)
    } catch (e: CancellationException) {
        // A cancelled coroutine must stay cancelled, so this is not a failed refresh.
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}

private fun EpisodeDto.toEntity() = EpisodeEntity(
    id = id,
    era = era,
    number = number,
    airDate = LocalDate.parse(airDate),
    extra = extra,
    compilation = compilation,
    description = description,
    audioUrl = audioUrl,
    durationSeconds = durationSeconds
)
