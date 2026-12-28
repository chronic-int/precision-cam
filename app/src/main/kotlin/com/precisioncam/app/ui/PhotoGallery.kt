package com.precisioncam.app.ui

import com.precisioncam.core.processing.PhotoStyle
import com.precisioncam.core.library.LibraryItem
import com.precisioncam.app.media.MediaNotes
import androidx.compose.ui.platform.LocalResources
import androidx.core.net.toUri
import android.os.Build
import android.media.MediaMetadataRetriever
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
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
import com.precisioncam.app.media.PhotoDetail
import com.precisioncam.app.media.PhotoThumbnail
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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

/** What is known about a photo or video: how large it is, how it was taken, what was done to it, and what its file is called. */
@Composable internal fun ItemFacts(item: LibraryItem, on: List<String>, modifier: Modifier, open: () -> Unit) {
    val context = LocalContext.current; val resources = LocalResources.current; val locale = LocalLocale.current.platformLocale; val uri = remember(item.id) { item.id.toUri() }
    val facts by produceState<List<Pair<Int, String>>?>(null, item.id) { value = withContext(Dispatchers.IO) { runCatching { buildList {
        val size = Formatter.formatShortFileSize(context, if (item.bytes > 0) item.bytes else context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: 0)
        if (item.video) { val reader = MediaMetadataRetriever(); try { context.contentResolver.openFileDescriptor(uri, "r").use { reader.setDataSource(checkNotNull(it).fileDescriptor); fun number(key: Int): Float { return reader.extractMetadata(key)?.toFloatOrNull() ?: 0f }; val w = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt(); val h = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt(); val turned = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION).toInt() % 180 != 0; val millis = number(MediaMetadataRetriever.METADATA_KEY_DURATION)
            add(R.string.fact_size to "${if (turned) h else w} × ${if (turned) w else h}, $size"); val frames = if (Build.VERSION.SDK_INT >= 28) number(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT) else 0f
            if (millis > 0) add(R.string.fact_length to listOfNotNull(length(millis.toLong()), if (frames > 1) String.format(locale, "%.0f fps", frames * 1_000 / millis) else null, String.format(locale, "%.0f Mbit/s", number(MediaMetadataRetriever.METADATA_KEY_BITRATE) / 1_000_000)).joinToString(", ")) } } finally { reader.release() } }
        else { val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }; context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            add(R.string.fact_size to String.format(locale, "%.1f MP, %d × %d, %s", bounds.outWidth.toLong() * bounds.outHeight / 1_000_000.0, bounds.outWidth, bounds.outHeight, size))
            val exif = runCatching { context.contentResolver.openInputStream(uri)?.use { ExifInterface(it) } }.getOrNull(); fun number(tag: String): Double { return exif?.getAttributeDouble(tag, 0.0) ?: 0.0 }; val seconds = number(ExifInterface.TAG_EXPOSURE_TIME); val iso = number(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY).toInt()
            val shot = listOfNotNull(if (seconds > 0) (if (seconds < 0.3) "1/${(1 / seconds).roundToInt()} s" else String.format(locale, "%.1f s", seconds)) else null, if (iso > 0) "ISO $iso" else null, number(ExifInterface.TAG_F_NUMBER).takeIf { it > 0 }?.let { String.format(locale, "f/%.1f", it) }); if (shot.isNotEmpty()) add(R.string.fact_light to shot.joinToString(", "))
            val equal = number(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM).toInt(); val focal = number(ExifInterface.TAG_FOCAL_LENGTH); val zoom = number(ExifInterface.TAG_DIGITAL_ZOOM_RATIO)
            val lens = listOfNotNull(if (equal > 0) "$equal mm" else if (focal > 0) String.format(locale, "%.1f mm", focal) else null, if (zoom > 1.05) String.format(locale, "%.1f×", zoom) else null); if (lens.isNotEmpty()) add(R.string.fact_lens to lens.joinToString(", "))
            val maker = listOfNotNull(exif?.getAttribute(ExifInterface.TAG_MAKE), exif?.getAttribute(ExifInterface.TAG_MODEL)).map { it.trim() }.filter { it.isNotEmpty() }.let { if (it.size == 2 && it[1].startsWith(it[0], true)) listOf(it[1]) else it }; if (maker.isNotEmpty()) add(R.string.fact_phone to maker.joinToString(" "))
            MediaNotes.of(context).edit(uri)?.let { edit -> val done = listOfNotNull(edit.style?.takeIf { it != PhotoStyle.ORIGINAL }?.let { resources.getString(it.title) }, if (edit.style == null) resources.getString(R.string.fact_by_hand) else null, if (edit.blur > 0) resources.getString(R.string.fact_background) else null, if (edit.shape.cuts) resources.getString(R.string.fact_cut) else null, if (edit.wipes.isNotEmpty()) resources.getString(R.string.fact_wiped) else null); if (done.isNotEmpty()) add(R.string.fact_edit to done.joinToString(", ")) } }
        if (item.name.isNotEmpty()) add(R.string.fact_name to item.name) } }.getOrNull() } }
    Column(modifier.background(CamColors.Elevated.copy(alpha = 0.94f), RoundedCornerShape(16.dp)).padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 4.dp), Arrangement.spacedBy(5.dp)) {
        if (on.isNotEmpty()) Text(on.joinToString(", "), color = CamColors.Gold, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        for ((name, words) in facts.orEmpty()) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) { Text(stringResource(name), Modifier.width(84.dp), color = CamColors.Secondary, fontSize = 13.sp, lineHeight = 18.sp); Text(words, Modifier.weight(1f), fontSize = 13.sp, lineHeight = 18.sp) }
        TextButton(open, Modifier.align(Alignment.End)) { Text(stringResource(R.string.gallery_open), textAlign = TextAlign.End) }
    }
}

@Composable internal fun rememberPhoto(uri: Uri?, side: Int): Bitmap? {
    val context = LocalContext.current.applicationContext
    val bitmap by produceState<Bitmap?>(null, uri, side) { value = if (uri == null) null else withContext(Dispatchers.IO) { PhotoThumbnail.load(context, uri, side) } ?: value }
    return bitmap
}

/** What of a photo of [w] by [h] is on a screen of [room], in parts of its sides, with a little more around it. */
private fun visible(w: Int, h: Int, room: IntSize, scale: Float, offset: Offset): Rect? { val fit = minOf(room.width / w.toFloat(), room.height / h.toFloat()); val pw = w * fit; val ph = h * fit; val mx = room.width / scale * 0.54f; val my = room.height / scale * 0.54f; val x = -offset.x / scale; val y = -offset.y / scale
    return Rect(((x - mx) / pw + 0.5f).coerceIn(0f, 1f), ((y - my) / ph + 0.5f).coerceIn(0f, 1f), ((x + mx) / pw + 0.5f).coerceIn(0f, 1f), ((y + my) / ph + 0.5f).coerceIn(0f, 1f)).takeIf { it.width > 0.001f && it.height > 0.001f } }
@Composable private fun rememberDetail(uri: Uri?, part: Rect?, pixels: Int): PhotoDetail.Part? {
    val context = LocalContext.current.applicationContext; val detail = remember(uri) { uri?.let { PhotoDetail(context, it) } }; var last by remember(uri) { mutableStateOf<PhotoDetail.Part?>(null) }
    DisposableEffect(detail) { onDispose { if (detail != null) kotlin.concurrent.thread { detail.close() } } }
    LaunchedEffect(detail, part) { if (detail != null && part != null) { delay(120); withContext(Dispatchers.IO) { detail.load(part.left, part.top, part.right, part.bottom, pixels) }?.let { last = it } } }
    return last
}
@Composable internal fun GalleryPhoto(uri: Uri, before: Uri?, comparing: Boolean, split: Float, divide: (Float) -> Unit, tap: () -> Unit) {
    var holding by remember(uri) { mutableStateOf(false) }; val dividing by rememberUpdatedState(comparing); val tapped by rememberUpdatedState(tap); val moved by rememberUpdatedState(divide)
    var scale by remember(uri) { mutableFloatStateOf(1f) }
    var offset by remember(uri) { mutableStateOf(Offset.Zero) }
    // A closer look needs more of the file's real detail than the screen-sized version holds, but only where somebody looks and only once the fingers rest.
    var touched by remember(uri) { mutableStateOf(false) }; var room by remember { mutableStateOf(IntSize.Zero) }
    val image = rememberPhoto(uri, 2048) ?: remember(uri) { Tiles.held(uri.toString()) }
    val original = rememberPhoto(before.takeIf { comparing || holding }, 2048)
    val close = image?.takeIf { scale > 1.3f && !touched && room.width > 0 }?.let { visible(it.width, it.height, room, scale, offset) }
    val fine = rememberDetail(uri, close, maxOf(room.width, room.height)); val fineBefore = rememberDetail(before.takeIf { original != null }, close, maxOf(room.width, room.height))
    val label = stringResource(R.string.gallery_photo); val position = stringResource(R.string.gallery_compare_slider)
    Box(Modifier.fillMaxSize().clipToBounds().onSizeChanged { room = it }
        .pointerInput(uri) { detectTapGestures(onTap = { tapped() }, onLongPress = { holding = true }, onPress = { tryAwaitRelease(); holding = false }, onDoubleTap = { point ->
            if (scale > 1f) { scale = 1f; offset = Offset.Zero } else { scale = 4f; offset = (Offset(size.width / 2f, size.height / 2f) - point) * 3f }
        }) }
        .pointerInput(uri) { awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false); touched = true
            try { do {
                val event = awaitPointerEvent()
                if (event.changes.count { it.pressed } > 1 || scale > 1f) {
                    scale = (scale * event.calculateZoom()).coerceIn(1f, 12f)
                    val x = size.width * (scale - 1) / 2; val y = size.height * (scale - 1) / 2
                    offset = (offset + event.calculatePan()).let { Offset(it.x.coerceIn(-x, x), it.y.coerceIn(-y, y)) }
                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                } else if (dividing) event.changes.firstOrNull()?.let { moved((it.position.x / size.width).coerceIn(0f, 1f)); if (it.positionChanged()) it.consume() }
            } while (event.changes.any { it.pressed }) } finally { touched = false }
        } }.semantics { contentDescription = label; role = Role.Image; if (comparing) { stateDescription = position; progressBarRangeInfo = ProgressBarRangeInfo(split, 0f..1f); setProgress { divide(it.coerceIn(0f, 1f)); true } } }, contentAlignment = Alignment.Center) {
        if (image == null) CircularProgressIndicator(color = CamColors.Ink)
        else Canvas(Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y }) {
            val fit = minOf(size.width / image.width, size.height / image.height)
            val shown = IntSize((image.width * fit).roundToInt(), (image.height * fit).roundToInt())
            val corner = IntOffset(((size.width - shown.width) / 2).roundToInt(), ((size.height - shown.height) / 2).roundToInt())
            fun part(of: PhotoDetail.Part) = withTransform({ translate(corner.x + of.left * shown.width, corner.y + of.top * shown.height); scale((of.right - of.left) * shown.width / of.picture.width, (of.bottom - of.top) * shown.height / of.picture.height, Offset.Zero) }) { drawImage(of.picture.asImageBitmap()) }
            drawImage(image.asImageBitmap(), dstOffset = corner, dstSize = shown); if (scale > 1.3f) fine?.let(::part)
            if (original != null) {
                // The divider stays where the slider is on the screen, whatever part of the photo is enlarged.
                val line = if (holding && !comparing) size.width else ((split - 0.5f) * size.width - offset.x) / scale + size.width / 2
                clipRect(right = line) { drawImage(original.asImageBitmap(), dstOffset = corner, dstSize = shown); if (scale > 1.3f) fineBefore?.let(::part) }
                if (comparing) drawLine(CamColors.Ink, Offset(line, corner.y.toFloat()), Offset(line, corner.y + shown.height.toFloat()), 2.dp.toPx() / scale)
            }
        }
        if (comparing || holding && original != null) Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = 72.dp, start = 16.dp, end = 16.dp), Arrangement.SpaceBetween) {
            for ((text, seen) in listOf(R.string.gallery_before to true, R.string.gallery_after to comparing)) if (seen) Text(stringResource(text), Modifier.background(CamColors.Glass, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 4.dp), fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
    }
}
