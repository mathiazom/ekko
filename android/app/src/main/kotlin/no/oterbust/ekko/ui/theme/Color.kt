package no.oterbust.ekko.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

// The palette of docs/design/prototype.html.
private val background = Color(0xFF1A1614)
private val surface = Color(0xFF2A2320)
private val raisedSurface = Color(0xFF3A302B)
private val ink = Color(0xFFF3ECE6)
private val subtleInk = Color(0xFFA99D94)
private val accent = Color(0xFF8FCB9B)
private val accentContainer = Color(0xFF2C3B2F)
private val amber = Color(0xFFE8B062)
private val amberContainer = Color(0xFF3B2E1F)
private val clay = Color(0xFFE07A5F)
private val clayContainer = Color(0xFF3E2620)

// Material components pick their colors from these roles: tonal buttons take secondaryContainer,
// sheets, cards and dialogs the surfaceContainer roles.
internal val ekkoColorScheme = darkColorScheme(
    primary = accent,
    onPrimary = background,
    primaryContainer = accentContainer,
    onPrimaryContainer = accent,
    secondary = accent,
    onSecondary = background,
    secondaryContainer = raisedSurface,
    onSecondaryContainer = ink,
    tertiary = amber,
    onTertiary = background,
    tertiaryContainer = amberContainer,
    onTertiaryContainer = amber,
    error = clay,
    onError = background,
    errorContainer = clayContainer,
    onErrorContainer = clay,
    background = background,
    onBackground = ink,
    surface = background,
    onSurface = ink,
    surfaceVariant = raisedSurface,
    onSurfaceVariant = subtleInk,
    surfaceContainerLowest = background,
    surfaceContainerLow = surface,
    surfaceContainer = surface,
    surfaceContainerHigh = surface,
    surfaceContainerHighest = surface,
    inverseSurface = ink,
    inverseOnSurface = background,
    outline = subtleInk,
    outlineVariant = raisedSurface,
    scrim = Color(0xFF0A0807)
)

data class WarningColors(val content: Color, val container: Color)

/** Longer running text, between [ink] and the subtle one in weight. */
val bodyInk = Color(0xFFDCD2CA)

/** The chronological marker dot where it sits on [ink]. */
val markerOnInk = Color(0xFF3C6B47)

// Not Material roles: tertiary and error have these values, but say nothing about severity.
val amberColors = WarningColors(amber, amberContainer)
val redColors = WarningColors(clay, clayContainer)
