package no.oterbust.ekko.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import no.oterbust.ekko.data.settings.Session
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AuthRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var test: TestBackups
    private val server get() = test.server
    private val address get() = test.address
    private val sessions get() = test.sessions
    private val settings get() = test.settings
    private val auth get() = test.auth

    @Before
    fun setUp() {
        test = TestBackups(folder.root)
    }

    @After
    fun tearDown() = test.close()

    private fun answer(code: Int = 200, body: String = "{}") = test.answer(code, body)

    // PocketBase sends the whole user record along; the app has no use for it.
    private fun answerWithToken(token: String) =
        answer(body = """{"token":"$token","record":{"id":"abc","username":"lytter"}}""")

    private suspend fun signedInBefore() {
        settings.setAddress(address)
        sessions.save(Session("old-token", address))
    }

    private suspend fun signIn() = auth.signIn(address, "lytter", "secret")

    @Test
    fun `signing in stores the token and the address, not the password`() = runBlocking {
        answerWithToken("new-token")
        test.answerWithSnapshot(null)

        assertEquals(SignInResult.SIGNED_IN, signIn())

        assertEquals(Session("new-token", address), sessions.session.first())
        assertEquals(address, settings.address.first())
        val request = test.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/collections/users/auth-with-password", request.url.encodedPath)
        val sent = Json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals("lytter", sent.getValue("identity").jsonPrimitive.content)
        assertEquals("secret", sent.getValue("password").jsonPrimitive.content)
    }

    @Test
    fun `a wrong password is rejected`() = runBlocking {
        answer(400, """{"status":400,"message":"Failed to authenticate."}""")

        assertEquals(SignInResult.REJECTED, signIn())
        assertNull(sessions.session.first())
    }

    @Test
    fun `a server error is not a wrong password`() = runBlocking {
        answer(500)

        assertEquals(SignInResult.UNREACHABLE, signIn())
        assertNull(sessions.session.first())
    }

    @Test
    fun `an address that can't be reached or read is unreachable`() = runBlocking {
        assertEquals(SignInResult.UNREACHABLE, auth.signIn("not a url", "lytter", "secret"))

        server.close()
        assertEquals(SignInResult.UNREACHABLE, signIn())
    }

    @Test
    fun `signed in means a login for the address in use`() = runBlocking {
        settings.setAddress(address)
        assertEquals(false, auth.signedIn.first())

        sessions.save(Session("token", address))
        assertEquals(true, auth.signedIn.first())

        settings.setAddress("https://elsewhere.example.test")
        assertEquals(false, auth.signedIn.first())
    }

    @Test
    fun `the token is only for the server that issued it`() = runBlocking {
        signedInBefore()

        assertEquals("old-token", auth.token(address))
        assertNull(auth.token("https://elsewhere.example.test"))
    }

    @Test
    fun `refreshing sends the token and stores the new one`() = runBlocking {
        signedInBefore()
        answerWithToken("new-token")

        auth.refresh()

        val request = test.takeRequest()
        assertEquals("/api/collections/users/auth-refresh", request.url.encodedPath)
        assertEquals("old-token", request.headers["Authorization"]?.removePrefix("Bearer "))
        assertEquals(Session("new-token", address), sessions.session.first())
    }

    @Test
    fun `a token the server no longer accepts signs out`() = runBlocking {
        signedInBefore()
        answer(401)

        auth.refresh()

        assertNull(sessions.session.first())
    }

    @Test
    fun `not getting an answer keeps the login`() = runBlocking {
        signedInBefore()
        answer(500)
        auth.refresh()
        answer(body = "<html>a captive portal</html>")
        auth.refresh()
        server.close()
        auth.refresh()

        assertEquals(Session("old-token", address), sessions.session.first())
    }

    @Test
    fun `refreshing while signed out calls nobody`() = runBlocking {
        settings.setAddress(address)

        auth.refresh()

        assertEquals(0, server.requestCount)
    }

    @Test
    fun `a wrong password keeps the login already there`() = runBlocking {
        signedInBefore()
        answer(400, """{"status":400,"message":"Failed to authenticate."}""")

        assertEquals(SignInResult.REJECTED, signIn())

        assertEquals(Session("old-token", address), sessions.session.first())
    }

    @Test
    fun `a bad request says nothing about the token`() = runBlocking {
        signedInBefore()
        answer(400)

        auth.refresh()

        assertEquals(Session("old-token", address), sessions.session.first())
    }

    @Test
    fun `signing in to an empty app restores the backup with the new token`() = runBlocking {
        answerWithToken("new-token")
        test.answerWithSnapshot(snapshotV1Json())

        assertEquals(SignInResult.SIGNED_IN, signIn())

        assertEquals(2, test.backups.export().listenEvents.size)
        test.takeRequest()
        assertEquals("new-token", test.takeRequest().headers["Authorization"])
    }

    // Signed in but not restored, the app would start over and later back that up.
    @Test
    fun `a restore that fails leaves the app signed out`() = runBlocking {
        answerWithToken("new-token")
        answer(500)

        assertEquals(SignInResult.UNREACHABLE, signIn())

        assertNull(sessions.session.first())
    }

    @Test
    fun `a backup from a newer app leaves it signed out`() = runBlocking {
        answerWithToken("new-token")
        test.answerWithSnapshot("""{"formatVersion":2}""")

        assertEquals(SignInResult.NEEDS_UPDATE, signIn())

        assertNull(sessions.session.first())
    }

    @Test
    fun `signing in forgets what was uploaded and starts counting backup days`() = runBlocking {
        test.store.saveUploadedHash("from the old server")
        answerWithToken("new-token")
        test.answerWithSnapshot(null)

        signIn()

        assertNull(test.store.uploadedHash.first())
        assertEquals(test.clock.now, test.store.lastSucceededAt.first())
    }
}
