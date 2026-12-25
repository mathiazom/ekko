package no.oterbust.ekko.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow
import no.oterbust.ekko.model.ListenHistory

@Dao
interface ListenEventDao {
    @Insert
    suspend fun insert(event: ListenEventEntity)

    @Query(
        "SELECT COUNT(*) AS count, MAX(finishedAt) AS lastFinishedAt FROM listenevententity WHERE episodeId = :episodeId"
    )
    fun observeHistory(episodeId: String): Flow<ListenHistory>
}
