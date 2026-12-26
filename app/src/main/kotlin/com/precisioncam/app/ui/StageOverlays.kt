package com.precisioncam.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.precisioncam.app.R
import com.precisioncam.app.camera.SensorStage
import com.precisioncam.app.camera.SensorWork
import com.precisioncam.core.device.ZoomCapability
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs

/** Text inside fixed badges: it grows with the reader's setting only as far as the badge can hold. */
@Composable internal fun badgeText(size: Int, limit: Float = 1.25f) = LocalDensity.current.let { (size * minOf(it.fontScale, limit) / it.fontScale).sp }

/** Stops inside this camera's real range. The active one shows the ratio of the picture and opens the full control. */
internal fun zoomStops(range: ZoomCapability): List<Float> = buildList {
    if (range.minRatio < 0.95) add(range.minRatio.toFloat())
    add(1f.coerceIn(range.minRatio.toFloat(), range.maxRatio.toFloat()))
    for (stop in listOf(2f, 5f)) if (range.maxRatio >= stop) add(stop)
}.distinct()

@Composable internal fun ZoomPills(range: ZoomCapability, /** Where the zoom is or is going to. */ target: Float, /** What it is at this moment. */ now: () -> Float, enabled: Boolean, select: (Float) -> Unit, more: () -> Unit, modifier: Modifier = Modifier) {
    val locale = LocalLocale.current.platformLocale
    val stops = remember(range) { zoomStops(range) }
    val active = stops.minBy { abs(it - target) / it }; val ratio = now()
    val title = stringResource(R.string.zoom_control)
    fun number(value: Float): String = if (abs(value - Math.round(value)) < 0.05f) Math.round(value).toString() else String.format(locale, "%.1f", value)
    Row(modifier.background(CamColors.Glass, CircleShape), verticalAlignment = Alignment.CenterVertically) {
        stops.forEach { stop ->
            val isActive = stop == active
            val state = stringResource(R.string.zoom_ratio_state, number(if (isActive) ratio else stop))
            val size by animateDpAsState(if (isActive) 38.dp else 30.dp, label = "Zoom stop")
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button) { if (isActive) more() else select(stop) }
                .clearAndSetSemantics { contentDescription = title; stateDescription = state; role = Role.Button; selected = isActive
                    if (enabled) onClick { if (isActive) more() else select(stop); true } else disabled() }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(size).background(CamColors.Glass, CircleShape), contentAlignment = Alignment.Center) {
                    Text(if (isActive) "${number(ratio)}×" else number(stop).removePrefix("0"), color = if (isActive) CamColors.Gold else CamColors.Ink,
                        fontSize = badgeText(if (isActive) 13 else 12, 1.1f), lineHeight = badgeText(16, 1.1f), fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}

/** Short messages float over the picture instead of moving the controls. Problems stay until something changes. */
@Composable internal fun StatusPill(message: String?, persistent: Boolean, warning: Boolean, modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(false) }
    var last by remember { mutableStateOf("") }
    LaunchedEffect(message, persistent) {
        if (message == null) { visible = false; return@LaunchedEffect }
        last = message; visible = true
        if (!persistent) { delay(3_000); visible = false }
    }
    AnimatedVisibility(visible, modifier, enter = fadeIn(), exit = fadeOut()) {
        Text(last, Modifier.padding(horizontal = 56.dp, vertical = 12.dp).background(CamColors.Void.copy(alpha = 0.62f), RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 7.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }, color = if (warning) CamColors.Amber else CamColors.Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
    }
}

/** The picture darkens for a moment when a photo is taken: the answer to the press, before anything is stored. */
@Composable internal fun BoxScope.ShutterBlink(exposing: Boolean) {
    val shade = remember { Animatable(0f) }
    var last by remember { mutableLongStateOf(0L) }
    // Waiting for the lens and exposing are two steps of one photo and get one answer.
    LaunchedEffect(exposing) { val now = android.os.SystemClock.uptimeMillis(); if (exposing && now - last > 500) { last = now; shade.snapTo(0.75f); shade.animateTo(0f, tween(220)) } else shade.snapTo(0f) }
    if (shade.value > 0f) Box(Modifier.matchParentSize().graphicsLayer { alpha = shade.value }.background(CamColors.Void, RoundedCornerShape(CamMetrics.StageRadius)))
}

/** Keeps the last view on screen while another session owns the camera, and says what is happening. */
@Composable internal fun SensorOverlay(work: SensorWork, live: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (!live) {
            Box(Modifier.fillMaxSize().background(CamColors.Void))
            work.frozen?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize().clip(RoundedCornerShape(CamMetrics.StageRadius)), contentScale = ContentScale.Fit, alpha = 0.6f) }
        }
        Column(Modifier.padding(24.dp).background(CamColors.Void.copy(alpha = 0.62f), RoundedCornerShape(20.dp)).padding(horizontal = 22.dp, vertical = 18.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CircularProgressIndicator(Modifier.size(28.dp), color = CamColors.Gold, strokeWidth = 3.dp)
            Text(when (work.stage) {
                SensorStage.PREPARING -> stringResource(R.string.sensor_preparing, work.megapixels)
                SensorStage.EXPOSING -> if (work.frames > 1) pluralStringResource(R.plurals.sensor_burst, work.frames, work.frames) else stringResource(R.string.sensor_exposing, work.megapixels)
                SensorStage.PROCESSING -> pluralStringResource(R.plurals.sensor_processing, work.frames, work.frames)
                SensorStage.SAVING -> String.format(Locale.ROOT, "%s · %d MP", stringResource(R.string.sensor_saving), work.megapixels)
            }, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, textAlign = TextAlign.Center)
            if (work.stage == SensorStage.PREPARING || work.stage == SensorStage.EXPOSING) Text(stringResource(R.string.sensor_hold), color = CamColors.Secondary, fontSize = 13.sp)
        }
    }
}
