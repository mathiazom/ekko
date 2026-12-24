package no.oterbust.ekko.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import no.oterbust.ekko.BuildConfig

// The server address is entered in the app, never compiled in, so a release APK holds nothing
// private. Debug builds fall back to a development address from local.properties.
// See docs/architecture.md#the-server-address-is-entered-in-the-app
@Singleton
class ServerSettings @Inject constructor(private val dataStore: DataStore<Preferences>) {
    private val serverAddressKey = stringPreferencesKey("server_address")

    val address: Flow<String> = dataStore.data.map { preferences ->
        preferences[serverAddressKey]?.takeUnless { it.isBlank() }
            ?: BuildConfig.DEFAULT_SERVER_ADDRESS
    }

    suspend fun setAddress(address: String) {
        dataStore.edit { it[serverAddressKey] = address }
    }
}
