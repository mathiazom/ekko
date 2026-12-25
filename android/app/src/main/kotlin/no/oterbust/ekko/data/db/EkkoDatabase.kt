package no.oterbust.ekko.data.db

import androidx.room3.AutoMigration
import androidx.room3.ColumnTypeConverters
import androidx.room3.Database
import androidx.room3.RoomDatabase

@Database(
    entities = [
        EpisodeEntity::class,
        PlaybackPositionEntity::class,
        ListenEventEntity::class,
        ListeningSessionEntity::class
    ],
    version = 2,
    autoMigrations = [
        AutoMigration(from = 1, to = 2)
    ]
)
@ColumnTypeConverters(Converters::class)
abstract class EkkoDatabase : RoomDatabase() {
    abstract fun episodeDao(): EpisodeDao

    abstract fun playbackPositionDao(): PlaybackPositionDao

    abstract fun listenEventDao(): ListenEventDao

    abstract fun listeningSessionDao(): ListeningSessionDao
}
