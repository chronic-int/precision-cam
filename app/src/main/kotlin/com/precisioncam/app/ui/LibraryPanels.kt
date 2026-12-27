package com.precisioncam.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.precisioncam.app.R
import com.precisioncam.app.media.Portrayed
import com.precisioncam.app.media.ReadingState
import com.precisioncam.core.library.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date

internal fun sceneName(scene: Scene) = when (scene) { Scene.PETS -> R.string.scene_pets; Scene.ANIMALS -> R.string.scene_animals; Scene.FOOD -> R.string.scene_food; Scene.NATURE -> R.string.scene_nature; Scene.VEHICLES -> R.string.scene_vehicles; Scene.CITY -> R.string.scene_city; Scene.SCREENS -> R.string.scene_screens }

/** Everything about each photo that somebody might type to find it again. */
@Composable internal fun rememberWords(items: List<LibraryItem>, people: List<Portrayed>, albums: List<OwnAlbum>): Map<String, String> {
    val resources = LocalResources.current; val locale = LocalLocale.current.platformLocale
    val words by produceState(emptyMap<String, String>(), items, people, albums, locale) { value = withContext(Dispatchers.Default) {
        val names = people.mapNotNull { one -> one.person.name?.let { one.person.id to it } }.toMap(); val own = HashMap<String, MutableList<String>>(); for (album in albums) for (id in album.items) own.getOrPut(id) { mutableListOf() } += album.name
        val date = SimpleDateFormat("d MMMM yyyy", locale); val kinds = Album.entries.filterNot { it.main }.associateWith { resources.getString(albumName(it)) }; val scenes = Scene.entries.associateWith { resources.getString(sceneName(it)) }
        val photo = resources.getString(R.string.gallery_photos); val video = resources.getString(R.string.video_library)
        items.associate { item -> item.id to Library.plain(buildList { add(resources.getString(kind(item))); add(if (item.video) video else photo); for ((album, name) in kinds) if (album.holds(item)) add(name); for (scene in item.scenes) add(scenes.getValue(scene)); for (id in item.people) names[id]?.let(::add); own[item.id]?.let(::addAll); add(date.format(Date(item.millis))) }.joinToString(" ").replace(',', ' ')) }
    } }
    return words
}

/** Searches by anything that is known, and offers people and scenery before a word is typed. */
@Composable internal fun SearchPage(typed: String, type: (String) -> Unit, found: List<LibraryItem>, items: List<LibraryItem>, people: List<Portrayed>, reads: Boolean, reading: ReadingState, top: Dp, bottom: Dp, open: (GalleryPlace) -> Unit, results: @Composable () -> Unit) {
    val focus = LocalFocusManager.current; val scenes = remember(items) { Scene.entries.associateWith { scene -> items.filter { scene in it.scenes } }.filterValues { it.isNotEmpty() } }
    Box(Modifier.fillMaxSize()) {
        if (typed.isNotBlank()) { if (found.isEmpty()) EmptyLibrary(R.string.search_nothing) else Box(Modifier.fillMaxSize().imePadding()) { results() } }
        else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = top, bottom = bottom)) {
            item(key = "people") { PeopleRow(people, reads, reading, open) }
            if (scenes.isNotEmpty()) item(key = "scenes") { SceneRow(scenes, open) }
            item(key = "hint") { Text(stringResource(R.string.search_hint), Modifier.padding(horizontal = 16.dp, vertical = 22.dp), color = CamColors.Secondary, fontSize = 14.sp, lineHeight = 20.sp) }
        }
        val label = stringResource(R.string.search_field)
        Row(Modifier.align(Alignment.TopCenter).padding(top = top - 58.dp, start = 16.dp, end = 16.dp).widthIn(max = 620.dp).fillMaxWidth().heightIn(min = 48.dp).clip(CircleShape).background(CamColors.Elevated).border(1.dp, CamColors.Hairline, CircleShape).padding(start = 14.dp, end = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            CamIcon(CameraGlyph.SEARCH, Modifier.size(20.dp), CamColors.Secondary)
            BasicTextField(typed, type, Modifier.weight(1f).padding(vertical = 12.dp).semantics { contentDescription = label }, textStyle = TextStyle(CamColors.Ink, fontSize = 16.sp), singleLine = true, cursorBrush = SolidColor(CamColors.Gold), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() })) { field ->
                Box { if (typed.isEmpty()) Text(label, color = CamColors.Secondary, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis); field() } }
            if (typed.isNotEmpty()) { val clear = stringResource(R.string.search_clear); Box(Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button) { type(""); focus.clearFocus() }.semantics { contentDescription = clear }, contentAlignment = Alignment.Center) { CamIcon(CameraGlyph.CLOSE, Modifier.size(18.dp), CamColors.Secondary) } }
        }
    }
}

@Composable internal fun PeopleRow(people: List<Portrayed>, reads: Boolean, reading: ReadingState, open: (GalleryPlace) -> Unit) = Column {
    Heading(R.string.people_title, if (people.isEmpty() && reads) null else stringResource(R.string.see_all)) { open(GalleryPlace.People) }
    if (people.isEmpty()) Text(if (!reads) stringResource(R.string.people_off) else if (reading.left > 0) pluralStringResource(R.plurals.people_looking, reading.left, reading.left) else stringResource(R.string.people_none), Modifier.padding(horizontal = 16.dp), color = CamColors.Secondary, fontSize = 14.sp, lineHeight = 20.sp)
    else LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) { items(people, key = { it.person.id }) { PersonTile(it, 72.dp, Modifier.width(88.dp)) { open(GalleryPlace.OfPerson(it.person.id)) } } }
}
@Composable private fun PersonTile(one: Portrayed, size: Dp, modifier: Modifier, action: () -> Unit) {
    val name = one.person.name ?: stringResource(R.string.people_unnamed); val count = one.items.distinct().size; val label = "$name, ${pluralStringResource(R.plurals.library_count, count, count)}"
    Column(modifier.clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = action).clearAndSetSemantics { contentDescription = label; role = Role.Button; onClick { action(); true } }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(size).clip(CircleShape).background(CamColors.Elevated)) { FaceImage(one.face, Modifier.fillMaxSize()) }
        Text(name, Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp), color = if (one.person.name == null) CamColors.Secondary else CamColors.Ink, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
@Composable internal fun SceneRow(scenes: Map<Scene, List<LibraryItem>>, open: (GalleryPlace) -> Unit) = Column {
    Heading(R.string.scenes_title); LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(scenes.entries.toList(), key = { it.key.name }) { (scene, items) -> val name = stringResource(sceneName(scene))
        Cover(remember(items) { Library.cover(items) }, Modifier.size(132.dp), 18.dp, "$name, ${pluralStringResource(R.plurals.library_count, items.size, items.size)}", { open(GalleryPlace.OfScene(scene)) }) { Text(name, Modifier.padding(12.dp), fontSize = 15.sp, fontWeight = FontWeight.Bold) } } }
}

/** Everybody who was found, and the switch that forgets them all. */
@Composable internal fun PeoplePage(people: List<Portrayed>, reads: Boolean, reading: ReadingState, state: LazyGridState, top: Dp, bottom: Dp, turn: (Boolean) -> Unit, open: (GalleryPlace) -> Unit) {
    LazyVerticalGrid(GridCells.Adaptive(104.dp), Modifier.fillMaxSize(), state, PaddingValues(start = 8.dp, end = 8.dp, top = top, bottom = bottom), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(people, key = { it.person.id }) { PersonTile(it, 88.dp, Modifier) { open(GalleryPlace.OfPerson(it.person.id)) } }
        item(key = "about", span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(8.dp)) {
                if (reads && people.isEmpty()) Text(stringResource(R.string.people_none), Modifier.padding(horizontal = 8.dp, vertical = 12.dp), color = CamColors.Secondary, fontSize = 14.sp, lineHeight = 20.sp)
                if (reads && reading.left > 0) Text(pluralStringResource(R.plurals.people_looking, reading.left, reading.left), Modifier.padding(horizontal = 8.dp, vertical = 8.dp), color = CamColors.Secondary, fontSize = 13.sp)
                Row(Modifier.clip(RoundedCornerShape(18.dp)).background(CamColors.Elevated).toggleable(reads, role = Role.Switch, onValueChange = turn).padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(stringResource(R.string.people_switch), fontSize = 15.sp, fontWeight = FontWeight.SemiBold); Text(stringResource(R.string.people_private), Modifier.padding(top = 4.dp), color = CamColors.Secondary, fontSize = 13.sp, lineHeight = 18.sp) }
                    Switch(reads, null, colors = SwitchDefaults.colors(checkedTrackColor = CamColors.Gold, checkedThumbColor = CamColors.Void)) }
            }
        }
    }
}

@Composable internal fun NameDialog(title: String, first: String, note: String?, confirm: String, cancel: () -> Unit, done: (String) -> Unit) {
    var name by remember { mutableStateOf(first) }
    AlertDialog(cancel, title = { Text(title) }, text = { Column { OutlinedTextField(name, { name = it.take(60) }, singleLine = true, label = { Text(stringResource(R.string.name_label)) }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) done(name) }))
        if (note != null) Text(note, Modifier.padding(top = 10.dp), color = CamColors.Secondary, fontSize = 13.sp, lineHeight = 18.sp) } },
        confirmButton = { TextButton({ done(name) }, enabled = name.isNotBlank()) { Text(confirm) } }, dismissButton = { TextButton(cancel) { Text(stringResource(R.string.editor_cancel)) } })
}
/** Into which of the owner's albums the chosen photos go. */
@Composable internal fun AlbumPicker(albums: List<OwnAlbum>, cancel: () -> Unit, new: () -> Unit, choose: (OwnAlbum) -> Unit) = AlertDialog(cancel, title = { Text(stringResource(R.string.album_add_title)) }, confirmButton = {}, dismissButton = { TextButton(cancel) { Text(stringResource(R.string.editor_cancel)) } }, text = {
    LazyColumn(Modifier.heightIn(max = 340.dp)) {
        item { PickerRow(stringResource(R.string.album_new), CameraGlyph.PLUS, null, new) }
        items(albums, key = { it.id }) { PickerRow(it.name, CameraGlyph.ALBUMS, "${it.items.size}") { choose(it) } } } })
@Composable private fun PickerRow(name: String, glyph: CameraGlyph, count: String?, action: () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = action).padding(horizontal = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    CamIcon(glyph, color = CamColors.Gold); Text(name, Modifier.weight(1f), CamColors.Ink, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis); if (count != null) Text(count, color = CamColors.Secondary, fontSize = 14.sp) }

@Composable internal fun Heading(text: Int, more: String? = null, action: () -> Unit = {}) = Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 14.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(stringResource(text), Modifier.weight(1f).semantics { heading() }, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    if (more != null) TextButton(action) { Text(more, color = CamColors.Gold, fontSize = 14.sp) } }
/** Says what has just happened, and lets it be taken back. */
@Composable internal fun Pill(text: String, action: String?, modifier: Modifier, act: () -> Unit) = Row(modifier.padding(horizontal = 16.dp).widthIn(max = 460.dp).clip(RoundedCornerShape(24.dp)).background(CamColors.Container).border(1.dp, CamColors.Hairline, RoundedCornerShape(24.dp)).padding(start = 18.dp, end = if (action == null) 18.dp else 6.dp).heightIn(min = 48.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Text(text, Modifier.weight(1f, false).padding(vertical = 10.dp), fontSize = 14.sp, lineHeight = 19.sp, textAlign = TextAlign.Start); if (action != null) TextButton(act) { Text(action, color = CamColors.Gold, fontWeight = FontWeight.SemiBold) } }
@Composable internal fun ButtonPill(label: String, enabled: Boolean = true, action: () -> Unit) = Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).background(CamColors.Glass).clickable(enabled = enabled, role = Role.Button, onClick = action).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { Text(label, color = if (enabled) CamColors.Ink else Color.Gray, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
