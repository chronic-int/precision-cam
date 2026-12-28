package com.precisioncam.app.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.precisioncam.app.R
import com.precisioncam.app.media.PhotoEdit
import com.precisioncam.app.media.PhotoImprover
import com.precisioncam.core.processing.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

internal val PhotoStyle.title get() = when (this) {
    PhotoStyle.ORIGINAL -> R.string.style_original; PhotoStyle.AUTO -> R.string.style_auto; PhotoStyle.VIVID -> R.string.style_vivid; PhotoStyle.WARM -> R.string.style_warm
    PhotoStyle.COOL -> R.string.style_cool; PhotoStyle.SOFT -> R.string.style_soft; PhotoStyle.DRAMATIC -> R.string.style_dramatic; PhotoStyle.MONO -> R.string.style_mono
}
private enum class Adjustment(val title: Int, val range: ClosedFloatingPointRange<Float>, val read: (PhotoLook) -> Float, val write: (PhotoLook, Float) -> PhotoLook) {
    LIGHT(R.string.adjust_light, 0f..2f, { it.light }, { look, v -> look.copy(light = v) }),
    EXPOSURE(R.string.adjust_exposure, -1f..1f, { it.exposure }, { look, v -> look.copy(exposure = v) }),
    CONTRAST(R.string.adjust_contrast, -1f..1f, { it.contrast }, { look, v -> look.copy(contrast = v) }),
    HIGHLIGHTS(R.string.adjust_highlights, -1f..1f, { it.highlights }, { look, v -> look.copy(highlights = v) }),
    SHADOWS(R.string.adjust_shadows, -1f..1f, { it.shadows }, { look, v -> look.copy(shadows = v) }),
    CLARITY(R.string.adjust_clarity, -1f..1f, { it.clarity }, { look, v -> look.copy(clarity = v) }),
    VIBRANCE(R.string.adjust_vibrance, -1f..1f, { it.vibrance }, { look, v -> look.copy(vibrance = v) }),
    SATURATION(R.string.adjust_saturation, -1f..1f, { it.saturation }, { look, v -> look.copy(saturation = v) }),
    WARMTH(R.string.adjust_warmth, -1f..1f, { it.warmth }, { look, v -> look.copy(warmth = v) }),
    TINT(R.string.adjust_tint, -1f..1f, { it.tint }, { look, v -> look.copy(tint = v) }),
    DETAIL(R.string.adjust_detail, 0f..2f, { it.detail }, { look, v -> look.copy(detail = v) }),
    NOISE(R.string.adjust_noise, 0f..2f, { it.denoise }, { look, v -> look.copy(denoise = v) }),
    VIGNETTE(R.string.adjust_vignette, -1f..1f, { it.vignette }, { look, v -> look.copy(vignette = v) }),
}
/** The steps of one visit to the editor. What a slider passes on its way is no step; only where it rests is. */
@Stable internal class EditSteps(private val start: PhotoEdit) {
    var now by mutableStateOf(start); private var rest = start; private val past = mutableStateListOf<PhotoEdit>(); private val future = mutableStateListOf<PhotoEdit>()
    val changed get() = now != start; val back get() = past.isNotEmpty(); val again get() = future.isNotEmpty()
    fun settle(next: PhotoEdit = now) { now = next; if (next != rest) { past += rest; if (past.size > 60) past.removeAt(0); future.clear(); rest = next } }
    /** Takes back what turned out to be impossible, as if it had never been asked. */
    fun drop() { if (past.isNotEmpty()) { rest = past.removeAt(past.lastIndex); now = rest } }
    fun undo() { settle(); if (past.isNotEmpty()) { future += rest; rest = past.removeAt(past.lastIndex); now = rest } }
    fun redo() { if (future.isNotEmpty()) { past += rest; rest = future.removeAt(future.lastIndex); now = rest } }
}
internal enum class EditPage(val title: Int, val glyph: CameraGlyph) { LOOK(R.string.editor_look, CameraGlyph.ADJUST), CUT(R.string.editor_cut, CameraGlyph.CROP), WIPE(R.string.editor_wipe, CameraGlyph.ERASER) }
/** [picture] as the engine finished it, and what of the edit it shows. */
private class Finished(val picture: Bitmap, val shape: PictureShape, val wipes: Int)

/** Changes are shown on a small copy by the same engine that then works on the whole file. The photo itself is never changed. */
@Composable internal fun PhotoEditor(uri: Uri, start: PhotoEdit, threads: () -> Int, /** The new version takes the place of the one before. */ replaces: Boolean, save: (PhotoEdit) -> Unit, cancel: () -> Unit) {
    val original = rememberPhoto(uri, PhotoImprover.COPY); val steps = remember(uri) { EditSteps(start) }; val edit = steps.now
    var page by remember(uri) { mutableStateOf(EditPage.LOOK) }; var adjustment by remember(uri) { mutableStateOf(Adjustment.LIGHT) }
    var shown by remember(uri) { mutableStateOf<Finished?>(null) }; var holding by remember(uri) { mutableStateOf(false) }; var word by remember(uri) { mutableStateOf<Int?>(null) }; var erasing by remember(uri) { mutableStateOf(false) }
    val copy by produceState<HeldPixels?>(null, original) { value = original?.let { withContext(Dispatchers.Default) { PhotoImprover.held(it) } } }
    /** The copy without what was erased so far, so that each new stroke only costs itself. */
    var mended by remember(copy) { mutableStateOf<Pair<List<Wipe>, PixelArea>?>(null) }; var portrait by remember(copy) { mutableStateOf<Pair<Any, PortraitRows>?>(null) }
    val shape = if (page == EditPage.LOOK) edit.shape else PictureShape.WHOLE
    LaunchedEffect(copy, edit.look, edit.blur, edit.backdrop, edit.wipes, shape) {
        val held = copy ?: return@LaunchedEffect
        delay(60) // A moving slider asks many times; only where it rests is worth computing.
        val before = mended?.takeIf { (done, _) -> done == edit.wipes.take(done.size) } ?: (emptyList<Wipe>() to held); val stop = { !coroutineContext[Job]!!.isActive }
        try {
            val area = if (before.first.size == edit.wipes.size) before.second else { erasing = true; withContext(Dispatchers.Default) { Eraser.mend(before.second, edit.wipes.drop(before.first.size), stop) } }
            erasing = false; if (before.first.size < edit.wipes.size && area === before.second) { word = R.string.editor_wipe_less; steps.drop(); return@LaunchedEffect }
            mended = edit.wipes to area
            val result = withContext(Dispatchers.Default) {
                val key = edit.wipes to shape.copy(turns = 0, mirrored = false); val cut = ShapedRows(area, shape.inFile(held.width, held.height, 0, false))
                val rows: PixelRows = if (maxOf(cut.width, cut.height) <= PREVIEW) cut else cut.reduced(PREVIEW).let { HeldPixels(it.width, it.height, it.pixels) }
                val behind = if (edit.blur > 0) (portrait?.takeIf { it.first == key }?.second ?: PortraitRows.of(rows, shape.turns * 90, edit.blur))?.let { if (it.strength == edit.blur && it.backdrop == edit.backdrop) it else it.before(edit.backdrop, edit.blur) } else null
                val out = ByteArrayOutputStream(512 * 1024); PhotoEnhancer(threads()).use { it.enhance(behind ?: rows, out, look = edit.look, cancelled = stop) }; ensureActive()
                val plain = out.toByteArray().let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                Triple(key, behind, if (shape.turns == 0 && !shape.mirrored) plain else Bitmap.createBitmap(plain, 0, 0, plain.width, plain.height, Matrix().apply { postRotate(shape.turns * 90f); if (shape.mirrored) postScale(-1f, 1f) }, true))
            }
            if (edit.blur > 0 && result.second == null) { word = R.string.no_person_status; steps.settle(edit.copy(blur = 0f)) } else result.second?.let { portrait = result.first to it }
            shown = Finished(result.third, shape, edit.wipes.size)
        } catch (error: java.util.concurrent.CancellationException) { throw CancellationException(error.message) } catch (_: OutOfMemoryError) { } catch (_: RuntimeException) { } finally { erasing = false }
    }
    LaunchedEffect(edit) { if (word != null && edit != start) { delay(4_000); word = null } }
    BackHandler(onBack = cancel); val compare = stringResource(R.string.editor_compare)
    val stage: @Composable (Modifier) -> Unit = { modifier -> val whole = shown?.takeIf { it.shape == shape }?.picture
        Box(modifier.clipToBounds(), contentAlignment = Alignment.Center) {
            val seen = whole ?: if (shape.whole) original else shown?.picture ?: original
            if (seen == null || original == null) CircularProgressIndicator(color = CamColors.Ink)
            else when (page) {
                EditPage.CUT -> CutStage(whole ?: original, edit.shape, original.width.toFloat(), original.height.toFloat(), steps)
                EditPage.WIPE -> WipeStage(whole ?: original, erasing, steps)
                EditPage.LOOK -> Box(Modifier.fillMaxSize().semantics { contentDescription = compare; role = Role.Image }.pointerInput(uri) { awaitEachGesture { awaitFirstDown(); holding = true; waitForUpOrCancellation(); holding = false } }, contentAlignment = Alignment.Center) {
                    Image((if (holding) original else seen).asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            } } }
    val controls: @Composable ColumnScope.() -> Unit = {
        Text(stringResource(word ?: when (page) { EditPage.LOOK -> R.string.editor_hint; EditPage.CUT -> R.string.editor_cut_hint; EditPage.WIPE -> R.string.editor_wipe_hint }), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), color = if (word != null) CamColors.Amber else CamColors.Secondary, fontSize = 12.sp, lineHeight = 16.sp)
        when (page) { EditPage.LOOK -> LookControls(steps, adjustment) { adjustment = it }; EditPage.CUT -> CutControls(steps, original, copy) { word = it }; EditPage.WIPE -> WipeControls() }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp).clip(CircleShape).background(CamColors.Elevated)) { for (one in EditPage.entries) { val on = one == page; val name = stringResource(one.title)
            Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape).background(if (on) CamColors.Container else Color.Transparent).selectable(on, role = Role.Tab) { page = one; word = null }.semantics { contentDescription = name }, Arrangement.Center, Alignment.CenterVertically) { CamIcon(one.glyph, Modifier.size(20.dp), if (on) CamColors.Gold else CamColors.Ink)
                Text(name, Modifier.padding(start = 6.dp).clearAndSetSemantics { }, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = if (on) CamColors.Gold else CamColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis) } } }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = cancel) { Text(stringResource(R.string.editor_cancel)) }
            GalleryAction(stringResource(if (replaces) R.string.save_name else R.string.editor_save), original != null && !erasing, Modifier.weight(1f)) { save(steps.now) }
        }
    }
    val header: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp).heightIn(min = 56.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Text(stringResource(R.string.gallery_edit), Modifier.weight(1f).semantics { heading() }, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            CamIconButton(stringResource(R.string.editor_undo), CameraGlyph.UNDO, enabled = steps.back, color = if (steps.back) CamColors.Ink else CamColors.Muted) { steps.undo() }; CamIconButton(stringResource(R.string.editor_redo), CameraGlyph.REDO, enabled = steps.again, color = if (steps.again) CamColors.Ink else CamColors.Muted) { steps.redo() }
            TextButton(onClick = { steps.settle(PhotoEdit(if (start.style == PhotoStyle.ORIGINAL) start.look else PhotoLook.AUTOMATIC, if (start.style == PhotoStyle.ORIGINAL) start.style else PhotoStyle.AUTO)) }) { Text(stringResource(R.string.editor_reset)) }
        } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxHeight < 480.dp && maxWidth > maxHeight) Row(Modifier.fillMaxSize()) { stage(Modifier.weight(1f).fillMaxHeight()); Column(Modifier.width(360.dp).fillMaxHeight().verticalScroll(rememberScrollState())) { header(); controls() } }
        else Column(Modifier.fillMaxSize()) { header(); stage(Modifier.weight(1f).fillMaxWidth()); controls() }
    }
}
/** Long side of what the engine finishes while something is being changed. */ private const val PREVIEW = 1024

@Composable private fun LookControls(steps: EditSteps, adjustment: Adjustment, choose: (Adjustment) -> Unit) {
    val edit = steps.now
    LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp)) {
        items(PhotoStyle.entries) { value -> EditorChip(stringResource(value.title), edit.style == value) { steps.settle(edit.copy(style = value, look = value.look)) } }
        // What stands behind the people, one at a time; the same chip takes it away again.
        items(Backdrop.entries) { value -> val on = edit.blur > 0 && edit.backdrop == value; EditorChip(stringResource(when (value) { Backdrop.BLUR -> R.string.editor_background; Backdrop.GREY -> R.string.editor_grey; Backdrop.STUDIO -> R.string.editor_studio }), on) { steps.settle(edit.copy(blur = if (on) 0f else if (edit.blur > 0) edit.blur else PortraitRows.USUAL, backdrop = value)) } }
    }
    HorizontalDivider(Modifier.padding(vertical = 2.dp), color = CamColors.Hairline)
    LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp)) { items(Adjustment.entries) { value -> EditorChip(stringResource(value.title), adjustment == value) { choose(value) } } }
    if (edit.blur > 0 && edit.backdrop == Backdrop.BLUR) { val title = stringResource(R.string.editor_blur)
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, fontSize = 13.sp, color = CamColors.Secondary)
            Slider(edit.blur, { steps.now = steps.now.copy(blur = (it * 20).roundToInt() / 20f) }, Modifier.weight(1f).semantics { contentDescription = title }, valueRange = 0.2f..2.1f, onValueChangeFinished = { steps.settle() })
            // The way photographers know it: a small number is a wide lens and a soft background.
            Text(stringResource(R.string.editor_aperture, "%.1f".format(java.util.Locale.ROOT, PortraitRows.aperture(edit.blur))), Modifier.widthIn(min = 48.dp), style = CamTelemetry.copy(fontSize = 13.sp), color = CamColors.Gold)
        } }
    val value = adjustment.read(edit.look); ValueSlider(stringResource(adjustment.title), value, adjustment.range, "${(value * 100).roundToInt()}", { next -> steps.now = steps.now.let { it.copy(look = adjustment.write(it.look, (next * 50).roundToInt() / 50f), style = null) } }) { steps.settle() }
}
@Composable internal fun EditorChip(label: String, active: Boolean, enabled: Boolean = true, action: () -> Unit) {
    Box(Modifier.heightIn(min = 48.dp).selectable(active, enabled = enabled, role = Role.RadioButton, onClick = action).padding(horizontal = 3.dp), contentAlignment = Alignment.Center) {
        Text(label, Modifier.background(if (active) CamColors.Gold else CamColors.Elevated, CircleShape).padding(horizontal = 13.dp, vertical = 7.dp),
            color = if (active) CamColors.Void else if (enabled) CamColors.Ink else CamColors.Muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}
/** A slider with its value beside it. */
@Composable internal fun ValueSlider(name: String, value: Float, range: ClosedFloatingPointRange<Float>, reading: String, change: (Float) -> Unit, rest: () -> Unit = {}) =
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Slider(value, change, Modifier.weight(1f).semantics { contentDescription = name }, valueRange = range, onValueChangeFinished = rest)
        Text(reading, Modifier.widthIn(min = 40.dp), style = CamTelemetry.copy(fontSize = 13.sp), color = CamColors.Gold)
    }
