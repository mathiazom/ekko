package no.oterbust.ekko.playback

import no.oterbust.ekko.data.db.toEpisode
import no.oterbust.ekko.data.episodeEntity
import no.oterbust.ekko.model.Lane
import no.oterbust.ekko.model.QueuedEpisode
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EpisodeMediaItemTest {
    @Test
    fun `the player finds cached audio by episode id, not by address`() {
        val queued = QueuedEpisode(Lane.CHRONOLOGICAL, episodeEntity(1).toEpisode())

        val item = queued.toMediaItem("Kronologisk")

        assertEquals("rr:e1", item.localConfiguration?.customCacheKey)
    }
}
