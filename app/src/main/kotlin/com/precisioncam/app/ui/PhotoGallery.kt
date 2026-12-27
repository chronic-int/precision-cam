package com.precisioncam.app.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.text.format.Formatter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.exifinterface.media.ExifInterface
import com.precisioncam.app.R
import com.precisioncam.app.media.PhotoThumbnail
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A sign with its word below. [spoken] says more to somebody who cannot see where it stands. */
@Composable internal fun ViewerAction(label: String, glyph: CameraGlyph, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color = CamColors.Ink, progress: Float? = null, spoken: String? = null, action: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled, role = Role.Button, onClick = action).clearAndSetSemantics { contentDescription = spoken ?: label; role = Role.Button; if (enabled) onClick { action(); true } else disabled() }
        .heightIn(min = 56.dp).padding(vertical = 6.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        val shade = if (enabled || progress != null) color else CamColors.Muted
        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) { CamIcon(glyph, Modifier.size(if (progress == null) 24.dp else 16.dp), shade); if (progress != null) CircularProgressIndicator({ progress }, Modifier.fillMaxSize(), color = CamColors.Gold, strokeWidth = 2.dp, trackColor = CamColors.Container) }
        Text(label, Modifier.padding(top = 3.dp), color = shade, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable internal fun GalleryAction(label: String, enabled: Boolean, modifier: Modifier, progress: Float? = null, action: () -> Unit) {
    Box(modifier.padding(horizontal = 12.dp).widthIn(max = 320.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp))
        .background(if (enabled) CamColors.Gold else CamColors.Container).clickable(enabled = enabled, role = Role.Button, onClick = action), contentAlignment = Alignment.Center) {
        if (progress != null) Canvas(Modifier.matchParentSize()) { drawRect(CamColors.Muted, size = size.copy(width = size.width * progress)) }
        Text(label, Modifier.padding(horizontal = 20.dp, vertical = 12.dp), color = if (enabled) CamColors.Void else CamColors.Ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, textAlign = TextAlign.Center)
    }
}

@Composable internal fun PhotoFacts(photo: Uri, modifier: Modifier, open: () -> Unit) {
    val context = LocalContext.current; val locale = LocalLocale.current.platformLocale
    val facts by produceState<List<String>?>(null, photo) {
        value = withContext(Dispatchers.IO) { runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(photo)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val bytes = context.contentResolver.openFileDescriptor(photo, "r")?.use { it.statSize } ?: 0
            val exif = runCatching { context.contentResolver.openInputStream(photo)?.use { ExifInterface(it) } }.getOrNull()
            val seconds = exif?.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0.0) ?: 0.0; val iso = exif?.getAttributeInt(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, 0) ?: 0
            listOfNotNull(String.format(locale, "%.1f MP · %d × %d · %s", bounds.outWidth.toLong() * bounds.outHeight / 1_000_000.0, bounds.outWidth, bounds.outHeight, Formatter.formatShortFileSize(context, bytes)),
                if (seconds > 0 && iso > 0) (if (seconds < 0.3) "1/${(1 / seconds).roundToInt()} s" else String.format(locale, "%.1f s", seconds)) + " · ISO $iso" else null)
        }.getOrNull() }
    }
    Row(modifier.background(CamColors.Elevated.copy(alpha = 0.92f), RoundedCornerShape(16.dp)).padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { facts.orEmpty().forEach { Text(it, fontSize = 13.sp) } }
        TextButton(open) { Text(stringResource(R.string.gallery_open), textAlign = TextAlign.End) }
    }
}

@Composable internal fun rememberPhoto(uri: Uri?, side: Int): Bitmap? {
    val context = LocalContext.current.applicationContext
    val bitmap by produceState<Bitmap?>(null, uri, side) { value = if (uri == null) null else withContext(Dispatchers.IO) { PhotoThumbnail.load(context, uri, side) } ?: value }
    return bitmap
}

@Composable internal fun GalleryPhoto(uri: Uri, before: Uri?, comparing: Boolean, split: Float, divide: (Float) -> Unit, tap: () -> Unit) {
    var holding by remember(uri) { mutableStateOf(false) }; val dividing by rememberUpdatedState(comparing); val tapped by rememberUpdatedState(tap); val moved by rememberUpdatedState(divide)
    var scale by remember(uri) { mutableFloatStateOf(1f) }
    var offset by remember(uri) { mutableStateOf(Offset.Zero) }
    // A closer look needs more of the file's real detail than the screen-sized version holds.
    var close by remember(uri) { mutableStateOf(false) }
    LaunchedEffect(scale > 1.5f) { if (scale > 1.5f) close = true }
    val image = rememberPhoto(uri, if (close) 4096 else 2048) ?: remember(uri) { Tiles.held(uri.toString()) }
    val original = rememberPhoto(before.takeIf { comparing || holding }, if (close) 4096 else 2048)
    val label = stringResource(R.string.gallery_photo); val position = stringResource(R.string.gallery_compare_slider)
    Box(Modifier.fillMaxSize().clipToBounds()
        .pointerInput(uri) { detectTapGestures(onTap = { tapped() }, onLongPress = { holding = true }, onPress = { tryAwaitRelease(); holding = false }, onDoubleTap = { point ->
            if (scale > 1f) { scale = 1f; offset = Offset.Zero } else { scale = 4f; offset = (Offset(size.width / 2f, size.height / 2f) - point) * 3f }
        }) }
        .pointerInput(uri) { awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            do {
                val event = awaitPointerEvent()
                if (event.changes.count { it.pressed } > 1 || scale > 1f) {
                    scale = (scale * event.calculateZoom()).coerceIn(1f, 12f)
                    val x = size.width * (scale - 1) / 2; val y = size.height * (scale - 1) / 2
                    offset = (offset + event.calculatePan()).let { Offset(it.x.coerceIn(-x, x), it.y.coerceIn(-y, y)) }
                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                } else if (dividing) event.changes.firstOrNull()?.let { moved((it.position.x / size.width).coerceIn(0f, 1f)); if (it.positionChanged()) it.consume() }
            } while (event.changes.any { it.pressed })
        } }.semantics { contentDescription = label; role = Role.Image; if (comparing) { stateDescription = position; progressBarRangeInfo = ProgressBarRangeInfo(split, 0f..1f); setProgress { divide(it.coerceIn(0f, 1f)); true } } }, contentAlignment = Alignment.Center) {
        if (image == null) CircularProgressIndicator(color = CamColors.Ink)
        else Canvas(Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y }) {
            val fit = minOf(size.width / image.width, size.height / image.height)
            val shown = IntSize((image.width * fit).roundToInt(), (image.height * fit).roundToInt())
            val corner = IntOffset(((size.width - shown.width) / 2).roundToInt(), ((size.height - shown.height) / 2).roundToInt())
            drawImage(image.asImageBitmap(), dstOffset = corner, dstSize = shown)
            if (original != null) {
                // The divider stays where the slider is on the screen, whatever part of the photo is enlarged.
                val line = if (holding && !comparing) size.width else ((split - 0.5f) * size.width - offset.x) / scale + size.width / 2
                clipRect(right = line) { drawImage(original.asImageBitmap(), dstOffset = corner, dstSize = shown) }
                if (comparing) drawLine(CamColors.Ink, Offset(line, corner.y.toFloat()), Offset(line, corner.y + shown.height.toFloat()), 2.dp.toPx() / scale)
            }
        }
        if (comparing || holding && original != null) Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = 72.dp, start = 16.dp, end = 16.dp), Arrangement.SpaceBetween) {
            for ((text, seen) in listOf(R.string.gallery_before to true, R.string.gallery_after to comparing)) if (seen) Text(stringResource(text), Modifier.background(CamColors.Glass, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 4.dp), fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
    }
}
