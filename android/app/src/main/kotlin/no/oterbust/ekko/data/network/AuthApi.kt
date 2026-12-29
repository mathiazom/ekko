package no.oterbust.ekko.data.network

import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.POST

@Serializable
data class SignInBody(
    /** PocketBase's name for whatever the collection signs in with: here the username. */
    val identity: String,
    val password: String
)

@Serializable
data class TokenResponse(val token: String)

/** PocketBase's login calls on the `users` collection. A refresh needs the current token. */
interface AuthApi {
    @POST("api/collections/users/auth-with-password")
    suspend fun signIn(@Body body: SignInBody): TokenResponse

    @POST("api/collections/users/auth-refresh")
    suspend fun refreshToken(): TokenResponse
}
