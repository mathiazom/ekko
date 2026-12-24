package no.oterbust.ekko.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import no.oterbust.ekko.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ServerSettingsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun TestScope.settings() = ServerSettings(
        PreferenceDataStoreFactory.create(scope = backgroundScope) {
            File(folder.root, "settings.preferences_pb")
        }
    )

    @Test
    fun `the address is the build's default until one is stored`() = runTest {
        assertEquals(BuildConfig.DEFAULT_SERVER_ADDRESS, settings().address.first())
    }

    @Test
    fun `a stored address replaces the default`() = runTest {
        val settings = settings()

        settings.setAddress("https://ekko.example.test")

        assertEquals("https://ekko.example.test", settings.address.first())
    }

    @Test
    fun `the latest address wins`() = runTest {
        val settings = settings()

        settings.setAddress("https://old.example.test")
        settings.setAddress("https://new.example.test")

        assertEquals("https://new.example.test", settings.address.first())
    }

    @Test
    fun `a blank address is treated as none`() = runTest {
        val settings = settings()

        settings.setAddress("   ")

        assertEquals(BuildConfig.DEFAULT_SERVER_ADDRESS, settings.address.first())
    }
}
