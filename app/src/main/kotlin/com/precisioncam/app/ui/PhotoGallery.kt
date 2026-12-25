package com.precisioncam.app.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.text.format.Formatter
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.precisioncam.app.R
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.app.camera.ImprovementState
import com.precisioncam.app.media.PhotoImprover
import com.precisioncam.app.media.PhotoThumbnail
import com.precisioncam.app.media.PublishedPhoto
import com.precisioncam.core.processing.PhotoLook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** This app's photos, newest first, with the improvement step. Nothing here changes an original. */
@Composable internal fun PhotoGallery(model: CameraUiState, photos: () -> List<PublishedPhoto>, improve: (Uri) -> Unit,
    edit: (Uri, PhotoLook, Boolean) -> Unit, threads: () -> Int, share: (Uri) -> Unit, open: (Uri) -> Unit, dismiss: () -> Unit) {
    var items by remember { mutableStateOf<List<PublishedPhoto>?>(null) }
    LaunchedEffect(model.lastPublished, model.improvement.pairs) { items = withContext(Dispatchers.IO) { runCatching(photos).getOrDefault(emptyList()) } }
    Dialog(dismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(CamColors.Base).safeDrawingPadding()) {
            val list = items
            when {
                list == null -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = CamColors.Ink)
                list.isEmpty() -> Text(stringResource(R.string.no_photos), Modifier.align(Alignment.Center).padding(24.dp), color = CamColors.Secondary)
                else -> GalleryPages(list, model.improvement, improve, edit, threads, share, open)
            }
            CamIconButton(stringResource(R.string.close_panel), CameraGlyph.CLOSE, Modifier.padding(8.dp), action = dismiss)
        }
    }
}

@Composable private fun GalleryPages(items: List<PublishedPhoto>, improvement: ImprovementState, improve: (Uri) -> Unit,
    edit: (Uri, PhotoLook, Boolean) -> Unit, threads: () -> Int, share: (Uri) -> Unit, open: (Uri) -> Unit) {
    val pager = rememberPagerState { items.size }
    val scope = rememberCoroutineScope()
    var requested by remember { mutableStateOf<Uri?>(null) }
    var comparing by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Uri?>(null) }
    var split by remember { mutableFloatStateOf(0.5f) }
    // The improved photo opens by itself, already set to be compared.
    LaunchedEffect(items, improvement.pairs) {
        val finished = improvement.pairs.entries.firstOrNull { it.value == requested && requested != null }?.key ?: return@LaunchedEffect
        val index = items.indexOfFirst { it.uri == finished }
        if (index >= 0) { requested = null; pager.scrollToPage(index); comparing = true; split = 0.5f }
    }
    val current = items[pager.currentPage.coerceIn(items.indices)]
    val before = improvement.pairs[current.uri]
    editing?.let { uri ->
        PhotoEditor(uri, threads, { look, blurred -> editing = null; requested = uri; edit(uri, look, blurred) }) { editing = null }
        return
    }
    Column(Modifier.fillMaxSize()) {
        PhotoFacts(current, Modifier.fillMaxWidth().padding(horizontal = 64.dp).heightIn(min = 64.dp))
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), key = { items[it].uri.toString() }) { page ->
            val item = items[page]
            GalleryPhoto(item.uri, improvement.pairs[item.uri].takeIf { comparing && item == current }, split)
        }
        if (comparing && before != null) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val label = stringResource(R.string.gallery_compare_slider)
            Text(stringResource(R.string.gallery_before), color = CamColors.Secondary, style = MaterialTheme.typography.bodySmall)
            Slider(split, { split = it }, Modifier.weight(1f).semantics { contentDescription = label })
            Text(stringResource(R.string.gallery_after), color = CamColors.Gold, style = MaterialTheme.typography.bodySmall)
        }
        LazyRow(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(items, key = { _, item -> item.uri.toString() }) { index, item ->
                val selectedItem = item == current
                val label = stringResource(R.string.gallery_position, index + 1, items.size)
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(CamColors.Container)
                    .border(if (selectedItem) 2.dp else 0.dp, if (selectedItem) CamColors.Gold else CamColors.Container, RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button) { scope.launch { pager.scrollToPage(index) } }.semantics { contentDescription = label; selected = selectedItem }) {
                    rememberPhoto(item.uri, 256)?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            CamIconButton(stringResource(R.string.gallery_share), CameraGlyph.SHARE) { share(current.uri) }
            when {
                requested == current.uri && improvement.active != current.uri && improvement.failed != current.uri -> GalleryAction(stringResource(R.string.gallery_waiting), false, Modifier.weight(1f)) {}
                before != null -> GalleryAction(stringResource(if (comparing) R.string.gallery_compare_stop else R.string.gallery_compare), true, Modifier.weight(1f)) { comparing = !comparing }
                improvement.active == current.uri -> GalleryAction(stringResource(R.string.gallery_improving, (improvement.progress * 100).roundToInt()), false, Modifier.weight(1f), improvement.progress) {}
                current.tag == PhotoImprover.TAG -> GalleryAction(stringResource(R.string.gallery_improved), false, Modifier.weight(1f)) {}
                else -> GalleryAction(stringResource(if (improvement.failed == current.uri) R.string.gallery_improve_retry else R.string.gallery_improve), true, Modifier.weight(1f)) { requested = current.uri; improve(current.uri) }
            }
            CamIconButton(stringResource(R.string.gallery_edit), CameraGlyph.ADJUST, enabled = requested == null || improvement.failed != null) { comparing = false; editing = current.uri }
            CamIconButton(stringResource(R.string.gallery_open), CameraGlyph.GALLERY) { open(current.uri) }
        }
    }
}

@Composable internal fun GalleryAction(label: String, enabled: Boolean, modifier: Modifier, progress: Float? = null, action: () -> Unit) {
    Box(modifier.padding(horizontal = 12.dp).widthIn(max = 320.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp))
        .background(if (enabled) CamColors.Gold else CamColors.Container).clickable(enabled = enabled, role = Role.Button, onClick = action), contentAlignment = Alignment.Center) {
        if (progress != null) Canvas(Modifier.matchParentSize()) { drawRect(CamColors.Muted, size = size.copy(width = size.width * progress)) }
        Text(label, Modifier.padding(horizontal = 20.dp, vertical = 12.dp), color = if (enabled) CamColors.Void else CamColors.Ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, textAlign = TextAlign.Center)
    }
}

@Composable private fun PhotoFacts(photo: PublishedPhoto, modifier: Modifier) {
    val context = LocalContext.current; val locale = LocalLocale.current.platformLocale
    val facts by produceState<String?>(null, photo.uri) {
        value = withContext(Dispatchers.IO) { runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(photo.uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val bytes = context.contentResolver.openFileDescriptor(photo.uri, "r")?.use { it.statSize } ?: 0
            String.format(locale, "%.1f MP · %d × %d · %s", bounds.outWidth.toLong() * bounds.outHeight / 1_000_000.0, bounds.outWidth, bounds.outHeight, Formatter.formatShortFileSize(context, bytes))
        }.getOrNull() }
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(stringResource(when (photo.tag) { PhotoImprover.TAG -> R.string.gallery_tag_improved; "burst" -> R.string.gallery_tag_burst; "sensor" -> R.string.gallery_tag_sensor
            "night" -> R.string.gallery_tag_night; "portrait" -> R.string.gallery_tag_portrait; "merged" -> R.string.gallery_tag_merged; "edited" -> R.string.gallery_tag_edited
            "macro" -> R.string.gallery_tag_macro; "document" -> R.string.gallery_tag_document; "raw" -> R.string.gallery_tag_raw; "panorama" -> R.string.gallery_tag_panorama
            "single" -> R.string.gallery_tag_single; else -> R.string.gallery_tag_photo }), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        Text(facts.orEmpty(), color = CamColors.Secondary, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}

@Composable internal fun rememberPhoto(uri: Uri?, side: Int): Bitmap? {
    val context = LocalContext.current.applicationContext
    val bitmap by produceState<Bitmap?>(null, uri, side) { value = if (uri == null) null else withContext(Dispatchers.IO) { PhotoThumbnail.load(context, uri, side) } ?: value }
    return bitmap
}

@Composable private fun GalleryPhoto(uri: Uri, before: Uri?, split: Float) {
    var scale by remember(uri) { mutableFloatStateOf(1f) }
    var offset by remember(uri) { mutableStateOf(Offset.Zero) }
    // A closer look needs more of the file's real detail than the screen-sized version holds.
    var close by remember(uri) { mutableStateOf(false) }
    LaunchedEffect(scale > 1.5f) { if (scale > 1.5f) close = true }
    val image = rememberPhoto(uri, if (close) 4096 else 2048)
    val original = rememberPhoto(before, if (close) 4096 else 2048)
    val label = stringResource(R.string.gallery_photo)
    Box(Modifier.fillMaxSize().clipToBounds()
        .pointerInput(uri) { detectTapGestures(onDoubleTap = { point ->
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
                }
            } while (event.changes.any { it.pressed })
        } }.semantics { contentDescription = label; role = Role.Image }, contentAlignment = Alignment.Center) {
        if (image == null) CircularProgressIndicator(color = CamColors.Ink)
        else Canvas(Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y }) {
            val fit = minOf(size.width / image.width, size.height / image.height)
            val shown = IntSize((image.width * fit).roundToInt(), (image.height * fit).roundToInt())
            val corner = IntOffset(((size.width - shown.width) / 2).roundToInt(), ((size.height - shown.height) / 2).roundToInt())
            drawImage(image.asImageBitmap(), dstOffset = corner, dstSize = shown)
            if (original != null) {
                // The divider stays where the slider is on the screen, whatever part of the photo is enlarged.
                val line = ((split - 0.5f) * size.width - offset.x) / scale + size.width / 2
                clipRect(right = line) { drawImage(original.asImageBitmap(), dstOffset = corner, dstSize = shown) }
                drawLine(CamColors.Ink, Offset(line, corner.y.toFloat()), Offset(line, corner.y + shown.height.toFloat()), 2.dp.toPx() / scale)
            }
        }
    }
}
