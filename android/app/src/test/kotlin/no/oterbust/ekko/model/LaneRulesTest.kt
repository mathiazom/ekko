package no.oterbust.ekko.model

import kotlin.random.Random
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val now = Instant.parse("2026-12-24T12:00:00Z")

private fun unheard(number: Int) = TimelineEntry("e$number", number, 0, null)

private fun heard(number: Int, daysAgo: Int = 400) =
    TimelineEntry("e$number", number, 1, now - daysAgo.days)

private fun on(lane: Lane, episodeId: String, finished: Boolean = false) =
    LaneState(lane, episodeId, finished)

class LaneRulesTest {
    // --- Where a lane is ---

    @Test
    fun `the chronological lane starts at the first episode, heard or not`() {
        assertEquals("e1", currentIn(Lane.CHRONOLOGICAL, null, listOf(heard(1), unheard(2))))
    }

    @Test
    fun `the unheard lane starts at the first episode never heard`() {
        val timeline = listOf(heard(1), unheard(2), unheard(3))

        assertEquals("e2", currentIn(Lane.UNHEARD, null, timeline))
    }

    @Test
    fun `a detour that was never rolled is nowhere`() {
        assertNull(currentIn(Lane.DETOUR, null, listOf(heard(1))))
    }

    @Test
    fun `an empty timeline has no current episode`() {
        for (lane in Lane.entries) assertNull(currentIn(lane, null, emptyList()))
    }

    @Test
    fun `a lane stays on its stored episode, even once that has been heard`() {
        val timeline = listOf(heard(1), heard(2, daysAgo = 0), unheard(3))

        for (lane in Lane.entries) {
            assertEquals("e2", currentIn(lane, on(lane, "e2"), timeline))
        }
    }

    @Test
    fun `a finished chronological marker moves on once there is a newer episode`() {
        val marker = on(Lane.CHRONOLOGICAL, "e2", finished = true)

        assertEquals("e2", currentIn(Lane.CHRONOLOGICAL, marker, listOf(heard(1), heard(2))))
        assertEquals(
            "e3",
            currentIn(Lane.CHRONOLOGICAL, marker, listOf(heard(1), heard(2), unheard(3)))
        )
    }

    // A change to the server's compilation rule can take a stored episode out of the timeline.
    @Test
    fun `a marker that is no longer in the timeline stays put, finished or not`() {
        val timeline = listOf(heard(1), heard(3))

        for (finished in listOf(false, true)) {
            val marker = on(Lane.CHRONOLOGICAL, "e2", finished)
            assertEquals("e2", currentIn(Lane.CHRONOLOGICAL, marker, timeline))
        }
    }

    // --- Switching to the unheard lane ---

    @Test
    fun `the unheard lane picks up where it was left`() {
        val timeline = listOf(unheard(1), unheard(2), unheard(3))

        assertEquals("e2", unheardResume(on(Lane.UNHEARD, "e2"), timeline))
    }

    @Test
    fun `it moves past an episode that has been heard in the meantime`() {
        val timeline = listOf(unheard(1), heard(2), unheard(3))

        assertEquals("e3", unheardResume(on(Lane.UNHEARD, "e2"), timeline))
    }

    @Test
    fun `it goes back to earlier unheard episodes when none are left after it`() {
        val timeline = listOf(unheard(1), unheard(2), heard(3))

        // In order, so the earliest of them.
        assertEquals("e1", unheardResume(on(Lane.UNHEARD, "e3"), timeline))
    }

    @Test
    fun `there is nothing to resume when everything is heard`() {
        assertNull(unheardResume(null, listOf(heard(1), heard(2))))
        assertNull(unheardResume(on(Lane.UNHEARD, "e1"), listOf(heard(1), heard(2))))
    }

    // --- What plays next ---

    private fun next(
        lane: Lane,
        episodeId: String,
        timeline: List<TimelineEntry>,
        marker: String? = null
    ): Upcoming? {
        val states = listOfNotNull(marker?.let { on(Lane.CHRONOLOGICAL, it) })
            .associateBy { it.lane }
        return upcoming(lane, episodeId, states, timeline, now)
    }

    @Test
    fun `the chronological lane takes the next episode, heard or not`() {
        val timeline = listOf(heard(1), heard(2, daysAgo = 0), unheard(3))

        assertEquals(
            Upcoming(Lane.CHRONOLOGICAL, "e2"),
            next(Lane.CHRONOLOGICAL, "e1", timeline)
        )
    }

    @Test
    fun `nothing follows the newest episode in the chronological lane`() {
        assertNull(next(Lane.CHRONOLOGICAL, "e2", listOf(heard(1), unheard(2))))
    }

    @Test
    fun `the unheard lane skips what has been heard`() {
        val timeline = listOf(unheard(1), heard(2), unheard(3))

        assertEquals(Upcoming(Lane.UNHEARD, "e3"), next(Lane.UNHEARD, "e1", timeline))
    }

    @Test
    fun `when the unheard run out, the chronological marker is next`() {
        val timeline = listOf(heard(1), heard(2), unheard(3))

        assertEquals(
            Upcoming(Lane.CHRONOLOGICAL, "e2"),
            next(Lane.UNHEARD, "e3", timeline, marker = "e2")
        )
    }

    @Test
    fun `a marker on the episode just played is passed over`() {
        val timeline = listOf(heard(1), unheard(2), heard(3))

        assertEquals(
            Upcoming(Lane.CHRONOLOGICAL, "e3"),
            next(Lane.UNHEARD, "e2", timeline, marker = "e2")
        )
    }

    @Test
    fun `a detour plays on in order, past unheard and recently heard episodes`() {
        val timeline = listOf(heard(1), unheard(2), heard(3, daysAgo = 30), heard(4))

        assertEquals(Upcoming(Lane.DETOUR, "e4"), next(Lane.DETOUR, "e1", timeline))
    }

    @Test
    fun `a detour that runs out hands over to the chronological marker`() {
        val timeline = listOf(heard(1), heard(2), unheard(3))

        assertEquals(
            Upcoming(Lane.CHRONOLOGICAL, "e1"),
            next(Lane.DETOUR, "e2", timeline, marker = "e1")
        )
    }

    // --- Detours ---

    @Test
    fun `a detour only plays what was heard more than six months ago`() {
        assertTrue(isDetourCandidate(heard(1, daysAgo = 184), now))
        assertFalse(isDetourCandidate(heard(1, daysAgo = 182), now))
        assertFalse(isDetourCandidate(unheard(1), now))
    }

    private fun heardSometime(number: Int) = TimelineEntry("e$number", number, 1, null)

    private fun picks(timeline: List<TimelineEntry>): Map<String?, Int> {
        val random = Random(1)
        return List(1000) { pickDetourStart(timeline, now, random) }.groupingBy { it }.eachCount()
    }

    @Test
    fun `a detour may play an episode heard at an unknown time`() {
        assertTrue(isDetourCandidate(heardSometime(1), now))
    }

    @Test
    fun `an unknown date weighs as much as the longest ago`() {
        val timeline = listOf(heardSometime(1), heard(2, daysAgo = 900), heard(3, daysAgo = 300))

        val picks = picks(timeline)

        // Weights 900, 900 and 300.
        assertTrue(picks.getValue("e1") in 380..480)
        assertTrue(picks.getValue("e2") in 380..480)
    }

    @Test
    fun `with no known dates every candidate is equally likely`() {
        val picks = picks(listOf(heardSometime(1), heardSometime(2), unheard(3)))

        assertEquals(setOf("e1", "e2"), picks.keys)
        assertTrue(picks.getValue("e1") in 450..550)
    }

    @Test
    fun `there is no detour start without candidates`() {
        val timeline = listOf(unheard(1), heard(2, daysAgo = 10))

        assertNull(pickDetourStart(timeline, now, Random(1)))
        assertNull(pickDetourStart(emptyList(), now, Random(1)))
    }

    @Test
    fun `only candidates are picked`() {
        val timeline = listOf(unheard(1), heard(2), heard(3, daysAgo = 10))
        val random = Random(1)

        repeat(100) { assertEquals("e2", pickDetourStart(timeline, now, random)) }
    }

    @Test
    fun `the chance of being picked grows with the time since last heard`() {
        // Heard 200 and 800 days ago: the second should be picked four times in five.
        val timeline = listOf(heard(1, daysAgo = 200), heard(2, daysAgo = 800))
        val random = Random(1)
        val draws = 10_000

        val picks = List(draws) { pickDetourStart(timeline, now, random) }

        assertEquals(0.8, picks.count { it == "e2" } / draws.toDouble(), 0.02)
        assertEquals(draws, picks.count { it == "e1" || it == "e2" })
    }

    // --- Tapping an episode in the list ---

    private fun tap(
        episodeId: String,
        activeLane: Lane,
        timeline: List<TimelineEntry>,
        vararg states: LaneState
    ) = laneToSwitchTo(episodeId, activeLane, states.associateBy { it.lane }, timeline)

    @Test
    fun `tapping the active lane's episode changes nothing`() {
        val timeline = listOf(heard(1), unheard(2))

        assertNull(tap("e1", Lane.DETOUR, timeline, on(Lane.DETOUR, "e1")))
        assertNull(tap("e2", Lane.UNHEARD, timeline, on(Lane.UNHEARD, "e2")))
        // Never used, the chronological lane is on the first episode.
        assertNull(tap("e1", Lane.CHRONOLOGICAL, timeline))
    }

    // It can count as heard while it is still the one playing, near the end or played again.
    @Test
    fun `tapping the unheard lane's episode changes nothing once it is heard`() {
        val timeline = listOf(heard(1), heard(2, daysAgo = 0), unheard(3))

        assertNull(tap("e2", Lane.UNHEARD, timeline, on(Lane.UNHEARD, "e2")))
    }

    @Test
    fun `tapping the marker switches to the chronological lane, heard or not`() {
        val timeline = listOf(heard(1), heard(2), unheard(3))
        val marker = on(Lane.CHRONOLOGICAL, "e2")

        assertEquals(
            Lane.CHRONOLOGICAL,
            tap("e2", Lane.DETOUR, timeline, marker, on(Lane.DETOUR, "e1"))
        )
    }

    @Test
    fun `the marker wins over the unheard lane when both are on the episode`() {
        val timeline = listOf(heard(1), unheard(2))
        val marker = on(Lane.CHRONOLOGICAL, "e2")

        assertEquals(
            Lane.CHRONOLOGICAL,
            tap("e2", Lane.DETOUR, timeline, marker, on(Lane.DETOUR, "e1"))
        )
    }

    @Test
    fun `tapping an unheard episode plays it in the unheard lane`() {
        val timeline = listOf(heard(1), unheard(2), unheard(3))

        assertEquals(Lane.UNHEARD, tap("e3", Lane.CHRONOLOGICAL, timeline))
        assertEquals(Lane.UNHEARD, tap("e3", Lane.UNHEARD, timeline, on(Lane.UNHEARD, "e2")))
    }

    @Test
    fun `tapping any other episode starts a detour there, also one heard recently`() {
        val timeline = listOf(heard(1), heard(2, daysAgo = 1), unheard(3))

        assertEquals(Lane.DETOUR, tap("e2", Lane.CHRONOLOGICAL, timeline))
        assertEquals(Lane.DETOUR, tap("e2", Lane.DETOUR, timeline, on(Lane.DETOUR, "e1")))
    }

    @Test
    fun `the unheard lane's stored episode is not its current one once heard`() {
        val timeline = listOf(heard(1), heard(2), unheard(3))

        assertEquals(
            Lane.DETOUR,
            tap("e2", Lane.CHRONOLOGICAL, timeline, on(Lane.UNHEARD, "e2"))
        )
    }

    // Its downloads are gone, so there is nothing to take up again.
    @Test
    fun `tapping where an inactive detour was starts a new one`() {
        val timeline = listOf(heard(1), heard(2))

        assertEquals(
            Lane.DETOUR,
            tap("e2", Lane.CHRONOLOGICAL, timeline, on(Lane.DETOUR, "e2"))
        )
    }
}
