package no.oterbust.ekko.ui

import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.window.core.layout.WindowSizeClass

/** A phone on its side: too low to stack everything, so screens split in two panes. */
@Composable
fun isLowWindow(): Boolean = !currentWindowAdaptiveInfoV2().windowSizeClass
    .isHeightAtLeastBreakpoint(WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND)
