package com.precisioncam.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.text.format.DateUtils
import android.util.LruCache
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import com.precisioncam.app.R
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.app.media.MediaLibrary
import com.precisioncam.app.media.MediaNotes
import com.precisioncam.app.media.PhotoImprover
import com.precisioncam.app.media.PhotoThumbnail
import com.precisioncam.app.media.VideoThumbnail
import com.precisioncam.core.library.*
import com.precisioncam.core.processing.PhotoLook
import com.precisioncam.core.video.VideoFinish
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the gallery may ask of the camera's controller. Nothing here changes an original. */
class GalleryActions(val improve: (Uri) -> Unit, val edit: (Uri, PhotoLook, Float) -> Unit, val threads: () -> Int, val steady: (Uri) -> Unit, val share: (List<Uri>) -> Unit, val open: (Uri) -> Unit)

/** Where the owner is: one of the two tabs, or one collection that was opened from them. */
internal sealed interface GalleryPlace { data object Library : GalleryPlace; data object Collections : GalleryPlace; data class OfAlbum(val album: Album) : GalleryPlace; data class OfDay(val millis: Long) : GalleryPlace }

/**
 * This app's photos and videos. The library shows every one of them once, at its best; the collections sort them by what was
 * done and by the mode they were taken in. [startWithNewest] opens the newest at once, which is what somebody wants who has just pressed the shutter.
 */
@Composable internal fun MediaGallery(model: CameraUiState, startWithNewest: Boolean, actions: GalleryActions, dismiss: () -> Unit) {
    val context = LocalContext.current.applicationContext; val scope = rememberCoroutineScope(); val library = remember { MediaLibrary(context) }; val notes = remember { MediaNotes.of(context) }
    var all by remember { mutableStateOf<List<LibraryItem>?>(null) }; var version by remember { mutableIntStateOf(0) }; var greeted by remember { mutableStateOf(!startWithNewest) }
    var place by remember { mutableStateOf<GalleryPlace>(GalleryPlace.Library) }; var cameFrom by remember { mutableStateOf<GalleryPlace>(GalleryPlace.Library) }; var span by remember { mutableStateOf(LibrarySpan.ALL) }
    var columns by remember { mutableIntStateOf(notes.columns) }; var filter by remember { mutableStateOf(LibraryFilter.ALL) }; var originals by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf<Set<String>?>(null) }; var viewed by remember { mutableStateOf<String?>(null) }; var doomed by remember { mutableStateOf<List<LibraryItem>>(emptyList()) }; var refused by remember { mutableStateOf(false) }
    LaunchedEffect(model.lastPublished, model.recording.lastPublished, model.improvement.pairs, model.improvement.active, model.finishing.done, version) {
        val found = withContext(Dispatchers.IO) { runCatching { library.load() }.getOrDefault(emptyList()) }
        if (!greeted) { greeted = true; viewed = Library.front(found).firstOrNull()?.id }; all = found }
    val items = all.orEmpty(); val front = remember(all, originals) { if (originals) items else Library.front(items) }; val shown = remember(front, filter) { front.filter(filter::shows) }
    val open = when (val here = place) { is GalleryPlace.OfAlbum -> remember(all, here) { items.filter(here.album::holds) }; is GalleryPlace.OfDay -> remember(front, here) { Library.days(front).firstOrNull { sameDay(it.millis, here.millis) }?.items.orEmpty() }; else -> shown }
    val grid = rememberLazyGridState(); val periods = rememberLazyListState(); val collections = rememberLazyListState(); val busy = remember(model.improvement, model.finishing) { buildMap { model.improvement.active?.let { put(it.toString(), model.improvement.progress) }; model.finishing.active?.let { put(it.toString(), model.finishing.progress) } } }
    val resize = { by: Int -> columns = STEPS[(STEPS.indexOf(columns).coerceAtLeast(0) + by).coerceIn(STEPS.indices)]; notes.columns = columns }
    val like = { which: List<LibraryItem> -> notes.like(which.map { it.id.toUri() }, which.any { !it.liked }); version++; Unit }
    val tap = { item: LibraryItem -> val set = chosen; if (set == null) viewed = item.id else chosen = if (item.id in set) set - item.id else set + item.id }
    val hold = { item: LibraryItem -> chosen = chosen.orEmpty() + item.id }
    fun back() { when { viewed != null -> viewed = null; chosen != null -> chosen = null; place is GalleryPlace.OfAlbum || place is GalleryPlace.OfDay -> place = cameFrom; place == GalleryPlace.Collections -> place = GalleryPlace.Library; else -> dismiss() } }
    Dialog(::back, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(CamColors.Base)) {
            AnimatedContent(place, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "place") { here ->
                Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                    val top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding() + 92.dp; val bottom = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding() + 148.dp
                    when (here) {
                        GalleryPlace.Library -> if (all == null) Waiting() else if (shown.isEmpty()) EmptyLibrary(if (filter == LibraryFilter.ALL) R.string.library_empty else R.string.library_empty_filter)
                            else if (span == LibrarySpan.ALL) LibraryGrid(shown, grid, columns, resize, top, bottom, chosen, busy, if (working(model)) ({ WorkCard(model, true, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) }) else null, hold, tap)
                            else PeriodList(shown, span, periods, top, bottom) { period ->
                                val next = if (span == LibrarySpan.YEARS) LibrarySpan.MONTHS else LibrarySpan.ALL
                                val target = if (next == LibrarySpan.MONTHS) Library.months(shown).indexOfFirst { it.items.first().id == period.items.first().id } else shown.indexOfFirst { it.id == period.items.first().id } + if (working(model)) 1 else 0
                                span = next; scope.launch { delay(50); if (next == LibrarySpan.MONTHS) periods.scrollToItem(target.coerceAtLeast(0)) else grid.scrollToItem(target.coerceAtLeast(0)) } }
                        GalleryPlace.Collections -> if (all == null) Waiting() else CollectionList(items, front, model, collections, top, bottom) { cameFrom = GalleryPlace.Collections; place = it }
                        else -> { val state = rememberLazyGridState(); val list = open; if (list.isEmpty()) EmptyLibrary(R.string.album_empty) else LibraryGrid(list, state, columns, resize, top, bottom, chosen, busy, null, hold, tap) }
                    }
                }
            }
            val chosenNow = chosen
            GalleryHeader(when { chosenNow != null -> if (chosenNow.isEmpty()) stringResource(R.string.library_select_title) else pluralStringResource(R.plurals.library_selected, chosenNow.size, chosenNow.size)
                    place == GalleryPlace.Collections -> stringResource(R.string.library_collections); place is GalleryPlace.OfAlbum -> stringResource(albumName((place as GalleryPlace.OfAlbum).album)); place is GalleryPlace.OfDay -> dayName((place as GalleryPlace.OfDay).millis)
                    span != LibrarySpan.ALL || shown.isEmpty() -> stringResource(R.string.library_title); else -> visibleDates(shown, grid, if (working(model)) 1 else 0) },
                if (place == GalleryPlace.Collections || all == null || chosenNow != null) null else pluralStringResource(R.plurals.library_count, open.size, open.size), if (chosenNow == null && (place is GalleryPlace.OfAlbum || place is GalleryPlace.OfDay)) ({ place = cameFrom }) else null, Modifier.align(Alignment.TopCenter)) {
                if (chosenNow != null) PillButton(stringResource(R.string.library_done)) { chosen = null }
                else { if (place == GalleryPlace.Library) FilterMenu(filter, { filter = it }, originals, { originals = it }, resize.takeIf { span == LibrarySpan.ALL })
                    if (open.isNotEmpty() && place != GalleryPlace.Collections && (place != GalleryPlace.Library || span == LibrarySpan.ALL)) CamIconButton(stringResource(R.string.library_select), CameraGlyph.SELECT) { chosen = emptySet() } }
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, CamColors.Void.copy(alpha = 0.8f)))).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(bottom = 10.dp, top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (chosenNow != null) { val which = open.filter { it.id in chosenNow }
                    Row(Modifier.padding(horizontal = 16.dp).widthIn(max = 420.dp).clip(RoundedCornerShape(30.dp)).background(CamColors.Elevated.copy(alpha = 0.96f)).border(1.dp, CamColors.Hairline, RoundedCornerShape(30.dp)).padding(horizontal = 8.dp)) {
                        ViewerAction(stringResource(R.string.gallery_share), CameraGlyph.SHARE, Modifier.weight(1f), which.isNotEmpty()) { actions.share(which.map { it.id.toUri() }) }
                        ViewerAction(stringResource(if (which.isNotEmpty() && which.all { it.liked }) R.string.library_unlike else R.string.library_like), if (which.isNotEmpty() && which.all { it.liked }) CameraGlyph.HEART_FULL else CameraGlyph.HEART, Modifier.weight(1f), which.isNotEmpty()) { like(which); chosen = null }
                        ViewerAction(stringResource(R.string.gallery_delete), CameraGlyph.TRASH, Modifier.weight(1f), which.isNotEmpty() && which.none { it.id in busy }) { doomed = which } }
                } else {
                    // One above the other on an upright phone, side by side where the screen is wide and low.
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    AnimatedVisibility(place == GalleryPlace.Library && items.isNotEmpty()) {
                        Row(Modifier.clip(CircleShape).background(CamColors.Elevated.copy(alpha = 0.92f)).padding(3.dp)) {
                            for ((value, name) in listOf(LibrarySpan.YEARS to R.string.library_years, LibrarySpan.MONTHS to R.string.library_months, LibrarySpan.ALL to R.string.library_all)) SpanTab(stringResource(name), span == value) { if (span != value) { span = value; scope.launch { periods.scrollToItem(0) } } } } }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.clip(RoundedCornerShape(30.dp)).background(CamColors.Elevated.copy(alpha = 0.96f)).border(1.dp, CamColors.Hairline, RoundedCornerShape(30.dp)).padding(4.dp)) {
                            GalleryTab(stringResource(R.string.library_title), CameraGlyph.GALLERY, place == GalleryPlace.Library) { if (place == GalleryPlace.Library) scope.launch { grid.animateScrollToItem(0) }; place = GalleryPlace.Library }
                            GalleryTab(stringResource(R.string.library_collections), CameraGlyph.ALBUMS, place != GalleryPlace.Library, working(model) && place == GalleryPlace.Library) { place = GalleryPlace.Collections } }
                        val camera = stringResource(R.string.library_camera)
                        Box(Modifier.size(58.dp).clip(CircleShape).background(CamColors.Elevated.copy(alpha = 0.96f)).border(1.dp, CamColors.Hairline, CircleShape).clickable(role = Role.Button, onClick = dismiss).semantics { contentDescription = camera }, contentAlignment = Alignment.Center) { CamIcon(CameraGlyph.CAMERA) }
                    }
                    }
                }
            }
            AnimatedVisibility(viewed != null && open.isNotEmpty(), enter = fadeIn() + scaleIn(initialScale = 0.94f), exit = fadeOut() + scaleOut(targetScale = 0.94f)) {
                // Leaving still shows the photo that is being left.
                var last by remember { mutableStateOf(viewed) }; LaunchedEffect(viewed) { if (viewed != null) last = viewed }
                (viewed ?: last)?.let { start -> if (open.isNotEmpty()) MediaViewer(open, items, start, model, actions, { like(listOf(it)) }, { doomed = listOf(it) }, { viewed = null }, dismiss) }
            }
        }
        BackHandler(chosen != null && viewed == null) { chosen = null }
        if (doomed.isNotEmpty()) { val sources = doomed.count { item -> items.any { it.id == item.source } }
            AlertDialog({ doomed = emptyList(); refused = false }, title = { Text(if (refused) stringResource(R.string.gallery_delete_failed) else if (doomed.size == 1) stringResource(R.string.gallery_delete_question) else pluralStringResource(R.plurals.library_delete_question, doomed.size, doomed.size)) },
                text = { if (!refused) Text(stringResource(R.string.gallery_delete_note) + if (sources > 0 && doomed.none { item -> doomed.any { it.source == item.id } }) " " + stringResource(R.string.library_delete_original) else "") },
                confirmButton = { if (!refused) TextButton({ val which = doomed; scope.launch {
                    val gone = withContext(Dispatchers.IO) { which.filter { library.delete(it.id) }.mapTo(HashSet()) { it.id } }
                    all = all?.filterNot { it.id in gone }; chosen = null; version++; if (open.all { it.id in gone }) viewed = null
                    if (gone.size == which.size) doomed = emptyList() else { doomed = which.filterNot { it.id in gone }; refused = true } } }) { Text(stringResource(R.string.gallery_delete), color = CamColors.Alert) } },
                dismissButton = { TextButton({ doomed = emptyList(); refused = false }) { Text(stringResource(if (refused) R.string.close_panel else R.string.editor_cancel)) } })
        }
    }
}
/** How many photos stand side by side on a phone; two fingers choose. */ private val STEPS = listOf(1, 2, 3, 4, 6)
internal fun working(model: CameraUiState) = model.improvement.active != null || model.improvement.waiting > 0 || model.finishing.active != null || model.finishing.waiting > 0
private fun sameYear(a: Long, b: Long): Boolean { val c = java.util.Calendar.getInstance(); c.timeInMillis = a; val year = c.get(java.util.Calendar.YEAR); c.timeInMillis = b; return year == c.get(java.util.Calendar.YEAR) }
private fun sameDay(a: Long, b: Long): Boolean { val c = java.util.Calendar.getInstance(); c.timeInMillis = a; val day = c.get(java.util.Calendar.DAY_OF_YEAR); val year = c.get(java.util.Calendar.YEAR); c.timeInMillis = b; return day == c.get(java.util.Calendar.DAY_OF_YEAR) && year == c.get(java.util.Calendar.YEAR) }

@Composable private fun Waiting() = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = CamColors.Ink) }
/** The days that are on the screen right now, in the owner's own way of writing dates. */
@Composable private fun visibleDates(items: List<LibraryItem>, state: LazyGridState, before: Int): String {
    val context = LocalContext.current; val seen by remember(items, before) { derivedStateOf { val rows = state.layoutInfo.visibleItemsInfo; val first = ((rows.firstOrNull()?.index ?: 0) - before).coerceIn(items.indices); val last = ((rows.lastOrNull()?.index ?: 0) - before).coerceIn(first, items.lastIndex); items[last].millis to items[first].millis } }
    val (from, to) = seen
    return if (sameDay(from, to)) dayName(to) else DateUtils.formatDateRange(context, from, to + 1, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or if (sameYear(from, System.currentTimeMillis())) DateUtils.FORMAT_NO_YEAR else 0)
}
@Composable private fun GalleryHeader(title: String, subtitle: String?, back: (() -> Unit)?, modifier: Modifier, buttons: @Composable RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth().background(Brush.verticalGradient(0f to CamColors.Void.copy(alpha = 0.9f), 0.6f to CamColors.Void.copy(alpha = 0.6f), 1f to Color.Transparent)).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(start = if (back == null) 16.dp else 6.dp, end = 12.dp, top = 12.dp, bottom = 24.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (back != null) CamIconButton(stringResource(R.string.library_back), CameraGlyph.BACK, action = back)
        Column(Modifier.weight(1f)) { BasicText(title, Modifier.semantics { heading() }, TextStyle(CamColors.Ink, fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis, autoSize = TextAutoSize.StepBased(16.sp, 27.sp, 1.sp)); if (subtitle != null) Text(subtitle, color = CamColors.Secondary, fontSize = 13.sp) }
        buttons()
    }
}
@Composable private fun PillButton(label: String, action: () -> Unit) = Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).background(CamColors.Glass).clickable(role = Role.Button, onClick = action).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
@Composable private fun GalleryTab(label: String, glyph: CameraGlyph, active: Boolean, dot: Boolean = false, action: () -> Unit) {
    Column(Modifier.widthIn(min = 104.dp).heightIn(min = 50.dp).clip(RoundedCornerShape(26.dp)).background(if (active) CamColors.Container else Color.Transparent).selectable(active, role = Role.Tab, onClick = action).padding(horizontal = 12.dp, vertical = 6.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Box { CamIcon(glyph, Modifier.size(22.dp), if (active) CamColors.Gold else CamColors.Ink); if (dot) Box(Modifier.align(Alignment.TopEnd).offset(6.dp, (-2).dp).size(7.dp).background(CamColors.Gold, CircleShape)) }
        Text(label, Modifier.padding(top = 2.dp), color = if (active) CamColors.Gold else CamColors.Ink, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}
@Composable private fun SpanTab(label: String, active: Boolean, action: () -> Unit) = Box(Modifier.heightIn(min = 40.dp).widthIn(min = 72.dp).clip(CircleShape).background(if (active) CamColors.Muted else Color.Transparent).selectable(active, role = Role.Tab, onClick = action).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
    Text(label, fontSize = 14.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal) }
@Composable private fun FilterMenu(filter: LibraryFilter, choose: (LibraryFilter) -> Unit, originals: Boolean, showOriginals: (Boolean) -> Unit, resize: ((Int) -> Unit)?) {
    var open by remember { mutableStateOf(false) }
    Box {
        CamIconButton(stringResource(R.string.library_filter), CameraGlyph.FILTER, color = if (filter == LibraryFilter.ALL && !originals) CamColors.Ink else CamColors.Gold) { open = true }
        DropdownMenu(open, { open = false }, containerColor = CamColors.Container) {
            for ((value, name) in listOf(LibraryFilter.ALL to R.string.library_filter_all, LibraryFilter.PHOTOS to R.string.gallery_photos, LibraryFilter.VIDEOS to R.string.video_library, LibraryFilter.LIKED to R.string.album_liked, LibraryFilter.IMPROVED to R.string.library_filter_improved))
                DropdownMenuItem({ Text(stringResource(name)) }, { choose(value); open = false }, Modifier.semantics { selected = value == filter }, trailingIcon = if (value == filter) ({ CamIcon(CameraGlyph.CHECK, Modifier.size(20.dp), CamColors.Gold) }) else null)
            HorizontalDivider(color = CamColors.HairlineStrong)
            DropdownMenuItem({ Text(stringResource(R.string.library_originals)) }, { showOriginals(!originals); open = false }, Modifier.semantics { selected = originals }, trailingIcon = if (originals) ({ CamIcon(CameraGlyph.CHECK, Modifier.size(20.dp), CamColors.Gold) }) else null)
            if (resize != null) { DropdownMenuItem({ Text(stringResource(R.string.library_larger)) }, { resize(-1) }); DropdownMenuItem({ Text(stringResource(R.string.library_smaller)) }, { resize(1) }) }
        }
    }
}
@Composable internal fun dayName(millis: Long): String { val context = LocalContext.current
    return if (DateUtils.isToday(millis)) stringResource(R.string.gallery_today) else if (DateUtils.isToday(millis + DateUtils.DAY_IN_MILLIS)) stringResource(R.string.gallery_yesterday)
    else DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_DATE) }
@Composable internal fun clock(millis: Long): String = DateUtils.formatDateTime(LocalContext.current, millis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_ALL)
internal fun kind(item: LibraryItem): Int = if (item.video) videoKind(item.finish) else photoKind(item.tag)
private fun photoKind(tag: String?): Int = when (tag) { PhotoImprover.TAG -> R.string.gallery_tag_improved; "burst" -> R.string.gallery_tag_burst; "sensor" -> R.string.gallery_tag_sensor
    "night" -> R.string.gallery_tag_night; "portrait" -> R.string.gallery_tag_portrait; "merged" -> R.string.gallery_tag_merged; "edited" -> R.string.gallery_tag_edited
    "macro" -> R.string.gallery_tag_macro; "document" -> R.string.gallery_tag_document; "raw" -> R.string.gallery_tag_raw; "panorama" -> R.string.gallery_tag_panorama
    "single" -> R.string.gallery_tag_single; else -> R.string.gallery_tag_photo }
private fun videoKind(finish: VideoFinish?): Int = when (finish) { VideoFinish.STEADY -> R.string.video_kind_steady; VideoFinish.TIME_LAPSE -> R.string.video_kind_lapse; VideoFinish.SLOW_MOTION -> R.string.video_kind_slow; else -> R.string.video_kind_recording }

/** Small pictures that were already seen, so that scrolling back costs nothing. */
private object Tiles {
    private val held = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).coerceAtMost(80L shl 20).toInt()) { override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount }
    /** A fast finger passes hundreds of photos; only a few at a time are worth reading. */ private val readers = Dispatchers.IO.limitedParallelism(4)
    fun held(uri: String, side: Int): Bitmap? = held.get("$side $uri") ?: held.get("${if (side == SMALL) LARGE else SMALL} $uri")
    suspend fun load(context: Context, id: String, video: Boolean, side: Int): Bitmap? { val uri = id.toUri(); held.get("$side $id")?.let { return it }
        // Android keeps small pictures of its own, which are far quicker than reading a photo of many megapixels.
        val quick = if (Build.VERSION.SDK_INT >= 29) withContext(readers) { runCatching { context.contentResolver.loadThumbnail(uri, Size(side, side), null) }.getOrNull() } else null
        val made = quick ?: if (video) { var found: Bitmap? = null; for (attempt in 0 until 6) { found = VideoThumbnail.load(context, uri); if (found != null) break; delay(400L + 200 * attempt) }; found } else withContext(readers) { PhotoThumbnail.load(context, uri, side) }
        return made?.also { held.put("$side $id", it) }
    }
    const val SMALL = 224; const val LARGE = 448
}
@Composable internal fun rememberTile(id: String, video: Boolean, large: Boolean = true): Bitmap? {
    val context = LocalContext.current.applicationContext; val side = if (large) Tiles.LARGE else Tiles.SMALL
    val bitmap by produceState(Tiles.held(id, side), id, side) { Tiles.load(context, id, video, side)?.let { value = it } }
    return bitmap
}
