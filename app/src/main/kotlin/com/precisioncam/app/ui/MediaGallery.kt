package com.precisioncam.app.ui

import com.precisioncam.app.media.PrivateAlbum
import com.precisioncam.app.media.PageFile
import com.precisioncam.app.media.Arrivals
import com.precisioncam.app.media.Tidy
import android.text.format.Formatter
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.text.format.DateUtils
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import com.precisioncam.app.R
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.app.media.Chosen
import com.precisioncam.app.media.EditStart
import com.precisioncam.app.media.LibraryReader
import com.precisioncam.app.media.MediaLibrary
import com.precisioncam.app.media.MediaNotes
import com.precisioncam.app.media.PhotoImprover
import com.precisioncam.app.media.Portrayed
import com.precisioncam.app.media.like
import com.precisioncam.app.media.start
import com.precisioncam.core.library.*
import com.precisioncam.core.video.VideoFinish
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** What the gallery may ask of the camera's controller. Nothing here changes an original. */
class GalleryActions(val improve: (Uri) -> Unit, val edit: (EditStart) -> Unit, val threads: () -> Int, val steady: (Uri) -> Unit, val share: (List<Uri>) -> Unit, val open: (Uri) -> Unit, val film: (List<Chosen>, String) -> Unit, val hurry: () -> Unit = {})

/** One collection that was opened over the three panels. */
internal sealed interface GalleryPlace { data class OfAlbum(val album: Album) : GalleryPlace; data class OfDay(val millis: Long) : GalleryPlace; data class OfOwn(val id: Int) : GalleryPlace; data class OfPerson(val id: Int) : GalleryPlace; data class OfScene(val scene: Scene) : GalleryPlace; data class OfIdea(val key: String) : GalleryPlace; data object Alike : GalleryPlace; data object People : GalleryPlace; data object Trash : GalleryPlace; data object Storage : GalleryPlace; /** Has a window of its own. */ data object Private : GalleryPlace }
/** The panels lie side by side and stay alive, so that going from one to another only moves them. */
private const val LIBRARY = 0; private const val COLLECTIONS = 1; private const val SEARCH = 2
/** The photos a finger can reach now, and the grid they lie in. */
private class Shelf(val items: List<LibraryItem>, val grid: LazyGridState, val before: Int)
/** A photo on its way between its place in the grid and the whole screen. */
private class Flight(val picture: Bitmap, val small: Rect?, val whole: Rect, val opening: Boolean)
private class Said(val text: String, val action: String? = null, val act: () -> Unit = {})
private enum class Naming { NEW, RENAME, PERSON }

/**
 * This app's photos and videos. The library shows every one of them once, at its best; the collections sort them by what was
 * done and by who and what is on them. [startWithNewest] opens the newest at once, which is what somebody wants who has just pressed the shutter.
 */
@Composable internal fun MediaGallery(model: CameraUiState, startWithNewest: Boolean, actions: GalleryActions, /** What another app has just shared. */ arrived: Uri? = null, arrivalSeen: () -> Unit = {}, /** Straight to what takes up room. */ storage: Boolean = false, dismiss: () -> Unit) {
    val context = LocalContext.current.applicationContext; val resources = LocalResources.current; val scope = rememberCoroutineScope(); val library = remember { MediaLibrary(context) }; val notes = remember { MediaNotes.of(context) }; val reader = remember { LibraryReader.of(context) }
    var all by remember { mutableStateOf<List<LibraryItem>?>(null) }; var version by remember { mutableIntStateOf(0) }; var greeted by remember { mutableStateOf(!startWithNewest) }; var reading by remember { mutableStateOf(reader.state) }
    var people by remember { mutableStateOf<List<Portrayed>>(emptyList()) }; var own by remember { mutableStateOf(notes.albums()) }; var thrown by remember { mutableStateOf<List<LibraryItem>?>(null) }
    val pager = rememberPagerState { 3 }; var warm by remember { mutableStateOf(false) }; val stack = remember { mutableStateListOf<GalleryPlace>().apply { if (storage) add(GalleryPlace.Storage) } }; val grids = remember { HashMap<GalleryPlace, LazyGridState>() }
    var span by remember { mutableStateOf(LibrarySpan.ALL) }; var columns by remember { mutableIntStateOf(notes.columns) }; var filter by remember { mutableStateOf(LibraryFilter.ALL) }; var originals by remember { mutableStateOf(false) }; var typed by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf<Set<String>?>(null) }; var viewed by remember { mutableStateOf<String?>(null) }; var flight by remember { mutableStateOf<Flight?>(null) }; val way = remember { Animatable(0f) }; var screen by remember { mutableStateOf(IntSize.Zero) }
    var doomed by remember { mutableStateOf<List<LibraryItem>>(emptyList()) }; var refused by remember { mutableStateOf(false) }; var said by remember { mutableStateOf<Said?>(null) }
    var naming by remember { mutableStateOf<Naming?>(null) }; var picking by remember { mutableStateOf<List<LibraryItem>>(emptyList()) }; var filling by remember { mutableStateOf<Int?>(null) }; var pasting by remember { mutableStateOf<List<Chosen>>(emptyList()) }; var filming by remember { mutableStateOf<List<Chosen>>(emptyList()) }
    var ideas by remember { mutableStateOf<List<Idea>>(emptyList()) }; var spare by remember { mutableStateOf<List<LibraryItem>>(emptyList()) }; var answers by remember { mutableIntStateOf(0) }; var copied by remember { mutableStateOf(notes.copied) }
    var vault by remember { mutableStateOf(false) }; var hiding by remember { mutableStateOf<List<LibraryItem>>(emptyList()) }; var allowed by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result -> val then = allowed; allowed = null; then?.invoke(result.resultCode == android.app.Activity.RESULT_OK) }
    /** Android itself asks the owner about files that do not belong to this app. [then] hears the answer. */
    fun allow(ids: List<String>, forever: Boolean, then: (Boolean) -> Unit) { val question = library.permissionToRemove(ids, forever); if (question == null) then(false) else { allowed = then; runCatching { permission.launch(IntentSenderRequest.Builder(question.intentSender).build()) }.onFailure { allowed = null; then(false) } } }
    DisposableEffect(reader) { reader.watched = true; val stop = reader.listen { reading = it }; onDispose { stop(); reader.watched = false } }
    LaunchedEffect(model.lastPublished, model.recording.lastPublished, model.improvement.pairs, model.improvement.active, model.finishing.done, version, reading.version) {
        val found = withContext(Dispatchers.IO) { Tiles.trim(context); runCatching { library.load() }.getOrDefault(emptyList()) }; val known = withContext(Dispatchers.IO) { if (reader.on) runCatching { reader.shown() }.getOrDefault(emptyList()) else emptyList() }; val gone = withContext(Dispatchers.IO) { if (library.keepsDeleted) library.trashed() else null }
        if (!greeted) { greeted = true; viewed = Library.front(found).firstOrNull()?.id }; val there = found.flatMapTo(HashSet()) { it.people }
        // What is as it was stays untouched, so nothing on the screen is drawn anew.
        val faces = known.filter { it.person.id in there }; if (faces.map { it.person to it.items } != people.map { it.person to it.items }) people = faces; own = notes.albums(); if (gone != thrown) thrown = gone; if (found != all) all = found }
    LaunchedEffect(all != null) { if (all != null) { delay(350); warm = true } }
    LaunchedEffect(arrived, all) { val new = arrived ?: return@LaunchedEffect; if (all.orEmpty().any { it.id == new.toString() }) { greeted = true; arrivalSeen(); stack.clear(); chosen = null; pager.scrollToPage(LIBRARY); span = LibrarySpan.ALL; filter = LibraryFilter.ALL; viewed = new.toString() } else version++ }
    // Old recordings go only if the owner chose so, and then the gallery says that they went.
    LaunchedEffect(Unit) { delay(1_500); withContext(Dispatchers.IO) { runCatching { Tidy.run(context) } }; val gone = notes.untold(); if (gone.isNotEmpty()) { notes.told(); version++
        said = if (library.keepsDeleted) Said(resources.getQuantityString(R.plurals.tidy_done, gone.size, gone.size), resources.getString(R.string.trash_undo)) { said = null; notes.tidyDays = 0; scope.launch { withContext(Dispatchers.IO) { gone.forEach { library.trash(it, false) } }; version++ } } else Said(resources.getQuantityString(R.plurals.tidy_done, gone.size, gone.size)) } }
    LaunchedEffect(said) { if (said != null) { delay(6_000); said = null } }
    val items = all.orEmpty(); val front = remember(all, originals) { if (originals) items else Library.front(items) }; val shown = remember(front, filter) { front.filter(filter::shows) }
    LaunchedEffect(all, people, own, answers, reading.version) { val list = all ?: return@LaunchedEffect; val names = people.filter { it.person.name != null }.mapTo(HashSet()) { it.person.id }; val albums = own
        val (offered, twice) = withContext(Dispatchers.Default) { val best = Library.front(list); val made = list.mapNotNull { item -> item.source?.let { item.id to it } }.toMap(); val looks = reader.looks()
            Ideas.of(best, names, albums, notes.answered(), System.currentTimeMillis()) to Ideas.spare(Ideas.alike(best) { looks[Library.root(it.id, made)] }, albums) }
        if (offered != ideas) ideas = offered; if (twice != spare) spare = twice }
    val words = rememberWords(front, people, own); val found = remember(front, words, typed) { if (typed.isBlank()) emptyList() else front.filter { item -> words[item.id]?.let { Library.finds(it, typed) } == true } }
    val grid = rememberLazyGridState(); val searchGrid = rememberLazyGridState(); val periods = rememberLazyListState(); val collections = rememberLazyListState()
    val busyNow = remember(model.improvement, model.finishing) { buildMap { model.improvement.active?.let { put(it.toString(), model.improvement.progress) }; model.finishing.active?.let { put(it.toString(), model.finishing.progress) } } }; val busy = rememberUpdatedState(busyNow)
    fun holds(place: GalleryPlace): List<LibraryItem> = when (place) { is GalleryPlace.OfAlbum -> items.filter(place.album::holds); is GalleryPlace.OfDay -> Library.days(front).firstOrNull { sameDay(it.millis, place.millis) }?.items.orEmpty()
        is GalleryPlace.OfOwn -> own.firstOrNull { it.id == place.id }?.items?.let { list -> val inside = list.toHashSet(); items.filter { it.id in inside }.let { if (originals) it else Library.front(it) } }.orEmpty()
        is GalleryPlace.OfPerson -> front.filter { place.id in it.people }; is GalleryPlace.OfScene -> front.filter { place.scene in it.scenes }; is GalleryPlace.OfIdea -> ideas.firstOrNull { it.key == place.key }?.items.orEmpty(); GalleryPlace.Alike -> spare; GalleryPlace.People, GalleryPlace.Storage, GalleryPlace.Private -> emptyList(); GalleryPlace.Trash -> thrown.orEmpty() }
    val place = stack.lastOrNull(); val tab = pager.targetPage; val open = remember(place, all, originals, own, thrown, people, ideas, spare) { place?.let(::holds).orEmpty() }
    val shelf = when { place != null -> Shelf(open, grids.getOrPut(place) { LazyGridState() }, 0); tab == SEARCH -> Shelf(found, searchGrid, 0); else -> Shelf(shown, grid, if (working(model)) 1 else 0) }
    val current by rememberUpdatedState(shelf); val left = with(LocalDensity.current) { WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal).asPaddingValues().calculateLeftPadding(LocalLayoutDirection.current).toPx() }
    val choosing = chosen ?: if (place == GalleryPlace.Trash && open.isNotEmpty()) emptySet() else null
    val resize = { by: Int -> columns = STEPS[(STEPS.indexOf(columns).coerceAtLeast(0) + by).coerceIn(STEPS.indices)]; notes.columns = columns }
    val like = { which: List<LibraryItem> -> notes.like(which.map { it.id.toUri() }, which.any { !it.liked }); version++; Unit }
    val sources = remember(all) { val there = items.mapTo(HashSet()) { it.id }; items.mapNotNull { item -> item.source?.takeIf(there::contains)?.let { item.id to it } }.toMap() }
    suspend fun aimed(which: List<LibraryItem>): List<Chosen> = withContext(Dispatchers.IO) { which.filterNot { it.video }.map { item -> val (x, y) = Collage.middle(reader.boxes(Library.root(item.id, sources)).map { Cell(it.left, it.top, it.right - it.left, it.bottom - it.top) }); Chosen(item.id, x, y) } }

    fun whole(picture: Bitmap): Rect { val fit = minOf(screen.width / picture.width.toFloat(), screen.height / picture.height.toFloat()); val w = picture.width * fit; val h = picture.height * fit; return Rect(Offset((screen.width - w) / 2, (screen.height - h) / 2), Size(w, h)) }
    val tap = { item: LibraryItem -> val set = chosen ?: if (place == GalleryPlace.Trash) emptySet() else null
        if (set != null) chosen = if (item.id in set) set - item.id else set + item.id
        else if (flight == null) { val picture = Tiles.held(item.id); val small = spot(current.grid, item.id, left)
            if (picture == null || small == null || screen.width == 0) viewed = item.id
            else { flight = Flight(picture, small, whole(picture), true); scope.launch { way.snapTo(0f); way.animateTo(1f, FLIGHT); viewed = item.id; repeat(4) { withFrameNanos { } }; flight = null } } } }
    /** Back to where the photo lies in the grid, which moves there first when it is out of sight. */
    fun leave(item: LibraryItem, pull: Float, size: Float) { val picture = Tiles.held(item.id); if (picture == null || screen.width == 0) { viewed = null; return }
        scope.launch { val at = current.items.indexOfFirst { it.id == item.id }; val gridSeen = place != null || tab == SEARCH || span == LibrarySpan.ALL
            if (gridSeen && at >= 0) { val seen = spot(current.grid, item.id, left); if (seen == null || seen.top < 0 || seen.bottom > screen.height) { current.grid.scrollToItem(at + current.before, -screen.height / 3); withFrameNanos { }; withFrameNanos { } } }
            val from = whole(picture).let { r -> val c = Offset(screen.width / 2f, screen.height / 2f); Rect(c.x + (r.left - c.x) * size, c.y + (r.top - c.y) * size + pull, c.x + (r.right - c.x) * size, c.y + (r.bottom - c.y) * size + pull) }
            flight = Flight(picture, if (gridSeen) spot(current.grid, item.id, left) else null, from, false); way.snapTo(1f); viewed = null; way.animateTo(0f, FLIGHT); flight = null } }
    fun go(to: GalleryPlace) { if (to == GalleryPlace.Private) { if (PhoneLock.there(context)) vault = true else said = Said(resources.getString(R.string.private_no_lock)); return }; grids[to] = LazyGridState(); chosen = null; stack += to }
    fun pop() { chosen = null; if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
    fun turn(to: Int) { chosen = null; filling = null; if (stack.isNotEmpty()) { stack.clear(); if (to != pager.currentPage) scope.launch { pager.scrollToPage(to) }; return }
        if (to == pager.targetPage) scope.launch { when (to) { LIBRARY -> grid.animateScrollToItem(0); COLLECTIONS -> collections.animateScrollToItem(0); else -> searchGrid.animateScrollToItem(0) } } else scope.launch { pager.animateScrollToPage(to, animationSpec = tween(320)) } }
    /** A proposed album becomes one of the owner's own. */
    fun accept(idea: Idea) { val name = ideaName(context, idea, people); val id = notes.newAlbum(name, idea.items.map { it.id }); notes.answer(idea.key); own = notes.albums(); answers++; if (place is GalleryPlace.OfIdea) { pop(); go(GalleryPlace.OfOwn(id)) }
        else said = Said(resources.getString(R.string.idea_made, name), resources.getString(R.string.see)) { said = null; go(GalleryPlace.OfOwn(id)) } }
    fun refuse(idea: Idea) { notes.answer(idea.key); answers++; said = Said(resources.getString(R.string.idea_refused), resources.getString(R.string.trash_undo)) { said = null; notes.answer(idea.key, false); answers++ } }
    /** Photos of other apps in another format than JPEG are first copied into the album; nothing here writes to a file of theirs. */
    suspend fun mine(item: LibraryItem): Uri { val uri = item.id.toUri(); return if (!item.foreign) uri else withContext(Dispatchers.IO) { if (context.contentResolver.getType(uri) == "image/jpeg") uri else Arrivals(context).take(uri) }.also { if (it != uri) version++ } }
    suspend fun begin(item: LibraryItem): EditStart { val uri = mine(item); return notes.start(if (uri.toString() == item.id) item else LibraryItem(uri.toString(), false, item.millis, Arrivals.TAG)) { id -> items.any { it.id == id } } }
    fun copyEdit(item: LibraryItem) { notes.copied = notes.edit(item.id.toUri()); copied = notes.copied; said = Said(resources.getString(R.string.edit_copied)) }
    /** The copied light and colour on every one of [which]; each is worked on in its turn. */
    fun paste(which: List<LibraryItem>) { val edit = copied ?: return; scope.launch { which.filterNot { it.video }.forEach { one -> runCatching { begin(one) }.onSuccess { actions.edit(it.like(edit)) } } }; chosen = null; said = Said(resources.getString(R.string.edit_pasting)) }
    /** Several photographed pages, oldest first, in one file for sending or printing. */
    fun pages(which: List<LibraryItem>) { val list = which.filterNot { it.video }.sortedBy { it.millis }.map { it.id }; chosen = null; said = Said(resources.getString(R.string.pdf_making))
        scope.launch { val made = withContext(Dispatchers.IO) { runCatching { PageFile.make(context, list) }.getOrNull() }; said = if (made == null) Said(resources.getString(R.string.pdf_failed)) else Said(resources.getString(if (Build.VERSION.SDK_INT >= 29) R.string.pdf_saved else R.string.pdf_ready), resources.getString(R.string.gallery_share)) { said = null; actions.share(listOf(made)) } } }
    /** Out of the gallery and behind the phone's lock, together with every other version of the same photo: one of them left behind would show it all the same. */
    fun hide(which: List<LibraryItem>) { if (Build.VERSION.SDK_INT < 29) return; val roots = which.mapTo(HashSet()) { Library.root(it.id, sources) }; val family = items.filter { Library.root(it.id, sources) in roots }; val album = PrivateAlbum.of(context); chosen = null; said = Said(resources.getString(R.string.private_moving))
        scope.launch { val safe = withContext(Dispatchers.IO) { runCatching { album.bring(family) }.getOrDefault(emptyMap()) }; val gone = withContext(Dispatchers.IO) { safe.keys.filter { library.delete(it) }.toSet() }; val rest = safe.keys - gone
            fun end(also: Set<String>) { scope.launch { withContext(Dispatchers.IO) { val all = gone + also; album.settle(safe, all); if (also.isNotEmpty()) { val uris = also.map { it.toUri() }; notes.forget(uris); reader.forget(uris) } }; viewed = null; version++; val moved = gone.size + also.size; said = Said(if (moved == family.size) resources.getString(R.string.private_done) else resources.getString(R.string.private_failed)) } }
            if (rest.isEmpty()) end(emptySet()) else allow(rest.toList(), true) { yes -> end(if (yes) rest else emptySet()) } } }
    /** What can be done with one photo or video beyond the row below it. */
    fun entries(item: LibraryItem): List<Pair<Int, () -> Unit>> = buildList { add(R.string.album_add_title to { picking = listOf(item) })
        if (!item.video) { if (notes.edit(item.id.toUri()) != null) add(R.string.edit_copy to { copyEdit(item) }); if (copied != null) add(R.string.edit_paste to { paste(listOf(item)) }); add(R.string.pdf_make to { pages(listOf(item)) }) }
        if (Build.VERSION.SDK_INT >= 29 && item.id !in busyNow) add(R.string.private_move to { if (PhoneLock.there(context)) hiding = listOf(item) else said = Said(resources.getString(R.string.private_no_lock)) }) }
    fun back() { when { flight != null -> { }; pasting.isNotEmpty() -> pasting = emptyList(); viewed != null -> viewed = null; chosen != null -> { chosen = null; filling = null }; stack.isNotEmpty() -> pop(); pager.currentPage != LIBRARY -> turn(LIBRARY); else -> dismiss() } }
    fun remove(which: List<LibraryItem>, older: Boolean, asked: Boolean = false) { val list = if (older) which + Library.before(which, items) else which
        scope.launch { val gone = withContext(Dispatchers.IO) { list.filter { library.remove(it.id) }.mapTo(HashSet()) { it.id } }
            // Whatever this app did not make, or made before it was installed anew, goes only after Android has asked.
            val rest = list.filterNot { it.id in gone }; if (!asked && rest.isNotEmpty() && library.keepsDeleted) { doomed = emptyList(); allow(rest.map { it.id }, false) { yes -> if (yes) { all = all?.filterNot { one -> rest.any { it.id == one.id } }; viewed = null; chosen = null }; version++ }; if (gone.isEmpty()) return@launch }
            val last = current.items.all { it.id in gone }; all = all?.filterNot { it.id in gone }; chosen = null; version++; if (last) viewed = null
            if (gone.size == list.size || library.keepsDeleted && !asked) { doomed = emptyList(); if (library.keepsDeleted) said = Said(resources.getQuantityString(R.plurals.trash_done, gone.size, gone.size), resources.getString(R.string.trash_undo)) { said = null; scope.launch { withContext(Dispatchers.IO) { gone.forEach { library.trash(it, false) } }; version++ } } }
            else { doomed = list.filterNot { it.id in gone }; refused = true } } }
    /** Where the phone keeps deleted photos for a month there is nothing to be asked, unless an original could go too. */
    fun ask(which: List<LibraryItem>) { if (which.isEmpty()) return; if (library.keepsDeleted && Library.before(which, items).isEmpty()) remove(which, false) else doomed = which }

    Dialog(::back, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(CamColors.Base).onSizeChanged { screen = it }) {
            val wide = maxWidth >= 600.dp && maxHeight < 500.dp; val top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding() + 92.dp; val floor = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding(); var bar by remember { mutableIntStateOf(0) }; val raised = with(LocalDensity.current) { bar.toDp() }.coerceAtLeast(floor + 92.dp); val bottom = raised
            val aside by animateFloatAsState(if (place == null) 0f else 1f, tween(300), label = "aside")
            HorizontalPager(pager, Modifier.fillMaxSize().graphicsLayer { translationX = -size.width * 0.22f * aside }.then(if (place == null) Modifier else Modifier.clearAndSetSemantics { }), beyondViewportPageCount = if (warm) 2 else 0, userScrollEnabled = place == null && choosing == null && viewed == null, key = { it }) { page ->
                Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                    when (page) {
                        LIBRARY -> { if (all == null) Waiting() else if (shown.isEmpty()) EmptyLibrary(if (filter == LibraryFilter.ALL) R.string.library_empty else R.string.library_empty_filter)
                            else Crossfade(span, animationSpec = tween(220), label = "span") { now -> if (now == LibrarySpan.ALL) LibraryGrid(shown, grid, columns, resize, top, bottom + 56.dp, chosen.takeIf { place == null }, busy, if (working(model)) ({ WorkCard(model, true, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), actions.hurry) }) else null, { chosen = it }, tap)
                                else PeriodList(shown, now, periods, top, bottom + 56.dp) { period -> val next = if (now == LibrarySpan.YEARS) LibrarySpan.MONTHS else LibrarySpan.ALL
                                    val target = if (next == LibrarySpan.MONTHS) Library.months(shown).indexOfFirst { it.items.first().id == period.items.first().id } else shown.indexOfFirst { it.id == period.items.first().id } + if (working(model)) 1 else 0
                                    span = next; scope.launch { delay(50); if (next == LibrarySpan.MONTHS) periods.scrollToItem(target.coerceAtLeast(0)) else grid.scrollToItem(target.coerceAtLeast(0)) } } }
                            Header(choosing.takeIf { place == null }, filling?.let { id -> own.firstOrNull { it.id == id }?.name }, { if (span != LibrarySpan.ALL || shown.isEmpty()) stringResource(R.string.library_title) else visibleDates(shown, grid, if (working(model)) 1 else 0) }, if (all == null) null else pluralStringResource(R.plurals.library_count, shown.size, shown.size), null, { chosen = shown.mapTo(HashSet()) { it.id } }, { chosen = null; filling = null }) {
                                FilterMenu(filter, { filter = it }, originals, { originals = it }, resize.takeIf { span == LibrarySpan.ALL }, reader.on)
                                if (shown.isNotEmpty() && span == LibrarySpan.ALL) CamIconButton(stringResource(R.string.library_select), CameraGlyph.SELECT) { chosen = emptySet() } }
                            if (items.isNotEmpty() && choosing == null) Row(Modifier.align(if (wide) Alignment.BottomStart else Alignment.BottomCenter).padding(bottom = if (wide) floor + 14.dp else raised - 14.dp, start = if (wide) 16.dp else 0.dp).clip(CircleShape).background(CamColors.Elevated.copy(alpha = 0.92f)).padding(3.dp)) {
                                for ((value, name) in listOf(LibrarySpan.YEARS to R.string.library_years, LibrarySpan.MONTHS to R.string.library_months, LibrarySpan.ALL to R.string.library_all)) SpanTab(stringResource(name), span == value) { if (span != value) { span = value; scope.launch { periods.scrollToItem(0) } } } } }
                        COLLECTIONS -> { if (all == null) Waiting() else CollectionList(items, front, own, ideas, spare.size, ::accept, ::refuse, people, reader.on, reading, thrown?.size, if (Build.VERSION.SDK_INT >= 29) 0 else null, remember(items) { Formatter.formatShortFileSize(context, items.sumOf { it.bytes }) }, model, collections, top, bottom, { naming = Naming.NEW }, actions.hurry, ::go)
                            Header(null, null, { stringResource(R.string.library_collections) }, null, null, {}, {}) { CamIconButton(stringResource(R.string.album_new), CameraGlyph.PLUS) { naming = Naming.NEW } } }
                        else -> { SearchPage(typed, { typed = it; if (it.isBlank()) chosen = null }, found, front, people, reader.on, reading, top + 50.dp, bottom, ::go) { LibraryGrid(found, searchGrid, columns, resize, top + 50.dp, bottom, chosen.takeIf { place == null }, busy, null, { chosen = it }, tap) }
                            Header(choosing.takeIf { place == null }, null, { stringResource(R.string.search_title) }, if (typed.isBlank()) null else pluralStringResource(R.plurals.library_count, found.size, found.size), null, { chosen = found.mapTo(HashSet()) { it.id } }, { chosen = null }) {} }
                    }
                }
            }
            AnimatedContent(place to stack.size, Modifier.fillMaxSize(), transitionSpec = { val deeper = targetState.second > initialState.second
                ContentTransform(if (deeper) slideInHorizontally(tween(300)) { it } else slideInHorizontally(tween(300)) { -it / 5 }, if (deeper) slideOutHorizontally(tween(300)) { -it / 5 } else slideOutHorizontally(tween(300)) { it }, targetState.second.toFloat(), null) }, label = "place") { (here, _) ->
                if (here != null) { val list = if (here == place) open else remember(here) { holds(here) }; val state = grids.getOrPut(here) { LazyGridState() }
                    Box(Modifier.fillMaxSize().background(CamColors.Base).pointerInput(Unit) { detectTapGestures { } }.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                        if (here == GalleryPlace.Storage) StoragePage(items, spare, thrown, top, bottom, { remove(it, false) }, { doomed = it }, { go(GalleryPlace.Alike) }, { said = Said(it) }) { version++ }
                        else if (here == GalleryPlace.People) PeoplePage(people, reader.on, reading, state, top, bottom, { reader.turn(it) }, ::go)
                        else if (list.isEmpty()) EmptyLibrary(when (here) { is GalleryPlace.OfOwn -> R.string.album_own_empty; GalleryPlace.Trash -> R.string.trash_empty; GalleryPlace.Alike -> R.string.alike_none; else -> R.string.album_empty })
                        else LibraryGrid(list, state, columns, resize, top, bottom, choosing.takeIf { here == place }, busy, null, { chosen = it }, tap)
                        val name = placeName(here, own, people, ideas)
                        Header(if (here == GalleryPlace.Trash && choosing.isNullOrEmpty()) null else choosing, null, { name }, if (here == GalleryPlace.People || here == GalleryPlace.Storage) null else if (here == GalleryPlace.Trash) stringResource(R.string.trash_note) else if (here == GalleryPlace.Alike) stringResource(R.string.alike_note) else pluralStringResource(R.plurals.library_count, list.size, list.size), ::pop, { chosen = list.mapTo(HashSet()) { it.id } }, { chosen = null }) {
                            if (here == GalleryPlace.Trash) { if (list.isNotEmpty()) ButtonPill(stringResource(R.string.select_all)) { chosen = list.mapTo(HashSet()) { it.id } } }
                            else if (here != GalleryPlace.People && here != GalleryPlace.Storage) {
                                if (here is GalleryPlace.OfIdea) ideas.firstOrNull { it.key == here.key }?.let { idea -> ButtonPill(stringResource(R.string.idea_make)) { accept(idea) } }
                                if (here is GalleryPlace.OfOwn) CamIconButton(stringResource(R.string.album_add_photos), CameraGlyph.PLUS) { filling = here.id; stack.clear(); span = LibrarySpan.ALL; filter = LibraryFilter.ALL; chosen = emptySet(); scope.launch { pager.scrollToPage(LIBRARY) } }
                                if (list.isNotEmpty()) CamIconButton(stringResource(R.string.library_select), CameraGlyph.SELECT) { chosen = emptySet() }
                                MoreMenu(buildList { if (here is GalleryPlace.OfPerson) { add(R.string.people_name to { naming = Naming.PERSON }); add(R.string.people_hide to { reader.hide(here.id); pop() }) }
                                    if (here is GalleryPlace.OfOwn) { add(R.string.album_rename to { naming = Naming.RENAME }); add(R.string.album_remove to { val album = own.firstOrNull { it.id == here.id }; notes.removeAlbum(here.id); pop(); version++; if (album != null) said = Said(resources.getString(R.string.album_removed, album.name), resources.getString(R.string.trash_undo)) { said = null; notes.newAlbum(album.name, album.items); version++ } }) }
                                    if (FILMS && list.count { !it.video } >= FilmPlan.FEWEST) add(R.string.create_film to { scope.launch { filming = aimed(spread(list.filterNot { it.video }.reversed(), 30)) } }) }) } }
                    } }
            }
            // The bar stands still. Only the mark on it moves, together with the panels.
            AnimatedContent(choosing != null && viewed == null, Modifier.align(if (wide) Alignment.BottomEnd else Alignment.BottomCenter), transitionSpec = { (fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 3 }) togetherWith (fadeOut(tween(120)) + slideOutVertically(tween(220)) { it / 3 }) using null }, label = "bar") { selecting ->
                Box(Modifier.onSizeChanged { if (!selecting) bar = it.height }.then(if (wide) Modifier else Modifier.background(Brush.verticalGradient(listOf(Color.Transparent, CamColors.Void.copy(alpha = 0.8f)))).fillMaxWidth()).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(bottom = 10.dp, top = 24.dp, start = 16.dp, end = 16.dp), contentAlignment = Alignment.Center) {
                    if (!selecting) GalleryBar(pager, working(model), ::turn, dismiss)
                    else { val set = choosing.orEmpty(); val which = shelf.items.filter { it.id in set }; val some = which.isNotEmpty()
                        Row(Modifier.widthIn(max = 460.dp).clip(RoundedCornerShape(30.dp)).background(CamColors.Elevated.copy(alpha = 0.96f)).border(1.dp, CamColors.Hairline, RoundedCornerShape(30.dp)).padding(horizontal = 8.dp)) { val part = Modifier.weight(1f); val album = filling
                            if (album != null) GalleryAction(if (some) pluralStringResource(R.plurals.album_add_count, which.size, which.size) else stringResource(R.string.album_add_photos), some, part.padding(vertical = 6.dp)) { notes.put(album, which.map { it.id }); own = notes.albums(); filling = null; go(GalleryPlace.OfOwn(album)); version++ }
                            else if (place == GalleryPlace.Trash) {
                                ViewerAction(stringResource(R.string.trash_restore), CameraGlyph.RESTORE, part, some) { chosen = null; scope.launch { withContext(Dispatchers.IO) { which.forEach { library.trash(it.id, false) } }; version++ } }
                                ViewerAction(stringResource(R.string.trash_erase), CameraGlyph.TRASH, part, some, CamColors.Alert) { doomed = which } }
                            else {
                                ShareAction(part, some, which, actions)
                                ViewerAction(stringResource(R.string.library_like), if (some && which.all { it.liked }) CameraGlyph.HEART_FULL else CameraGlyph.HEART, part, some, spoken = if (some && which.all { it.liked }) stringResource(R.string.library_unlike) else null) { like(which); chosen = null }
                                when (place) { is GalleryPlace.OfOwn -> ViewerAction(stringResource(R.string.album_take_short), CameraGlyph.MINUS, part, some, spoken = stringResource(R.string.album_take)) { notes.take(place.id, which.flatMapTo(HashSet()) { listOf(it.id, Library.root(it.id, sources)) }); chosen = null; version++ }
                                    is GalleryPlace.OfPerson -> ViewerAction(stringResource(R.string.people_wrong_short), CameraGlyph.MINUS, part, some, spoken = stringResource(R.string.people_wrong)) { reader.wrong(place.id, which.mapTo(HashSet()) { Library.root(it.id, sources) }); chosen = null }
                                    else -> ViewerAction(stringResource(R.string.album_add_short), CameraGlyph.ALBUMS, part, some, spoken = stringResource(R.string.album_add_title)) { picking = which } }
                                CreateAction(part, which.count { !it.video }, if (copied == null) null else ({ paste(which) }), { pages(which) }, if (Build.VERSION.SDK_INT < 29 || !some) null else ({ if (PhoneLock.there(context)) hiding = which else said = Said(resources.getString(R.string.private_no_lock)) }), { scope.launch { pasting = aimed(which.take(Collage.MOST)) } }) { scope.launch { filming = aimed(which.reversed()).take(FilmPlan.MOST) } }
                                ViewerAction(stringResource(R.string.gallery_delete), CameraGlyph.TRASH, part, some && which.none { it.id in busyNow }) { ask(which) } } } }
                }
            }
            viewed?.let { start -> if (shelf.items.isNotEmpty()) MediaViewer(shelf.items, items, start, model, actions, { item -> val names = people.mapNotNull { one -> one.person.name?.takeIf { one.person.id in item.people } }; names + item.scenes.map { resources.getString(sceneName(it)) } }, { like(listOf(it)) }, { ask(listOf(it)) }, ::begin, ::mine, ::entries, { _, photo -> version++; said = Said(resources.getString(if (photo) R.string.cut_still_saved else R.string.cut_saved)) }, ::leave, dismiss) }
            AnimatedVisibility(said != null, Modifier.align(Alignment.BottomCenter).padding(bottom = if (viewed == null) raised else floor + 150.dp), enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) { var last by remember { mutableStateOf(said) }; LaunchedEffect(said) { if (said != null) last = said }; (said ?: last)?.let { Pill(it.text, it.action, Modifier, it.act) } }
            flight?.let { now -> val picture = remember(now) { now.picture.asImageBitmap() }
                Canvas(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) { val p = way.value; drawRect(CamColors.Void, alpha = p); val end = now.small ?: Rect(now.whole.center - Offset(now.whole.width, now.whole.height) * 0.44f, Size(now.whole.width, now.whole.height) * 0.88f); val r = lerp(end, now.whole, p)
                    // The middle part that a square in the grid shows grows into the whole photo.
                    val fit = minOf(picture.width / r.width, picture.height / r.height); val w = (r.width * fit).roundToInt().coerceIn(1, picture.width); val h = (r.height * fit).roundToInt().coerceIn(1, picture.height)
                    drawImage(picture, IntOffset((picture.width - w) / 2, (picture.height - h) / 2), IntSize(w, h), IntOffset(r.left.roundToInt(), r.top.roundToInt()), IntSize(r.width.roundToInt(), r.height.roundToInt()), alpha = if (now.small == null) p else 1f) } }
            if (pasting.isNotEmpty()) CollageScreen(pasting, { pasting = emptyList() }) { made -> pasting = emptyList(); chosen = null; version++; said = Said(resources.getString(R.string.collage_saved), resources.getString(R.string.see)) { said = null; if (items.any { it.id == made }) { turn(LIBRARY); span = LibrarySpan.ALL; filter = LibraryFilter.ALL; viewed = made } } }
        }
        if (naming != null) { val person = (place as? GalleryPlace.OfPerson)?.id; val album = (place as? GalleryPlace.OfOwn)?.id
            NameDialog(stringResource(when (naming) { Naming.PERSON -> R.string.people_name; Naming.RENAME -> R.string.album_rename; else -> R.string.album_new }), when (naming) { Naming.PERSON -> people.firstOrNull { it.person.id == person }?.person?.name.orEmpty(); Naming.RENAME -> own.firstOrNull { it.id == album }?.name.orEmpty(); else -> "" }, if (naming == Naming.PERSON) stringResource(R.string.people_name_note) else null, stringResource(if (naming == Naming.NEW) R.string.album_create else R.string.save_name), { naming = null }) { name ->
                when (naming) { Naming.PERSON -> if (person != null) { reader.name(person, name); val twin = people.firstOrNull { it.person.id != person && it.person.name.equals(name.trim(), true) }; if (twin != null) { pop(); go(GalleryPlace.OfPerson(twin.person.id)) } }
                    Naming.RENAME -> if (album != null) notes.rename(album, name)
                    else -> { val into = picking; val id = notes.newAlbum(name, into.map { it.id }); own = notes.albums(); picking = emptyList(); chosen = null; if (into.isEmpty()) go(GalleryPlace.OfOwn(id)) else said = Said(resources.getString(R.string.album_added, name.trim())) } }
                naming = null; own = notes.albums(); version++ } }
        else if (picking.isNotEmpty()) AlbumPicker(own, { picking = emptyList() }, { naming = Naming.NEW }) { album -> notes.put(album.id, picking.map { it.id }); own = notes.albums(); picking = emptyList(); chosen = null; said = Said(resources.getString(R.string.album_added, album.name)) }
        if (filming.isNotEmpty()) FilmDialog(filming, place?.takeIf { it is GalleryPlace.OfDay || it is GalleryPlace.OfOwn || it is GalleryPlace.OfPerson && people.any { one -> one.person.id == it.id && one.person.name != null } }?.let { placeName(it, own, people, ideas) }.orEmpty(), { filming = emptyList() }) { title -> actions.film(filming, title); filming = emptyList(); chosen = null; said = Said(resources.getString(R.string.film_started)) }
        if (vault && Build.VERSION.SDK_INT >= 29) PrivatePage(columns, resize, { version++ }) { vault = false }
        if (hiding.isNotEmpty()) { val which = hiding; AlertDialog({ hiding = emptyList() }, title = { Text(stringResource(R.string.private_move)) }, text = { Text(stringResource(R.string.private_question)) }, confirmButton = { TextButton({ hiding = emptyList(); hide(which) }) { Text(stringResource(R.string.private_yes)) } }, dismissButton = { TextButton({ hiding = emptyList() }) { Text(stringResource(R.string.editor_cancel)) } }) }
        if (doomed.isNotEmpty()) { val older = remember(doomed) { if (refused || place == GalleryPlace.Trash || place == GalleryPlace.Storage) emptyList() else Library.before(doomed, items) }; val bin = place == GalleryPlace.Trash || place == GalleryPlace.Storage; val forever = !library.keepsDeleted || bin
            AlertDialog({ doomed = emptyList(); refused = false }, title = { Text(if (refused) stringResource(R.string.gallery_delete_failed) else if (!forever) stringResource(R.string.delete_original_question) else if (doomed.size == 1) stringResource(R.string.gallery_delete_question) else pluralStringResource(R.plurals.library_delete_question, doomed.size, doomed.size)) },
                text = { if (!refused) Text(listOfNotNull(if (forever) stringResource(R.string.gallery_delete_note) else null, if (older.isNotEmpty()) stringResource(R.string.delete_original_note) else null).joinToString(" ")) },
                confirmButton = { if (!refused) { if (older.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.End) { TextButton({ remove(doomed, false) }) { Text(stringResource(R.string.delete_only_this)) }; TextButton({ remove(doomed, true) }) { Text(stringResource(R.string.delete_both), color = CamColors.Alert) } }
                    else TextButton({ val which = doomed; if (!bin) remove(which, false) else scope.launch { val left = withContext(Dispatchers.IO) { which.filterNot { library.delete(it.id) } }; chosen = null; version++; doomed = left; refused = left.isNotEmpty() } }) { Text(stringResource(R.string.gallery_delete), color = CamColors.Alert) } } },
                dismissButton = { TextButton({ doomed = emptyList(); refused = false }) { Text(stringResource(if (refused) R.string.close_panel else R.string.editor_cancel)) } })
        }
    }
}
private val FLIGHT = tween<Float>(280, easing = FastOutSlowInEasing)
/** Films need Android's newer gallery, like everything else that is made of videos here. */ private val FILMS = Build.VERSION.SDK_INT >= 29
/** At most [most] of them, taken evenly from the first to the last. */ private fun <T> spread(all: List<T>, most: Int) = if (all.size <= most) all else List(most) { all[it * (all.size - 1) / (most - 1)] }
@Composable private fun placeName(place: GalleryPlace, own: List<OwnAlbum>, people: List<Portrayed>, ideas: List<Idea>): String = when (place) { is GalleryPlace.OfAlbum -> stringResource(albumName(place.album)); is GalleryPlace.OfDay -> dayName(place.millis); is GalleryPlace.OfOwn -> own.firstOrNull { it.id == place.id }?.name.orEmpty()
    is GalleryPlace.OfPerson -> people.firstOrNull { it.person.id == place.id }?.person?.name ?: stringResource(R.string.people_page); is GalleryPlace.OfScene -> stringResource(sceneName(place.scene)); is GalleryPlace.OfIdea -> ideas.firstOrNull { it.key == place.key }?.let { ideaName(LocalContext.current, it, people) }.orEmpty(); GalleryPlace.Alike -> stringResource(R.string.alike_title); GalleryPlace.People -> stringResource(R.string.people_title); GalleryPlace.Trash -> stringResource(R.string.trash_title); GalleryPlace.Storage -> stringResource(R.string.storage_title); GalleryPlace.Private -> stringResource(R.string.private_title) }
/** The upper edge of a panel. While something is being chosen it counts, and offers everything at once. */
@Composable private fun BoxScope.Header(chosen: Set<String>?, into: String?, title: @Composable () -> String, subtitle: String?, back: (() -> Unit)?, everything: () -> Unit, done: () -> Unit, buttons: @Composable RowScope.() -> Unit) =
    GalleryHeader(if (chosen == null) title() else if (chosen.isEmpty()) into ?: stringResource(R.string.library_select_title) else pluralStringResource(R.plurals.library_selected, chosen.size, chosen.size), if (chosen != null) null else subtitle, back.takeIf { chosen == null }, Modifier.align(Alignment.TopCenter)) {
        if (chosen != null) { ButtonPill(stringResource(R.string.select_all), action = everything); ButtonPill(stringResource(R.string.library_done), action = done) } else buttons() }
@Composable private fun GalleryBar(pager: PagerState, working: Boolean, turn: (Int) -> Unit, dismiss: () -> Unit) = Row(Modifier.widthIn(max = 440.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
    Row(Modifier.weight(1f, false).clip(RoundedCornerShape(30.dp)).background(CamColors.Elevated.copy(alpha = 0.96f)).border(1.dp, CamColors.Hairline, RoundedCornerShape(30.dp)).padding(4.dp).drawBehind { val part = size.width / 3; val at = pager.currentPage + pager.currentPageOffsetFraction; drawRoundRect(CamColors.Container, Offset(part * at, 0f), Size(part, size.height), CornerRadius(size.height / 2)) }) {
        for ((at, look) in listOf(R.string.library_title to CameraGlyph.GALLERY, R.string.library_collections to CameraGlyph.ALBUMS, R.string.search_title to CameraGlyph.SEARCH).withIndex()) GalleryTab(stringResource(look.first), look.second, pager.targetPage == at, Modifier.weight(1f), working && at == COLLECTIONS && pager.targetPage != COLLECTIONS) { turn(at) } }
    val camera = stringResource(R.string.library_camera)
    Box(Modifier.size(58.dp).clip(CircleShape).background(CamColors.Elevated.copy(alpha = 0.96f)).border(1.dp, CamColors.Hairline, CircleShape).clickable(role = Role.Button, onClick = dismiss).semantics { contentDescription = camera }, contentAlignment = Alignment.Center) { CamIcon(CameraGlyph.CAMERA) }
}
@Composable internal fun MoreMenu(entries: List<Pair<Int, () -> Unit>>) { if (entries.isEmpty()) return; var open by remember { mutableStateOf(false) }
    Box { CamIconButton(stringResource(R.string.more_options), CameraGlyph.MORE) { open = true }; DropdownMenu(open, { open = false }, containerColor = CamColors.Container) { for ((name, act) in entries) DropdownMenuItem({ Text(stringResource(name)) }, { open = false; act() }) } } }
@Composable private fun CreateAction(modifier: Modifier, photos: Int, paste: (() -> Unit)?, pages: () -> Unit, hide: (() -> Unit)?, collage: () -> Unit, film: () -> Unit) { var open by remember { mutableStateOf(false) }
    Box(modifier) { ViewerAction(stringResource(R.string.create), CameraGlyph.COLLAGE, Modifier.fillMaxWidth(), photos >= 1 || hide != null) { open = true }
        DropdownMenu(open, { open = false }, containerColor = CamColors.Container) {
            DropdownMenuItem({ Text(stringResource(R.string.create_collage)) }, { open = false; collage() }, enabled = photos in Collage.FEWEST..Collage.MOST, leadingIcon = { CamIcon(CameraGlyph.COLLAGE) })
            if (paste != null) DropdownMenuItem({ Text(stringResource(R.string.edit_paste)) }, { open = false; paste() }, leadingIcon = { CamIcon(CameraGlyph.ADJUST) })
            if (FILMS) DropdownMenuItem({ Text(stringResource(R.string.create_film)) }, { open = false; film() }, enabled = photos >= 2, leadingIcon = { CamIcon(CameraGlyph.FILM) })
            DropdownMenuItem({ Text(stringResource(R.string.pdf_make)) }, { open = false; pages() }, enabled = photos >= 1, leadingIcon = { CamIcon(CameraGlyph.PAGE) })
            if (hide != null) DropdownMenuItem({ Text(stringResource(R.string.private_move)) }, { open = false; hide() }, leadingIcon = { CamIcon(CameraGlyph.LOCK) }) } } }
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
    Row(modifier.fillMaxWidth().background(Brush.verticalGradient(0f to CamColors.Void.copy(alpha = 0.96f), 0.62f to CamColors.Void.copy(alpha = 0.9f), 1f to Color.Transparent)).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(start = if (back == null) 16.dp else 6.dp, end = 12.dp, top = 12.dp, bottom = 24.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (back != null) CamIconButton(stringResource(R.string.library_back), CameraGlyph.BACK, action = back)
        Column(Modifier.weight(1f)) { BasicText(title, Modifier.semantics { heading() }, TextStyle(CamColors.Ink, fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis, autoSize = TextAutoSize.StepBased(16.sp, 27.sp, 1.sp)); if (subtitle != null) Text(subtitle, color = CamColors.Secondary, fontSize = 13.sp) }
        buttons()
    }
}
@Composable private fun GalleryTab(label: String, glyph: CameraGlyph, active: Boolean, modifier: Modifier, dot: Boolean = false, action: () -> Unit) {
    Column(modifier.widthIn(max = 120.dp).fillMaxWidth().heightIn(min = 50.dp).clip(RoundedCornerShape(26.dp)).selectable(active, role = Role.Tab, onClick = action).semantics { contentDescription = label }.padding(horizontal = 4.dp, vertical = 6.dp), Arrangement.Center, Alignment.CenterHorizontally) { val shade by animateColorAsState(if (active) CamColors.Gold else CamColors.Ink, label = "tab")
        Box { CamIcon(glyph, Modifier.size(22.dp), shade); if (dot) Box(Modifier.align(Alignment.TopEnd).offset(6.dp, (-2).dp).size(7.dp).background(CamColors.Gold, CircleShape)) }
        // With very large letters the words would be cut off, and the icon with its spoken name says more.
        if (androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.4f) Text(label, Modifier.padding(top = 2.dp).clearAndSetSemantics { }, color = shade, fontSize = badgeText(11, 1.15f), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
@Composable private fun SpanTab(label: String, active: Boolean, action: () -> Unit) = Box(Modifier.heightIn(min = 40.dp).widthIn(min = 72.dp).clip(CircleShape).background(if (active) CamColors.Muted else Color.Transparent).selectable(active, role = Role.Tab, onClick = action).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
    Text(label, fontSize = 14.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal) }
@Composable private fun FilterMenu(filter: LibraryFilter, choose: (LibraryFilter) -> Unit, originals: Boolean, showOriginals: (Boolean) -> Unit, resize: ((Int) -> Unit)?, reads: Boolean) {
    var open by remember { mutableStateOf(false) }
    Box {
        CamIconButton(stringResource(R.string.library_filter), CameraGlyph.FILTER, color = if (filter == LibraryFilter.ALL && !originals) CamColors.Ink else CamColors.Gold) { open = true }
        DropdownMenu(open, { open = false }, containerColor = CamColors.Container) {
            for ((value, name) in listOf(LibraryFilter.ALL to R.string.library_filter_all, LibraryFilter.PHOTOS to R.string.gallery_photos, LibraryFilter.VIDEOS to R.string.video_library, LibraryFilter.LIKED to R.string.album_liked, LibraryFilter.IMPROVED to R.string.library_filter_improved, LibraryFilter.SELFIES to R.string.album_selfies, LibraryFilter.PEOPLE to R.string.library_filter_people)) if (reads || value != LibraryFilter.PEOPLE)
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
internal fun kind(item: LibraryItem): Int = if (item.foreign) R.string.kind_foreign else if (item.video) videoKind(item.finish) else photoKind(item.tag)
private fun photoKind(tag: String?): Int = when (tag) { PhotoImprover.TAG -> R.string.gallery_tag_improved; "burst" -> R.string.gallery_tag_burst; "sensor" -> R.string.gallery_tag_sensor
    "night" -> R.string.gallery_tag_night; "portrait" -> R.string.gallery_tag_portrait; "merged" -> R.string.gallery_tag_merged; "edited" -> R.string.gallery_tag_edited
    "macro" -> R.string.gallery_tag_macro; "document" -> R.string.gallery_tag_document; "raw" -> R.string.gallery_tag_raw; "panorama" -> R.string.gallery_tag_panorama
    "single" -> R.string.gallery_tag_single; "collage" -> R.string.create_collage; "shared" -> R.string.kind_foreign; "still" -> R.string.kind_still; else -> R.string.gallery_tag_photo }
private fun videoKind(finish: VideoFinish?): Int = when (finish) { VideoFinish.STEADY -> R.string.video_kind_steady; VideoFinish.TIME_LAPSE -> R.string.video_kind_lapse; VideoFinish.SLOW_MOTION -> R.string.video_kind_slow; VideoFinish.FILM -> R.string.album_film; VideoFinish.CUT -> R.string.album_cut; else -> R.string.video_kind_recording }
