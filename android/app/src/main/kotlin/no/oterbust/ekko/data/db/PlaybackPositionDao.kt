package no.oterbust.ekko.data.db

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert

@Dao
interface PlaybackPositionDao {
    @Upsert
    suspend fun upsert(position: PlaybackPositionEntity)

    @Query("SELECT * FROM playbackpositionentity WHERE episodeId = :episodeId")
    suspend fun find(episodeId: String): PlaybackPositionEntity?

    @Query("DELETE FROM playbackpositionentity WHERE episodeId = :episodeId")
    suspend fun delete(episodeId: String)
}
