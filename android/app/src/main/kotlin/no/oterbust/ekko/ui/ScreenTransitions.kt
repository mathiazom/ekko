package no.oterbust.ekko.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset

// How one screen gives way to another (docs/ux.md).

// Forward and back are Material 3's horizontal shared axis, with the values Navigation 3 has on
// its main branch.
private const val SLIDE_FRACTION = 0.2f
private val sharedAxisFade =
    tween<Float>(durationMillis = 90, delayMillis = 50, easing = LinearEasing)

internal val forwardTransition: ContentTransform =
    (slideInHorizontally { (it * SLIDE_FRACTION).toInt() } + fadeIn(sharedAxisFade)) togetherWith
        (slideOutHorizontally { (-it * SLIDE_FRACTION).toInt() } + fadeOut(sharedAxisFade))

internal val backTransition: ContentTransform =
    (
        (slideInHorizontally { (-it * SLIDE_FRACTION).toInt() } + fadeIn(sharedAxisFade))
            togetherWith
            (slideOutHorizontally { (it * SLIDE_FRACTION).toInt() } + fadeOut(sharedAxisFade))
        ).apply { targetContentZIndex = -1f }

// The back gesture shows the screen leaving the way it came: the same slide, spread over the whole
// swipe. The fade through at 35 % is from Android's design guidance:
// https://developer.android.com/design/ui/mobile/guides/patterns/predictive-back
// The gesture's progress seeks through this transition, so a share of the duration is the same
// share of the swipe.
private const val BACK_PREVIEW_MILLIS = 300
private const val FADE_THROUGH_MILLIS = (BACK_PREVIEW_MILLIS * 0.35f).toInt()

internal val predictiveBackTransition: ContentTransform = run {
    val slide = tween<IntOffset>(BACK_PREVIEW_MILLIS, easing = LinearEasing)
    val fadeOutFirst = tween<Float>(FADE_THROUGH_MILLIS, easing = LinearEasing)
    val fadeInAfter = tween<Float>(
        durationMillis = BACK_PREVIEW_MILLIS - FADE_THROUGH_MILLIS,
        delayMillis = FADE_THROUGH_MILLIS,
        easing = LinearEasing
    )
    (
        slideInHorizontally(slide) {
            (-it * SLIDE_FRACTION).toInt()
        } + fadeIn(fadeInAfter)
        ) togetherWith
        (slideOutHorizontally(slide) { (it * SLIDE_FRACTION).toInt() } + fadeOut(fadeOutFirst))
}
