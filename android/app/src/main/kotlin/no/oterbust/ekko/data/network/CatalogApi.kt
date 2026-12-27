package no.oterbust.ekko.data.network

import retrofit2.http.GET

interface CatalogApi {
    @GET("api/catalog")
    suspend fun catalog(): CatalogDto
}
