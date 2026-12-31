package no.oterbust.ekko.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.Player

/**
 * Plays [episodeId] as soon as it is the player's current item, and only that once.
 *
 * The screen picks an episode by writing to Room, and QueueSync loads it a little later. Playing
 * before that would start the episode that is being left.
 */
class PlayWhenLoaded(private val player: Player, private val episodeId: String) : Player.Listener {

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        if (mediaItem?.mediaId != episodeId) return
        player.play()
        cancel()
    }

    fun start() {
        if (player.currentEpisodeId == episodeId) {
            player.play()
            return
        }
        player.addListener(this)
    }

    /** Gives up waiting. */
    fun cancel() {
        player.removeListener(this)
    }
}
