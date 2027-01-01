package no.oterbust.ekko.data.network

import kotlinx.serialization.Serializable
import retrofit2.http.GET

@Serializable
data class PhotoRecord(val id: String, val collectionId: String, val file: String)

@Serializable
data class PhotoRecords(val items: List<PhotoRecord>)

/** PocketBase's record API on the `photos` collection. The call needs the token. */
interface PhotoApi {
    /** All of them: one page far larger than there will ever be photos. */
    @GET("api/collections/photos/records?perPage=500&skipTotal=true")
    suspend fun photos(): PhotoRecords
}
