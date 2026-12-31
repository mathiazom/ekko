package no.oterbust.ekko.model

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupRulesTest {
    private fun episode(number: Int, airDate: String) =
        EpisodeListItem("rr:e$number", number, LocalDate.parse(airDate), listenCount = 0)

    private val episodes = listOf(
        episode(1, "2012-03-19"),
        episode(2, "2012-03-20"),
        episode(3, "2012-03-26"),
        episode(4, "2012-04-02")
    )

    private fun date(text: String) = LocalDate.parse(text)

    @Test
    fun `without a marker, signing in comes first`() {
        assertEquals(SetupStep.SIGN_IN, setupStep(markerChosen = false, signedIn = false))
    }

    @Test
    fun `signed in without a marker, the history is asked for`() {
        assertEquals(SetupStep.HISTORY, setupStep(markerChosen = false, signedIn = true))
    }

    @Test
    fun `with a marker the app opens, also when signed out`() {
        assertEquals(SetupStep.DONE, setupStep(markerChosen = true, signedIn = true))
        assertEquals(SetupStep.DONE, setupStep(markerChosen = true, signedIn = false))
    }

    @Test
    fun `a date means the episode aired that day`() {
        assertEquals(2, firstAiredFrom(date("2012-03-20"), episodes)?.number)
    }

    @Test
    fun `a date without an episode means the next one aired`() {
        assertEquals(3, firstAiredFrom(date("2012-03-21"), episodes)?.number)
    }

    @Test
    fun `of two episodes on one date the lower number comes first`() {
        val sameDay = listOf(episode(6, "2012-04-09"), episode(5, "2012-04-09"))

        assertEquals(5, firstAiredFrom(date("2012-04-09"), sameDay)?.number)
    }

    @Test
    fun `there is no episode after the last one`() {
        assertNull(firstAiredFrom(date("2012-04-03"), episodes))
    }

    @Test
    fun `the two dates become the two numbers`() {
        val numbers = seedNumbers(date("2012-03-20"), date("2012-03-27"), episodes)

        assertEquals(SeedNumbers(marker = 2, firstUnheard = 4), numbers)
    }

    @Test
    fun `without an episode to put the marker on there are no numbers`() {
        assertNull(seedNumbers(date("2012-04-03"), date("2012-03-19"), episodes))
    }

    @Test
    fun `nothing is unheard when no episode aired from that date`() {
        val numbers = seedNumbers(date("2012-03-19"), date("2012-04-03"), episodes)

        assertTrue(checkNotNull(numbers).firstUnheard > episodes.last().number)
    }
}
