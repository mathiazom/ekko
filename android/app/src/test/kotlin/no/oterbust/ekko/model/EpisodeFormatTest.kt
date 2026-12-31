package no.oterbust.ekko.model

import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class EpisodeFormatTest {
    @Test
    fun `weekday and month are written in lowercase Norwegian`() {
        val date = LocalDate.of(2026, 12, 22)
        assertEquals("tirsdag", date.weekdayText())
        assertEquals("22. desember 2026", date.dateText())
    }

    @Test
    fun `a single-digit day has no leading zero`() {
        val date = LocalDate.of(2012, 3, 19)
        assertEquals("mandag", date.weekdayText())
        assertEquals("19. mars 2012", date.dateText())
        assertEquals("1. januar 2027", LocalDate.of(2027, 1, 1).dateText())
    }

    @Test
    fun `a moment is written as its month where the listener is`() {
        val oslo = ZoneId.of("Europe/Oslo")
        assertEquals("juli 2024", Instant.parse("2024-07-15T12:00:00Z").monthText(oslo))
        assertEquals("januar 2027", Instant.parse("2026-12-31T23:30:00Z").monthText(oslo))
    }

    @Test
    fun `short months are three letters`() {
        val expected = "jan feb mar apr mai jun jul aug sep okt nov des".split(" ")

        assertEquals(expected, java.time.Month.entries.map { it.shortText() })
    }
}
