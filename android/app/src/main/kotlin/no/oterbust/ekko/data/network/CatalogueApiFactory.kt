package no.oterbust.ekko.data.network

import javax.inject.Inject
import javax.inject.Singleton
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

// Retrofit wants its base URL when it is built, but the server address is entered by the user
// at runtime, so the API is created per address. The OkHttpClient (and its HTTP cache) is shared.
@Singleton
class CatalogueApiFactory @Inject constructor(private val client: OkHttpClient) {
    /** Throws IllegalArgumentException if [address] is not an http(s) URL. */
    fun create(address: String): CatalogueApi = Retrofit.Builder()
        .baseUrl(address.trimEnd('/') + "/")
        .client(client)
        .addConverterFactory(ekkoJson.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(CatalogueApi::class.java)
}
