package com.precisioncam.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.precisioncam.app.R

/**
 * Ultra-refined dark optical instrument palette blending Precision Cam's achromatic neutrality
 * with flagship iPhone Camera frosted dark glass and crisp optical gold accents.
 */
object PrecisionCamColors {
    // Pure Obsidian & Frosted Glass Surfaces
    val PureBlack = Color(0xFF000000)
    val SurfaceBase = Color(0xFF080A09)
    val SurfaceElevated = Color(0xFF111413)
    val SurfaceContainer = Color(0xFF1B201E)
    val SurfaceHover = Color(0xFF252B28)
    val GlassSurface = Color(0x88141716) // 53% translucent obsidian glass
    val GlassSurfaceActive = Color(0xB8202623) // 72% elevated glass
    val GlassBorder = Color(0x2EFFFFFF) // Subtle 18% specular hairline
    val ScrimTranslucent = Color(0xA6000000) // 65% vignette scrim
    val ScrimHeavy = Color(0xE6080A09) // 90% modal scrim
    val BorderHairline = Color(0x28E8EEEA)
    val BorderStrong = Color(0x66FFD60A)

    // Content & Iconic Optical Accents
    val InkPrimary = Color(0xFFF7F9F8)
    val InkSecondary = Color(0xFFAAB4AE)
    val InkDisabled = Color(0xFF5D6661)
    val OpticalGold = Color(0xFFFFD60A) // Iconic active mode / focus / zoom accent
    val AccentVerified = Color(0xFFB4D6BE) // Verified hardware & session proof
    val AccentPrecision = Color(0xFF68B684) // Verified active / level aligned
    val AccentOverride = Color(0xFFF5B041) // Manual override / fallback / retained media
    val AccentRecording = Color(0xFFFF3B30) // Flagship crimson tally red
    val FocusActive = Color(0xFFFFD60A)
    val FocusKeyline = Color(0xB3000000)
}

val SpaceGroteskFontFamily = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Normal),
    Font(R.font.space_grotesk, FontWeight.Medium),
    Font(R.font.space_grotesk, FontWeight.SemiBold),
    Font(R.font.space_grotesk, FontWeight.Bold),
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono, FontWeight.Bold),
)

object PrecisionCamType {
    val DisplayHero = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp,
    )

    val TitleMode = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.5.sp,
        lineHeight = 16.sp,
        letterSpacing = 1.4.sp,
    )

    val TelemetryValue = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.5.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
        fontFeatureSettings = "tnum",
    )

    val TelemetryLabel = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        letterSpacing = 0.9.sp,
    )

    val BodyPrimary = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.5.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.sp,
    )

    val BodyCaption = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp,
    )
}

private val PrecisionDarkColorScheme = darkColorScheme(
    primary = PrecisionCamColors.OpticalGold,
    onPrimary = PrecisionCamColors.PureBlack,
    primaryContainer = PrecisionCamColors.SurfaceContainer,
    onPrimaryContainer = PrecisionCamColors.OpticalGold,
    secondary = PrecisionCamColors.AccentVerified,
    onSecondary = PrecisionCamColors.PureBlack,
    secondaryContainer = PrecisionCamColors.SurfaceContainer,
    onSecondaryContainer = PrecisionCamColors.InkPrimary,
    tertiary = PrecisionCamColors.AccentOverride,
    onTertiary = PrecisionCamColors.PureBlack,
    error = PrecisionCamColors.AccentRecording,
    onError = PrecisionCamColors.InkPrimary,
    background = PrecisionCamColors.PureBlack,
    onBackground = PrecisionCamColors.InkPrimary,
    surface = PrecisionCamColors.SurfaceElevated,
    onSurface = PrecisionCamColors.InkPrimary,
    surfaceVariant = PrecisionCamColors.SurfaceContainer,
    onSurfaceVariant = PrecisionCamColors.InkSecondary,
    outline = PrecisionCamColors.BorderHairline,
    outlineVariant = PrecisionCamColors.BorderHairline,
)

private val PrecisionMaterialTypography = Typography(
    headlineLarge = PrecisionCamType.DisplayHero,
    titleMedium = PrecisionCamType.TitleMode,
    titleSmall = PrecisionCamType.TelemetryValue,
    labelLarge = PrecisionCamType.TitleMode,
    labelMedium = PrecisionCamType.TelemetryValue,
    labelSmall = PrecisionCamType.TelemetryLabel,
    bodyLarge = PrecisionCamType.BodyPrimary,
    bodyMedium = PrecisionCamType.BodyPrimary,
    bodySmall = PrecisionCamType.BodyCaption,
)

@Composable
fun PrecisionCamTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PrecisionDarkColorScheme,
        typography = PrecisionMaterialTypography,
        content = content,
    )
}
