package no.oterbust.ekko.data.network

import okhttp3.Interceptor
import okhttp3.Response

/** Sends [token] with every request. PocketBase takes it without a "Bearer" prefix. */
class AuthInterceptor(private val token: String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val authenticated = chain.request().newBuilder()
            .header("Authorization", token)
            .build()
        return chain.proceed(authenticated)
    }
}
