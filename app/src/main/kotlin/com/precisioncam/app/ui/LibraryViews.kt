package com.precisioncam.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.precisioncam.app.R
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.app.media.Processing
import com.precisioncam.core.library.*
import kotlin.math.roundToInt

/** Photos and videos without a gap that says nothing. Two fingers make them larger or smaller, a long press starts choosing. */
@Composable internal fun LibraryGrid(items: List<LibraryItem>, state: LazyGridState, columns: Int, resize: (Int) -> Unit, top: Dp, bottom: Dp, chosen: Set<String>?, busy: Map<String, Float>, header: (@Composable () -> Unit)?, hold: (LibraryItem) -> Unit, tap: (LibraryItem) -> Unit) {
    val step by rememberUpdatedState(resize)
    BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) { awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial); var zoom = 1f
        do { val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.changes.count { it.pressed } > 1) { zoom *= event.calculateZoom(); event.changes.forEach { it.consume() }; if (zoom > 1.35f) { step(-1); zoom = 1f } else if (zoom < 0.74f) { step(1); zoom = 1f } }
        } while (event.changes.any { it.pressed })
    } }) {
        val wide = (maxWidth / 480.dp).roundToInt().coerceAtLeast(1); val count = columns * wide
        LazyVerticalGrid(GridCells.Fixed(count), state = state, contentPadding = PaddingValues(top = top, bottom = bottom), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (header != null) item(key = "header", span = { GridItemSpan(maxLineSpan) }) { header() }
            items(items, key = { it.id }) { item -> Tile(item, columns, chosen?.contains(item.id), busy[item.id], Modifier.animateItem(), { hold(item) }) { tap(item) } }
        }
    }
}
@Composable private fun Tile(item: LibraryItem, columns: Int, chosen: Boolean?, progress: Float?, modifier: Modifier, hold: () -> Unit, tap: () -> Unit) {
    val image = rememberTile(item.id, item.video, columns < 4); val label = "${stringResource(kind(item))}, ${clock(item.millis)}"; val choose = stringResource(R.string.library_select); val small = columns > 4
    Box(modifier.fillMaxWidth().aspectRatio(if (columns == 1) 4f / 3 else 1f).background(CamColors.Elevated).combinedClickable(onLongClickLabel = choose, onLongClick = hold, onClick = tap, role = Role.Button).semantics { contentDescription = label; if (chosen != null) selected = chosen }) {
        if (image != null) Image(image.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        if (item.video && !small || item.liked) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(34.dp).background(Brush.verticalGradient(listOf(Color.Transparent, CamColors.Void.copy(alpha = 0.55f)))))
        if (item.liked) CamIcon(CameraGlyph.HEART_FULL, Modifier.align(Alignment.BottomStart).padding(6.dp).size(if (small) 12.dp else 15.dp))
        if (item.video && !small) Text(if (item.lengthMillis > 0) length(item.lengthMillis) else "▶", Modifier.align(Alignment.BottomEnd).padding(horizontal = 6.dp, vertical = 4.dp), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        if (progress != null) CircularProgressIndicator({ progress }, Modifier.align(Alignment.TopStart).padding(6.dp).size(20.dp), color = CamColors.Gold, strokeWidth = 3.dp, trackColor = CamColors.Glass)
        if (chosen != null) { if (chosen) Box(Modifier.matchParentSize().background(CamColors.Void.copy(alpha = 0.35f)))
            Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp).clip(CircleShape).background(if (chosen) CamColors.Gold else CamColors.Glass).border(1.5.dp, if (chosen) CamColors.Gold else CamColors.Ink, CircleShape), contentAlignment = Alignment.Center) { if (chosen) CamIcon(CameraGlyph.CHECK, Modifier.size(16.dp), CamColors.Void) } }
    }
}
internal fun length(millis: Long): String { val seconds = (millis + 500) / 1_000; return if (seconds >= 3_600) "%d:%02d:%02d".format(java.util.Locale.ROOT, seconds / 3_600, seconds / 60 % 60, seconds % 60) else "%d:%02d".format(java.util.Locale.ROOT, seconds / 60, seconds % 60) }

@Composable internal fun EmptyLibrary(text: Int) = Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) { CamIcon(CameraGlyph.GALLERY, Modifier.size(44.dp), CamColors.Muted); Text(stringResource(text), Modifier.padding(top = 14.dp), color = CamColors.Secondary, fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center) }

/** Years or months, each behind the picture that stands for it best. */
@Composable internal fun PeriodList(items: List<LibraryItem>, span: LibrarySpan, state: LazyListState, top: Dp, bottom: Dp, open: (LibraryPeriod) -> Unit) {
    val periods = remember(items, span) { if (span == LibrarySpan.YEARS) Library.years(items) else Library.months(items) }
    LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(start = 12.dp, end = 12.dp, top = top, bottom = bottom), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        items(periods, key = { it.items.first().id }) { period -> val name = if (span == LibrarySpan.YEARS) year(period.millis) else month(period.millis)
            Cover(period.cover, Modifier.widthIn(max = 620.dp).fillMaxWidth().aspectRatio(if (span == LibrarySpan.YEARS) 1.15f else 1.6f), 22.dp, "$name, ${pluralStringResource(R.plurals.library_count, period.items.size, period.items.size)}", { open(period) }) {
                Column(Modifier.align(Alignment.TopStart).padding(16.dp)) { Text(name, fontSize = if (span == LibrarySpan.YEARS) 34.sp else 25.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold); Text(pluralStringResource(R.plurals.library_count, period.items.size, period.items.size), color = CamColors.Ink.copy(alpha = 0.85f), fontSize = 13.sp) } } }
    }
}
@Composable private fun year(millis: Long) = remember(millis) { val c = java.util.Calendar.getInstance(); c.timeInMillis = millis; c.get(java.util.Calendar.YEAR).toString() }
@Composable private fun month(millis: Long): String = DateUtils.formatDateTime(LocalContext.current, millis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_MONTH_DAY or DateUtils.FORMAT_SHOW_YEAR).replaceFirstChar { it.uppercaseChar() }
/** A picture with words on its upper part, which is darkened just enough to read them. */
@Composable private fun Cover(item: LibraryItem, modifier: Modifier, corner: Dp, label: String, action: () -> Unit, words: @Composable BoxScope.() -> Unit) {
    val image = rememberTile(item.id, item.video)
    Box(modifier.clip(RoundedCornerShape(corner)).background(CamColors.Elevated).clickable(role = Role.Button, onClick = action).clearAndSetSemantics { contentDescription = label; role = Role.Button; onClick { action(); true } }) {
        if (image != null) Image(image.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to CamColors.Void.copy(alpha = 0.55f), 0.5f to Color.Transparent))); words() }
}

/** Albums that fill themselves: what was done to a photo or video, the days it was taken on, and the mode. */
@Composable internal fun CollectionList(items: List<LibraryItem>, front: List<LibraryItem>, model: CameraUiState, state: LazyListState, top: Dp, bottom: Dp, open: (GalleryPlace) -> Unit) {
    val albums = remember(items) { Album.entries.associateWith { album -> items.filter(album::holds) } }; val days = remember(front) { Library.days(front).take(12) }
    val others = Album.entries.filter { !it.main && albums.getValue(it).isNotEmpty() }
    BoxWithConstraints(Modifier.fillMaxSize()) { val beside = if (maxWidth >= 600.dp) 4 else 2
        LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(top = top, bottom = bottom), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (working(model)) item(key = "work") { WorkCard(model, false, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) }
            items(Album.entries.filter { it.main }.chunked(beside), key = { it.first().name }) { row ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp)) { for (album in row) AlbumCard(album, albums.getValue(album), Modifier.weight(1f)) { open(GalleryPlace.OfAlbum(album)) } } }
            if (days.isNotEmpty()) item(key = "days") { Heading(R.string.library_recent_days)
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(days, key = { it.items.first().id }) { day -> val name = dayName(day.millis)
                    Cover(day.cover, Modifier.size(150.dp, 190.dp), 18.dp, "$name, ${pluralStringResource(R.plurals.library_count, day.items.size, day.items.size)}", { open(GalleryPlace.OfDay(day.millis)) }) { Text(name, Modifier.padding(12.dp), fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold) } } } }
            if (others.isNotEmpty()) item(key = "kinds") { Heading(R.string.library_kinds)
                Column(Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(18.dp)).background(CamColors.Elevated)) { others.forEachIndexed { at, album ->
                    if (at > 0) Box(Modifier.fillMaxWidth().padding(start = 52.dp).height(1.dp).background(CamColors.Hairline)); val count = albums.getValue(album).size
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button) { open(GalleryPlace.OfAlbum(album)) }.padding(horizontal = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                        CamIcon(albumGlyph(album), color = CamColors.Gold); Text(stringResource(albumName(album)), Modifier.weight(1f), fontSize = 16.sp); Text("$count", color = CamColors.Secondary, fontSize = 15.sp); CamIcon(CameraGlyph.CHEVRON, Modifier.size(16.dp).rotate(-90f), CamColors.Muted) } } } }
        } }
}
@Composable private fun Heading(text: Int) = Text(stringResource(text), Modifier.padding(start = 16.dp, top = 18.dp, bottom = 10.dp).semantics { heading() }, fontSize = 20.sp, fontWeight = FontWeight.Bold)
@Composable private fun AlbumCard(album: Album, items: List<LibraryItem>, modifier: Modifier, open: () -> Unit) {
    val name = stringResource(albumName(album)); val count = pluralStringResource(R.plurals.library_count, items.size, items.size); val cover = remember(items) { if (items.isEmpty()) null else Library.cover(items) }
    Column(modifier.padding(bottom = 8.dp).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClick = open).clearAndSetSemantics { contentDescription = "$name, $count"; role = Role.Button; onClick { open(); true } }) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp)).background(CamColors.Elevated), contentAlignment = Alignment.Center) {
            val image = cover?.let { rememberTile(it.id, it.video) }
            if (image != null) Image(image.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else CamIcon(albumGlyph(album), Modifier.size(34.dp), CamColors.Muted)
            if (image != null && (album == Album.IMPROVED_PHOTOS || album == Album.IMPROVED_VIDEOS)) Box(Modifier.align(Alignment.BottomStart).padding(8.dp).size(28.dp).background(CamColors.Glass, CircleShape), contentAlignment = Alignment.Center) { CamIcon(CameraGlyph.SPARK, Modifier.size(17.dp), CamColors.Gold) } }
        Text(name, Modifier.padding(top = 8.dp, start = 4.dp), fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis); Text("${items.size}", Modifier.padding(start = 4.dp, bottom = 4.dp), color = CamColors.Secondary, fontSize = 13.sp) }
}
internal fun albumName(album: Album) = when (album) { Album.IMPROVED_PHOTOS -> R.string.album_improved_photos; Album.PLAIN_PHOTOS -> R.string.album_plain_photos; Album.IMPROVED_VIDEOS -> R.string.album_improved_videos; Album.PLAIN_VIDEOS -> R.string.album_plain_videos
    Album.LIKED -> R.string.album_liked; Album.SELFIES -> R.string.album_selfies; Album.PORTRAIT -> R.string.album_portrait; Album.NIGHT -> R.string.album_night; Album.MACRO -> R.string.gallery_tag_macro; Album.DOCUMENT -> R.string.album_document; Album.PANORAMA -> R.string.album_panorama
    Album.RAW -> R.string.album_raw; Album.EDITED -> R.string.album_edited; Album.SLOW_MOTION -> R.string.album_slow; Album.TIME_LAPSE -> R.string.album_lapse }
private fun albumGlyph(album: Album) = when (album) { Album.IMPROVED_PHOTOS, Album.IMPROVED_VIDEOS -> CameraGlyph.SPARK; Album.PLAIN_PHOTOS -> CameraGlyph.GALLERY; Album.PLAIN_VIDEOS -> CameraGlyph.PLAY; Album.LIKED -> CameraGlyph.HEART; Album.SELFIES -> CameraGlyph.SWITCH; Album.PORTRAIT -> CameraGlyph.PERSON
    Album.NIGHT -> CameraGlyph.MOON; Album.MACRO -> CameraGlyph.FLOWER; Album.DOCUMENT -> CameraGlyph.PAGE; Album.PANORAMA -> CameraGlyph.WIDE; Album.RAW -> CameraGlyph.GRID; Album.EDITED -> CameraGlyph.ADJUST; Album.SLOW_MOTION -> CameraGlyph.SLOW; Album.TIME_LAPSE -> CameraGlyph.TIMER }

/** What is being made at this moment, how far it is and how long it will still take. */
@Composable internal fun WorkCard(model: CameraUiState, brief: Boolean, modifier: Modifier) {
    val context = LocalContext.current; val photo = model.improvement; val film = model.finishing; val waiting = photo.waiting + film.waiting
    var allowed by remember { mutableStateOf(Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CamColors.Elevated).padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
        val more = if (waiting > 0) pluralStringResource(R.plurals.working_more, waiting, waiting) else null
        if (photo.active != null) Work(stringResource(R.string.improving_status), photo.progress, more.takeIf { brief && film.active == null })
        if (film.active != null) Work(finishingText(film.kind), film.progress, listOfNotNull(film.millisLeft?.let { Processing.timeLeft(context, it) }, more.takeIf { brief }).joinToString(", ").ifEmpty { null })
        if (photo.active == null && film.active == null) Text(stringResource(R.string.work_waits), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        if (!brief) Text(listOfNotNull(more?.replaceFirstChar { it.uppercaseChar() }, stringResource(R.string.work_goes_on)).joinToString(". "), color = CamColors.Secondary, fontSize = 13.sp, lineHeight = 18.sp)
        if (!brief && !allowed && Build.VERSION.SDK_INT >= 33) TextButton({ ask.launch(Manifest.permission.POST_NOTIFICATIONS) }, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.work_tell_me)) }
    }
}
@Composable private fun Work(title: String, progress: Float, left: String?) = Column {
    Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold); if (left != null) Text(left.replaceFirstChar { it.uppercaseChar() }, color = CamColors.Secondary, fontSize = 13.sp) }; Text("${(progress * 100).roundToInt()}%", style = CamTelemetry, color = CamColors.Gold) }
    LinearProgressIndicator({ progress }, Modifier.fillMaxWidth().padding(top = 8.dp), color = CamColors.Gold, trackColor = CamColors.Container, drawStopIndicator = {})
}
