package com.precisioncam.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object CamColors {
    val Void = Color(0xFF050706)
    val Base = Color(0xFF0A0D0B)
    val Elevated = Color(0xFF121614)
    val Container = Color(0xFF1B211D)
    val Glass = Color(0xD9121614)
    val Hairline = Color(0x40E2E8E4)
    val Ink = Color(0xFFF5F7F6)
    val Secondary = Color(0xFFA6B2AC)
    val Sage = Color(0xFFB4D6BE)
    val Gold = Color(0xFFF7D154)
    val Amber = Color(0xFFE5A93C)
    val Alert = Color(0xFFE05246)
}
val CamTelemetry = TextStyle(fontSize = 14.sp, fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")

@Composable fun ObsidianTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = darkColorScheme(background = CamColors.Base, surface = CamColors.Elevated,
        surfaceVariant = CamColors.Container, primary = CamColors.Sage, onPrimary = CamColors.Base,
        onSurface = CamColors.Ink, onBackground = CamColors.Ink, error = CamColors.Alert), content = content)
}
