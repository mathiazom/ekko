package no.oterbust.ekko.data.db

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import no.oterbust.ekko.model.TimelineEntry

private const val TIMELINE_QUERY = """
    SELECT e.id, e.number, COUNT(le.id) AS listenCount, MAX(le.finishedAt) AS lastHeardAt
    FROM episodeentity AS e
    LEFT JOIN listenevententity AS le
    ON e.id = le.episodeId
    WHERE e.compilation = 0
    GROUP BY e.id
    ORDER BY e.number, e.id
"""

@Dao
interface EpisodeDao {
    @Upsert
    suspend fun upsertAll(episodes: List<EpisodeEntity>)

    // Until lanes exist (slice 4), "current" means the first episode in the
    // timeline: the lowest number, skipping compilations. null while there is no such episode.
    @Query("SELECT * FROM episodeentity WHERE compilation = 0 ORDER BY number, id LIMIT 1")
    fun observeCurrent(): Flow<EpisodeEntity?>

    @Query("SELECT * FROM episodeentity WHERE id = :id")
    suspend fun find(id: String): EpisodeEntity?

    @Query(TIMELINE_QUERY)
    fun observeTimeline(): Flow<List<TimelineEntry>>

    @Query(TIMELINE_QUERY)
    suspend fun timeline(): List<TimelineEntry>

    @Query("SELECT COUNT(*) FROM episodeentity")
    suspend fun count(): Int
}
