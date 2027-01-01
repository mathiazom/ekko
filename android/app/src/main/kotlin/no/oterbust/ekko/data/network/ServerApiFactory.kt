package no.oterbust.ekko.data.network

import javax.inject.Inject
import javax.inject.Singleton
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

// Retrofit wants its base URL when it is built, but the server address is entered by the user
// at runtime, so an API is created per address. The OkHttpClient (and its HTTP cache) is shared.
// The token is added here and not on the shared client, so it only goes to our server.
@Singleton
class ServerApiFactory @Inject constructor(private val client: OkHttpClient) {
    /** Throws IllegalArgumentException if [address] is not an http(s) URL. */
    fun catalog(address: String, token: String?): CatalogApi =
        retrofit(address, token).create(CatalogApi::class.java)

    /** Throws IllegalArgumentException if [address] is not an http(s) URL. */
    fun photos(address: String, token: String?): PhotoApi =
        retrofit(address, token).create(PhotoApi::class.java)

    /** Throws IllegalArgumentException if [address] is not an http(s) URL. */
    fun backup(address: String, token: String): BackupApi =
        retrofit(address, token).create(BackupApi::class.java)

    /** Throws IllegalArgumentException if [address] is not an http(s) URL. */
    fun auth(address: String, token: String? = null): AuthApi =
        retrofit(address, token).create(AuthApi::class.java)

    private fun retrofit(address: String, token: String?) = Retrofit.Builder()
        .baseUrl(address.trimEnd('/') + "/")
        .client(token?.let(::authorized) ?: client)
        .addConverterFactory(ekkoJson.asConverterFactory("application/json".toMediaType()))
        .build()

    private fun authorized(token: String) =
        client.newBuilder().addInterceptor(AuthInterceptor(token)).build()
}
