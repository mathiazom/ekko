package no.oterbust.ekko.data.db

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import no.oterbust.ekko.model.EpisodeListItem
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
private const val LIST_QUERY = """
    SELECT e.id, e.number, e.airDate, COUNT(le.id) AS listenCount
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

    @Query("SELECT * FROM episodeentity WHERE id = :id")
    suspend fun find(id: String): EpisodeEntity?

    @Query(TIMELINE_QUERY)
    fun observeTimeline(): Flow<List<TimelineEntry>>

    @Query(TIMELINE_QUERY)
    suspend fun timeline(): List<TimelineEntry>

    @Query(LIST_QUERY)
    fun observeList(): Flow<List<EpisodeListItem>>

    @Query("SELECT COUNT(*) FROM episodeentity")
    suspend fun count(): Int
}
