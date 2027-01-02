package no.oterbust.ekko.ui.playerbar

import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavMetadataKey
import androidx.navigation3.runtime.contains
import androidx.navigation3.runtime.metadata
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneDecoratorStrategy
import androidx.navigation3.scene.SceneDecoratorStrategyScope
import androidx.navigation3.ui.LocalNavAnimatedContentScope

private object PlayerBarKey : NavMetadataKey<Boolean>

/** Metadata for the entries that have the player bar under them. */
val withPlayerBar = metadata { put(PlayerBarKey, true) }

/**
 * Puts [playerBar] under the scenes of entries marked [withPlayerBar]. Between two such scenes it
 * is a shared element, so it stays put while the screens above it move.
 *
 * After https://developer.android.com/guide/navigation/navigation-3/recipes/navscenedecorator,
 * without its movable content: the bar holds no state of its own, so each scene composes it.
 */
class PlayerBarSceneDecoratorStrategy<T : Any>(
    private val sharedTransitionScope: SharedTransitionScope,
    /** Whether [playerBar] draws anything. */
    private val isShown: State<Boolean>,
    private val playerBar: @Composable () -> Unit
) : SceneDecoratorStrategy<T> {
    override fun SceneDecoratorStrategyScope<T>.decorateScene(scene: Scene<T>): Scene<T> =
        if (PlayerBarKey in scene.metadata) {
            PlayerBarScene(scene, sharedTransitionScope, isShown, playerBar)
        } else {
            scene
        }
}

private data class PlayerBarScene<T : Any>(
    private val scene: Scene<T>,
    private val sharedTransitionScope: SharedTransitionScope,
    private val isShown: State<Boolean>,
    private val playerBar: @Composable () -> Unit
) : Scene<T> by scene {
    override val key = scene::class to scene.key

    override val content: @Composable () -> Unit = {
        val isBarShown by isShown
        // The bar covers the bottom edge, so the screen above must not pad for it as well.
        val covered = if (isBarShown) {
            Modifier.consumeWindowInsets(playerBarInsets.only(WindowInsetsSides.Bottom))
        } else {
            Modifier
        }
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).then(covered)) { scene.content() }
            with(sharedTransitionScope) {
                Box(
                    Modifier.sharedElement(
                        sharedContentState = rememberSharedContentState(PlayerBarKey),
                        animatedVisibilityScope = LocalNavAnimatedContentScope.current,
                        // Above the screens, should they be shared too.
                        zIndexInOverlay = 1f
                    )
                ) {
                    playerBar()
                }
            }
        }
    }
}
