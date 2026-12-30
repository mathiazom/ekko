package no.oterbust.ekko.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** What is remembered about the last backup. */
@Singleton
class BackupStore @Inject constructor(private val dataStore: DataStore<Preferences>) {
    private val uploadedHashKey = stringPreferencesKey("backup_uploaded_hash")

    /** The content hash of the snapshot last uploaded, or null. */
    val uploadedHash: Flow<String?> = dataStore.data.map { it[uploadedHashKey] }

    suspend fun saveUploadedHash(hash: String) {
        dataStore.edit { it[uploadedHashKey] = hash }
    }

    suspend fun forgetUploadedHash() {
        dataStore.edit { it.remove(uploadedHashKey) }
    }
}
