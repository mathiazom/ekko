package no.oterbust.ekko.debug

import androidx.room3.withWriteTransaction
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.uuid.Uuid
import no.oterbust.ekko.data.db.EkkoDatabase
import no.oterbust.ekko.data.db.ListenEventEntity

private const val LEFT_UNHEARD = 40

/**
 * Gives RR episodes two listens and Papaya episodes one, except the newest [LEFT_UNHEARD].
 * Every tenth episode was heard last month, so that detours have something to skip. Episodes
 * with history are left alone, so running it twice changes nothing.
 */
suspend fun seedHistory(database: EkkoDatabase, clock: Clock = Clock.System) {
    database.withWriteTransaction {
        val now = clock.now()
        val events = database.listenEventDao()
        database.episodeDao().timeline()
            .dropLast(LEFT_UNHEARD)
            .filter { it.isUnheard }
            .forEach { entry ->
                val listens = if (entry.id.startsWith("rr:")) 2 else 1
                val daysAgo = if (entry.number % 10 == 0) 30 else 200 + entry.number % 900
                repeat(listens) { listen ->
                    val finishedAt = now - (daysAgo + listen * 365).days
                    events.insert(
                        ListenEventEntity(Uuid.random().toString(), entry.id, finishedAt)
                    )
                }
            }
    }
}
