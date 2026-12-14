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
 * Exact semantic design tokens from docs/ux/DESIGN_SYSTEM.md (v1.3).
 * Permanently dark-themed to preserve achromatic surround neutrality for white balance & skin tone judging.
 */
object PrecisionCamColors {
    // Surface & Scrim Tokens
    val SurfaceBase = Color(0xFF0B0D0C)
    val SurfaceElevated = Color(0xFF101412)
    val SurfaceContainer = Color(0xFF1A201D)
    val SurfaceHover = Color(0xFF222A26)
    val ScrimTranslucent = Color(0xBF0B0D0C) // 75% alpha
    val ScrimHeavy = Color(0xE60B0D0C) // 90% alpha
    val BorderHairline = Color(0x33E4EAE6) // 20% alpha
    val BorderStrong = Color(0x5CB4D6BE) // 36% alpha

    // Content & Accent Tokens
    val InkPrimary = Color(0xFFF2F5F3)
    val InkSecondary = Color(0xFFB5C0BA)
    val InkDisabled = Color(0xFF68736D)
    val AccentVerified = Color(0xFFB4D6BE)
    val AccentPrecision = Color(0xFF68B684)
    val AccentOverride = Color(0xFFE5A93C)
    val AccentRecording = Color(0xFFE05246)
    val FocusActive = Color(0xFFF7D154)
    val FocusKeyline = Color(0xCC000000)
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
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.2).sp,
    )

    val TitleMode = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 1.2.sp,
    )

    val TelemetryValue = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.4.sp,
        fontFeatureSettings = "tnum",
    )

    val TelemetryLabel = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        letterSpacing = 0.8.sp,
    )

    val BodyPrimary = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp,
    )

    val BodyCaption = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
    )
}

private val PrecisionDarkColorScheme = darkColorScheme(
    primary = PrecisionCamColors.AccentVerified,
    onPrimary = PrecisionCamColors.SurfaceBase,
    primaryContainer = PrecisionCamColors.SurfaceContainer,
    onPrimaryContainer = PrecisionCamColors.AccentVerified,
    secondary = PrecisionCamColors.AccentPrecision,
    onSecondary = PrecisionCamColors.SurfaceBase,
    secondaryContainer = PrecisionCamColors.SurfaceContainer,
    onSecondaryContainer = PrecisionCamColors.InkPrimary,
    tertiary = PrecisionCamColors.AccentOverride,
    onTertiary = PrecisionCamColors.SurfaceBase,
    error = PrecisionCamColors.AccentRecording,
    onError = PrecisionCamColors.InkPrimary,
    background = PrecisionCamColors.SurfaceBase,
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
