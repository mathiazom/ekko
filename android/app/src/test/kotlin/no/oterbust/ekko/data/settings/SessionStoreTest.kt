package no.oterbust.ekko.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SessionStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val session = Session("token", "https://ekko.example.test")

    private fun TestScope.dataStore() = PreferenceDataStoreFactory.create(scope = backgroundScope) {
        File(folder.root, "settings.preferences_pb")
    }

    @Test
    fun `there is no session until one is saved`() = runTest {
        assertNull(SessionStore(dataStore()).session.first())
    }

    @Test
    fun `a saved session is read back`() = runTest {
        val sessions = SessionStore(dataStore())

        sessions.save(session)

        assertEquals(session, sessions.session.first())
    }

    @Test
    fun `clearing removes the session and leaves the other settings`() = runTest {
        val dataStore = dataStore()
        val sessions = SessionStore(dataStore)
        val settings = ServerSettings(dataStore)
        settings.setAddress(session.address)
        sessions.save(session)

        sessions.clear()

        assertNull(sessions.session.first())
        assertEquals(session.address, settings.address.first())
    }
}
