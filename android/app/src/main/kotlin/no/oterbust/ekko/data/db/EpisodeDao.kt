package no.oterbust.ekko.data.db

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface EpisodeDao {
    @Upsert
    suspend fun upsertAll(episodes: List<EpisodeEntity>)

    // Until positions and lanes exist (slices 3-4), "current" means the first episode in the
    // timeline: the lowest number, skipping compilations. null while there is no such episode.
    @Query("SELECT * FROM episodeentity WHERE compilation == 0 ORDER BY number, id LIMIT 1")
    fun observeCurrent(): Flow<EpisodeEntity?>

    @Query("SELECT COUNT(*) FROM episodeentity")
    suspend fun count(): Int
}
