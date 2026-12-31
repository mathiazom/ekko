package no.oterbust.ekko.data.db

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ExtraDownloadDao {
    @Upsert
    suspend fun addAll(extras: List<ExtraDownloadEntity>)

    @Query("SELECT * FROM extradownloadentity")
    fun observeAll(): Flow<List<ExtraDownloadEntity>>

    @Query("DELETE FROM extradownloadentity")
    suspend fun deleteAll()

    /** For reading inside a transaction, where a Flow must not be collected. */
    @Query("SELECT * FROM extradownloadentity")
    suspend fun all(): List<ExtraDownloadEntity>
}
