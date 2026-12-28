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
        ListeningSessionEntity::class,
        LaneEntity::class
    ],
    version = 5,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5)
    ]
)
@ColumnTypeConverters(Converters::class)
abstract class EkkoDatabase : RoomDatabase() {
    abstract fun episodeDao(): EpisodeDao

    abstract fun playbackPositionDao(): PlaybackPositionDao

    abstract fun listenEventDao(): ListenEventDao

    abstract fun listeningSessionDao(): ListeningSessionDao

    abstract fun laneDao(): LaneDao
}
