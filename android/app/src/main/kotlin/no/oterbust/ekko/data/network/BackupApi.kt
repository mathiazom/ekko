package no.oterbust.ekko.data.network

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import no.oterbust.ekko.data.backup.Snapshot
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

/** A record to create in the `snapshots` collection. */
@Serializable
data class NewSnapshotRecord(val data: Snapshot)

/** [data] stays JSON until its format version has been checked (decodeSnapshot). */
@Serializable
data class SnapshotRecord(val data: JsonObject)

@Serializable
data class SnapshotRecords(val items: List<SnapshotRecord>)

/** A record with only its id asked for, or the one an upload created. */
@Serializable
data class SnapshotId(val id: String)

@Serializable
data class SnapshotIds(val items: List<SnapshotId>)

/** PocketBase's record API on the `snapshots` collection. Every call needs the token. */
interface BackupApi {
    /** The newest snapshot, or none. */
    @GET("api/collections/snapshots/records?sort=-created&perPage=1&skipTotal=true")
    suspend fun newest(): SnapshotRecords

    /** The id of the newest snapshot, or none, without the megabytes of its data. */
    @GET("api/collections/snapshots/records?sort=-created&perPage=1&skipTotal=true&fields=id")
    suspend fun newestRecordId(): SnapshotIds

    /** Returns the id the server gave the new record. */
    @POST("api/collections/snapshots/records")
    suspend fun upload(@Body record: NewSnapshotRecord): SnapshotId
}
