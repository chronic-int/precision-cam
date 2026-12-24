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

object CamColors {
    val Void = Color(0xFF040605)
    val Base = Color(0xFF0A0D0B)
    val Elevated = Color(0xFF121614)
    val Container = Color(0xFF181E1A)
    val Glass = Color(0xE60A0D0B)
    val Hairline = Color(0x1FFFFFFF)
    val HairlineStrong = Color(0x3DFFFFFF)
    val Ink = Color(0xFFF5F7F6)
    val Secondary = Color(0xFF9EAAA3)
    val Muted = Color(0xFF5A6660)
    val Sage = Color(0xFFB4D6BE)
    val Gold = Color(0xFFF5CA38)
    val Amber = Color(0xFFE5A93C)
    val Alert = Color(0xFFE05246)
    val RecordingRed = Color(0xFFE02E2E)
}
object CamMetrics {
    val TouchTarget = 48.dp
    val Shutter = 80.dp
    val CapsuleRadius = 28.dp
    val CardRadius = 20.dp
    val Gap = 8.dp
}
// One regular file per family; Compose synthesizes the heavier weights. Licences: assets/licenses.
private val SpaceGrotesk = FontFamily(Font(R.font.space_grotesk, FontWeight.Normal))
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
        surfaceVariant = CamColors.Container, primary = CamColors.Sage, onPrimary = CamColors.Base,
        onSurface = CamColors.Ink, onBackground = CamColors.Ink, error = CamColors.Alert),
        typography = Typography(
            titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
            bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 19.sp),
            bodySmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp),
            labelLarge = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold),
        ).withFamily(SpaceGrotesk), content = content)
}
