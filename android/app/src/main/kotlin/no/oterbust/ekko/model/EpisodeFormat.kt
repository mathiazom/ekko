package no.oterbust.ekko.model

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val norwegian = Locale.forLanguageTag("nb-NO")
private val weekdayFormat = DateTimeFormatter.ofPattern("EEEE", norwegian)
private val dateFormat = DateTimeFormatter.ofPattern("d. MMMM yyyy", norwegian)

// Norwegian weekdays and months are lowercase, which is what the formatter produces.
fun LocalDate.weekdayText(): String = format(weekdayFormat)

fun LocalDate.dateText(): String = format(dateFormat)
