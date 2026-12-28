package com.precisioncam.app.ui

import android.net.Uri
import android.os.Build
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import android.text.format.Formatter
import androidx.compose.ui.platform.LocalContext
import com.precisioncam.app.R
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.app.media.EditStart
import com.precisioncam.app.media.MediaNotes
import com.precisioncam.app.media.Moments
import com.precisioncam.app.media.PhotoImprover
import com.precisioncam.app.media.SharedCopies
import com.precisioncam.core.camera.MomentFile
import com.precisioncam.core.library.LibraryItem
import com.precisioncam.core.video.VideoFinish
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** What the video on the screen is doing. */
private class Playback { var player by mutableStateOf<VideoView?>(null); var playing by mutableStateOf(false); var at by mutableIntStateOf(0); var length by mutableIntStateOf(0); var failed by mutableStateOf(false)
    fun toggle() { val view = player ?: return; if (view.isPlaying) { view.pause(); playing = false } else if (length > 0) { view.start(); playing = true } }
    fun pause() { player?.pause(); playing = false } }

/** What somebody asked for and waits to see: the photo that was on the screen, the one that is worked on, and the results that were there before. */
private class Asked(val shown: Uri, val source: Uri, val known: Set<Uri>)

/** One photo or video over the whole screen. A tap takes everything else away, a pull downwards leads back; holding the finger on a photo shows what it was before. */
@Composable internal fun MediaViewer(items: List<LibraryItem>, all: List<LibraryItem>, start: String, model: CameraUiState, actions: GalleryActions, what: (LibraryItem) -> List<String>, like: (LibraryItem) -> Unit, delete: (LibraryItem) -> Unit, begin: suspend (LibraryItem) -> EditStart, own: suspend (LibraryItem) -> Uri, more: (LibraryItem) -> List<Pair<Int, () -> Unit>>, /** The video editor has made something. */ made: (Uri, Boolean) -> Unit, leave: (LibraryItem, Float, Float) -> Unit, close: () -> Unit) {
    val improvement = model.improvement; val finishing = model.finishing; val pager = rememberPagerState(items.indexOfFirst { it.id == start }.coerceAtLeast(0)) { items.size }; val scope = rememberCoroutineScope()
    var asked by remember { mutableStateOf<Asked?>(null) }; var comparing by remember { mutableStateOf(false) }; var editing by remember { mutableStateOf<EditStart?>(null) }; var split by remember { mutableFloatStateOf(0.5f) }; var chrome by remember { mutableStateOf(false) }; var facts by remember { mutableStateOf(false) }
    // The improved photo opens by itself, already set to be compared.
    LaunchedEffect(items, improvement.pairs) { val finished = asked?.let { ask -> improvement.pairs.entries.firstOrNull { it.value == ask.source && it.key !in ask.known } }?.key?.toString() ?: return@LaunchedEffect
        val index = items.indexOfFirst { it.id == finished }; if (index >= 0) { asked = null; pager.scrollToPage(index); comparing = true; split = 0.5f } }
    fun request(photo: Uri, source: Uri = photo) { asked = Asked(photo, source, improvement.pairs.keys) }
    val current = items[pager.currentPage.coerceIn(items.indices)]; val uri = current.id.toUri(); val ids = remember(all) { all.mapTo(HashSet()) { it.id } }
    val requested = asked?.shown; val source = asked?.takeIf { it.shown == uri }?.source ?: uri
    fun before(item: LibraryItem) = item.source?.takeIf { !item.video && it in ids }?.toUri()
    val before = before(current); val play = remember(current.id) { Playback() }
    LaunchedEffect(current.id) { if (before == null) comparing = false; facts = false; chrome = true }
    editing?.let { from -> Box(Modifier.fillMaxSize().background(CamColors.Base).windowInsetsPadding(WindowInsets.safeDrawing)) { PhotoEditor(from.photo, from.edit, actions.threads, from.instead != null, { edit -> editing = null; if (edit != from.edit || from.instead == null) { request(from.instead ?: from.photo, from.photo); actions.edit(from.copy(edit = edit)) } }) { editing = null } }; return }
    var cutting by remember { mutableStateOf<LibraryItem?>(null) }
    cutting?.let { item -> if (Build.VERSION.SDK_INT >= 29) Box(Modifier.fillMaxSize().background(CamColors.Base)) { VideoEditor(item, { uri, photo -> if (!photo) cutting = null; made(uri, photo) }) { cutting = null } }; return }
    var moving by remember { mutableStateOf<MomentFile?>(null) }; val places = LocalContext.current.applicationContext
    // Only what is really there is offered: the oldest moments go, and a photo may be looked at before its own is written.
    val moment by produceState<String?>(null, current.id, moving == null) { value = null; if (!current.video) { repeat(3) { value = withContext(Dispatchers.IO) { MediaNotes.of(places).moment(uri)?.takeIf(Moments(places)::has) }; if (value != null) return@produceState; delay(900) } } }
    moving?.let { now -> Box(Modifier.fillMaxSize().background(CamColors.Void)) { MomentPage(now, uri, { found, photo -> moving = null; made(found, photo) }) { moving = null } }; return }
    LaunchedEffect(play.player, play.playing) { while (play.playing) { play.player?.let { play.at = it.currentPosition }; delay(100) } }
    // A film that runs is looked at, not operated.
    LaunchedEffect(play.playing, chrome) { if (play.playing && chrome) { delay(2_500); chrome = false } else if (current.video && !play.playing && play.at > 0) chrome = true }
    val pull = remember { Animatable(0f) }; val far = with(LocalDensity.current) { 110.dp.toPx() }; val seen by rememberUpdatedState(current)
    val grid = { play.pause(); leave(seen, pull.value, 1 - (pull.value / far / 10).coerceIn(0f, 0.25f)) }; BackHandler(onBack = grid)
    Box(Modifier.fillMaxSize().background(CamColors.Void.copy(alpha = 1 - (pull.value / far / 4).coerceIn(0f, 0.6f)))) {
        HorizontalPager(pager, Modifier.fillMaxSize().draggable(rememberDraggableState { by -> scope.launch { pull.snapTo((pull.value + by).coerceAtLeast(0f)) } }, Orientation.Vertical, enabled = !comparing, onDragStopped = { speed -> if (pull.value > far || pull.value > far / 4 && speed > far * 8) grid() else pull.animateTo(0f) })
            .graphicsLayer { translationY = pull.value; val size = 1 - (pull.value / far / 10).coerceIn(0f, 0.25f); scaleX = size; scaleY = size }, userScrollEnabled = !comparing, pageSpacing = 16.dp, key = { items[it].id }) { page ->
            val item = items[page]
            if (item.video) VideoPage(item, if (item.id == current.id && pager.settledPage == page) play else null) { chrome = !chrome }
            else GalleryPhoto(remember(item.id) { item.id.toUri() }, before(item), comparing && item.id == current.id, split, { split = it }) { chrome = !chrome }
        }
        AnimatedVisibility(chrome, Modifier.align(Alignment.TopCenter), enter = fadeIn(), exit = fadeOut()) {
            Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(CamColors.Void.copy(alpha = 0.75f), Color.Transparent))).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                CamIconButton(stringResource(R.string.gallery_grid), CameraGlyph.BACK, action = grid); Spacer(Modifier.width(6.dp)); CamIconButton(stringResource(R.string.library_camera), CameraGlyph.CAMERA, action = close)
                Column(Modifier.weight(1f).padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) { Text(stringResource(kind(current)), fontWeight = FontWeight.SemiBold, fontSize = 15.sp, textAlign = TextAlign.Center); Text(clock(current.millis), color = CamColors.Secondary, fontSize = 12.sp) }
                CamIconButton(stringResource(if (current.liked) R.string.library_unlike else R.string.library_like), if (current.liked) CameraGlyph.HEART_FULL else CameraGlyph.HEART, color = if (current.liked) CamColors.Alert else CamColors.Ink) { like(current) }
                Spacer(Modifier.width(6.dp)); MoreMenu(more(current))
            }
        }
        if (current.video && !play.failed && (chrome || !play.playing) && !pager.isScrollInProgress) CamIconButton(stringResource(if (play.playing) R.string.video_pause else R.string.video_play), if (play.playing) CameraGlyph.PAUSE else CameraGlyph.PLAY, Modifier.align(Alignment.Center).size(68.dp)) { play.toggle() }
        AnimatedVisibility(chrome, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
            Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, CamColors.Void.copy(alpha = 0.85f), CamColors.Void))).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))) {
                if (!comparing) moment?.let { id -> Row(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 4.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button) { scope.launch { moving = withContext(Dispatchers.IO) { Moments(places).read(id) } } }.background(CamColors.Container.copy(alpha = 0.85f)).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    CamIcon(CameraGlyph.SLOW, Modifier.size(20.dp), CamColors.Gold); Text(stringResource(R.string.moment_open), fontSize = 14.sp, fontWeight = FontWeight.SemiBold) } }
                if (facts) ItemFacts(current, remember(current) { what(current) }, Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { play.pause(); actions.open(uri) }
                if (current.video && play.length > 1) { val seek = stringResource(R.string.video_position); Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    Text(length(play.at.toLong()), style = CamTelemetry.copy(fontSize = 12.sp)); Slider(play.at.toFloat().coerceAtMost(play.length.toFloat()), { play.at = it.toInt(); play.player?.seekTo(play.at) }, Modifier.weight(1f).semantics { contentDescription = seek }, valueRange = 0f..play.length.toFloat()); Text(length(play.length.toLong()), style = CamTelemetry.copy(fontSize = 12.sp)) } }
                if (comparing) Text(stringResource(R.string.gallery_compare_hint), Modifier.fillMaxWidth().padding(8.dp), color = CamColors.Secondary, fontSize = 12.sp, textAlign = TextAlign.Center) else Filmstrip(items, pager.currentPage) { scope.launch { pager.scrollToPage(it) } }
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    val slot = Modifier.weight(1f)
                    ShareAction(slot, true, listOf(current), actions) { play.pause() }
                    if (current.video) {
                        if (finishing.active == uri) ViewerAction("${(finishing.progress * 100).roundToInt()}%", CameraGlyph.SPARK, slot, false, CamColors.Gold, finishing.progress, finishingText(finishing.kind)) {}
                        // Steadying always makes a new video, and doing it twice would only cost sharpness.
                        else if (Build.VERSION.SDK_INT >= 29 && current.finish == null && !current.foreign && all.none { it.finish == VideoFinish.STEADY && it.source == current.id }) ViewerAction(stringResource(if (requested == uri) R.string.video_waiting else R.string.video_make_steady), CameraGlyph.SPARK, slot, requested != uri, CamColors.Gold) { request(uri); actions.steady(uri) }
                        if (Build.VERSION.SDK_INT >= 29) ViewerAction(stringResource(R.string.cut_action), CameraGlyph.CUT, slot, finishing.active != uri) { play.pause(); cutting = current }
                    } else {
                        ViewerAction(stringResource(R.string.gallery_edit), CameraGlyph.ADJUST, slot, enabled = requested == null || improvement.failed != null) { comparing = false; scope.launch { runCatching { begin(current) }.onSuccess { editing = it } } }
                        when {
                            improvement.active == source -> ViewerAction("${(improvement.progress * 100).roundToInt()}%", CameraGlyph.SPARK, slot, false, CamColors.Gold, improvement.progress, stringResource(R.string.gallery_improving, (improvement.progress * 100).roundToInt())) {}
                            requested == uri && improvement.failed != source -> ViewerAction(stringResource(R.string.gallery_waiting), CameraGlyph.SPARK, slot, false) {}
                            before != null -> ViewerAction(stringResource(R.string.gallery_action_compare), CameraGlyph.COMPARE, slot, color = CamColors.Gold, spoken = stringResource(if (comparing) R.string.gallery_compare_stop else R.string.gallery_compare)) { comparing = !comparing; split = 0.5f }
                            current.tag == PhotoImprover.TAG -> ViewerAction(stringResource(R.string.gallery_action_improved), CameraGlyph.SPARK, slot, false) {}
                            else -> ViewerAction(stringResource(if (improvement.failed == uri) R.string.gallery_action_again else R.string.gallery_improve), CameraGlyph.SPARK, slot, color = CamColors.Gold, spoken = if (improvement.failed == uri) stringResource(R.string.gallery_improve_retry) else null) { scope.launch { runCatching { own(current) }.onSuccess { from -> request(uri, from); actions.improve(from) } } }
                        }
                    }
                    ViewerAction(stringResource(R.string.gallery_info), CameraGlyph.INFO, slot, color = if (facts) CamColors.Gold else CamColors.Ink) { facts = !facts }
                    ViewerAction(stringResource(R.string.gallery_delete), CameraGlyph.TRASH, slot, enabled = improvement.active != uri && finishing.active != uri && (requested != uri || improvement.failed == source)) { play.pause(); delete(current) }
                }
            }
        }
    }
}
/** The phone's own player does the work, so everything that the phone can play is played. A page that is only passing by shows a still picture. */
@Composable private fun VideoPage(item: LibraryItem, play: Playback?, tap: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        if (play == null || play.length == 0) rememberTile(item.id, true)?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
        if (play != null) key(item.id) { AndroidView({ context -> VideoView(context).apply {
            // Another app's music goes on until this video is started.
            if (Build.VERSION.SDK_INT >= 26) setAudioFocusRequest(android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            setOnPreparedListener { play.length = it.duration.coerceAtLeast(1); seekTo(1) }; setOnCompletionListener { play.playing = false }; setOnErrorListener { _, _, _ -> play.failed = true; play.playing = false; true }
            setVideoURI(item.id.toUri()); play.player = this } }, Modifier.align(Alignment.Center), onRelease = { play.player = null; it.stopPlayback() }) }
        Box(Modifier.matchParentSize().clickable(remember { MutableInteractionSource() }, null, onClick = tap))
        if (play?.failed == true) Text(stringResource(R.string.video_cannot_play), Modifier.align(Alignment.Center).padding(24.dp), color = CamColors.Secondary)
    }
}
@Composable private fun Filmstrip(items: List<LibraryItem>, page: Int, choose: (Int) -> Unit) {
    val strip = rememberLazyListState((page - 3).coerceAtLeast(0)); LaunchedEffect(page) { strip.animateScrollToItem((page - 3).coerceAtLeast(0)) }
    LazyRow(Modifier.fillMaxWidth().padding(vertical = 4.dp), strip, PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
            val label = stringResource(R.string.library_position, index + 1, items.size)
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(6.dp)).background(CamColors.Container).border(if (index == page) 2.dp else 0.dp, if (index == page) CamColors.Gold else CamColors.Container, RoundedCornerShape(6.dp))
                .clickable(role = Role.Button) { choose(index) }.semantics { contentDescription = label; selected = index == page }) {
                rememberTile(item.id, item.video, Tiles.SMALL)?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                if (item.video) CamIcon(CameraGlyph.PLAY, Modifier.align(Alignment.Center).size(18.dp))
            }
        }
    }
}
/** The whole file, or a light copy for those who pay for every megabyte. Videos and files that are light already are simply shared. */
@Composable internal fun ShareAction(modifier: Modifier, enabled: Boolean, items: List<LibraryItem>, actions: GalleryActions, before: () -> Unit = {}) {
    val context = LocalContext.current; val scope = rememberCoroutineScope(); var open by remember { mutableStateOf(false) }; var working by remember { mutableStateOf(false) }
    val bytes by produceState(0L, items, open) { if (open) value = withContext(Dispatchers.IO) { items.sumOf { item -> runCatching { context.contentResolver.openFileDescriptor(item.id.toUri(), "r")?.use { it.statSize } }.getOrNull() ?: 0L } } }
    Box(modifier) { ViewerAction(stringResource(R.string.gallery_share), CameraGlyph.SHARE, Modifier.fillMaxWidth(), enabled && !working) { before(); if (items.none { !it.video }) actions.share(items.map { it.id.toUri() }) else open = true }
        DropdownMenu(open, { open = false }, containerColor = CamColors.Container) {
            DropdownMenuItem({ ShareChoice(R.string.share_full, if (bytes > 0) Formatter.formatShortFileSize(context, bytes) else "…") }, { open = false; actions.share(items.map { it.id.toUri() }) })
            DropdownMenuItem({ ShareChoice(R.string.share_light, stringResource(R.string.share_light_note)) }, { open = false; working = true; scope.launch { try { val photos = items.filterNot { it.video }; val copies = withContext(Dispatchers.IO) { SharedCopies.of(context, photos.map { it.id.toUri() }) }
                actions.share(copies + items.filter { it.video }.map { it.id.toUri() }) } finally { working = false } } }) } }
}
@Composable private fun ShareChoice(name: Int, note: String) = Column(Modifier.padding(vertical = 4.dp)) { Text(stringResource(name), fontSize = 15.sp); Text(note, color = CamColors.Secondary, fontSize = 12.sp, lineHeight = 16.sp) }
