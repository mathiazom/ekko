package no.oterbust.ekko.model

import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.time.Instant
import kotlin.time.toJavaInstant

private val norwegian = Locale.forLanguageTag("nb-NO")
private val weekdayFormat = DateTimeFormatter.ofPattern("EEEE", norwegian)
private val dateFormat = DateTimeFormatter.ofPattern("d. MMMM yyyy", norwegian)
private val dayMonthFormat = DateTimeFormatter.ofPattern("d. MMMM", norwegian)
private val monthFormat = DateTimeFormatter.ofPattern("MMMM yyyy", norwegian)

// Norwegian weekdays and months are lowercase, which is what the formatter produces.
fun LocalDate.weekdayText(): String = format(weekdayFormat)

fun LocalDate.dateText(): String = format(dateFormat)

/** For a date close enough that the year goes without saying. */
fun LocalDate.dayMonthText(): String = format(dayMonthFormat)

fun Instant.monthText(zone: ZoneId = ZoneId.systemDefault()): String =
    toJavaInstant().atZone(zone).format(monthFormat)
