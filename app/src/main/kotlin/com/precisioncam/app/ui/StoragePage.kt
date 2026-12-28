package com.precisioncam.app.ui

import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.precisioncam.app.R
import com.precisioncam.app.media.KeptCopy
import com.precisioncam.app.media.MediaNotes
import com.precisioncam.app.media.Reach
import com.precisioncam.core.library.LibraryItem
import com.precisioncam.core.library.StoredKind
import com.precisioncam.core.library.Storing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What takes up room, what could go, and what the gallery may do by itself. Nothing is deleted here without being asked for. */
@Composable internal fun StoragePage(items: List<LibraryItem>, spare: List<LibraryItem>, thrown: List<LibraryItem>?, top: Dp, bottom: Dp, clear: (List<LibraryItem>) -> Unit, erase: (List<LibraryItem>) -> Unit, alike: () -> Unit, say: (String) -> Unit, changed: () -> Unit) {
    val context = LocalContext.current; val resources = LocalResources.current; val notes = remember { MediaNotes.of(context) }; val scope = rememberCoroutineScope(); fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    val shares = remember(items) { Storing.shares(items) }; val films = remember(items) { Storing.replaced(items, true) }; val photos = remember(items) { Storing.replaced(items, false) }; val gone = thrown.orEmpty()
    val free by produceState(-1L, items, thrown) { value = withContext(Dispatchers.IO) { runCatching { @Suppress("DEPRECATION") StatFs(Environment.getExternalStorageDirectory().path).availableBytes }.getOrDefault(-1L) } }
    var days by remember { mutableIntStateOf(notes.tidyDays) }; var whole by remember { mutableStateOf(notes.wholePhone && Reach.granted(context)) }; var sure by remember { mutableStateOf<Pair<Int, List<LibraryItem>>?>(null) }; var busy by remember { mutableStateOf(false) }
    val refused = stringResource(R.string.storage_whole_refused)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { whole = Reach.granted(context); notes.wholePhone = whole; if (whole) changed() else say(refused) }
    /** Runs one of the two steps with the kept copy and says how it went. */
    fun kept(work: (KeptCopy) -> String, failed: Int) { if (busy) return; busy = true; scope.launch { val words = withContext(Dispatchers.IO) { runCatching { work(KeptCopy(context)) }.getOrElse { resources.getString(failed) } }; busy = false; say(words); changed() } }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { to: Uri? -> if (to != null) kept({ it.save(to); resources.getString(R.string.kept_saved) }, R.string.kept_save_failed) }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { from: Uri? -> if (from != null) kept({ copy -> val back = copy.load(from); resources.getQuantityString(R.plurals.kept_restored, back.items, back.items) }, R.string.kept_load_failed) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top, bottom = bottom), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        item(key = "room") { Card { val own = shares.sumOf { it.bytes }
            Text(size(own), fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold)
            if (free >= 0) Text(stringResource(R.string.storage_free, size(free)), color = CamColors.Secondary, fontSize = 14.sp)
            if (own > 0) { Row(Modifier.padding(top = 14.dp, bottom = 6.dp).fillMaxWidth().height(12.dp).clip(CircleShape), Arrangement.spacedBy(2.dp)) { for (share in shares) if (share.bytes * 200 > own) Box(Modifier.weight(share.bytes.toFloat()).fillMaxHeight().background(shade(share.kind))) }
                for (share in shares) Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Box(Modifier.size(9.dp).background(shade(share.kind), CircleShape)); Text(stringResource(kindName(share.kind)), Modifier.weight(1f), fontSize = 14.sp, lineHeight = 18.sp); Text(pluralStringResource(R.plurals.storage_files, share.count, share.count), color = CamColors.Secondary, fontSize = 13.sp); Text(size(share.bytes), fontSize = 14.sp, fontWeight = FontWeight.Medium) } } } }
        item(key = "clean") { Title(R.string.storage_clean); Card { var any = false
            @Composable fun offer(title: Int, note: Int, of: List<LibraryItem>, button: Int, act: () -> Unit) { if (of.isEmpty()) return; if (any) Line(); any = true
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(stringResource(title), fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium); Text(pluralStringResource(R.plurals.storage_gain, of.size, of.size, size(of.sumOf { it.bytes })), color = CamColors.Gold, fontSize = 13.sp); Text(stringResource(note), color = CamColors.Secondary, fontSize = 13.sp, lineHeight = 18.sp) }; ButtonPill(stringResource(button), action = act) } }
            offer(R.string.storage_films, R.string.storage_films_note, films, R.string.storage_clear) { sure = R.string.storage_films to films }
            offer(R.string.storage_photos, R.string.storage_photos_note, photos, R.string.storage_clear) { sure = R.string.storage_photos to photos }
            offer(R.string.alike_title, R.string.storage_alike_note, spare, R.string.see, alike)
            offer(R.string.trash_title, R.string.storage_trash_note, gone, R.string.storage_empty) { erase(gone) }
            if (!any) Text(stringResource(R.string.storage_nothing), color = CamColors.Secondary, fontSize = 14.sp, lineHeight = 20.sp) } }
        item(key = "tidy") { Title(R.string.storage_tidy); Card { Text(stringResource(R.string.storage_tidy_note), color = CamColors.Secondary, fontSize = 13.sp, lineHeight = 18.sp)
            Row(Modifier.padding(top = 10.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp)) { for (choice in listOf(0, 7, 30)) Choice(if (choice == 0) stringResource(R.string.storage_never) else pluralStringResource(R.plurals.storage_days, choice, choice), days == choice, Modifier.weight(1f)) { days = choice; notes.tidyDays = choice } } } }
        item(key = "whole") { Title(R.string.storage_whole); Card { val label = stringResource(R.string.storage_whole_switch); val turn = { if (whole) { whole = false; notes.wholePhone = false; changed() } else if (Reach.granted(context)) { whole = true; notes.wholePhone = true; changed() } else ask.launch(Reach.asked) }
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { turn() }.clearAndSetSemantics { contentDescription = label; role = Role.Switch; toggleableState = if (whole) ToggleableState.On else ToggleableState.Off; onClick { turn(); true } }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Text(label, Modifier.weight(1f), fontSize = 15.sp, lineHeight = 20.sp); Switch(whole, null) }
            Text(stringResource(R.string.storage_whole_note), color = CamColors.Secondary, fontSize = 13.sp, lineHeight = 18.sp) } }
        item(key = "kept") { Title(R.string.kept_title); Card { Text(stringResource(R.string.kept_note), color = CamColors.Secondary, fontSize = 13.sp, lineHeight = 18.sp)
            Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(10.dp)) { ButtonPill(stringResource(R.string.kept_save), !busy) { runCatching { save.launch(KeptCopy.NAME) }.onFailure { say(resources.getString(R.string.kept_save_failed)) } }; ButtonPill(stringResource(R.string.kept_load), !busy) { runCatching { load.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }.onFailure { say(resources.getString(R.string.kept_load_failed)) } } } } }
    }
    sure?.let { (title, of) -> AlertDialog({ sure = null }, title = { Text(stringResource(title)) }, text = { Text(pluralStringResource(if (thrown != null) R.plurals.storage_sure_bin else R.plurals.storage_sure, of.size, of.size, size(of.sumOf { it.bytes }))) },
        confirmButton = { TextButton({ sure = null; clear(of) }) { Text(stringResource(R.string.storage_clear), color = CamColors.Alert) } }, dismissButton = { TextButton({ sure = null }) { Text(stringResource(R.string.editor_cancel)) } }) }
}
@Composable private fun Title(text: Int) = Text(stringResource(text), Modifier.widthIn(max = 620.dp).fillMaxWidth().padding(top = 12.dp, bottom = 10.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold)
@Composable private fun Card(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.widthIn(max = 620.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CamColors.Elevated).padding(16.dp), content = content)
@Composable private fun Line() = Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(1.dp).background(CamColors.Hairline))
@Composable internal fun Choice(label: String, chosen: Boolean, modifier: Modifier = Modifier, action: () -> Unit) = Box(modifier.heightIn(min = 48.dp).clip(CircleShape).background(if (chosen) CamColors.Gold else CamColors.Container).selectable(chosen, role = Role.RadioButton, onClick = action).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) { Text(label, color = if (chosen) CamColors.Void else CamColors.Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1) }
private fun kindName(kind: StoredKind.Kind) = when (kind) { StoredKind.Kind.FINISHED_PHOTOS -> R.string.album_improved_photos; StoredKind.Kind.PHOTOS -> R.string.album_plain_photos; StoredKind.Kind.FINISHED_VIDEOS -> R.string.album_improved_videos; StoredKind.Kind.RECORDINGS -> R.string.album_plain_videos; StoredKind.Kind.OTHERS -> R.string.album_others }
/** Steps of one colour and of grey, told apart by their lightness. */
private fun shade(kind: StoredKind.Kind) = when (kind) { StoredKind.Kind.FINISHED_VIDEOS -> CamColors.Gold; StoredKind.Kind.RECORDINGS -> CamColors.Gold.copy(alpha = 0.5f); StoredKind.Kind.FINISHED_PHOTOS -> CamColors.Ink; StoredKind.Kind.PHOTOS -> CamColors.Secondary; StoredKind.Kind.OTHERS -> Color(0xFF5A5A60) }
