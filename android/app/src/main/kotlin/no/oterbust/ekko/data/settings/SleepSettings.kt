package no.oterbust.ekko.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

const val DEFAULT_CUSTOM_SLEEP_MINUTES = 90

/** The sleep timer's choices that are remembered. The running timer itself is not stored. */
@Singleton
class SleepSettings @Inject constructor(private val dataStore: DataStore<Preferences>) {
    private val customMinutesKey = intPreferencesKey("custom_sleep_timer_minutes")

    val customMinutes: Flow<Int> = dataStore.data.map { preferences ->
        preferences[customMinutesKey] ?: DEFAULT_CUSTOM_SLEEP_MINUTES
    }

    suspend fun setCustomMinutes(minutes: Int) {
        dataStore.edit { it[customMinutesKey] = minutes }
    }
}
