package no.oterbust.ekko.data.db

import androidx.room3.ColumnTypeConverters
import androidx.room3.Database
import androidx.room3.RoomDatabase

@Database(entities = [EpisodeEntity::class], version = 1)
@ColumnTypeConverters(Converters::class)
abstract class EkkoDatabase : RoomDatabase() {
    abstract fun episodeDao(): EpisodeDao
}
