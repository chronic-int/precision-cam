package com.precisioncam.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.text.format.DateUtils
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.precisioncam.app.R
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.app.media.PhotoImprover
import com.precisioncam.app.media.PhotoThumbnail
import com.precisioncam.app.media.PublishedPhoto
import com.precisioncam.app.media.PublishedVideo
import com.precisioncam.app.media.VideoThumbnail
import com.precisioncam.core.processing.PhotoLook
import com.precisioncam.core.video.VideoFinish
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** What the gallery may ask of the camera's controller. Nothing here changes an original. */
class GalleryActions(val photos: () -> List<PublishedPhoto>, val videos: () -> List<PublishedVideo>, val improve: (Uri) -> Unit, val edit: (Uri, PhotoLook, Float) -> Unit,
    val threads: () -> Int, val steady: (Uri) -> Unit, val share: (Uri) -> Unit, val open: (Uri) -> Unit)

/** This app's photos and videos, by day. It opens on the newest one, because that is what somebody who has just pressed the shutter wants to see. */
@Composable internal fun MediaGallery(model: CameraUiState, startWithVideos: Boolean, actions: GalleryActions, dismiss: () -> Unit) {
    val context = LocalContext.current.applicationContext; val scope = rememberCoroutineScope()
    var showVideos by remember { mutableStateOf(startWithVideos) }; var version by remember { mutableIntStateOf(0) }
    var photos by remember { mutableStateOf<List<PublishedPhoto>?>(null) }; var videos by remember { mutableStateOf<List<PublishedVideo>?>(null) }
    var photo by remember { mutableStateOf<Uri?>(null) }; var video by remember { mutableStateOf<Uri?>(null) }; var greeted by remember { mutableStateOf(startWithVideos) }
    var doomed by remember { mutableStateOf<Uri?>(null) }; var refused by remember { mutableStateOf(false) }
    LaunchedEffect(model.lastPublished, model.improvement.pairs, version) { val found = withContext(Dispatchers.IO) { runCatching(actions.photos).getOrDefault(emptyList()) }; if (!greeted) { greeted = true; photo = found.firstOrNull()?.uri }; photos = found }
    LaunchedEffect(model.recording.lastPublished, model.finishing.done, version) { videos = withContext(Dispatchers.IO) { runCatching(actions.videos).getOrDefault(emptyList()) } }
    val photoGrid = rememberLazyGridState(); val videoGrid = rememberLazyGridState()
    Dialog({ if (photo != null) photo = null else if (video != null) video = null else dismiss() }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(CamColors.Base).safeDrawingPadding()) {
            val openPhoto = photo; val openVideo = videos?.firstOrNull { it.uri == video }; val shots = photos
            when {
                openPhoto != null && !shots.isNullOrEmpty() -> PhotoViewer(shots, openPhoto, model.improvement, actions, { doomed = it }, { photo = null }, dismiss)
                openVideo != null -> VideoViewer(openVideo, model.finishing, steadyOffered(openVideo, videos.orEmpty()), actions, { doomed = openVideo.uri }) { video = null }
                else -> Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CamIconButton(stringResource(R.string.close_panel), CameraGlyph.CLOSE, action = dismiss)
                        Spacer(Modifier.weight(1f))
                        Row(Modifier.background(CamColors.Elevated, CircleShape).padding(horizontal = 3.dp)) {
                            GalleryTab(stringResource(R.string.gallery_photos), !showVideos) { showVideos = false }; GalleryTab(stringResource(R.string.video_library), showVideos) { showVideos = true } }
                        Spacer(Modifier.weight(1f)); Spacer(Modifier.width(48.dp))
                    }
                    val finishing = model.finishing
                    if (showVideos && finishing.active != null) Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)) {
                        Row { Text(finishingText(finishing.kind), Modifier.weight(1f), fontSize = 14.sp); Text(stringResource(R.string.video_progress, (finishing.progress * 100).roundToInt()), color = CamColors.Secondary, fontSize = 13.sp) }
                        LinearProgressIndicator({ finishing.progress }, Modifier.fillMaxWidth().padding(vertical = 8.dp), color = CamColors.Gold, trackColor = CamColors.Container) }
                    if (showVideos) videos.let { list -> MediaGrid(list, videoGrid, 2, R.string.video_library_empty, R.string.video_library_note, { it.uri }, { it.createdMillis }) { item ->
                        val kind = stringResource(videoKind(item.finish)); MediaTile(item.uri, true, "$kind, ${clock(item.createdMillis)}", kind, if (item.uri == finishing.active) finishing.progress else null) { video = item.uri } } }
                    else photos.let { list -> MediaGrid(list, photoGrid, 3, R.string.no_photos, null, { it.uri }, { it.createdMillis }) { item ->
                        val kind = stringResource(photoKind(item.tag)); val note = when (item.tag) { PhotoImprover.TAG -> R.string.gallery_action_improved; "portrait" -> R.string.gallery_tag_portrait; "panorama" -> R.string.gallery_tag_panorama; "document" -> R.string.gallery_tag_document
                            "edited" -> R.string.gallery_badge_edited; "night" -> R.string.gallery_badge_night; "macro" -> R.string.gallery_tag_macro; else -> null }?.let { stringResource(it) }
                        MediaTile(item.uri, false, "$kind, ${clock(item.createdMillis)}", note, if (item.uri == model.improvement.active) model.improvement.progress else null) { photo = item.uri } } }
                }
            }
        }
        doomed?.let { uri ->
            AlertDialog({ doomed = null; refused = false }, title = { Text(stringResource(if (refused) R.string.gallery_delete_failed else R.string.gallery_delete_question)) }, text = { if (!refused) Text(stringResource(R.string.gallery_delete_note)) },
                confirmButton = { if (!refused) TextButton({ scope.launch {
                    // The next one takes its place, as when a print is taken from the top of a pile.
                    val list = photos.orEmpty(); val at = list.indexOfFirst { it.uri == uri }; val gone = withContext(Dispatchers.IO) { runCatching { context.contentResolver.delete(uri, null, null) > 0 }.getOrDefault(false) }
                    if (gone) { if (photo != null) photo = (list.getOrNull(at + 1) ?: list.getOrNull(at - 1))?.uri; photos = list.filterNot { it.uri == uri }; if (video == uri) video = null; version++; doomed = null } else refused = true } }) { Text(stringResource(R.string.gallery_delete), color = CamColors.Alert) } },
                dismissButton = { TextButton({ doomed = null; refused = false }) { Text(stringResource(if (refused) R.string.close_panel else R.string.editor_cancel)) } })
        }
    }
}
/** Steadying always makes a new video, and doing it twice would only cost sharpness. */
private fun steadyOffered(video: PublishedVideo, all: List<PublishedVideo>) = Build.VERSION.SDK_INT >= 29 && video.finish == null && all.none { it.finish == VideoFinish.STEADY && it.source == video.uri }

@Composable private fun GalleryTab(label: String, active: Boolean, action: () -> Unit) {
    Box(Modifier.heightIn(min = 48.dp).selectable(active, role = Role.Tab, onClick = action), contentAlignment = Alignment.Center) {
        Text(label, Modifier.background(if (active) CamColors.Muted else CamColors.Elevated, CircleShape).padding(horizontal = 16.dp, vertical = 8.dp), fontSize = 14.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
    }
}
@Composable private fun <T> MediaGrid(items: List<T>?, state: androidx.compose.foundation.lazy.grid.LazyGridState, least: Int, empty: Int, note: Int?, uri: (T) -> Uri, time: (T) -> Long, tile: @Composable (T) -> Unit) {
    if (items == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = CamColors.Ink) }
    else if (items.isEmpty()) Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) { CamIcon(CameraGlyph.GALLERY, Modifier.size(44.dp), CamColors.Muted); Text(stringResource(empty), Modifier.padding(top = 14.dp), color = CamColors.Secondary, textAlign = TextAlign.Center) }
    else { val days = remember(items) { items.groupBy { val c = java.util.Calendar.getInstance(); c.timeInMillis = time(it); c.get(java.util.Calendar.YEAR) * 1_000 + c.get(java.util.Calendar.DAY_OF_YEAR) }.toList() }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            LazyVerticalGrid(GridCells.Fixed((maxWidth / (if (least == 3) 128.dp else 190.dp)).toInt().coerceAtLeast(least)), state = state, contentPadding = PaddingValues(bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for ((day, list) in days) {
                    item(key = "day-$day", span = { GridItemSpan(maxLineSpan) }) { Text(dayName(time(list.first())), Modifier.padding(start = 16.dp, top = 18.dp, bottom = 8.dp).semantics { heading() }, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
                    items(list, key = { uri(it).toString() }) { tile(it) }
                }
                if (note != null) item(span = { GridItemSpan(maxLineSpan) }) { Text(stringResource(note), Modifier.padding(16.dp), color = CamColors.Secondary, fontSize = 12.sp) }
            }
        } }
}
@Composable private fun MediaTile(uri: Uri, video: Boolean, label: String, note: String?, progress: Float?, action: () -> Unit) {
    val image = rememberTile(uri, video)
    Box(Modifier.fillMaxWidth().aspectRatio(if (video) 1.25f else 1f).background(CamColors.Elevated).clickable(role = Role.Button, onClick = action).semantics { contentDescription = label }) {
        if (image != null) Image(image.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        if (video) Box(Modifier.align(Alignment.Center).size(40.dp).background(CamColors.Glass, CircleShape), contentAlignment = Alignment.Center) { CamIcon(CameraGlyph.PLAY, Modifier.size(20.dp)) }
        if (note != null) Text(note, Modifier.align(Alignment.BottomStart).padding(5.dp).background(CamColors.Void.copy(alpha = 0.6f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp).clearAndSetSemantics {}, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (progress != null) CircularProgressIndicator({ progress }, Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp), color = CamColors.Gold, strokeWidth = 3.dp, trackColor = CamColors.Glass)
    }
}
@Composable private fun dayName(millis: Long): String { val context = LocalContext.current
    return if (DateUtils.isToday(millis)) stringResource(R.string.gallery_today) else if (DateUtils.isToday(millis + DateUtils.DAY_IN_MILLIS)) stringResource(R.string.gallery_yesterday)
    else DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY) }
@Composable internal fun clock(millis: Long): String = DateUtils.formatDateTime(LocalContext.current, millis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_ALL)
internal fun photoKind(tag: String?): Int = when (tag) { PhotoImprover.TAG -> R.string.gallery_tag_improved; "burst" -> R.string.gallery_tag_burst; "sensor" -> R.string.gallery_tag_sensor
    "night" -> R.string.gallery_tag_night; "portrait" -> R.string.gallery_tag_portrait; "merged" -> R.string.gallery_tag_merged; "edited" -> R.string.gallery_tag_edited
    "macro" -> R.string.gallery_tag_macro; "document" -> R.string.gallery_tag_document; "raw" -> R.string.gallery_tag_raw; "panorama" -> R.string.gallery_tag_panorama
    "single" -> R.string.gallery_tag_single; else -> R.string.gallery_tag_photo }
internal fun videoKind(finish: VideoFinish?): Int = when (finish) { VideoFinish.STEADY -> R.string.video_kind_steady; VideoFinish.TIME_LAPSE -> R.string.video_kind_lapse; VideoFinish.SLOW_MOTION -> R.string.video_kind_slow; else -> R.string.video_kind_recording }

/** Small pictures that were already seen, so that scrolling back costs nothing. */
private object Tiles {
    private val held = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 12).coerceAtMost(32L shl 20).toInt()) { override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount }
    fun held(uri: Uri): Bitmap? = held.get(uri.toString())
    suspend fun load(context: Context, uri: Uri, video: Boolean): Bitmap? {
        // Android keeps small pictures of its own, which are far quicker than reading a photo of many megapixels.
        val quick = if (Build.VERSION.SDK_INT >= 29) withContext(Dispatchers.IO) { runCatching { context.contentResolver.loadThumbnail(uri, android.util.Size(384, 384), null) }.getOrNull() } else null
        val made = quick ?: if (video) { var found: Bitmap? = null; for (attempt in 0 until 6) { found = VideoThumbnail.load(context, uri); if (found != null) break; delay(400L + 200 * attempt) }; found } else withContext(Dispatchers.IO) { PhotoThumbnail.load(context, uri, 384) }
        return made?.also { held.put(uri.toString(), it) }
    }
}
@Composable internal fun rememberTile(uri: Uri, video: Boolean): Bitmap? {
    val context = LocalContext.current.applicationContext
    val bitmap by produceState(Tiles.held(uri), uri) { if (value == null) value = Tiles.load(context, uri, video) }
    return bitmap
}
