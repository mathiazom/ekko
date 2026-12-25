package no.oterbust.ekko.data.db

import androidx.room3.ColumnTypeConverter
import java.time.LocalDate
import kotlin.time.Instant

class Converters {
    @ColumnTypeConverter
    fun fromLocalDate(date: LocalDate): Long = date.toEpochDay()

    @ColumnTypeConverter
    fun toLocalDate(value: Long): LocalDate = LocalDate.ofEpochDay(value)

    // Nullable, because MAX() over no rows is NULL.
    @ColumnTypeConverter
    fun fromInstant(instant: Instant?): Long? = instant?.toEpochMilliseconds()

    @ColumnTypeConverter
    fun toInstant(value: Long?): Instant? = value?.let(Instant::fromEpochMilliseconds)
}
