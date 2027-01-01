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

class ExtraDownloadRulesTest {
    private fun extra(number: Int, daysAgo: Int = 0) =
        ExtraDownload("e$number", now - daysAgo.days, Lane.CHRONOLOGICAL)

    private fun next(
        count: Int,
        activeLane: Lane,
        vararg states: LaneState,
        alreadyWanted: List<String> = emptyList(),
        timeline: List<TimelineEntry> = episodes
    ) = nextExtras(
        count,
        activeLane,
        states.associateBy { it.lane },
        timeline,
        alreadyWanted.toSet(),
        now
    )

    @Test
    fun `extras are kept in playing order until heard`() {
        val extras = listOf(extra(14), extra(12))

        assertEquals(ids(12, 14), unheardExtras(extras, episodes))
    }

    @Test
    fun `an extra heard before it was asked for is kept`() {
        // Heard 400 days ago, asked for now.
        assertEquals(ids(3), unheardExtras(listOf(extra(3)), episodes))
    }

    @Test
    fun `an extra heard since it was asked for is done with`() {
        val timeline = listOf(TimelineEntry("e1", 1, 2, now - 1.days))

        assertEquals(emptyList<String>(), unheardExtras(listOf(extra(1, daysAgo = 2)), timeline))
    }

    @Test
    fun `an extra that has left the timeline is not kept`() {
        assertEquals(emptyList<String>(), unheardExtras(listOf(extra(99)), episodes))
    }

    @Test
    fun `extras are the next episodes of the active lane that are not wanted yet`() {
        val marker = on(Lane.CHRONOLOGICAL, 2)

        assertEquals(
            ids(6, 7, 9),
            next(3, Lane.CHRONOLOGICAL, marker, alreadyWanted = ids(2, 3, 4, 5, 8))
        )
    }

    @Test
    fun `a lane that runs out gives the extras there are`() {
        val marker = on(Lane.CHRONOLOGICAL, 18)

        assertEquals(ids(19, 20), next(10, Lane.CHRONOLOGICAL, marker, alreadyWanted = ids(18)))
    }

    @Test
    fun `extras in the unheard lane are unheard`() {
        val timeline = episodes.map {
            if (it.id == "e13") it.copy(listenCount = 1) else it
        }

        assertEquals(
            ids(12, 14, 15),
            next(
                3,
                Lane.UNHEARD,
                on(Lane.UNHEARD, 11),
                alreadyWanted = ids(11),
                timeline = timeline
            )
        )
    }

    @Test
    fun `extras in a detour skip the recently heard, then follow the marker`() {
        val timeline = episodes.map {
            if (it.id == "e9") it.copy(lastHeardAt = now - 1.days) else it
        }.take(10)
        val states = arrayOf(on(Lane.CHRONOLOGICAL, 2), on(Lane.DETOUR, 7))

        assertEquals(
            ids(8, 10, 2, 3),
            next(4, Lane.DETOUR, *states, alreadyWanted = ids(7), timeline = timeline)
        )
    }

    @Test
    fun `an episode the walk comes to twice counts once`() {
        // From 9 the detour plays 10, and then the marker on 8 leads over 9 and 10 again.
        val states = arrayOf(on(Lane.CHRONOLOGICAL, 8), on(Lane.DETOUR, 9))

        assertEquals(
            ids(10, 8, 11),
            next(3, Lane.DETOUR, *states, alreadyWanted = ids(9), timeline = episodes.take(11))
        )
    }

    @Test
    fun `the extras are downloaded after what the lanes want`() {
        val wanted = wantedDownloads(
            Lane.CHRONOLOGICAL,
            emptyMap(),
            episodes,
            now,
            extraIds = ids(2, 7)
        )

        assertEquals(ids(1, 2, 3, 4, 11, 12, 13, 14, 7), wanted)
    }
}

class DownloadGroupRulesTest {
    private fun extra(number: Int, lane: Lane) = ExtraDownload("e$number", now, lane)

    private fun kept(vararg numbers: Int) = LaneDownloadIds(ids(*numbers), emptyList())

    /** As a list, so that the order of the lanes counts. */
    private fun groups(
        activeLane: Lane,
        keptByLane: Map<Lane, List<String>>,
        vararg extras: ExtraDownload
    ) = groupDownloads(activeLane, keptByLane, extras.toList()).toList()

    @Test
    fun `the active lane comes first, the others in their usual order`() {
        val keptByLane = mapOf(
            Lane.CHRONOLOGICAL to ids(1),
            Lane.UNHEARD to ids(11),
            Lane.DETOUR to ids(5)
        )

        assertEquals(
            listOf(
                Lane.DETOUR to kept(5),
                Lane.CHRONOLOGICAL to kept(1),
                Lane.UNHEARD to kept(11)
            ),
            groups(Lane.DETOUR, keptByLane)
        )
    }

    @Test
    fun `an episode two lanes keep is shown in the first`() {
        val keptByLane = mapOf(Lane.CHRONOLOGICAL to ids(11, 12), Lane.UNHEARD to ids(12, 13))

        assertEquals(
            listOf(Lane.UNHEARD to kept(12, 13), Lane.CHRONOLOGICAL to kept(11)),
            groups(Lane.UNHEARD, keptByLane)
        )
    }

    @Test
    fun `extras are listed in the lane they were asked from, in the order given`() {
        val keptByLane = mapOf(Lane.CHRONOLOGICAL to ids(1), Lane.UNHEARD to ids(11))

        assertEquals(
            listOf(
                Lane.CHRONOLOGICAL to LaneDownloadIds(ids(1), ids(2, 3)),
                Lane.UNHEARD to LaneDownloadIds(ids(11), ids(12))
            ),
            groups(
                Lane.CHRONOLOGICAL,
                keptByLane,
                extra(2, Lane.CHRONOLOGICAL),
                extra(12, Lane.UNHEARD),
                extra(3, Lane.CHRONOLOGICAL)
            )
        )
    }

    @Test
    fun `an extra that any lane keeps is shown as kept`() {
        val keptByLane = mapOf(Lane.CHRONOLOGICAL to ids(1), Lane.UNHEARD to ids(11))

        assertEquals(
            listOf(Lane.CHRONOLOGICAL to kept(1), Lane.UNHEARD to kept(11)),
            groups(Lane.CHRONOLOGICAL, keptByLane, extra(11, Lane.CHRONOLOGICAL))
        )
    }

    @Test
    fun `a detour that was left still has its extras`() {
        val keptByLane = mapOf(Lane.CHRONOLOGICAL to ids(1))

        assertEquals(
            listOf(
                Lane.CHRONOLOGICAL to kept(1),
                Lane.DETOUR to LaneDownloadIds(emptyList(), ids(5))
            ),
            groups(Lane.CHRONOLOGICAL, keptByLane, extra(5, Lane.DETOUR))
        )
    }

    @Test
    fun `a lane with nothing to show is left out`() {
        val keptByLane = mapOf(Lane.CHRONOLOGICAL to ids(11), Lane.UNHEARD to ids(11))

        assertEquals(listOf(Lane.CHRONOLOGICAL to kept(11)), groups(Lane.CHRONOLOGICAL, keptByLane))
    }
}
