package com.precisioncam.app.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.precisioncam.app.R
import com.precisioncam.core.processing.Backdrop
import com.precisioncam.core.processing.PhotoEnhancer
import com.precisioncam.core.processing.PhotoLook
import com.precisioncam.core.processing.PhotoStyle
import com.precisioncam.core.processing.PixelRows
import com.precisioncam.core.processing.PortraitRows
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

private val PhotoStyle.title get() = when (this) {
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
private class BitmapRows(bitmap: Bitmap) : PixelRows {
    override val width = bitmap.width / 2 * 2; override val height = bitmap.height / 2 * 2
    private val pixels = IntArray(width * height).also { bitmap.getPixels(it, 0, width, 0, 0, width, height) }
    override fun read(top: Int, rows: Int, into: IntArray) { pixels.copyInto(into, 0, top * width, (top + rows) * width) }
}

/** Changes are shown on a small copy by the same engine that then works on the whole file. The photo itself is never changed. */
@Composable internal fun PhotoEditor(uri: Uri, threads: () -> Int, save: (PhotoLook, Float, Backdrop) -> Unit, cancel: () -> Unit) {
    val original = rememberPhoto(uri, 1024)
    var look by remember(uri) { mutableStateOf(PhotoLook.AUTOMATIC) }
    var style by remember(uri) { mutableStateOf<PhotoStyle?>(PhotoStyle.AUTO) }
    var blurred by remember(uri) { mutableStateOf(false) }
    var blur by remember(uri) { mutableFloatStateOf(PortraitRows.USUAL) }
    var backdrop by remember(uri) { mutableStateOf(Backdrop.BLUR) }
    var nobody by remember(uri) { mutableStateOf(false) }
    var adjustment by remember(uri) { mutableStateOf(Adjustment.LIGHT) }
    var shown by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var holding by remember(uri) { mutableStateOf(false) }
    val source = remember(original) { original?.let(::BitmapRows) }
    var portrait by remember(source) { mutableStateOf<PortraitRows?>(null) }
    LaunchedEffect(source, look, blurred, blur, backdrop) {
        val rows = source ?: return@LaunchedEffect
        delay(60) // A moving slider asks many times; only where it rests is worth computing.
        val result = withContext(Dispatchers.Default) {
            try {
                val behind = if (blurred) (portrait ?: PortraitRows.of(rows, 0, blur))?.let { if (it.strength == blur && it.backdrop == backdrop) it else it.before(backdrop, blur) } else null
                val out = ByteArrayOutputStream(512 * 1024)
                PhotoEnhancer(threads()).use { it.enhance(behind ?: rows, out, look = look, cancelled = { !coroutineContext[kotlinx.coroutines.Job]!!.isActive }) }
                ensureActive()
                behind to out.toByteArray().let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            } catch (error: java.util.concurrent.CancellationException) { throw CancellationException(error.message) } catch (_: OutOfMemoryError) { null } catch (_: RuntimeException) { null }
        } ?: return@LaunchedEffect
        if (blurred && result.first == null) { blurred = false; nobody = true } else portrait = result.first ?: portrait
        shown = result.second
    }
    BackHandler(onBack = cancel)
    val compare = stringResource(R.string.editor_compare)
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp).heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.gallery_edit), Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            TextButton(onClick = { look = PhotoLook.AUTOMATIC; style = PhotoStyle.AUTO; blurred = false; backdrop = Backdrop.BLUR; blur = PortraitRows.USUAL; nobody = false }) { Text(stringResource(R.string.editor_reset)) }
        }
        Box(Modifier.weight(1f).fillMaxWidth().semantics { contentDescription = compare; role = Role.Image }
            .pointerInput(uri) { awaitEachGesture { awaitFirstDown(); holding = true; waitForUpOrCancellation(); holding = false } }, contentAlignment = Alignment.Center) {
            val picture = if (holding) original else shown ?: original
            if (picture == null) CircularProgressIndicator(color = CamColors.Ink)
            else Image(picture.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
        Text(stringResource(if (nobody) R.string.no_person_status else R.string.editor_hint), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            color = if (nobody) CamColors.Amber else CamColors.Secondary, fontSize = 12.sp)
        LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp)) {
            items(PhotoStyle.entries) { value -> EditorChip(stringResource(value.title), style == value) { style = value; look = value.look } }
            // What stands behind the people, one at a time; the same chip takes it away again.
            items(Backdrop.entries) { value -> val on = blurred && backdrop == value; EditorChip(stringResource(when (value) { Backdrop.BLUR -> R.string.editor_background; Backdrop.GREY -> R.string.editor_grey; Backdrop.STUDIO -> R.string.editor_studio }), on) { nobody = false; blurred = !on; backdrop = value } }
        }
        HorizontalDivider(Modifier.padding(vertical = 2.dp), color = CamColors.Hairline)
        LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp)) {
            items(Adjustment.entries) { value -> EditorChip(stringResource(value.title), adjustment == value) { adjustment = value } }
        }
        if (blurred && backdrop == Backdrop.BLUR) {
            val title = stringResource(R.string.editor_blur)
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, fontSize = 13.sp, color = CamColors.Secondary)
                Slider(blur, { blur = (it * 20).roundToInt() / 20f }, Modifier.weight(1f).semantics { contentDescription = title }, valueRange = 0.2f..2.1f)
                // The way photographers know it: a small number is a wide lens and a soft background.
                Text(stringResource(R.string.editor_aperture, "%.1f".format(java.util.Locale.ROOT, PortraitRows.aperture(blur))), Modifier.widthIn(min = 48.dp), style = CamTelemetry.copy(fontSize = 13.sp), color = CamColors.Gold)
            }
        }
        val name = stringResource(adjustment.title); val value = adjustment.read(look)
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Slider(value, { look = adjustment.write(look, (it * 50).roundToInt() / 50f); style = null }, Modifier.weight(1f).semantics { contentDescription = name }, valueRange = adjustment.range)
            Text("${(value * 100).roundToInt()}", Modifier.widthIn(min = 40.dp), style = CamTelemetry.copy(fontSize = 13.sp), color = CamColors.Gold)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = cancel) { Text(stringResource(R.string.editor_cancel)) }
            GalleryAction(stringResource(R.string.editor_save), source != null, Modifier.weight(1f)) { save(look, if (blurred) blur else 0f, backdrop) }
        }
    }
}
@Composable internal fun EditorChip(label: String, active: Boolean, enabled: Boolean = true, action: () -> Unit) {
    Box(Modifier.heightIn(min = 48.dp).selectable(active, enabled = enabled, role = Role.RadioButton, onClick = action).padding(horizontal = 3.dp), contentAlignment = Alignment.Center) {
        Text(label, Modifier.background(if (active) CamColors.Gold else CamColors.Elevated, CircleShape).padding(horizontal = 13.dp, vertical = 7.dp),
            color = if (active) CamColors.Void else if (enabled) CamColors.Ink else CamColors.Muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}
