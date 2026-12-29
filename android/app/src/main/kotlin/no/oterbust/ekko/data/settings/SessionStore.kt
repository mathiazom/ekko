package no.oterbust.ekko.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A login: the token, and the server that issued it. */
// Stored as JSON: a new field needs a default, or the session already on the phone won't decode.
@Serializable
data class Session(val token: String, val address: String)

// The password is never stored. The token is in app-private storage, which is not backed up to
// the cloud.
@Singleton
class SessionStore @Inject constructor(private val dataStore: DataStore<Preferences>) {
    private val sessionKey = stringPreferencesKey("login_session")

    val session: Flow<Session?> = dataStore.data.map { preferences ->
        preferences[sessionKey]?.let { Json.decodeFromString<Session>(it) }
    }

    suspend fun save(session: Session) {
        dataStore.edit {
            it[sessionKey] = Json.encodeToString(session)
        }
    }

    suspend fun clear() {
        dataStore.edit {
            it.remove(sessionKey)
        }
    }
}
