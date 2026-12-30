package no.oterbust.ekko.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ListeningSessionDao {
    @Insert
    suspend fun insertAll(sessions: List<ListeningSessionEntity>)

    @Upsert
    suspend fun upsert(session: ListeningSessionEntity)

    @Query(
        "SELECT COALESCE(SUM(endedAt - startedAt), 0) FROM ListeningSessionEntity " +
            "WHERE endedAt > startedAt"
    )
    fun observeTotalMs(): Flow<Long>

    @Query("SELECT * FROM listeningsessionentity ORDER BY id")
    suspend fun all(): List<ListeningSessionEntity>
}
