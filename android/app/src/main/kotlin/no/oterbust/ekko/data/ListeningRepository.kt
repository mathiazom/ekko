package no.oterbust.ekko.data

import androidx.room3.withWriteTransaction
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import no.oterbust.ekko.data.db.EkkoDatabase
import no.oterbust.ekko.data.db.ListenEventDao
import no.oterbust.ekko.data.db.ListenEventEntity
import no.oterbust.ekko.data.db.ListeningSessionDao
import no.oterbust.ekko.data.db.ListeningSessionEntity
import no.oterbust.ekko.data.db.PlaybackPositionDao
import no.oterbust.ekko.data.db.PlaybackPositionEntity
import no.oterbust.ekko.model.ListenHistory
import no.oterbust.ekko.model.ListeningSession
import no.oterbust.ekko.model.SavedPosition
import no.oterbust.ekko.model.isExpired

/** Where each episode was left off, and when it has been heard. */
@Singleton
class ListeningRepository @Inject constructor(
    private val database: EkkoDatabase,
    private val positions: PlaybackPositionDao,
    private val events: ListenEventDao,
    private val sessions: ListeningSessionDao,
    private val clock: Clock
) {
    /** The position to resume from, or null if there is none, or it has expired. */
    suspend fun savedPosition(episodeId: String, isCurrent: Boolean): SavedPosition? =
        positions.find(episodeId)?.takeUnless {
            isExpired(it.updatedAt, clock.now(), isCurrent)
        }?.let { SavedPosition(it.positionMs.milliseconds, it.updatedAt) }

    suspend fun savePosition(episodeId: String, position: Duration) {
        positions.upsert(
            PlaybackPositionEntity(episodeId, position.inWholeMilliseconds, clock.now())
        )
    }

    /** Records one finished listen; the episode then starts from the beginning again. */
    suspend fun recordListen(episodeId: String) {
        database.withWriteTransaction {
            events.insert(ListenEventEntity(Uuid.random().toString(), episodeId, clock.now()))
            positions.delete(episodeId)
        }
    }

    fun history(episodeId: String): Flow<ListenHistory> = events.observeHistory(episodeId)

    /** Stores a session, or how far it has got if it is already stored. */
    suspend fun saveSession(session: ListeningSession) {
        sessions.upsert(
            ListeningSessionEntity(
                id = session.id,
                episodeId = session.episodeId,
                startPositionMs = session.startPosition.inWholeMilliseconds,
                endPositionMs = session.endPosition.inWholeMilliseconds,
                startedAt = session.startedAt,
                endedAt = session.endedAt
            )
        )
    }

    /** All the time spent listening. */
    fun listeningTime(): Flow<Duration> = sessions.observeTotalMs().map { it.milliseconds }
}
