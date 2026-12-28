package no.oterbust.ekko.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SleepSettingsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun TestScope.settings() = SleepSettings(
        PreferenceDataStoreFactory.create(scope = backgroundScope) {
            File(folder.root, "settings.preferences_pb")
        }
    )

    @Test
    fun `the custom time is 90 minutes until one is chosen`() = runTest {
        assertEquals(90, settings().customMinutes.first())
    }

    @Test
    fun `the chosen custom time is remembered`() = runTest {
        val settings = settings()

        settings.setCustomMinutes(25)

        assertEquals(25, settings.customMinutes.first())
    }
}
