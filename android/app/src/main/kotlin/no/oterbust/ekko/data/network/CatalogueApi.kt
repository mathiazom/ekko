package no.oterbust.ekko.data.network

import retrofit2.http.GET

interface CatalogueApi {
    @GET("api/catalogue")
    suspend fun catalogue(): CatalogueDto
}
