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

/** What is remembered about the last backup. */
@Singleton
class BackupStore @Inject constructor(private val dataStore: DataStore<Preferences>) {
    private val uploadedHashKey = stringPreferencesKey("backup_uploaded_hash")

    private val lastSucceededKey = longPreferencesKey("backup_last_succeeded_ms")

    /** The content hash of the snapshot last uploaded, or null. */
    val uploadedHash: Flow<String?> = dataStore.data.map { it[uploadedHashKey] }

    /** When the server last had everything, or null. */
    val lastSucceededAt: Flow<Instant?> =
        dataStore.data.map { it[lastSucceededKey]?.let(Instant::fromEpochMilliseconds) }

    suspend fun saveLastSucceededAt(time: Instant) {
        dataStore.edit { it[lastSucceededKey] = time.toEpochMilliseconds() }
    }

    suspend fun saveUploadedHash(hash: String) {
        dataStore.edit { it[uploadedHashKey] = hash }
    }

    suspend fun forgetUploadedHash() {
        dataStore.edit { it.remove(uploadedHashKey) }
    }
}
