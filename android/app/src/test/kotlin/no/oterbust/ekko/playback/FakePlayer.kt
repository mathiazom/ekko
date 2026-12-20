package no.oterbust.ekko.playback

import androidx.media3.common.Player
import java.lang.reflect.Proxy

/**
 * A [Player] that records every call and answers the getters in [answers] by method name.
 * Anything else returns the default for its type. [androidx.media3.common.BasePlayer] makes
 * most of the convenience methods final, so a hand-written subclass can't observe them.
 */
class FakePlayer(private val answers: Map<String, Any?> = emptyMap()) {
    val calls = mutableListOf<String>()

    val player: Player = Proxy.newProxyInstance(
        Player::class.java.classLoader,
        arrayOf(Player::class.java)
    ) { _, method, _ ->
        if (method.name in answers) {
            answers[method.name]
        } else {
            calls += method.name
            when (method.returnType) {
                Boolean::class.javaPrimitiveType -> false
                Long::class.javaPrimitiveType -> 0L
                Int::class.javaPrimitiveType -> 0
                else -> null
            }
        }
    } as Player
}
