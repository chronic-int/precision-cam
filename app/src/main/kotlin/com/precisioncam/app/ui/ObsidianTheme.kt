package com.precisioncam.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import com.precisioncam.app.R

/** Black glass, white controls and one gold accent for what is active. */
object CamColors {
    val Void = Color(0xFF000000)
    val Base = Color(0xFF000000)
    val Elevated = Color(0xFF1C1C1E)
    val Container = Color(0xFF2C2C2E)
    val Glass = Color(0x73000000)
    /** Behind controls that stand on the picture itself. */ val Shade = Color(0x80000000)
    /** Behind words and icons that have to be readable over any picture. */ val Panel = Color(0xD9101012)
    val Hairline = Color(0x1FFFFFFF)
    val HairlineStrong = Color(0x3DFFFFFF)
    val Ink = Color(0xFFFFFFFF)
    val Secondary = Color(0xFFAEAEB2)
    val Muted = Color(0xFF636366)
    val Sage = Color(0xFF32D74B)
    val Gold = Color(0xFFFFD60A)
    val Amber = Color(0xFFFF9F0A)
    val Alert = Color(0xFFFF453A)
    val RecordingRed = Color(0xFFFF3B30)
}
object CamMetrics {
    val TouchTarget = 48.dp
    val Shutter = 76.dp
    val CapsuleRadius = 28.dp
    val CardRadius = 20.dp
    val Gap = 8.dp
}
// Controls use the phone's own typeface; only technical read-outs are monospaced. Licence: assets/licenses.
private val JetBrainsMono = FontFamily(Font(R.font.jetbrains_mono, FontWeight.Normal))
private fun Typography.withFamily(family: FontFamily) = Typography(
    displayLarge.copy(fontFamily = family), displayMedium.copy(fontFamily = family), displaySmall.copy(fontFamily = family),
    headlineLarge.copy(fontFamily = family), headlineMedium.copy(fontFamily = family), headlineSmall.copy(fontFamily = family),
    titleLarge.copy(fontFamily = family), titleMedium.copy(fontFamily = family), titleSmall.copy(fontFamily = family),
    bodyLarge.copy(fontFamily = family), bodyMedium.copy(fontFamily = family), bodySmall.copy(fontFamily = family),
    labelLarge.copy(fontFamily = family), labelMedium.copy(fontFamily = family), labelSmall.copy(fontFamily = family))
val CamTelemetry = TextStyle(fontSize = 14.sp, fontFamily = JetBrainsMono,
    fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")

@Composable fun ObsidianTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = darkColorScheme(background = CamColors.Base, surface = CamColors.Elevated,
        surfaceVariant = CamColors.Container, primary = CamColors.Gold, onPrimary = CamColors.Void,
        secondaryContainer = CamColors.Gold, onSecondaryContainer = CamColors.Void, onSurfaceVariant = CamColors.Secondary, outline = CamColors.Muted,
        onSurface = CamColors.Ink, onBackground = CamColors.Ink, error = CamColors.Alert),
        typography = Typography(
            titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
            bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 19.sp),
            bodySmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp),
            labelLarge = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold),
        ), content = content)
}
