package no.oterbust.ekko.model

import java.time.LocalDate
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
}
