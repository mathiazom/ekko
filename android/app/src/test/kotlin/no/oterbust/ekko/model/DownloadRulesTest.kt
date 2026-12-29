package no.oterbust.ekko.model

import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

private val now = Instant.parse("2026-12-24T12:00:00Z")

/** 1–10 heard long ago, 11–20 never heard. */
private val episodes = (1..20).map { number ->
    if (number <= 10) {
        TimelineEntry("e$number", number, 1, now - 400.days)
    } else {
        TimelineEntry("e$number", number, 0, null)
    }
}

private fun on(lane: Lane, number: Int, finished: Boolean = false) =
    LaneState(lane, "e$number", finished)

private fun ids(vararg numbers: Int) = numbers.map { "e$it" }

class DownloadRulesTest {
    private fun wanted(
        activeLane: Lane,
        vararg states: LaneState,
        timeline: List<TimelineEntry> = episodes
    ) = wantedDownloads(activeLane, states.associateBy { it.lane }, timeline, now)

    @Test
    fun `each lane keeps its episode and the three after it, the active lane first`() {
        val marker = on(Lane.CHRONOLOGICAL, 2)

        assertEquals(ids(2, 3, 4, 5, 11, 12, 13, 14), wanted(Lane.CHRONOLOGICAL, marker))
        assertEquals(ids(11, 12, 13, 14, 2, 3, 4, 5), wanted(Lane.UNHEARD, marker))
    }

    @Test
    fun `an episode two lanes want is listed once`() {
        assertEquals(ids(11, 12, 13, 14), wanted(Lane.CHRONOLOGICAL, on(Lane.CHRONOLOGICAL, 11)))
    }

    @Test
    fun `an inactive unheard lane wants what switching to it would play`() {
        val states = arrayOf(on(Lane.CHRONOLOGICAL, 2), on(Lane.UNHEARD, 5))

        assertEquals(ids(2, 3, 4, 5, 11, 12, 13, 14), wanted(Lane.CHRONOLOGICAL, *states))
    }

    @Test
    fun `an active unheard lane keeps its episode, even once that has been heard`() {
        val states = arrayOf(on(Lane.CHRONOLOGICAL, 2), on(Lane.UNHEARD, 5))

        assertEquals(ids(5, 11, 12, 13, 2, 3, 4), wanted(Lane.UNHEARD, *states))
    }

    @Test
    fun `an active detour is kept like the other lanes`() {
        val states = arrayOf(on(Lane.CHRONOLOGICAL, 15), on(Lane.DETOUR, 3))

        assertEquals(
            ids(3, 4, 5, 6, 15, 16, 17, 18, 11, 12, 13, 14),
            wanted(Lane.DETOUR, *states)
        )
    }

    @Test
    fun `an inactive detour is not kept`() {
        val states = arrayOf(on(Lane.CHRONOLOGICAL, 15), on(Lane.DETOUR, 3))

        assertEquals(ids(15, 16, 17, 18, 11, 12, 13, 14), wanted(Lane.CHRONOLOGICAL, *states))
    }

    @Test
    fun `a detour wants what it would play, not what it skips`() {
        val timeline = episodes.map {
            if (it.id == "e4") it.copy(lastHeardAt = now - 10.days) else it
        }
        val states = arrayOf(on(Lane.CHRONOLOGICAL, 15), on(Lane.DETOUR, 3))

        assertEquals(
            ids(3, 5, 6, 7, 15, 16, 17, 18, 11, 12, 13, 14),
            wanted(Lane.DETOUR, *states, timeline = timeline)
        )
    }

    @Test
    fun `a lane about to run out wants the marker episodes it hands over to`() {
        val states = arrayOf(on(Lane.CHRONOLOGICAL, 2), on(Lane.DETOUR, 9))

        assertEquals(
            ids(9, 10, 2, 3, 4, 5, 11, 12),
            wanted(Lane.DETOUR, *states, timeline = episodes.take(12))
        )
    }

    @Test
    fun `after handing over, what follows is the chronological lane's choice`() {
        val states = arrayOf(on(Lane.CHRONOLOGICAL, 2), on(Lane.UNHEARD, 12))

        assertEquals(
            ids(12, 2, 3, 4, 5),
            wanted(Lane.UNHEARD, *states, timeline = episodes.take(12))
        )
    }

    @Test
    fun `a finished marker wants the episodes after it`() {
        val marker = on(Lane.CHRONOLOGICAL, 2, finished = true)

        assertEquals(ids(3, 4, 5, 6, 11, 12, 13, 14), wanted(Lane.CHRONOLOGICAL, marker))
    }

    @Test
    fun `the newest episode has nothing after it`() {
        val marker = on(Lane.CHRONOLOGICAL, 10)

        assertEquals(ids(10), wanted(Lane.CHRONOLOGICAL, marker, timeline = episodes.take(10)))
    }

    @Test
    fun `nothing is wanted without episodes`() {
        assertEquals(emptyList<String>(), wanted(Lane.CHRONOLOGICAL, timeline = emptyList()))
    }
}
