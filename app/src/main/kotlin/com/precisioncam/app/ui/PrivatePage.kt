package com.precisioncam.app.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.precisioncam.app.R
import com.precisioncam.app.media.PrivateAlbum
import com.precisioncam.core.library.LibraryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The phone's own lock guards the private album, so there is no second code to forget. */
internal object PhoneLock { fun there(context: Context) = context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
    /** Finger, face or code, whatever the owner has set up. */
    @Suppress("DEPRECATION") fun question(context: Context, title: String) = context.getSystemService(KeyguardManager::class.java)?.createConfirmDeviceCredentialIntent(title, null) }

/** Behind the phone's lock, and kept out of screenshots and the list of recent apps. It locks again as soon as it is out of sight. */
@RequiresApi(29) @Composable internal fun PrivatePage(columns: Int, resize: (Int) -> Unit, changed: () -> Unit, close: () -> Unit) {
    val context = LocalContext.current; val resources = LocalResources.current; val album = remember { PrivateAlbum.of(context) }; val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }; var asking by remember { mutableStateOf(false) }; var items by remember { mutableStateOf<List<LibraryItem>?>(null) }; var version by remember { mutableIntStateOf(0) }; var chosen by remember { mutableStateOf<Set<String>?>(null) }; var viewed by remember { mutableStateOf<String?>(null) }; var doomed by remember { mutableStateOf<List<LibraryItem>>(emptyList()) }; var said by remember { mutableStateOf<String?>(null) }; val busy = remember { mutableStateOf(emptyMap<String, Float>()) }
    val title = stringResource(R.string.private_title); val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { asking = false; if (it.resultCode == Activity.RESULT_OK) open = true else close() }
    LaunchedEffect(Unit) { val question = PhoneLock.question(context, title); if (question == null) close() else { asking = true; runCatching { ask.launch(question) }.onFailure { close() } } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (open && !asking) close() }
    if (!open) return
    LaunchedEffect(version) { items = withContext(Dispatchers.IO) { album.items() } }
    val list = items.orEmpty()
    /** Back to the gallery that every app sees. */
    fun release(which: List<LibraryItem>) { chosen = null; viewed = null; scope.launch { val back = withContext(Dispatchers.IO) { which.count { runCatching { album.release(it) }.isSuccess } }; version++; changed(); said = if (back == which.size) resources.getQuantityString(R.plurals.private_released, back, back) else resources.getString(R.string.private_failed) } }
    fun back() { when { viewed != null -> viewed = null; chosen != null -> chosen = null; else -> close() } }
    Dialog(::back, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, securePolicy = SecureFlagPolicy.SecureOn)) {
        Box(Modifier.fillMaxSize().background(CamColors.Base)) { val top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding() + 92.dp; val bottom = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding() + 96.dp; val set = chosen; val which = list.filter { set != null && it.id in set }
            if (items != null && list.isEmpty()) EmptyLibrary(R.string.private_empty) else LibraryGrid(list, rememberLazyGridState(), columns, resize, top, bottom, set, busy, null, { chosen = it }) { item -> if (set != null) chosen = if (item.id in set) set - item.id else set + item.id else viewed = item.id }
            Row(Modifier.fillMaxWidth().background(CamColors.Void.copy(alpha = 0.7f)).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(horizontal = 6.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { CamIconButton(stringResource(R.string.library_back), CameraGlyph.BACK, action = ::back)
                Column(Modifier.weight(1f)) { Text(if (set == null) title else pluralStringResource(R.plurals.library_selected, set.size, set.size), Modifier.semantics { heading() }, fontSize = 22.sp, fontWeight = FontWeight.Bold); if (set == null) Text(stringResource(R.string.private_note), color = CamColors.Secondary, fontSize = 12.sp, lineHeight = 16.sp) }
                if (list.isNotEmpty() && set == null) CamIconButton(stringResource(R.string.library_select), CameraGlyph.SELECT) { chosen = emptySet() } }
            if (set != null) Actions(which, Modifier.align(Alignment.BottomCenter), ::release) { doomed = it }
            said?.let { words -> LaunchedEffect(words) { kotlinx.coroutines.delay(5_000); said = null }; Pill(words, null, Modifier.align(Alignment.BottomCenter).padding(bottom = bottom)) {} }
            viewed?.let { id -> val start = list.indexOfFirst { it.id == id }; if (start >= 0) Look(list, start, ::back, ::release) { doomed = it } }
        }
        if (doomed.isNotEmpty()) AlertDialog({ doomed = emptyList() }, title = { Text(pluralStringResource(R.plurals.library_delete_question, doomed.size, doomed.size)) }, text = { Text(stringResource(R.string.gallery_delete_note)) },
            confirmButton = { TextButton({ val gone = doomed; doomed = emptyList(); chosen = null; viewed = null; scope.launch { withContext(Dispatchers.IO) { gone.forEach(album::erase) }; version++; changed() } }) { Text(stringResource(R.string.gallery_delete), color = CamColors.Alert) } }, dismissButton = { TextButton({ doomed = emptyList() }) { Text(stringResource(R.string.editor_cancel)) } })
    }
}
@Composable private fun Actions(which: List<LibraryItem>, modifier: Modifier, release: (List<LibraryItem>) -> Unit, erase: (List<LibraryItem>) -> Unit) = Row(modifier.fillMaxWidth().background(CamColors.Void.copy(alpha = 0.8f)).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(8.dp)) {
    ViewerAction(stringResource(R.string.private_release), CameraGlyph.RESTORE, Modifier.weight(1f), which.isNotEmpty()) { release(which) }; ViewerAction(stringResource(R.string.gallery_delete), CameraGlyph.TRASH, Modifier.weight(1f), which.isNotEmpty(), CamColors.Alert) { erase(which) } }
@Composable private fun Look(items: List<LibraryItem>, start: Int, back: () -> Unit, release: (List<LibraryItem>) -> Unit, erase: (List<LibraryItem>) -> Unit) { val pager = rememberPagerState(start) { items.size }; var chrome by remember { mutableStateOf(true) }; BackHandler(onBack = back)
    Box(Modifier.fillMaxSize().background(CamColors.Void)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), pageSpacing = 16.dp, key = { items[it].id }) { page -> val item = items[page]; if (item.video) Film(item, pager.settledPage == page) { chrome = !chrome } else GalleryPhoto(remember(item.id) { item.id.toUri() }, null, false, 0.5f, {}) { chrome = !chrome } }
        if (chrome) { CamIconButton(stringResource(R.string.gallery_grid), CameraGlyph.BACK, Modifier.align(Alignment.TopStart).windowInsetsPadding(WindowInsets.safeDrawing).padding(8.dp), action = back); Actions(listOfNotNull(items.getOrNull(pager.currentPage)), Modifier.align(Alignment.BottomCenter), release, erase) } } }
@Composable private fun Film(item: LibraryItem, here: Boolean, tap: () -> Unit) { var view by remember { mutableStateOf<VideoView?>(null) }; var playing by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize(), Alignment.Center) { if (here) { AndroidView({ VideoView(it).apply { setOnPreparedListener { seekTo(1) }; setOnCompletionListener { playing = false }; setOnErrorListener { _, _, _ -> true }; setVideoURI(item.id.toUri()); view = this } }, onRelease = { view = null; it.stopPlayback() }) } else TileImage(item.id, true, Tiles.LARGE, Modifier.fillMaxWidth().aspectRatio(16f / 9))
        Box(Modifier.matchParentSize().clickable(remember { MutableInteractionSource() }, null) { if (playing) { view?.pause(); playing = false }; tap() }); if (!playing && here) CamIconButton(stringResource(R.string.video_play), CameraGlyph.PLAY, Modifier.size(68.dp)) { view?.start(); playing = true } } }
