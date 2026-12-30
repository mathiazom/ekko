package no.oterbust.ekko.data

import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import no.oterbust.ekko.data.network.ServerApiFactory
import no.oterbust.ekko.data.network.SignInBody
import no.oterbust.ekko.data.settings.BackupStore
import no.oterbust.ekko.data.settings.ServerSettings
import no.oterbust.ekko.data.settings.Session
import no.oterbust.ekko.data.settings.SessionStore
import retrofit2.HttpException

enum class SignInResult {
    SIGNED_IN,

    /** The server turned down the username and password. */
    REJECTED,

    /** No usable answer: a bad address, no network or a server error. */
    UNREACHABLE,

    /** The server has a backup that only a newer app can restore. */
    NEEDS_UPDATE
}

// The login against our own server (docs/server.md#auth). AuthRepositoryTest spells out the rules.
@Singleton
class AuthRepository @Inject constructor(
    private val apiFactory: ServerApiFactory,
    private val sessions: SessionStore,
    private val settings: ServerSettings,
    private val backups: BackupRepository,
    private val backupStore: BackupStore
) {
    /** Whether there is a login for the server address in use. */
    val signedIn: Flow<Boolean> =
        combine(sessions.session, settings.address) { session, address ->
            session?.address == address
        }

    /** Signs in, restores a backup if due, and makes [address] the server address. */
    suspend fun signIn(address: String, username: String, password: String): SignInResult = try {
        val token = apiFactory.auth(address).signIn(SignInBody(username, password)).token
        // Restored before the login is saved: an app that is signed in has checked for a backup,
        // so an empty one can never start over and be backed up in its place.
        if (backups.restore(apiFactory.backup(address, token)) == RestoreResult.NEWER_FORMAT) {
            return SignInResult.NEEDS_UPDATE
        }
        // This may be another server, or a rebuilt one, without the data that was uploaded before.
        backupStore.forgetUploadedHash()
        sessions.save(Session(token, address))
        settings.setAddress(address)
        SignInResult.SIGNED_IN
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // PocketBase answers 400, not 401, to a wrong username or password.
        if (e is HttpException && e.code() == HTTP_BAD_REQUEST) {
            SignInResult.REJECTED
        } else {
            SignInResult.UNREACHABLE
        }
    }

    /** Swaps the token for one that lasts longer. Does nothing when signed out. */
    suspend fun refresh() {
        val session = sessions.session.first() ?: return
        try {
            val token = apiFactory.auth(session.address, session.token).refreshToken().token
            sessions.save(session.copy(token = token))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            signOutIfRejected(e)
        }
    }

    /** The token to send to [address], if it was issued by that server. */
    suspend fun token(address: String): String? =
        sessions.session.first()?.takeIf { it.address == address }?.token

    /** Signs out if [failure] shows that the server no longer accepts the token. */
    suspend fun signOutIfRejected(failure: Throwable) {
        if (failure is HttpException && failure.code() == HTTP_UNAUTHORIZED) {
            sessions.clear()
        }
    }
}
