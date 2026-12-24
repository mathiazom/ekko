package no.oterbust.ekko.data.db

import androidx.room3.ColumnTypeConverter
import java.time.LocalDate

class Converters {
    @ColumnTypeConverter
    fun fromLocalDate(date: LocalDate): Long = date.toEpochDay()

    @ColumnTypeConverter
    fun toLocalDate(value: Long): LocalDate = LocalDate.ofEpochDay(value)
}
