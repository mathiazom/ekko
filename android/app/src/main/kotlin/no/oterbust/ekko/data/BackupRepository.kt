package no.oterbust.ekko.data

import androidx.room3.withReadTransaction
import androidx.room3.withWriteTransaction
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import no.oterbust.ekko.data.backup.SNAPSHOT_FORMAT_VERSION
import no.oterbust.ekko.data.backup.Snapshot
import no.oterbust.ekko.data.backup.contentHash
import no.oterbust.ekko.data.backup.decodeSnapshot
import no.oterbust.ekko.data.backup.isEmpty
import no.oterbust.ekko.data.backup.toEntity
import no.oterbust.ekko.data.backup.toSnapshot
import no.oterbust.ekko.data.db.EkkoDatabase
import no.oterbust.ekko.data.db.LaneDao
import no.oterbust.ekko.data.db.ListenEventDao
import no.oterbust.ekko.data.db.ListeningSessionDao
import no.oterbust.ekko.data.db.PlaybackPositionDao
import no.oterbust.ekko.data.network.BackupApi
import no.oterbust.ekko.data.network.NewSnapshotRecord
import no.oterbust.ekko.data.network.ServerApiFactory
import no.oterbust.ekko.data.settings.BackupStore
import no.oterbust.ekko.data.settings.SessionStore
import no.oterbust.ekko.data.settings.UploadedSnapshot
import no.oterbust.ekko.model.overdueBackupDays

enum class RestoreResult {
    /** Restored, or there was nothing to do. */
    DONE,

    /** The newest snapshot needs a newer app. Nothing was imported. */
    NEWER_FORMAT
}

// Backup and restore of the listening data (docs/server.md#backup). BackupRepositoryTest spells
// out the rules.
@Singleton
class BackupRepository @Inject constructor(
    private val database: EkkoDatabase,
    private val listenEvents: ListenEventDao,
    private val positions: PlaybackPositionDao,
    private val listeningSessions: ListeningSessionDao,
    private val lanes: LaneDao,
    private val apiFactory: ServerApiFactory,
    private val sessionStore: SessionStore,
    private val backupStore: BackupStore,
    private val clock: Clock
) {
    /** When the server was last seen to have everything, or null. */
    val lastSucceededAt: Flow<Instant?> = backupStore.lastSucceededAt

    /** Null while there is nothing to say (model/BackupRules.kt). */
    val overdueDays: Flow<Int?> =
        combine(backupStore.lastSucceededAt, backupStore.signedInAt) { lastSuccess, signedIn ->
            // From sign-in until the first success, so that backups that never succeed are noticed.
            overdueBackupDays(lastSuccess ?: signedIn, clock.now())
        }

    /** All the listening data, as it is at one moment. */
    suspend fun export(): Snapshot = database.withReadTransaction {
        Snapshot(
            formatVersion = SNAPSHOT_FORMAT_VERSION,
            createdAt = clock.now(),
            listenEvents = listenEvents.all().map { it.toSnapshot() },
            positions = positions.all().map { it.toSnapshot() },
            lanes = lanes.all().map { it.toSnapshot() },
            listeningSessions = listeningSessions.all().map { it.toSnapshot() }
        )
    }

    /** Writes everything in [snapshot], or nothing. The tables must be empty. */
    suspend fun import(snapshot: Snapshot) {
        database.withWriteTransaction {
            listenEvents.insertAll(snapshot.listenEvents.map { it.toEntity() })
            positions.insertAll(snapshot.positions.map { it.toEntity() })
            lanes.insertAll(snapshot.lanes.map { it.toEntity() })
            listeningSessions.insertAll(snapshot.listeningSessions.map { it.toEntity() })
        }
    }

    /**
     * Makes sure the server has what is on the phone, uploading it if not. Does nothing when
     * signed out or with nothing to back up. Throws if the server doesn't answer or refuses.
     */
    suspend fun backUp() {
        val session = sessionStore.session.first() ?: return
        val snapshot = export()
        if (snapshot.isEmpty) return
        uploadUnlessStored(snapshot, apiFactory.backup(session.address, session.token))
        backupStore.saveLastSucceededAt(clock.now())
    }

    private suspend fun uploadUnlessStored(snapshot: Snapshot, api: BackupApi) {
        val hash = snapshot.contentHash
        val lastUpload = backupStore.uploaded.first()
        // Changed data is uploaded whatever the server holds, so only unchanged data asks.
        val isOnServer = hash == lastUpload?.hash &&
            api.newestRecordId().items.firstOrNull()?.id == lastUpload.id
        if (isOnServer) return

        val newRecord = api.upload(NewSnapshotRecord(snapshot))
        backupStore.saveUploaded(UploadedSnapshot(hash, newRecord.id))
    }

    /** To call when signing in. The server has nothing from this phone until a run says so. */
    suspend fun onSignIn() {
        backupStore.saveSignIn(clock.now())
    }

    /**
     * Imports the newest snapshot, if this app has no listening data of its own. Throws if the
     * server can't be asked.
     */
    suspend fun restore(api: BackupApi): RestoreResult {
        if (!export().isEmpty) return RestoreResult.DONE
        val record = api.newest().items.firstOrNull() ?: return RestoreResult.DONE
        val snapshot = decodeSnapshot(record.data) ?: return RestoreResult.NEWER_FORMAT
        import(snapshot)
        return RestoreResult.DONE
    }
}
