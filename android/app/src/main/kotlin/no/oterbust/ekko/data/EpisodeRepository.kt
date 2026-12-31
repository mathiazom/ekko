package no.oterbust.ekko.data

import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import no.oterbust.ekko.data.db.EpisodeDao
import no.oterbust.ekko.data.db.EpisodeEntity
import no.oterbust.ekko.data.network.EpisodeDto
import no.oterbust.ekko.data.network.ServerApiFactory
import no.oterbust.ekko.data.settings.ServerSettings
import no.oterbust.ekko.model.EpisodeListItem

// Room is the source of truth: the UI only reads from it, and refresh() writes to it.
@Singleton
class EpisodeRepository @Inject constructor(
    private val dao: EpisodeDao,
    private val apiFactory: ServerApiFactory,
    private val settings: ServerSettings,
    private val auth: AuthRepository
) {
    /** Every episode the list shows, in playing order. */
    val episodeList: Flow<List<EpisodeListItem>>
        get() = dao.observeList()

    /**
     * Fetches the catalog and stores it. Any failure (no address, no network, a bad response)
     * leaves the stored episodes untouched, and a refused token also signs out. Episodes the
     * server no longer lists stay stored: positions and listen events refer to their ids.
     */
    suspend fun refresh(): Result<Unit> = try {
        val address = settings.address.first()
        val api = apiFactory.catalog(address, auth.token(address))
        dao.upsertAll(api.catalog().episodes.map { it.toEntity() })
        Result.success(Unit)
    } catch (e: CancellationException) {
        // A canceled coroutine must stay canceled, so this is not a failed refresh.
        throw e
    } catch (e: Exception) {
        auth.signOutIfRejected(e)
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
