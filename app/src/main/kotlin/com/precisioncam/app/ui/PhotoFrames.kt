package com.precisioncam.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.precisioncam.app.R
import com.precisioncam.core.processing.HeldPixels
import com.precisioncam.core.processing.PictureShape
import com.precisioncam.core.processing.Upright
import com.precisioncam.core.processing.Wipe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Turns [p] clockwise on the screen. */
private fun turned(p: Offset, degrees: Float): Offset { val a = degrees * PI / 180; val c = cos(a).toFloat(); val s = sin(a).toFloat(); return Offset(c * p.x - s * p.y, s * p.x + c * p.y) }
/** The frame of [shape] on the screen, from the middle of the photo and in its pixels as it is seen now. */
private fun frame(shape: PictureShape, w: Float, h: Float): Rect { val middle = turned(Offset((shape.x - 0.5f) * w, (shape.y - 0.5f) * h), shape.turns * 90 + shape.degrees).let { if (shape.mirrored) Offset(-it.x, it.y) else it }
    val fw = shape.width * w; val fh = shape.height * h; val lying = shape.turns % 2 == 1; val size = if (lying) Size(fh, fw) else Size(fw, fh); return Rect(middle - Offset(size.width / 2, size.height / 2), size) }
private fun PictureShape.with(frame: Rect, w: Float, h: Float): PictureShape { val middle = turned(frame.center.let { if (mirrored) Offset(-it.x, it.y) else it }, -(turns * 90 + degrees)); val lying = turns % 2 == 1
    return copy(x = (middle.x / w + 0.5f).coerceIn(0f, 1f), y = (middle.y / h + 0.5f).coerceIn(0f, 1f), width = ((if (lying) frame.height else frame.width) / w).coerceIn(0.001f, 2f), height = ((if (lying) frame.width else frame.height) / h).coerceIn(0.001f, 2f)) }
/** As much of the way from one frame to another as stays inside the photo. */
private fun PictureShape.towards(from: Rect, to: Rect, w: Float, h: Float): Rect { fun ok(r: Rect) = with(r, w, h).let { it.fitted(w * 1.0005f, h * 1.0005f).width >= it.width * 0.9995f }
    if (ok(to)) return to
    fun at(t: Float) = Rect(from.left + (to.left - from.left) * t, from.top + (to.top - from.top) * t, from.right + (to.right - from.right) * t, from.bottom + (to.bottom - from.bottom) * t)
    var low = 0f; var high = 1f
    repeat(14) { val t = (low + high) / 2; if (ok(at(t))) low = t else high = t }; return at(low) }

/** The formats a photo can be cut to, width by height as it is seen. Null is free, 0 the photo's own. */
private val FORMATS = listOf(null, 0f, 1f, 4 / 5f, 3 / 4f, 4 / 3f, 16 / 9f, 9 / 16f)
/** The format that is held, so that the stage and the chips below it agree. */
internal val EditSteps.format get() = formats.getOrPut(this) { mutableStateOf(null) }
private val formats = java.util.WeakHashMap<EditSteps, MutableState<Float?>>()

/** The whole photo, turned as it was asked, with the frame that will be left. Corners and sides change it, its middle moves it. */
@Composable internal fun CutStage(picture: Bitmap, shape: PictureShape, w: Float, h: Float, steps: EditSteps) {
    val image = remember(picture) { picture.asImageBitmap() }; val label = stringResource(R.string.editor_frame); val format by steps.format
    Canvas(Modifier.fillMaxSize().semantics { contentDescription = label; role = Role.Image }.pointerInput(w, h) { awaitEachGesture {
        val down = awaitFirstDown(); val now = steps.now.shape; val lying = now.turns % 2 == 1; val k = scale(size.width.toFloat(), size.height.toFloat(), if (lying) h else w, if (lying) w else h, 28.dp.toPx())
        val start = frame(now, w, h); val at = (down.position - Offset(size.width / 2f, size.height / 2f)) / k; val near = 30.dp.toPx() / k; val least = 56.dp.toPx() / k
        val left = abs(at.x - start.left) < near; val right = !left && abs(at.x - start.right) < near; val upper = abs(at.y - start.top) < near; val lower = !upper && abs(at.y - start.bottom) < near
        val inX = at.x > start.left - near && at.x < start.right + near; val inY = at.y > start.top - near && at.y < start.bottom + near; if (!inX || !inY) return@awaitEachGesture
        var held = start; var wanted = start; val ratio = (if (format == 0f) (if (lying) h / w else w / h) else format)
        down.consume()
        while (true) { val event = awaitPointerEvent(); val finger = event.changes.firstOrNull { it.id == down.id } ?: break; if (!finger.pressed) break; val by = (finger.position - finger.previousPosition) / k; finger.consume()
            if (!left && !right && !upper && !lower) { wanted = held.translate(by); held = now.towards(held, held.translate(by.x, 0f), w, h).let { now.towards(it, it.translate(0f, by.y), w, h) } }
            else { wanted = Rect(if (left) min(wanted.left + by.x, held.right - least) else wanted.left, if (upper) min(wanted.top + by.y, held.bottom - least) else wanted.top, if (right) max(wanted.right + by.x, held.left + least) else wanted.right, if (lower) max(wanted.bottom + by.y, held.top + least) else wanted.bottom)
                if (ratio == null) held = now.towards(held, Rect(wanted.left, held.top, wanted.right, held.bottom), w, h).let { now.towards(it, Rect(it.left, wanted.top, it.right, wanted.bottom), w, h) }
                else { // The side that was moved decides, and the opposite corner or side stays.
                    val wide = if (left || right) wanted.width.let { if (upper || lower) max(it, wanted.height * ratio) else it } else wanted.height * ratio; val tall = wide / ratio
                    val x = if (left) held.right - wide else if (right) held.left else held.center.x - wide / 2; val y = if (upper) held.bottom - tall else if (lower) held.top else held.center.y - tall / 2; held = now.towards(held, Rect(x, y, x + wide, y + tall), w, h) } }
            steps.now = steps.now.copy(shape = now.with(held, w, h)) }
        steps.settle()
    } }) {
        val lying = shape.turns % 2 == 1; val k = scale(size.width, size.height, if (lying) h else w, if (lying) w else h, 28.dp.toPx())
        withTransform({ translate(size.width / 2, size.height / 2); scale(if (shape.mirrored) -1f else 1f, 1f, Offset.Zero); rotate(shape.turns * 90 + shape.degrees, Offset.Zero) }) { drawImage(image, dstOffset = IntOffset((-w * k / 2).roundToInt(), (-h * k / 2).roundToInt()), dstSize = IntSize((w * k).roundToInt(), (h * k).roundToInt())) }
        val f = frame(shape, w, h).let { Rect(it.left * k + size.width / 2, it.top * k + size.height / 2, it.right * k + size.width / 2, it.bottom * k + size.height / 2) }
        clipRect(f.left, f.top, f.right, f.bottom, ClipOp.Difference) { drawRect(CamColors.Base.copy(alpha = 0.72f)) }
        for (i in 1..2) { val x = f.left + f.width * i / 3; val y = f.top + f.height * i / 3; drawLine(CamColors.Ink.copy(alpha = 0.4f), Offset(x, f.top), Offset(x, f.bottom), 1.dp.toPx()); drawLine(CamColors.Ink.copy(alpha = 0.4f), Offset(f.left, y), Offset(f.right, y), 1.dp.toPx()) }
        drawRect(CamColors.Ink, f.topLeft, f.size, style = Stroke(1.5.dp.toPx())); val arm = min(22.dp.toPx(), min(f.width, f.height) / 3); val thick = 4.dp.toPx()
        for (x in listOf(f.left, f.right)) for (y in listOf(f.top, f.bottom)) { val dx = if (x == f.left) arm else -arm; val dy = if (y == f.top) arm else -arm; drawLine(CamColors.Ink, Offset(x, y), Offset(x + dx, y), thick, StrokeCap.Round); drawLine(CamColors.Ink, Offset(x, y), Offset(x, y + dy), thick, StrokeCap.Round) }
    }
}
private fun scale(width: Float, height: Float, w: Float, h: Float, margin: Float) = min((width - 2 * margin) / w, (height - 2 * margin) / h).coerceAtLeast(0.001f)

@Composable internal fun CutControls(steps: EditSteps, picture: Bitmap?, copy: HeldPixels?, say: (Int?) -> Unit) {
    val shape = steps.now.shape; val w = picture?.width?.toFloat() ?: 4f; val h = picture?.height?.toFloat() ?: 3f; var format by steps.format; val scope = rememberCoroutineScope(); val locale = LocalLocale.current.platformLocale
    fun ratio(now: PictureShape) = when (val f = format) { null -> frame(now, w, h).let { it.width / it.height }; 0f -> null; else -> f }
    /** A frame that filled the photo goes on filling it at every angle; one that somebody chose only shrinks as far as it must. */
    fun level(degrees: Float): PictureShape { val now = steps.now.shape; val whole = PictureShape.of(ratio(now), now, w, h).width <= now.width * 1.01f; val next = now.copy(degrees = degrees); return if (whole) PictureShape.of(ratio(now), next, w, h) else next.fitted(w, h) }
    LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp)) { items(FORMATS) { value -> EditorChip(when (value) { null -> stringResource(R.string.editor_free); 0f -> stringResource(R.string.style_original); 1f -> "1:1"; 4 / 5f -> "4:5"; 3 / 4f -> "3:4"; 4 / 3f -> "4:3"; 16 / 9f -> "16:9"; else -> "9:16" }, format == value) {
        format = value; if (value != null) steps.settle(steps.now.copy(shape = PictureShape.of(if (value == 0f) null else value, steps.now.shape, w, h))) } } }
    val name = stringResource(R.string.editor_straighten); val sign = if (shape.mirrored) -1 else 1
    ValueSlider(name, shape.degrees * sign, -PictureShape.MOST..PictureShape.MOST, String.format(locale, "%.1f°", shape.degrees * sign), { v -> val to = (v * 5).roundToInt() / 5f; steps.now = steps.now.copy(shape = level(if (abs(to) < 0.4f) 0f else to * sign)) }) { steps.settle() }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), Arrangement.SpaceEvenly) { val part = Modifier.weight(1f)
        ViewerAction(stringResource(R.string.editor_turn), CameraGlyph.TURN, part) { format = format?.let { if (it > 0f) 1 / it else it }?.let { f -> FORMATS.firstOrNull { it != null && abs(it - f) < 0.001f } }; steps.settle(steps.now.copy(shape = steps.now.shape.turned())) }
        ViewerAction(stringResource(R.string.editor_mirror), CameraGlyph.MIRROR, part) { steps.settle(steps.now.copy(shape = steps.now.shape.mirrored())) }
        ViewerAction(stringResource(R.string.editor_level), CameraGlyph.LEVEL, part, copy != null) { scope.launch { val found = withContext(Dispatchers.Default) { copy?.let { Upright.find(it.reduced(640)) } }
            if (found == null) say(R.string.editor_level_none) else { say(null); steps.settle(steps.now.copy(shape = level(found))) } } }
    }
}

/** How thick the finger draws, as a part of the stage's shorter side. */
private var brush by mutableFloatStateOf(0.05f)
/** The photo under a finger that erases. Two fingers bring it closer. */
@Composable internal fun WipeStage(picture: Bitmap, busy: Boolean, steps: EditSteps) {
    val image = remember(picture) { picture.asImageBitmap() }; val label = stringResource(R.string.editor_wipe_stage); var zoom by remember { mutableFloatStateOf(1f) }; var shift by remember { mutableStateOf(Offset.Zero) }; val drawn = remember { mutableStateListOf<Offset>() }; val working by rememberUpdatedState(busy)
    // The last stroke stays visible until the photo without it is there.
    LaunchedEffect(busy) { if (!busy) drawn.clear() }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = label; role = Role.Image }.pointerInput(picture.width, picture.height) { awaitEachGesture {
            val down = awaitFirstDown(); if (working) return@awaitEachGesture; down.consume(); var moving = false; drawn.clear(); val centre = Offset(size.width / 2f, size.height / 2f); val k = min(size.width / picture.width.toFloat(), size.height / picture.height.toFloat())
            /** From the finger to the photo, in screen pixels of the unenlarged photo from its middle. */
            fun place(at: Offset) = (at - centre - shift) / zoom
            drawn += place(down.position); val radius = brush * min(size.width, size.height) / zoom
            while (true) { val event = awaitPointerEvent(); if (event.changes.count { it.pressed } > 1) { moving = true; drawn.clear() }
                if (moving && event.changes.count { it.pressed } > 1) { val by = event.calculateZoom(); val next = (zoom * by).coerceIn(1f, 8f); val centroid = event.calculateCentroid(false).let { if (it == Offset.Unspecified) centre else it } - centre; shift = centroid - (centroid - shift) * (next / zoom) + event.calculatePan(); zoom = next
                    val mx = size.width * (zoom - 1) / 2; val my = size.height * (zoom - 1) / 2; shift = Offset(shift.x.coerceIn(-mx, mx), shift.y.coerceIn(-my, my)) }
                else if (!moving) event.changes.firstOrNull { it.id == down.id }?.let { val to = place(it.position); if (it.pressed && (to - drawn.last()).getDistance() > radius / 4 && drawn.size < 400) drawn += to }
                event.changes.forEach { it.consume() }; if (event.changes.none { it.pressed }) break }
            val w = picture.width * k; val h = picture.height * k
            if (!moving && drawn.any { abs(it.x) < w / 2 + radius && abs(it.y) < h / 2 + radius }) steps.settle(steps.now.copy(wipes = steps.now.wipes + Wipe((radius / max(w, h)).coerceIn(0.002f, 0.25f), drawn.map { (it.x / w + 0.5f) to (it.y / h + 0.5f) }))) else drawn.clear()
        } }) {
            val k = min(size.width / picture.width, size.height / picture.height)
            withTransform({ translate(size.width / 2 + shift.x, size.height / 2 + shift.y); scale(zoom, zoom, Offset.Zero) }) { val w = picture.width * k; val h = picture.height * k
                drawImage(image, dstOffset = IntOffset((-w / 2).roundToInt(), (-h / 2).roundToInt()), dstSize = IntSize(w.roundToInt(), h.roundToInt()))
                if (drawn.isNotEmpty()) { val path = Path().apply { moveTo(drawn[0].x, drawn[0].y); lineTo(drawn[0].x + 0.1f, drawn[0].y); for (p in drawn.drop(1)) lineTo(p.x, p.y) }; drawPath(path, CamColors.Gold.copy(alpha = 0.55f), style = Stroke(2 * brush * min(size.width, size.height) / zoom, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
        }
        if (busy) CircularProgressIndicator(color = CamColors.Ink)
    }
}
@Composable internal fun WipeControls() { val name = stringResource(R.string.editor_brush)
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Text(name, fontSize = 13.sp, color = CamColors.Secondary); Slider(brush, { brush = it }, Modifier.weight(1f).semantics { contentDescription = name }, valueRange = 0.015f..0.14f)
        Canvas(Modifier.size(40.dp)) { drawCircle(CamColors.Gold, 3.dp.toPx() + 17.dp.toPx() * (brush - 0.015f) / 0.125f) } } }
