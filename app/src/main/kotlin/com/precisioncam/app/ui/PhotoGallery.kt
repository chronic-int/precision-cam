package com.precisioncam.app.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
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
import com.precisioncam.app.camera.ImprovementState
import com.precisioncam.app.media.PhotoImprover
import com.precisioncam.app.media.PhotoThumbnail
import com.precisioncam.app.media.PublishedPhoto
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One photo over the whole screen. A tap takes everything else away; holding the finger down shows what the photo was before. */
@Composable internal fun PhotoViewer(items: List<PublishedPhoto>, start: Uri, improvement: ImprovementState, actions: GalleryActions, delete: (Uri) -> Unit, grid: () -> Unit, close: () -> Unit) {
    val pager = rememberPagerState(items.indexOfFirst { it.uri == start }.coerceAtLeast(0)) { items.size }
    val scope = rememberCoroutineScope()
    var requested by remember { mutableStateOf<Uri?>(null) }
    var comparing by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Uri?>(null) }
    var split by remember { mutableFloatStateOf(0.5f) }
    var chrome by remember { mutableStateOf(true) }
    var facts by remember { mutableStateOf(false) }
    // The improved photo opens by itself, already set to be compared.
    LaunchedEffect(items, improvement.pairs) {
        val finished = improvement.pairs.entries.firstOrNull { it.value == requested && requested != null }?.key ?: return@LaunchedEffect
        val index = items.indexOfFirst { it.uri == finished }
        if (index >= 0) { requested = null; pager.scrollToPage(index); comparing = true; split = 0.5f }
    }
    val current = items[pager.currentPage.coerceIn(items.indices)]
    fun before(uri: Uri) = improvement.pairs[uri]?.takeIf { old -> items.any { it.uri == old } }
    val before = before(current.uri)
    LaunchedEffect(current.uri) { if (before == null) comparing = false }
    editing?.let { uri ->
        PhotoEditor(uri, actions.threads, { look, blur -> editing = null; requested = uri; actions.edit(uri, look, blur) }) { editing = null }
        return
    }
    BackHandler(onBack = grid)
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = !comparing, pageSpacing = 16.dp, key = { items[it].uri.toString() }) { page ->
            val item = items[page]; GalleryPhoto(item.uri, before(item.uri), comparing && item == current, split, { split = it }) { chrome = !chrome }
        }
        AnimatedVisibility(chrome, Modifier.align(Alignment.TopCenter), enter = fadeIn(), exit = fadeOut()) {
            Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(CamColors.Void.copy(alpha = 0.75f), Color.Transparent))).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                CamIconButton(stringResource(R.string.close_panel), CameraGlyph.CLOSE, action = close)
                Column(Modifier.weight(1f).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(photoKind(current.tag)), fontWeight = FontWeight.SemiBold, fontSize = 15.sp, textAlign = TextAlign.Center); Text(clock(current.createdMillis), color = CamColors.Secondary, fontSize = 12.sp) }
                CamIconButton(stringResource(R.string.gallery_grid), CameraGlyph.GRID, action = grid)
            }
        }
        AnimatedVisibility(chrome, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
            Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, CamColors.Void.copy(alpha = 0.85f), CamColors.Void)))) {
                if (facts) PhotoFacts(current, Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { actions.open(current.uri) }
                if (comparing) Text(stringResource(R.string.gallery_compare_hint), Modifier.fillMaxWidth().padding(8.dp), color = CamColors.Secondary, fontSize = 12.sp, textAlign = TextAlign.Center)
                else Filmstrip(items, pager.currentPage) { scope.launch { pager.scrollToPage(it) } }
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    ViewerAction(stringResource(R.string.gallery_share), CameraGlyph.SHARE, Modifier.weight(1f)) { actions.share(current.uri) }
                    ViewerAction(stringResource(R.string.gallery_edit), CameraGlyph.ADJUST, Modifier.weight(1f), enabled = requested == null || improvement.failed != null) { comparing = false; editing = current.uri }
                    when {
                        improvement.active == current.uri -> ViewerAction("${(improvement.progress * 100).roundToInt()}%", CameraGlyph.SPARK, Modifier.weight(1f), false, CamColors.Gold, improvement.progress, stringResource(R.string.gallery_improving, (improvement.progress * 100).roundToInt())) {}
                        requested == current.uri && improvement.failed != current.uri -> ViewerAction(stringResource(R.string.gallery_waiting), CameraGlyph.SPARK, Modifier.weight(1f), false) {}
                        before != null -> ViewerAction(stringResource(R.string.gallery_action_compare), CameraGlyph.COMPARE, Modifier.weight(1f), color = CamColors.Gold, spoken = stringResource(if (comparing) R.string.gallery_compare_stop else R.string.gallery_compare)) { comparing = !comparing; split = 0.5f }
                        current.tag == PhotoImprover.TAG -> ViewerAction(stringResource(R.string.gallery_action_improved), CameraGlyph.SPARK, Modifier.weight(1f), false) {}
                        else -> ViewerAction(stringResource(if (improvement.failed == current.uri) R.string.gallery_action_again else R.string.gallery_improve), CameraGlyph.SPARK, Modifier.weight(1f), color = CamColors.Gold,
                            spoken = if (improvement.failed == current.uri) stringResource(R.string.gallery_improve_retry) else null) { requested = current.uri; actions.improve(current.uri) }
                    }
                    ViewerAction(stringResource(R.string.gallery_info), CameraGlyph.INFO, Modifier.weight(1f), color = if (facts) CamColors.Gold else CamColors.Ink) { facts = !facts }
                    ViewerAction(stringResource(R.string.gallery_delete), CameraGlyph.TRASH, Modifier.weight(1f), enabled = improvement.active != current.uri && requested != current.uri) { delete(current.uri) }
                }
            }
        }
    }
}
@Composable private fun Filmstrip(items: List<PublishedPhoto>, page: Int, choose: (Int) -> Unit) {
    val strip = rememberLazyListState(page); LaunchedEffect(page) { strip.animateScrollToItem((page - 3).coerceAtLeast(0)) }
    LazyRow(Modifier.fillMaxWidth().padding(vertical = 4.dp), strip, PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        itemsIndexed(items, key = { _, item -> item.uri.toString() }) { index, item ->
            val label = stringResource(R.string.gallery_position, index + 1, items.size)
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(6.dp)).background(CamColors.Container).border(if (index == page) 2.dp else 0.dp, if (index == page) CamColors.Gold else CamColors.Container, RoundedCornerShape(6.dp))
                .clickable(role = Role.Button) { choose(index) }.semantics { contentDescription = label; selected = index == page }) {
                rememberTile(item.uri, false)?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
        }
    }
}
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

@Composable private fun PhotoFacts(photo: PublishedPhoto, modifier: Modifier, open: () -> Unit) {
    val context = LocalContext.current; val locale = LocalLocale.current.platformLocale
    val facts by produceState<List<String>?>(null, photo.uri) {
        value = withContext(Dispatchers.IO) { runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(photo.uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val bytes = context.contentResolver.openFileDescriptor(photo.uri, "r")?.use { it.statSize } ?: 0
            val exif = runCatching { context.contentResolver.openInputStream(photo.uri)?.use { ExifInterface(it) } }.getOrNull()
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

@Composable private fun GalleryPhoto(uri: Uri, before: Uri?, comparing: Boolean, split: Float, divide: (Float) -> Unit, tap: () -> Unit) {
    var holding by remember(uri) { mutableStateOf(false) }; val dividing by rememberUpdatedState(comparing); val tapped by rememberUpdatedState(tap); val moved by rememberUpdatedState(divide)
    var scale by remember(uri) { mutableFloatStateOf(1f) }
    var offset by remember(uri) { mutableStateOf(Offset.Zero) }
    // A closer look needs more of the file's real detail than the screen-sized version holds.
    var close by remember(uri) { mutableStateOf(false) }
    LaunchedEffect(scale > 1.5f) { if (scale > 1.5f) close = true }
    val image = rememberPhoto(uri, if (close) 4096 else 2048)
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
