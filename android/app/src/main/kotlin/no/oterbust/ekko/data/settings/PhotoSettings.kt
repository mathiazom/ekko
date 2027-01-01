package no.oterbust.ekko.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Which photo was last tapped to. It may since have been removed. */
@Singleton
class PhotoSettings @Inject constructor(private val dataStore: DataStore<Preferences>) {
    private val chosenIdKey = stringPreferencesKey("chosen_photo_id")

    val chosenId: Flow<String?> = dataStore.data.map { preferences -> preferences[chosenIdKey] }

    suspend fun choose(photoId: String) {
        dataStore.edit { it[chosenIdKey] = photoId }
    }
}
