package no.oterbust.ekko.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The content hash of an uploaded snapshot, and the id the server gave its record. */
data class UploadedSnapshot(val hash: String, val id: String)

/** What is remembered about backups. */
@Singleton
class BackupStore @Inject constructor(private val dataStore: DataStore<Preferences>) {
    private val uploadedHashKey = stringPreferencesKey("backup_uploaded_hash")
    private val uploadedIdKey = stringPreferencesKey("backup_uploaded_id")

    private val lastSucceededKey = longPreferencesKey("backup_last_succeeded_ms")
    private val signedInKey = longPreferencesKey("backup_signed_in_ms")

    /** The snapshot last uploaded, or null. */
    val uploaded: Flow<UploadedSnapshot?> = dataStore.data.map { preferences ->
        val hash = preferences[uploadedHashKey] ?: return@map null
        val id = preferences[uploadedIdKey] ?: return@map null
        UploadedSnapshot(hash, id)
    }

    /** When the server was last seen to have everything, or null. */
    val lastSucceededAt: Flow<Instant?> = instant(lastSucceededKey)

    val signedInAt: Flow<Instant?> = instant(signedInKey)

    suspend fun saveUploaded(snapshot: UploadedSnapshot) {
        dataStore.edit {
            it[uploadedHashKey] = snapshot.hash
            it[uploadedIdKey] = snapshot.id
        }
    }

    suspend fun saveLastSucceededAt(time: Instant) {
        dataStore.edit { it[lastSucceededKey] = time.toEpochMilliseconds() }
    }

    /** Also forgets the last success, which may have been on another server. */
    suspend fun saveSignIn(time: Instant) {
        dataStore.edit {
            it[signedInKey] = time.toEpochMilliseconds()
            it.remove(lastSucceededKey)
        }
    }

    private fun instant(key: Preferences.Key<Long>): Flow<Instant?> =
        dataStore.data.map { it[key]?.let(Instant::fromEpochMilliseconds) }
}
