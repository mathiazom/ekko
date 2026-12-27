package no.oterbust.ekko.data.db

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface LaneDao {
    @Upsert
    suspend fun upsert(lane: LaneEntity)

    @Query("SELECT * FROM laneentity")
    fun observeAll(): Flow<List<LaneEntity>>

    @Query("SELECT * FROM laneentity")
    suspend fun all(): List<LaneEntity>
}
