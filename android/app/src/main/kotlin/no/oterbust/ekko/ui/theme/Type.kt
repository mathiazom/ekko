package no.oterbust.ekko.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import no.oterbust.ekko.R

// Both are variable fonts: one file holds every weight, but each weight has to be listed.
@OptIn(ExperimentalTextApi::class)
private fun variableFont(resourceId: Int, weight: FontWeight) = Font(
    resId = resourceId,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
)

private val bodyFont = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)
        .map { variableFont(R.font.inter, it) }
)

private val headingFont = FontFamily(
    listOf(FontWeight.Bold, FontWeight.ExtraBold)
        .map { variableFont(R.font.bricolage_grotesque, it) }
)

private val defaults = Typography()

private fun TextStyle.asHeading() =
    copy(fontFamily = headingFont, fontWeight = FontWeight.ExtraBold)

internal val ekkoTypography = Typography(
    displayLarge = defaults.displayLarge.asHeading(),
    displayMedium = defaults.displayMedium.asHeading(),
    displaySmall = defaults.displaySmall.asHeading(),
    headlineLarge = defaults.headlineLarge.asHeading(),
    headlineMedium = defaults.headlineMedium.asHeading(),
    headlineSmall = defaults.headlineSmall.asHeading(),
    titleLarge = defaults.titleLarge.asHeading(),
    titleMedium = defaults.titleMedium.copy(fontFamily = bodyFont),
    titleSmall = defaults.titleSmall.copy(fontFamily = bodyFont),
    bodyLarge = defaults.bodyLarge.copy(fontFamily = bodyFont),
    bodyMedium = defaults.bodyMedium.copy(fontFamily = bodyFont),
    bodySmall = defaults.bodySmall.copy(fontFamily = bodyFont),
    labelLarge = defaults.labelLarge.copy(fontFamily = bodyFont),
    labelMedium = defaults.labelMedium.copy(fontFamily = bodyFont),
    labelSmall = defaults.labelSmall.copy(fontFamily = bodyFont)
)
