package com.precisioncam.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.precisioncam.app.R
import com.precisioncam.app.media.Chosen
import com.precisioncam.app.media.CollageMaker
import com.precisioncam.core.library.Cell
import com.precisioncam.core.library.Collage
import com.precisioncam.core.library.CollageShape
import com.precisioncam.core.library.FilmPlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val GROUNDS = listOf(Color.White, Color.Black, Color(0xFF2B2B2E), Color(0xFF1F3A34), Color(0xFF7A2E2E), Color(0xFF2C3E66))
private val GAPS = listOf(0f, 0.012f, 0.03f)

/** Two to nine photos on one sheet. A finger moves a photo within its place, two enlarge it, and touching two after another swaps them. */
@Composable internal fun CollageScreen(photos: List<Chosen>, cancel: () -> Unit, saved: (String) -> Unit) {
    val context = LocalContext.current.applicationContext; val scope = rememberCoroutineScope()
    // One entry per place: which photo, what stands in its middle, and how much it is enlarged.
    val order = remember(photos) { mutableStateListOf<Pair<Chosen, Float>>().apply { addAll(photos.map { it to 1f }) } }; val layouts = remember(photos) { Collage.layouts(photos.size) }
    var layout by remember { mutableIntStateOf(0) }; var shape by remember { mutableStateOf(CollageShape.PORTRAIT) }; var gap by remember { mutableIntStateOf(1) }; var round by remember { mutableStateOf(false) }; var ground by remember { mutableStateOf(GROUNDS[0]) }
    var marked by remember { mutableStateOf<Int?>(null) }; var saving by remember { mutableStateOf(false) }; var failed by remember { mutableStateOf(false) }; val cells = layouts[layout]; val places by rememberUpdatedState(cells)
    val pictures = photos.associate { it.id to rememberPhoto(remember(it.id) { it.id.toUri() }, 900) }; val curve = if (round) 0.03f else 0f; val label = stringResource(R.string.collage_preview)
    BackHandler(onBack = cancel)
    Column(Modifier.fillMaxSize().background(CamColors.Base).pointerInput(Unit) { detectTapGestures { } }.windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(Modifier.fillMaxWidth().padding(8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { CamIconButton(stringResource(R.string.editor_cancel), CameraGlyph.CLOSE, action = cancel); Text(stringResource(R.string.create_collage), Modifier.weight(1f).semantics { heading() }, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).background(if (saving) CamColors.Container else CamColors.Gold).clickable(!saving, role = Role.Button) { saving = true; failed = false; scope.launch { val made = withContext(Dispatchers.IO) { try { CollageMaker.save(context, order.toList(), cells, shape.ratio, GAPS[gap], curve, ground.toArgb()) } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null } }; saving = false; if (made == null) failed = true else saved(made.toString()) } }.padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                if (saving) CircularProgressIndicator(Modifier.size(20.dp), CamColors.Ink, strokeWidth = 2.dp) else Text(stringResource(R.string.editor_save), color = CamColors.Void, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) } }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(16.dp), Alignment.Center) { val tall = maxWidth / shape.ratio > maxHeight
            Canvas((if (tall) Modifier.fillMaxHeight().aspectRatio(shape.ratio, true) else Modifier.fillMaxWidth().aspectRatio(shape.ratio)).semantics { contentDescription = label; role = Role.Image }
                .pointerInput(photos) { fun at(p: Offset) = places.indexOfFirst { p.x / size.width in it.x..(it.x + it.width) && p.y / size.height in it.y..(it.y + it.height) }
                    detectTapGestures { p -> val now = at(p); val before = marked; if (now < 0 || now == before) marked = null else if (before == null) marked = now else { val held = order[now]; order[now] = order[before]; order[before] = held; marked = null } } }
                .pointerInput(photos) { detectTransformGestures { centre, pan, zoom, _ -> val i = places.indexOfFirst { centre.x / size.width in it.x..(it.x + it.width) && centre.y / size.height in it.y..(it.y + it.height) }; if (i < 0) return@detectTransformGestures; val (photo, now) = order[i]; val picture = pictures[photo.id] ?: return@detectTransformGestures
                    val cell = places[i]; val w = cell.width * size.width; val h = cell.height * size.height; val larger = (now * zoom).coerceIn(1f, 5f); val part = Collage.part(picture.width.toFloat() / picture.height, w / h, photo.x, photo.y, larger)
                    order[i] = photo.copy(x = part.x + part.width / 2 - pan.x / w * part.width, y = part.y + part.height / 2 - pan.y / h * part.height) to larger } }) {
                drawIntoCanvas { CollageMaker.draw(it.nativeCanvas, size.width.toInt(), size.height.toInt(), cells.mapIndexed { i, cell -> val (photo, zoom) = order[i]; CollageMaker.Piece(pictures[photo.id], cell, photo.x, photo.y, zoom) }, GAPS[gap], curve, ground.toArgb()) }
                marked?.let { i -> val c = cells[i]; drawRect(CamColors.Gold, Offset(c.x * size.width, c.y * size.height), Size(c.width * size.width, c.height * size.height), style = Stroke(3.dp.toPx())) }
            } }
        Text(stringResource(if (failed) R.string.collage_failed else R.string.collage_hint), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), color = if (failed) CamColors.Amber else CamColors.Secondary, fontSize = 13.sp, lineHeight = 18.sp)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { itemsIndexed(layouts) { i, one -> LayoutChip(one, shape.ratio, i == layout, stringResource(R.string.collage_layout, i + 1)) { layout = i; marked = null } } }
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
            itemsIndexed(CollageShape.entries) { _, value -> EditorChip(when (value) { CollageShape.SQUARE -> "1:1"; CollageShape.PORTRAIT -> "4:5"; CollageShape.STORY -> "9:16"; CollageShape.WIDE -> "16:9" }, value == shape) { shape = value } }
            itemsIndexed(listOf(R.string.collage_gap_none, R.string.collage_gap_thin, R.string.collage_gap_wide)) { i, name -> EditorChip(stringResource(name), i == gap) { gap = i } }
            item { EditorChip(stringResource(R.string.collage_round), round) { round = !round } } }
        val names = listOf(R.string.colour_white, R.string.colour_black, R.string.colour_grey, R.string.colour_green, R.string.colour_red, R.string.colour_blue)
        Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) { GROUNDS.forEachIndexed { i, colour -> val name = stringResource(names[i]); Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.RadioButton) { ground = colour }.semantics { contentDescription = name; selected = ground == colour }, contentAlignment = Alignment.Center) { Box(Modifier.size(30.dp).clip(CircleShape).background(colour).border(if (ground == colour) 3.dp else 1.dp, if (ground == colour) CamColors.Gold else CamColors.HairlineStrong, CircleShape)) } } }
    }
}
@Composable private fun LayoutChip(cells: List<Cell>, ratio: Float, active: Boolean, label: String, choose: () -> Unit) = Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(CamColors.Elevated).border(if (active) 2.dp else 0.dp, if (active) CamColors.Gold else Color.Transparent, RoundedCornerShape(12.dp)).clickable(role = Role.RadioButton, onClick = choose).semantics { contentDescription = label; selected = active }, contentAlignment = Alignment.Center) {
    Canvas(Modifier.size(36.dp)) { val w = size.width * minOf(1f, ratio); val h = size.height * minOf(1f, 1 / ratio); val corner = Offset((size.width - w) / 2, (size.height - h) / 2); val space = 1.dp.toPx()
        for (c in cells) drawRect(if (active) CamColors.Gold else CamColors.Secondary, corner + Offset(c.x * w + space, c.y * h + space), Size(c.width * w - 2 * space, c.height * h - 2 * space)) } }

@Composable internal fun FilmDialog(photos: List<Chosen>, suggested: String, cancel: () -> Unit, make: (String) -> Unit) {
    var title by remember { mutableStateOf(suggested) }; val plan = remember(photos) { FilmPlan(photos.map { it.x to it.y }) }
    AlertDialog(cancel, title = { Text(stringResource(R.string.create_film)) }, text = { Column { Text(pluralStringResource(R.plurals.film_about, photos.size, photos.size, plan.seconds.roundToInt()), color = CamColors.Secondary, fontSize = 14.sp, lineHeight = 20.sp)
        OutlinedTextField(title, { title = it.take(60) }, Modifier.padding(top = 12.dp), singleLine = true, label = { Text(stringResource(R.string.film_title)) }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)) } },
        confirmButton = { TextButton({ make(title.trim()) }) { Text(stringResource(R.string.film_make)) } }, dismissButton = { TextButton(cancel) { Text(stringResource(R.string.editor_cancel)) } })
}
