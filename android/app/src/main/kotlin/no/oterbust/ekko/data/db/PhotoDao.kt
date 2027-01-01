package no.oterbust.ekko.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface PhotoDao {
    /** Ordered, so that "the next photo" means the same every time. */
    @Query("SELECT * FROM photoentity ORDER BY id")
    fun observeAll(): Flow<List<PhotoEntity>>

    @Query("DELETE FROM photoentity")
    suspend fun deleteAll()

    @Insert
    suspend fun insertAll(photos: List<PhotoEntity>)

    /** Unlike an episode, a photo removed on the server must go here too. */
    @Transaction
    suspend fun replaceAll(photos: List<PhotoEntity>) {
        deleteAll()
        insertAll(photos)
    }
}
