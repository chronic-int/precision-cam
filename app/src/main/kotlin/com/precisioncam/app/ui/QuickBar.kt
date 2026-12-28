package com.precisioncam.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.precisioncam.app.R
import com.precisioncam.app.camera.CameraCoordinator
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.core.camera.*
import com.precisioncam.core.video.FrameRate
import com.precisioncam.core.video.SteadyChoice
import kotlin.math.abs

/** Lines over the viewfinder that help to compose. [setLevel] is null on a phone that cannot feel which way is down. */
internal class Guides(val grid: Boolean, val cross: Boolean, val level: Boolean, val setGrid: (Boolean) -> Unit, val setCross: (Boolean) -> Unit, val setLevel: ((Boolean) -> Unit)?)

/** Up opens and down closes, wherever the finger starts. Touches and sideways movements pass through. */
internal fun Modifier.verticalSwipe(up: () -> Unit, down: () -> Unit): Modifier = composed {
    val upward by rememberUpdatedState(up); val downward by rememberUpdatedState(down)
    Modifier.pointerInput(Unit) {
        var way = 0f; var done = false
        detectVerticalDragGestures(onDragStart = { way = 0f; done = false }) { change, amount ->
            change.consume(); way += amount
            if (!done && abs(way) > 28.dp.toPx()) { done = true; if (way < 0) upward() else downward() }
        }
    }
}

/** What everybody writes the same way, or null for the one that has a name. */
internal fun formatNumbers(format: PhotoFormat): String? = when (format) { PhotoFormat.CLASSIC -> "4:3"; PhotoFormat.WIDE -> "16:9"; PhotoFormat.SQUARE -> "1:1"; PhotoFormat.SCREEN -> null }
@Composable internal fun formatName(format: PhotoFormat): String = formatNumbers(format) ?: stringResource(R.string.format_screen)

/** The outline of a photo of that shape, standing as the phone does. */
@Composable internal fun FormatGlyph(ratio: Double, color: Color, modifier: Modifier = Modifier) = Canvas(modifier.size(24.dp)) {
    val high = 20.dp.toPx() * if (ratio < 1.2) 0.8f else 1f; val wide = (high / ratio).toFloat(); val line = 1.8.dp.toPx()
    drawRoundRect(color, Offset((size.width - wide) / 2, (size.height - high) / 2), Size(wide, high), CornerRadius(2.5.dp.toPx()), style = Stroke(line))
}

/** All four shapes side by side, so that nobody has to step through them. */
@Composable private fun FormatRow(chosen: PhotoFormat, screen: Double, enabled: Boolean, choose: (PhotoFormat) -> Unit) {
    val title = stringResource(R.string.format_label)
    Row(Modifier.fillMaxWidth().semantics { contentDescription = title }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PhotoFormat.entries.forEach { format -> val active = format == chosen; val name = formatName(format)
            val back by animateColorAsState(if (active) CamColors.Gold else CamColors.Container, label = "Format"); val ink = (if (active) CamColors.Void else CamColors.Ink).copy(alpha = if (enabled) 1f else 0.4f)
            Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).background(back).selectable(active, enabled = enabled, role = Role.RadioButton) { if (!active) choose(format) }
                .semantics { contentDescription = name }.padding(horizontal = 2.dp), Arrangement.Center, Alignment.CenterVertically) {
                FormatGlyph(format.ratio(screen), ink)
                formatNumbers(format)?.let { Text(it, Modifier.padding(start = 3.dp), color = ink, fontSize = badgeText(12), fontWeight = FontWeight.SemiBold, maxLines = 1) }
            } }
    }
}

/** What is wanted between two photos, within reach of the thumb. Everything else stays in the settings. */
@Composable internal fun QuickBar(model: CameraUiState, controller: CameraCoordinator, guides: Guides, openEv: (() -> Unit)?, requestAudio: () -> Unit, settings: (() -> Unit)?, close: () -> Unit, modifier: Modifier = Modifier) {
    val enabled = navigationEnabled(model) && model.camera.preview == PreviewLifecycle.ACTIVE; val photo = model.camera.mode == CameraMode.PHOTO; val video = model.recording
    val label = stringResource(R.string.quick_options)
    val film = if (photo || video.qualities.isEmpty()) emptyList() else buildList {
        val quality = video.selectedQuality
        if (quality != null) add(Tile(stringResource(R.string.video_quality_label), stringResource(R.string.quick_quality), qualityName(quality), quality == "UHD", CameraGlyph.FILM, enabled && video.eligibleQualities.size > 1) {
            controller.selectVideoQuality(video.eligibleQualities[(video.eligibleQualities.indexOf(quality) + 1) % video.eligibleQualities.size]) })
        if (!ownSpeed(model.shownMode)) {
            if (video.rates.size > 1) add(Tile(stringResource(R.string.video_rate_label), stringResource(R.string.quick_rate), "${video.rate.fps} fps", video.rate == FrameRate.SMOOTH, CameraGlyph.SLOW, enabled) { controller.selectFrameRate(video.rates[(video.rates.indexOf(video.rate) + 1) % video.rates.size]) })
            add(Tile(stringResource(R.string.video_steady_label), stringResource(R.string.quick_steady), stringResource(steadyName(video.steady)), video.steady != SteadyChoice.OFF, if (video.steady == SteadyChoice.OFF) CameraGlyph.STEADY_OFF else CameraGlyph.STEADY, enabled) {
                controller.setVideoSteady(SteadyChoice.entries[(video.steady.ordinal + 1) % SteadyChoice.entries.size]) })
        }
        add(Tile(stringResource(R.string.video_microphone), stringResource(R.string.quick_sound), stringResource(if (video.audioRequested) R.string.settings_on else R.string.settings_off), video.audioRequested, if (video.audioRequested) CameraGlyph.MIC else CameraGlyph.MIC_OFF, enabled) { if (video.audioRequested) controller.setVideoAudio(false) else requestAudio() })
    }
    val size = (model.activeResolution?.size ?: model.photoDimensions)?.let(model::kept)
    val sizes = if (!photo || size == null || model.resolutionOptions.isEmpty() || model.scene !in setOf(CameraMode.PHOTO, CameraMode.PRO_PHOTO, CameraMode.HIGH_RESOLUTION)) emptyList() else
        listOf(Tile(stringResource(R.string.resolution_label), stringResource(R.string.resolution_label), "$size MP", model.activeResolution != null, CameraGlyph.WIDE, enabled) { controller.cycleResolution() })
    val aids = if (model.shownMode == CameraMode.PRO_PHOTO || model.shownMode == CameraMode.PRO_VIDEO) aidTiles(model, controller) else emptyList()
    val tiles = film + sizes + aids + sharedTiles(model, controller, enabled, guides, openEv?.let { open -> { close(); open() } }) +
        listOfNotNull(settings?.let { all -> Tile(stringResource(R.string.quick_settings), stringResource(R.string.quick_more), "", false, CameraGlyph.ADJUST) { close(); all() } })
    Column(modifier.padding(horizontal = 8.dp).widthIn(max = 460.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(CamColors.Panel).verticalSwipe({}, close)
        .semantics { contentDescription = label; isTraversalGroup = true }.padding(start = 10.dp, end = 10.dp, bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        // The handle says that the panel can be pushed down again, and a touch does the same.
        val hide = stringResource(R.string.quick_close)
        Box(Modifier.fillMaxWidth().height(24.dp).clickable(role = Role.Button, onClick = close).semantics { contentDescription = hide }, contentAlignment = Alignment.Center) { Box(Modifier.size(36.dp, 4.dp).background(CamColors.Secondary, CircleShape)) }
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (photo && model.shownMode != CameraMode.DOCUMENT) FormatRow(model.format, model.screenRatio, !model.captureInFlight && model.countdown == null) { controller.selectFormat(it) }
            if (photo && styled(model.shownMode)) StyleRow(model.wishes.style, !model.captureInFlight) { style -> controller.wish { it.copy(style = style) } }
            SettingTiles(tiles, 4, low = true)
        }
    }
}
