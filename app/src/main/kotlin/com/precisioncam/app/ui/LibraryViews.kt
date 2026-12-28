package com.precisioncam.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.precisioncam.app.media.Portrayed
import com.precisioncam.app.media.Processing
import com.precisioncam.app.media.ReadingState
import com.precisioncam.core.library.*
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** How strongly the grid moves by itself while a choosing finger rests near its border. */
private const val EDGE = 0.18f
/** Where a photo stands in [state]'s grid, or null when it is not on the screen. */
internal fun spot(state: LazyGridState, id: String, left: Float): Rect? { val info = state.layoutInfo; val found = info.visibleItemsInfo.firstOrNull { it.key == id } ?: return null; val y = found.offset.y - info.viewportStartOffset.toFloat()
    return Rect(left + found.offset.x, y, left + found.offset.x + found.size.width, y + found.size.height) }

/**
 * Photos and videos without a gap that says nothing. Two fingers make them larger or smaller; a finger that rests starts choosing,
 * and as it moves on, everything it passes is chosen too. Once something is being chosen, a finger that sets off sideways chooses at once.
 */
@Composable internal fun LibraryGrid(items: List<LibraryItem>, state: LazyGridState, columns: Int, resize: (Int) -> Unit, top: Dp, bottom: Dp, chosen: Set<String>?, busy: State<Map<String, Float>>, header: (@Composable () -> Unit)?, choose: (Set<String>) -> Unit, tap: (LibraryItem) -> Unit) {
    val step by rememberUpdatedState(resize); val list by rememberUpdatedState(items); val picked by rememberUpdatedState(chosen); val pick by rememberUpdatedState(choose); val extra by rememberUpdatedState(if (header == null) 0 else 1)
    val haptic = LocalHapticFeedback.current; var push by remember { mutableFloatStateOf(0f) }; var finger by remember { mutableStateOf(Offset.Zero) }; var from by remember { mutableIntStateOf(-1) }; var already by remember { mutableStateOf<Set<String>>(emptySet()) }
    fun under(at: Offset): Int { val info = state.layoutInfo; val y = at.y + info.viewportStartOffset; return (info.visibleItemsInfo.firstOrNull { at.x >= it.offset.x && at.x < it.offset.x + it.size.width && y >= it.offset.y && y < it.offset.y + it.size.height }?.index ?: return -1) - extra }
    fun reach(at: Offset) { val now = under(at).takeIf { it in list.indices } ?: return; if (from in list.indices) { val next = already + list.subList(min(from, now), max(from, now) + 1).map { it.id }; if (next != picked) pick(next) } }
    LaunchedEffect(push != 0f) { while (push != 0f) { withFrameNanos { }; state.scrollBy(push); reach(finger) } }
    BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) { awaitEachGesture {
        // Watched before the photos themselves see it, so that a finger that chooses neither opens nor scrolls.
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial); var zoom = 1f; var resting = true; var choosing = false; var last = down.uptimeMillis; val due = down.uptimeMillis + viewConfiguration.longPressTimeoutMillis
        try { while (true) {
            val event = if (resting) withTimeoutOrNull((due - last).coerceAtLeast(1)) { awaitPointerEvent(PointerEventPass.Initial) } else awaitPointerEvent(PointerEventPass.Initial)
            if (event == null) { resting = false; val at = under(down.position); if (at in list.indices) { choosing = true; from = at; already = picked.orEmpty(); haptic.performHapticFeedback(HapticFeedbackType.LongPress); reach(down.position) }; continue }
            last = event.changes.first().uptimeMillis
            if (choosing) { val now = event.changes.firstOrNull { it.pressed }; event.changes.forEach { it.consume() }
                if (now != null) { finger = now.position; val part = finger.y / size.height; push = if (part < EDGE) -(EDGE - part) * 180 else if (part > 1 - EDGE) (part - 1 + EDGE) * 180 else 0f; reach(finger) } }
            else if (event.changes.count { it.pressed } > 1) { resting = false; zoom *= event.calculateZoom(); event.changes.forEach { it.consume() }; if (zoom > 1.35f) { step(-1); zoom = 1f } else if (zoom < 0.74f) { step(1); zoom = 1f } }
            else if (resting && picked != null && event.changes.size == 1 && (event.changes[0].position - down.position).let { kotlin.math.abs(it.x) > viewConfiguration.touchSlop && kotlin.math.abs(it.x) > 2 * kotlin.math.abs(it.y) }) {
                resting = false; val at = under(down.position); if (at in list.indices) { choosing = true; from = at; already = picked.orEmpty(); event.changes.forEach { it.consume() }; haptic.performHapticFeedback(HapticFeedbackType.LongPress); finger = event.changes[0].position; reach(finger) } }
            else if (resting && event.changes.any { (it.position - down.position).getDistance() > viewConfiguration.touchSlop }) resting = false
            if (event.changes.none { it.pressed }) break
        } } finally { push = 0f; from = -1 }
    } }) {
        val wide = (maxWidth / 480.dp).roundToInt().coerceAtLeast(1); val count = columns * wide
        LazyVerticalGrid(GridCells.Fixed(count), state = state, contentPadding = PaddingValues(top = top, bottom = bottom), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (header != null) item(key = "header", span = { GridItemSpan(maxLineSpan) }) { header() }
            items(items, key = { it.id }) { item -> Tile(item, columns, chosen?.contains(item.id), busy, Modifier.animateItem(), { choose(chosen.orEmpty() + item.id) }) { tap(item) } }
        }
    }
}
@Composable private fun Tile(item: LibraryItem, columns: Int, chosen: Boolean?, busy: State<Map<String, Float>>, modifier: Modifier, hold: () -> Unit, tap: () -> Unit) {
    val progress by remember(item.id) { derivedStateOf { busy.value[item.id] } }; val label = "${stringResource(kind(item))}, ${clock(item.millis)}"; val choose = stringResource(R.string.library_select); val small = columns > 4
    Box(modifier.fillMaxWidth().aspectRatio(if (columns == 1) 4f / 3 else 1f).background(CamColors.Elevated).clickable(role = Role.Button, onClick = tap).semantics { contentDescription = label; onLongClick(choose) { hold(); true }; if (chosen != null) selected = chosen }) {
        TileImage(item.id, item.video, if (columns == 1) Tiles.HUGE else if (columns < 4) Tiles.LARGE else Tiles.SMALL, Modifier.fillMaxSize())
        if (item.video && !small || item.liked) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(34.dp).background(Brush.verticalGradient(listOf(Color.Transparent, CamColors.Void.copy(alpha = 0.55f)))))
        if (item.liked) CamIcon(CameraGlyph.HEART_FULL, Modifier.align(Alignment.BottomStart).padding(6.dp).size(if (small) 12.dp else 15.dp))
        if (item.video && !small) Text(if (item.lengthMillis > 0) length(item.lengthMillis) else "▶", Modifier.align(Alignment.BottomEnd).padding(horizontal = 6.dp, vertical = 4.dp), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        progress?.let { done -> CircularProgressIndicator({ done }, Modifier.align(Alignment.TopStart).padding(6.dp).size(20.dp), color = CamColors.Gold, strokeWidth = 3.dp, trackColor = CamColors.Glass) }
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
@Composable internal fun Cover(item: LibraryItem, modifier: Modifier, corner: Dp, label: String, action: () -> Unit, words: @Composable BoxScope.() -> Unit) {
    Box(modifier.clip(RoundedCornerShape(corner)).background(CamColors.Elevated).clickable(role = Role.Button, onClick = action).clearAndSetSemantics { contentDescription = label; role = Role.Button; onClick { action(); true } }) {
        TileImage(item.id, item.video, Tiles.LARGE, Modifier.fillMaxSize())
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to CamColors.Void.copy(alpha = 0.55f), 0.5f to Color.Transparent))); words() }
}

/** The owner's own albums, and those that fill themselves: what was done to a photo or video, who and what is on it, the days it was taken on, and the mode. */
@Composable internal fun CollectionList(items: List<LibraryItem>, front: List<LibraryItem>, own: List<OwnAlbum>, ideas: List<Idea>, spare: Int, accept: (Idea) -> Unit, refuse: (Idea) -> Unit, people: List<Portrayed>, reads: Boolean, reading: ReadingState, thrownAway: Int?, hidden: Int?, room: String, model: CameraUiState, state: LazyListState, top: Dp, bottom: Dp, new: () -> Unit, hurry: () -> Unit, open: (GalleryPlace) -> Unit) {
    val albums = remember(items) { Album.entries.associateWith { album -> items.filter(album::holds) } }; val days = remember(front) { Library.days(front).take(12) }; val known = remember(items) { items.associateBy { it.id } }
    val others = Album.entries.filter { !it.main && albums.getValue(it).isNotEmpty() }; val scenes = remember(front) { Scene.entries.associateWith { scene -> front.filter { scene in it.scenes } }.filterValues { it.isNotEmpty() } }
    BoxWithConstraints(Modifier.fillMaxSize()) { val beside = if (maxWidth >= 600.dp) 4 else 2
        LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(top = top, bottom = bottom), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (working(model)) item(key = "work") { WorkCard(model, false, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp), hurry) }
            items(Album.entries.filter { it.main }.chunked(beside), key = { it.first().name }) { row ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp)) { for (album in row) AlbumCard(stringResource(albumName(album)), albumGlyph(album), albums.getValue(album), album == Album.IMPROVED_PHOTOS || album == Album.IMPROVED_VIDEOS, Modifier.weight(1f)) { open(GalleryPlace.OfAlbum(album)) } } }
            if (ideas.isNotEmpty()) item(key = "ideas") { Column(Modifier.animateItem()) { Heading(R.string.ideas_title)
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(ideas, key = { it.key }) { idea -> IdeaCard(idea, people, Modifier.animateItem(), { open(GalleryPlace.OfIdea(idea.key)) }, { accept(idea) }) { refuse(idea) } } } } }
            item(key = "own") { Heading(R.string.albums_own, stringResource(R.string.album_new), new)
                if (own.isEmpty()) Text(stringResource(R.string.albums_own_none), Modifier.padding(horizontal = 16.dp), color = CamColors.Secondary, fontSize = 14.sp, lineHeight = 20.sp)
                else { val row = rememberLazyListState(); val first = own.first().id; var shownFirst by rememberSaveable { mutableIntStateOf(first) }
                    // The row would stay with the album it showed, and a new one would come in out of sight.
                    LaunchedEffect(first) { if (first != shownFirst) { shownFirst = first; row.animateScrollToItem(0) } }
                    LazyRow(state = row, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(own, key = { it.id }) { album -> val list = remember(album, known) { album.items.mapNotNull(known::get) }; AlbumCard(album.name, CameraGlyph.ALBUMS, list, false, Modifier.width(150.dp).animateItem()) { open(GalleryPlace.OfOwn(album.id)) } } } } }
            item(key = "people") { PeopleRow(people, reads, reading, open) }
            if (scenes.isNotEmpty()) item(key = "scenes") { SceneRow(scenes, open) }
            if (days.isNotEmpty()) item(key = "days") { Heading(R.string.library_recent_days)
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(days, key = { it.items.first().id }) { day -> val name = dayName(day.millis)
                    Cover(day.cover, Modifier.size(150.dp, 190.dp), 18.dp, "$name, ${pluralStringResource(R.plurals.library_count, day.items.size, day.items.size)}", { open(GalleryPlace.OfDay(day.millis)) }) { Text(name, Modifier.padding(12.dp), fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold) } } } }
            item(key = "kinds") { Heading(R.string.library_kinds)
                Column(Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(18.dp)).background(CamColors.Elevated)) {
                    others.forEachIndexed { at, album -> if (at > 0) RowLine(); AlbumRow(stringResource(albumName(album)), albumGlyph(album), "${albums.getValue(album).size}") { open(GalleryPlace.OfAlbum(album)) } }
                    if (spare > 0) { if (others.isNotEmpty()) RowLine(); AlbumRow(stringResource(R.string.alike_title), CameraGlyph.COMPARE, "$spare") { open(GalleryPlace.Alike) } }
                    if (thrownAway != null) { if (others.isNotEmpty() || spare > 0) RowLine(); AlbumRow(stringResource(R.string.trash_title), CameraGlyph.TRASH, "$thrownAway") { open(GalleryPlace.Trash) } }
                    if (hidden != null) { if (others.isNotEmpty() || spare > 0 || thrownAway != null) RowLine(); AlbumRow(stringResource(R.string.private_title), CameraGlyph.LOCK, "") { open(GalleryPlace.Private) } }
                    if (others.isNotEmpty() || spare > 0 || thrownAway != null || hidden != null) RowLine(); AlbumRow(stringResource(R.string.storage_title), CameraGlyph.DISK, room) { open(GalleryPlace.Storage) } } }
        } }
}
/** What the app would call a proposed album: who, what or when, whatever says most. */
internal fun ideaName(context: android.content.Context, idea: Idea, people: List<Portrayed>): String {
    val names = idea.people.mapNotNull { id -> people.firstOrNull { it.person.id == id }?.person?.name }; val flags = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_YEAR
    fun date(from: Long, to: Long) = DateUtils.formatDateRange(context, from, to + 1, flags)
    return when (idea.kind) { IdeaKind.TOGETHER -> if (names.size == 2) context.getString(R.string.idea_together, names[0], names[1]) else context.getString(R.string.people_title)
        IdeaKind.MONTH -> context.getString(R.string.idea_month, DateUtils.formatDateTime(context, idea.to, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_MONTH_DAY or DateUtils.FORMAT_NO_YEAR))
        IdeaKind.YEARS_AGO -> if (idea.years == 1) context.getString(R.string.idea_year) else context.resources.getQuantityString(R.plurals.idea_years, idea.years, idea.years)
        IdeaKind.EVENT -> { val time = if (idea.evening) context.getString(R.string.idea_evening, date(idea.from, idea.from)) else date(idea.from, idea.to); val about = names.firstOrNull()?.let { context.getString(R.string.idea_with, it) } ?: idea.scene?.let { context.getString(sceneName(it)) }; if (about == null) time.replaceFirstChar { it.uppercaseChar() } else "$about, ${time.replaceFirstChar { it.lowercaseChar() }}" } }
}
/** Three of its pictures, its name, and the two answers. */
@Composable private fun IdeaCard(idea: Idea, people: List<Portrayed>, modifier: Modifier, open: () -> Unit, accept: () -> Unit, refuse: () -> Unit) {
    val context = LocalContext.current; val name = remember(idea, people) { ideaName(context, idea, people) }; val count = pluralStringResource(R.plurals.library_count, idea.items.size, idea.items.size)
    val shown = remember(idea) { val cover = Library.cover(idea.items); (listOf(cover) + idea.items.filter { it.id != cover.id }.let { rest -> if (rest.size < 3) rest else listOf(rest[rest.size / 3], rest[rest.size * 2 / 3]) }).take(3) }
    Column(modifier.width(290.dp).clip(RoundedCornerShape(20.dp)).background(CamColors.Elevated)) {
        Row(Modifier.fillMaxWidth().height(168.dp).clickable(role = Role.Button, onClick = open).clearAndSetSemantics { contentDescription = "$name, $count"; role = Role.Button; onClick { open(); true } }, Arrangement.spacedBy(2.dp)) {
            TileImage(shown[0].id, shown[0].video, Tiles.LARGE, Modifier.weight(if (shown.size > 1) 1.9f else 1f).fillMaxHeight())
            if (shown.size > 1) Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(2.dp)) { for (item in shown.drop(1)) TileImage(item.id, item.video, Tiles.SMALL, Modifier.fillMaxWidth().weight(1f)) } }
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 11.dp)) { Text(name, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(count, color = CamColors.Secondary, fontSize = 13.sp) }
        Row(Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) { TextButton(accept) { Text(stringResource(R.string.idea_make), fontSize = 14.sp) }; Spacer(Modifier.weight(1f)); TextButton(refuse) { Text(stringResource(R.string.idea_no), color = CamColors.Secondary, fontSize = 14.sp, fontWeight = FontWeight.Normal) } }
    }
}
@Composable private fun RowLine() = Box(Modifier.fillMaxWidth().padding(start = 52.dp).height(1.dp).background(CamColors.Hairline))
@Composable private fun AlbumRow(name: String, glyph: CameraGlyph, count: String, open: () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button, onClick = open).padding(horizontal = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    CamIcon(glyph, color = CamColors.Gold); Text(name, Modifier.weight(1f), fontSize = 16.sp); Text(count, color = CamColors.Secondary, fontSize = 15.sp); CamIcon(CameraGlyph.CHEVRON, Modifier.size(16.dp).rotate(-90f), CamColors.Muted) }
@Composable private fun AlbumCard(name: String, glyph: CameraGlyph, items: List<LibraryItem>, spark: Boolean, modifier: Modifier, open: () -> Unit) {
    val count = pluralStringResource(R.plurals.library_count, items.size, items.size); val cover = remember(items) { if (items.isEmpty()) null else Library.cover(items) }
    Column(modifier.padding(bottom = 6.dp).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClick = open).clearAndSetSemantics { contentDescription = "$name, $count"; role = Role.Button; onClick { open(); true } }) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.4f).clip(RoundedCornerShape(18.dp)).background(CamColors.Elevated), contentAlignment = Alignment.Center) {
            if (cover != null) TileImage(cover.id, cover.video, Tiles.LARGE, Modifier.fillMaxSize()) else CamIcon(glyph, Modifier.size(34.dp), CamColors.Muted)
            if (cover != null && spark) Box(Modifier.align(Alignment.BottomStart).padding(8.dp).size(28.dp).background(CamColors.Glass, CircleShape), contentAlignment = Alignment.Center) { CamIcon(CameraGlyph.SPARK, Modifier.size(17.dp), CamColors.Gold) } }
        Text(name, Modifier.padding(top = 8.dp, start = 4.dp), fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis); Text("${items.size}", Modifier.padding(start = 4.dp, bottom = 4.dp), color = CamColors.Secondary, fontSize = 13.sp) }
}
internal fun albumName(album: Album) = when (album) { Album.IMPROVED_PHOTOS -> R.string.album_improved_photos; Album.PLAIN_PHOTOS -> R.string.album_plain_photos; Album.IMPROVED_VIDEOS -> R.string.album_improved_videos; Album.PLAIN_VIDEOS -> R.string.album_plain_videos
    Album.LIKED -> R.string.album_liked; Album.SELFIES -> R.string.album_selfies; Album.PORTRAIT -> R.string.album_portrait; Album.NIGHT -> R.string.album_night; Album.MACRO -> R.string.gallery_tag_macro; Album.DOCUMENT -> R.string.album_document; Album.PANORAMA -> R.string.album_panorama
    Album.RAW -> R.string.album_raw; Album.EDITED -> R.string.album_edited; Album.SLOW_MOTION -> R.string.album_slow; Album.TIME_LAPSE -> R.string.album_lapse; Album.COLLAGE -> R.string.album_collage; Album.GROUPS -> R.string.album_groups; Album.FILM -> R.string.album_film; Album.CUT_VIDEOS -> R.string.album_cut; Album.SHARED -> R.string.album_shared; Album.OTHERS -> R.string.album_others }
private fun albumGlyph(album: Album) = when (album) { Album.IMPROVED_PHOTOS, Album.IMPROVED_VIDEOS -> CameraGlyph.SPARK; Album.PLAIN_PHOTOS -> CameraGlyph.GALLERY; Album.PLAIN_VIDEOS -> CameraGlyph.PLAY; Album.LIKED -> CameraGlyph.HEART; Album.SELFIES -> CameraGlyph.SWITCH; Album.PORTRAIT -> CameraGlyph.PERSON
    Album.NIGHT -> CameraGlyph.MOON; Album.MACRO -> CameraGlyph.FLOWER; Album.DOCUMENT -> CameraGlyph.PAGE; Album.PANORAMA -> CameraGlyph.WIDE; Album.RAW -> CameraGlyph.GRID; Album.EDITED -> CameraGlyph.ADJUST; Album.SLOW_MOTION -> CameraGlyph.SLOW; Album.TIME_LAPSE -> CameraGlyph.TIMER; Album.COLLAGE -> CameraGlyph.COLLAGE; Album.GROUPS -> CameraGlyph.PEOPLE; Album.FILM -> CameraGlyph.FILM; Album.CUT_VIDEOS -> CameraGlyph.CUT; Album.SHARED -> CameraGlyph.SHARE; Album.OTHERS -> CameraGlyph.GRID }

/** What is being made at this moment, how far it is and how long it will still take. */
@Composable internal fun WorkCard(model: CameraUiState, brief: Boolean, modifier: Modifier, hurry: () -> Unit) {
    val context = LocalContext.current; val photo = model.improvement; val film = model.finishing; val resting = film.resting; val waiting = photo.waiting + film.waiting - resting
    var allowed by remember { mutableStateOf(Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CamColors.Elevated).padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
        val more = if (waiting > 0) pluralStringResource(R.plurals.working_more, waiting, waiting) else null
        if (photo.active != null) Work(stringResource(R.string.improving_status), photo.progress, more.takeIf { brief && film.active == null })
        if (film.active != null) Work(finishingText(film.kind), film.progress, listOfNotNull(film.millisLeft?.let { Processing.timeLeft(context, it) }, more.takeIf { brief }).joinToString(", ").ifEmpty { null })
        if (photo.active == null && film.active == null && waiting > 0) Text(stringResource(R.string.work_waits), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        if (resting > 0) Row(verticalAlignment = Alignment.CenterVertically) { Text(pluralStringResource(R.plurals.work_resting, resting, resting), Modifier.weight(1f), fontSize = 14.sp, lineHeight = 19.sp)
            TextButton(hurry, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.work_do_now)) } }
        if (!brief) Text(listOfNotNull(more?.replaceFirstChar { it.uppercaseChar() }, stringResource(R.string.work_goes_on)).joinToString(". "), color = CamColors.Secondary, fontSize = 13.sp, lineHeight = 18.sp)
        if (!brief && !allowed && Build.VERSION.SDK_INT >= 33) TextButton({ ask.launch(Manifest.permission.POST_NOTIFICATIONS) }, contentPadding = PaddingValues(0.dp), shape = RoundedCornerShape(4.dp)) { Text(stringResource(R.string.work_tell_me)) }
    }
}
@Composable private fun Work(title: String, progress: Float, left: String?) = Column {
    Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold); if (left != null) Text(left.replaceFirstChar { it.uppercaseChar() }, color = CamColors.Secondary, fontSize = 13.sp, lineHeight = 18.sp) }; Text("${(progress * 100).roundToInt()}%", style = CamTelemetry, color = CamColors.Gold) }
    LinearProgressIndicator({ progress }, Modifier.fillMaxWidth().padding(top = 8.dp), color = CamColors.Gold, trackColor = CamColors.Container, drawStopIndicator = {})
}
