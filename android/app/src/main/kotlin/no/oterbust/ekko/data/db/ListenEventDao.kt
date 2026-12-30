package no.oterbust.ekko.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow
import no.oterbust.ekko.model.ListenHistory
import no.oterbust.ekko.model.SEEDED_ID_PREFIX

@Dao
interface ListenEventDao {
    @Insert
    suspend fun insert(event: ListenEventEntity)

    @Insert
    suspend fun insertAll(events: List<ListenEventEntity>)

    @Query("DELETE FROM listenevententity WHERE id LIKE '${SEEDED_ID_PREFIX}%'")
    suspend fun deleteSeeded()

    @Query(
        "SELECT COUNT(*) AS count, MAX(finishedAt) AS lastFinishedAt FROM listenevententity WHERE episodeId = :episodeId"
    )
    fun observeHistory(episodeId: String): Flow<ListenHistory>

    @Query("SELECT * FROM listenevententity ORDER BY id")
    suspend fun all(): List<ListenEventEntity>
}
