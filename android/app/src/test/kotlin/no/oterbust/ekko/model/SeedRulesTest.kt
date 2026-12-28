package no.oterbust.ekko.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeedRulesTest {
    private fun entry(number: Int, listenCount: Int = 0) =
        TimelineEntry("rr:e$number", number, listenCount, lastHeardAt = null)

    private fun List<SeededListen>.episodeIds() = map { it.episodeId }

    @Test
    fun `every episode below the first unheard one was heard once`() {
        val timeline = listOf(entry(10), entry(11), entry(12))

        val listens = seededListens(timeline, firstUnheard = 12)

        assertEquals(listOf("rr:e10", "rr:e11"), listens.episodeIds())
    }

    @Test
    fun `the first unheard number need not be in the timeline`() {
        // Number 11 is a compilation, which the timeline leaves out.
        val timeline = listOf(entry(10), entry(12))

        val listens = seededListens(timeline, firstUnheard = 11)

        assertEquals(listOf("rr:e10"), listens.episodeIds())
    }

    @Test
    fun `an episode already heard in ekko is seeded like any other`() {
        val listens = seededListens(listOf(entry(1, listenCount = 1)), firstUnheard = 2)

        assertEquals(listOf("rr:e1"), listens.episodeIds())
    }

    @Test
    fun `seeded ids are marked, unique and the same every time`() {
        val timeline = listOf(entry(1), entry(2))

        val ids = seededListens(timeline, firstUnheard = 3).map { it.id }
        val idsAgain = seededListens(timeline, firstUnheard = 3).map { it.id }

        assertTrue(ids.all { it.startsWith(SEEDED_ID_PREFIX) })
        assertEquals(ids.size, ids.toSet().size)
        assertEquals(ids, idsAgain)
    }
}
