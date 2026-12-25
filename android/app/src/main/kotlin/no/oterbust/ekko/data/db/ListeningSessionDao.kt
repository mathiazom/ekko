package no.oterbust.ekko.data.db

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ListeningSessionDao {
    @Upsert
    suspend fun upsert(session: ListeningSessionEntity)

    @Query(
        "SELECT COALESCE(SUM(endedAt - startedAt), 0) FROM ListeningSessionEntity " +
            "WHERE endedAt > startedAt"
    )
    fun observeTotalMs(): Flow<Long>
}
