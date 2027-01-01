package no.oterbust.ekko.data.db

import androidx.room3.AutoMigration
import androidx.room3.ColumnTypeConverters
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.migration.AutoMigrationSpec

@Database(
    entities = [
        EpisodeEntity::class,
        PlaybackPositionEntity::class,
        ListenEventEntity::class,
        ListeningSessionEntity::class,
        LaneEntity::class,
        ExtraDownloadEntity::class,
        PhotoEntity::class
    ],
    version = 8,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7),
        AutoMigration(from = 7, to = 8)
    ]
)
@ColumnTypeConverters(Converters::class)
abstract class EkkoDatabase : RoomDatabase() {
    abstract fun episodeDao(): EpisodeDao

    abstract fun playbackPositionDao(): PlaybackPositionDao

    abstract fun listenEventDao(): ListenEventDao

    abstract fun listeningSessionDao(): ListeningSessionDao

    abstract fun laneDao(): LaneDao

    abstract fun extraDownloadDao(): ExtraDownloadDao

    abstract fun photoDao(): PhotoDao
}
