package com.precisioncam.app.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.precisioncam.app.R

enum class CameraGlyph { SWITCH, GALLERY, FLASH, FLASH_AUTO, FLASH_OFF, CHEVRON, ARCHIVE, INFO, SUN, CLOSE, PAUSE, PLAY, TORCH, TIMER, SHARE, ADJUST, GRID, TRASH, SPARK, COMPARE,
    BACK, CHECK, SELECT, FILTER, ALBUMS, CAMERA, HEART, HEART_FULL, PERSON, MOON, FLOWER, PAGE, WIDE, SLOW, SEARCH, MORE, PLUS, FILM, COLLAGE, PEOPLE, RESTORE, MINUS, MIC, MIC_OFF, STEADY, STEADY_OFF, MIRROR, FLAG, NEXT, CROP, ERASER, UNDO, REDO, TURN, LEVEL, LOCK, DISK, CUT, BARS, STRIPES, FOCUS, CODE, PLACE }

/** Degrees by which icons turn so that they stand upright however the phone is held. */
val LocalTilt = staticCompositionLocalOf { 0 }
/** Turns the shortest way, and only what is drawn: the place that is touched stays. */
@Composable fun Modifier.upright(): Modifier {
    val tilt = LocalTilt.current; val angle = remember { Animatable(tilt.toFloat()) }
    LaunchedEffect(tilt) { val way = Math.floorMod(Math.round(tilt - angle.value) + 180, 360) - 180; if (way != 0) angle.animateTo(angle.value + way, tween(240)) }
    // Turned while it is drawn. A layer of its own would count as something to read out, and would take the name of the button around it.
    return drawWithContent { rotate(angle.value) { this@drawWithContent.drawContent() } }
}

/** Small vector strokes, no icon font or bitmap assets. Labels live on the accessible parent. */
@Composable fun CamIcon(glyph: CameraGlyph, modifier: Modifier = Modifier, color: Color = CamColors.Ink) {
    Canvas(modifier.size(24.dp)) {
        val unit = size.minDimension / 24
        fun point(x: Float, y: Float) = Offset(x * unit, y * unit)
        fun line(x: Float, y: Float, x2: Float, y2: Float) = drawLine(color, point(x, y), point(x2, y2), 1.8f * unit, androidx.compose.ui.graphics.StrokeCap.Round)
        when (glyph) {
            CameraGlyph.SWITCH -> {
                drawArc(color, 205f, 140f, false, point(4f, 4f), Size(16 * unit, 16 * unit), style = Stroke(1.8f * unit))
                drawArc(color, 25f, 140f, false, point(4f, 4f), Size(16 * unit, 16 * unit), style = Stroke(1.8f * unit))
                line(19f, 4f, 19f, 9f); line(19f, 9f, 14f, 9f)
                line(5f, 20f, 5f, 15f); line(5f, 15f, 10f, 15f)
            }
            CameraGlyph.GALLERY -> {
                drawRoundRect(color, point(3f, 3f), Size(18 * unit, 18 * unit), androidx.compose.ui.geometry.CornerRadius(3 * unit), style = Stroke(1.8f * unit))
                line(4f, 18f, 10f, 11f); line(10f, 11f, 16f, 18f); line(14f, 15f, 18f, 11f); line(18f, 11f, 21f, 15f)
                drawCircle(color, 1.5f * unit, point(8f, 8f))
            }
            CameraGlyph.FLASH, CameraGlyph.FLASH_AUTO, CameraGlyph.FLASH_OFF -> {
                val path = Path().apply { moveTo(14 * unit, 2 * unit); lineTo(5 * unit, 14 * unit); lineTo(11 * unit, 14 * unit); lineTo(10 * unit, 22 * unit); lineTo(19 * unit, 10 * unit); lineTo(13 * unit, 10 * unit); close() }
                drawPath(path, color, style = if (glyph == CameraGlyph.FLASH_OFF) Stroke(1.6f * unit) else androidx.compose.ui.graphics.drawscope.Fill)
                if (glyph == CameraGlyph.FLASH_OFF) line(3f, 3f, 21f, 21f)
                if (glyph == CameraGlyph.FLASH_AUTO) { line(16f, 23f, 19f, 15f); line(19f, 15f, 22f, 23f); line(17f, 20f, 21f, 20f) }
            }
            CameraGlyph.MIC, CameraGlyph.MIC_OFF -> { drawRoundRect(color, point(9f, 2.5f), Size(6 * unit, 11.5f * unit), androidx.compose.ui.geometry.CornerRadius(3 * unit), style = Stroke(1.8f * unit))
                drawArc(color, 0f, 180f, false, point(5.5f, 5f), Size(13 * unit, 12.5f * unit), style = Stroke(1.8f * unit, cap = androidx.compose.ui.graphics.StrokeCap.Round)); line(12f, 17.5f, 12f, 21.5f)
                if (glyph == CameraGlyph.MIC_OFF) line(3.5f, 3f, 20.5f, 21f) }
            // Somebody on the run, whose video stays calm.
            CameraGlyph.STEADY, CameraGlyph.STEADY_OFF -> { drawCircle(color, 2.1f * unit, point(15.5f, 4f)); for ((x, y, x2, y2) in RUNNER) line(x, y, x2, y2)
                if (glyph == CameraGlyph.STEADY_OFF) line(3f, 3f, 21f, 21f) }
            CameraGlyph.MIRROR -> { line(12f, 3f, 12f, 21f); for (side in listOf(-1, 1)) drawPath(Path().apply { moveTo((12 + side * 3.5f) * unit, 7 * unit); lineTo((12 + side * 9.5f) * unit, 18 * unit); lineTo((12 + side * 3.5f) * unit, 18 * unit); close() }, color, style = if (side < 0) Stroke(1.8f * unit) else androidx.compose.ui.graphics.drawscope.Fill) }
            CameraGlyph.FLAG -> { drawRoundRect(color, point(3f, 4f), Size(18 * unit, 13 * unit), androidx.compose.ui.geometry.CornerRadius(3 * unit), style = Stroke(1.8f * unit)); line(8f, 17f, 8f, 21f); line(8f, 21f, 12f, 17f); line(7.5f, 10.5f, 16.5f, 10.5f) }
            CameraGlyph.NEXT -> { line(9f, 5f, 16f, 12f); line(16f, 12f, 9f, 19f) }
            CameraGlyph.CHEVRON -> { line(6f, 9f, 12f, 15f); line(12f, 15f, 18f, 9f) }
            CameraGlyph.ARCHIVE -> { line(3f, 5f, 21f, 5f); line(4f, 5f, 4f, 20f); line(4f, 20f, 20f, 20f); line(20f, 20f, 20f, 5f); line(9f, 10f, 15f, 10f) }
            CameraGlyph.INFO -> { drawCircle(color, 9 * unit, style = Stroke(1.8f * unit)); line(12f, 10f, 12f, 17f); drawCircle(color, unit, point(12f, 7f)) }
            CameraGlyph.SUN -> {
                drawCircle(color, 4 * unit, style = Stroke(1.6f * unit))
                for (i in 0..7) { val angle = i * Math.PI / 4; drawLine(color, center + Offset(kotlin.math.cos(angle).toFloat(), kotlin.math.sin(angle).toFloat()) * (7 * unit), center + Offset(kotlin.math.cos(angle).toFloat(), kotlin.math.sin(angle).toFloat()) * (10 * unit), 1.5f * unit) }
            }
            CameraGlyph.TORCH -> {
                line(7f, 3f, 17f, 3f); line(7f, 3f, 7f, 7f); line(17f, 3f, 17f, 7f); line(7f, 7f, 17f, 7f)
                line(7f, 7f, 10f, 11f); line(17f, 7f, 14f, 11f); line(10f, 11f, 10f, 21f); line(14f, 11f, 14f, 21f); line(10f, 21f, 14f, 21f)
                line(12f, 13f, 12f, 16f)
            }
            CameraGlyph.TIMER -> { drawCircle(color, 8 * unit, point(12f, 14f), style = Stroke(1.8f * unit)); line(9f, 2f, 15f, 2f); line(12f, 14f, 12f, 9f); line(12f, 14f, 15f, 14f) }
            CameraGlyph.SHARE -> { line(12f, 3f, 12f, 15f); line(8f, 7f, 12f, 3f); line(12f, 3f, 16f, 7f); line(6f, 11f, 6f, 20f); line(6f, 20f, 18f, 20f); line(18f, 20f, 18f, 11f) }
            CameraGlyph.ADJUST -> { for ((y, knob) in listOf(6f to 15f, 12f to 8f, 18f to 13f)) { line(4f, y, 20f, y); drawCircle(color, 2.6f * unit, point(knob, y)) } }
            CameraGlyph.GRID -> for (x in listOf(4f, 13.5f)) for (y in listOf(4f, 13.5f)) drawRoundRect(color, point(x, y), Size(6.5f * unit, 6.5f * unit), androidx.compose.ui.geometry.CornerRadius(1.5f * unit), style = Stroke(1.8f * unit))
            CameraGlyph.TRASH -> { line(4f, 6.5f, 20f, 6.5f); line(9f, 6f, 9.5f, 3.5f); line(9.5f, 3.5f, 14.5f, 3.5f); line(14.5f, 3.5f, 15f, 6f); line(6f, 7f, 7f, 20.5f); line(7f, 20.5f, 17f, 20.5f); line(17f, 20.5f, 18f, 7f); line(10f, 10.5f, 10.3f, 17f); line(14f, 10.5f, 13.7f, 17f) }
            CameraGlyph.SPARK -> for ((x, y, r) in listOf(Triple(10f, 13f, 8.5f), Triple(18.5f, 5.5f, 4f))) { val s = Path().apply { moveTo(x * unit, (y - r) * unit); for ((dx, dy) in listOf(r to 0f, 0f to r, -r to 0f, 0f to -r)) quadraticTo(x * unit, y * unit, (x + dx) * unit, (y + dy) * unit); close() }; drawPath(s, color, style = if (r > 5) Stroke(1.6f * unit) else androidx.compose.ui.graphics.drawscope.Fill) }
            CameraGlyph.COMPARE -> { drawRoundRect(color, point(3f, 5f), Size(18 * unit, 14 * unit), androidx.compose.ui.geometry.CornerRadius(2.5f * unit), style = Stroke(1.8f * unit)); line(12f, 2.5f, 12f, 21.5f); drawRect(color.copy(alpha = color.alpha * 0.45f), point(4f, 6f), Size(8 * unit, 12 * unit)) }
            CameraGlyph.BACK -> { line(15f, 5f, 8f, 12f); line(8f, 12f, 15f, 19f) }
            CameraGlyph.CHECK -> { line(5f, 12.5f, 10f, 17.5f); line(10f, 17.5f, 19f, 7f) }
            CameraGlyph.SELECT -> { drawCircle(color, 9 * unit, style = Stroke(1.8f * unit)); line(8f, 12.5f, 11f, 15.5f); line(11f, 15.5f, 16.5f, 9f) }
            CameraGlyph.FILTER -> { line(4f, 7f, 20f, 7f); line(7f, 12f, 17f, 12f); line(10f, 17f, 14f, 17f) }
            CameraGlyph.ALBUMS -> { line(7f, 3.5f, 17f, 3.5f); line(5f, 7f, 19f, 7f); drawRoundRect(color, point(3f, 10.5f), Size(18 * unit, 10.5f * unit), androidx.compose.ui.geometry.CornerRadius(2.5f * unit), style = Stroke(1.8f * unit)) }
            CameraGlyph.CAMERA -> { drawRoundRect(color, point(2.5f, 7f), Size(19 * unit, 13 * unit), androidx.compose.ui.geometry.CornerRadius(3 * unit), style = Stroke(1.8f * unit)); line(8.5f, 7f, 10f, 4f); line(10f, 4f, 14f, 4f); line(14f, 4f, 15.5f, 7f); drawCircle(color, 3.6f * unit, point(12f, 13.5f), style = Stroke(1.8f * unit)) }
            CameraGlyph.HEART, CameraGlyph.HEART_FULL -> { val heart = Path().apply { moveTo(12 * unit, 20.5f * unit); cubicTo(2 * unit, 13 * unit, 2 * unit, 8 * unit, 4 * unit, 5.7f * unit); cubicTo(6.6f * unit, 2.8f * unit, 10.6f * unit, 3.9f * unit, 12 * unit, 7 * unit)
                cubicTo(13.4f * unit, 3.9f * unit, 17.4f * unit, 2.8f * unit, 20 * unit, 5.7f * unit); cubicTo(22 * unit, 8 * unit, 22 * unit, 13 * unit, 12 * unit, 20.5f * unit); close() }
                drawPath(heart, color, style = if (glyph == CameraGlyph.HEART) Stroke(1.8f * unit) else androidx.compose.ui.graphics.drawscope.Fill) }
            CameraGlyph.PERSON -> { drawCircle(color, 4 * unit, point(12f, 8f), style = Stroke(1.8f * unit)); drawArc(color, 180f, 180f, false, point(4.5f, 14.5f), Size(15 * unit, 13 * unit), style = Stroke(1.8f * unit)) }
            CameraGlyph.MOON -> { val moon = Path().apply { moveTo(14 * unit, 3 * unit); cubicTo(4 * unit, 2.5f * unit, 1.5f * unit, 13.5f * unit, 8 * unit, 18.5f * unit); cubicTo(12.5f * unit, 22 * unit, 19 * unit, 20 * unit, 20.5f * unit, 15 * unit); cubicTo(13 * unit, 17 * unit, 8.5f * unit, 9 * unit, 14 * unit, 3 * unit); close() }; drawPath(moon, color, style = Stroke(1.8f * unit)) }
            CameraGlyph.FLOWER -> { drawCircle(color, 2.4f * unit, point(12f, 12f), style = Stroke(1.6f * unit)); for (i in 0..4) { val a = i * 2 * Math.PI / 5 - Math.PI / 2; drawCircle(color, 3.4f * unit, point(12 + 6 * kotlin.math.cos(a).toFloat(), 12 + 6 * kotlin.math.sin(a).toFloat()), style = Stroke(1.6f * unit)) } }
            CameraGlyph.PAGE -> { drawRoundRect(color, point(5f, 3f), Size(14 * unit, 18 * unit), androidx.compose.ui.geometry.CornerRadius(2 * unit), style = Stroke(1.8f * unit)); line(8.5f, 8f, 15.5f, 8f); line(8.5f, 12f, 15.5f, 12f); line(8.5f, 16f, 12.5f, 16f) }
            CameraGlyph.WIDE -> { drawRoundRect(color, point(2f, 7.5f), Size(20 * unit, 9 * unit), androidx.compose.ui.geometry.CornerRadius(2 * unit), style = Stroke(1.8f * unit)); line(4f, 15f, 9f, 11f); line(9f, 11f, 13f, 15f); line(12f, 14f, 16f, 10.5f); line(16f, 10.5f, 20f, 14f) }
            CameraGlyph.SLOW -> { for (i in 0..11) { val a = i * Math.PI / 6; drawCircle(color, 1.1f * unit, point(12 + 9 * kotlin.math.cos(a).toFloat(), 12 + 9 * kotlin.math.sin(a).toFloat())) }; drawCircle(color, 4 * unit, style = Stroke(1.8f * unit)) }
            CameraGlyph.SEARCH -> { drawCircle(color, 6.5f * unit, point(10.5f, 10.5f), style = Stroke(1.8f * unit)); line(15.5f, 15.5f, 20.5f, 20.5f) }
            CameraGlyph.MORE -> for (x in listOf(5f, 12f, 19f)) drawCircle(color, 1.7f * unit, point(x, 12f))
            CameraGlyph.PLUS -> { line(12f, 5f, 12f, 19f); line(5f, 12f, 19f, 12f) }
            CameraGlyph.MINUS -> { drawCircle(color, 9 * unit, style = Stroke(1.8f * unit)); line(8f, 12f, 16f, 12f) }
            CameraGlyph.FILM -> { drawRoundRect(color, point(3f, 5f), Size(18 * unit, 14 * unit), androidx.compose.ui.geometry.CornerRadius(2.5f * unit), style = Stroke(1.8f * unit)); line(7.5f, 5.5f, 7.5f, 18.5f); line(16.5f, 5.5f, 16.5f, 18.5f); line(3.5f, 12f, 7f, 12f); line(17f, 12f, 20.5f, 12f) }
            CameraGlyph.COLLAGE -> { drawRoundRect(color, point(3f, 3f), Size(18 * unit, 18 * unit), androidx.compose.ui.geometry.CornerRadius(3 * unit), style = Stroke(1.8f * unit)); line(12.5f, 3.5f, 12.5f, 20.5f); line(12.5f, 10.5f, 20.5f, 10.5f) }
            CameraGlyph.PEOPLE -> { drawCircle(color, 3.4f * unit, point(9f, 8.5f), style = Stroke(1.8f * unit)); drawArc(color, 180f, 180f, false, point(2.5f, 14f), Size(13 * unit, 12 * unit), style = Stroke(1.8f * unit)); drawArc(color, 230f, 190f, false, point(13f, 5.5f), Size(6 * unit, 6 * unit), style = Stroke(1.8f * unit)); drawArc(color, 270f, 90f, false, point(12f, 14f), Size(9.5f * unit, 12 * unit), style = Stroke(1.8f * unit)) }
            CameraGlyph.RESTORE -> { drawArc(color, 200f, 290f, false, point(4.5f, 4.5f), Size(15 * unit, 15 * unit), style = Stroke(1.8f * unit)); line(4f, 4.5f, 4.7f, 9.5f); line(4.7f, 9.5f, 9.5f, 8.7f) }
            CameraGlyph.CROP -> { line(7f, 2.5f, 7f, 17f); line(7f, 17f, 21.5f, 17f); line(2.5f, 7f, 17f, 7f); line(17f, 7f, 17f, 21.5f) }
            CameraGlyph.ERASER -> { val rubber = Path().apply { moveTo(9 * unit, 20 * unit); lineTo(3.5f * unit, 14.5f * unit); lineTo(14 * unit, 4 * unit); lineTo(20.5f * unit, 10.5f * unit); lineTo(11 * unit, 20 * unit); close() }; drawPath(rubber, color, style = Stroke(1.8f * unit, join = androidx.compose.ui.graphics.StrokeJoin.Round)); line(8.5f, 9.5f, 15f, 16f); line(9f, 20f, 20f, 20f) }
            CameraGlyph.UNDO -> { line(4f, 9f, 8.5f, 4.5f); line(4f, 9f, 8.5f, 13.5f); line(4f, 9f, 14f, 9f); drawArc(color, 270f, 180f, false, point(9f, 9f), Size(10 * unit, 10 * unit), style = Stroke(1.8f * unit)); line(14f, 19f, 9f, 19f) }
            CameraGlyph.REDO -> { line(20f, 9f, 15.5f, 4.5f); line(20f, 9f, 15.5f, 13.5f); line(20f, 9f, 10f, 9f); drawArc(color, 90f, 180f, false, point(5f, 9f), Size(10 * unit, 10 * unit), style = Stroke(1.8f * unit)); line(10f, 19f, 15f, 19f) }
            CameraGlyph.TURN -> { drawRoundRect(color, point(4f, 10f), Size(11 * unit, 11 * unit), androidx.compose.ui.geometry.CornerRadius(2 * unit), style = Stroke(1.8f * unit)); drawArc(color, 270f, 90f, false, point(4f, 4f), Size(16 * unit, 16 * unit), style = Stroke(1.8f * unit)); line(12f, 4f, 15f, 1.5f); line(12f, 4f, 15f, 6.5f) }
            CameraGlyph.LEVEL -> { line(2.5f, 12f, 7.5f, 12f); line(16.5f, 12f, 21.5f, 12f); drawCircle(color, 4.5f * unit, style = Stroke(1.8f * unit)); line(12f, 2.5f, 12f, 5.5f); drawCircle(color, 1.3f * unit) }
            CameraGlyph.LOCK -> { drawRoundRect(color, point(5f, 10.5f), Size(14 * unit, 10 * unit), androidx.compose.ui.geometry.CornerRadius(2.2f * unit), style = Stroke(1.8f * unit)); drawArc(color, 180f, 180f, false, point(8f, 3.5f), Size(8 * unit, 8 * unit), style = Stroke(1.8f * unit)); line(8f, 7.5f, 8f, 10.5f); line(16f, 7.5f, 16f, 10.5f) }
            CameraGlyph.DISK -> { drawRoundRect(color, point(3f, 4f), Size(18 * unit, 7 * unit), androidx.compose.ui.geometry.CornerRadius(2 * unit), style = Stroke(1.8f * unit)); drawRoundRect(color, point(3f, 13f), Size(18 * unit, 7 * unit), androidx.compose.ui.geometry.CornerRadius(2 * unit), style = Stroke(1.8f * unit)); for (y in listOf(7.5f, 16.5f)) drawCircle(color, 1.2f * unit, point(6.8f, y)) }
            CameraGlyph.BARS -> { line(4f, 20f, 20f, 20f); line(6f, 16.5f, 6f, 13f); line(10f, 16.5f, 10f, 7f); line(14f, 16.5f, 14f, 4f); line(18f, 16.5f, 18f, 10f) }
            CameraGlyph.STRIPES -> { drawRoundRect(color, point(4f, 4f), Size(16 * unit, 16 * unit), androidx.compose.ui.geometry.CornerRadius(3 * unit), style = Stroke(1.8f * unit)); line(5f, 12f, 12f, 5f); line(5.5f, 18.5f, 18.5f, 5.5f); line(12f, 19f, 19f, 12f) }
            CameraGlyph.FOCUS -> { drawCircle(color, 3 * unit, point(12f, 12f), style = Stroke(1.8f * unit)); for (x in listOf(4f, 20f)) for (y in listOf(4f, 20f)) { val inX = if (x == 4f) 4f else -4f; val inY = if (y == 4f) 4f else -4f; line(x, y, x + inX, y); line(x, y, x, y + inY) } }
            CameraGlyph.CODE -> { for ((x, y) in listOf(4f to 4f, 14f to 4f, 4f to 14f)) drawRoundRect(color, point(x, y), Size(6 * unit, 6 * unit), androidx.compose.ui.geometry.CornerRadius(1.2f * unit), style = Stroke(1.8f * unit)); line(14.5f, 14.5f, 14.5f, 16.5f); line(19.5f, 14.5f, 19.5f, 14.5f); line(17f, 19.5f, 19.5f, 19.5f); line(14.5f, 19.8f, 14.5f, 19.8f) }
            CameraGlyph.PLACE -> { drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(12f * unit, 21f * unit); cubicTo(7f * unit, 15.5f * unit, 5.2f * unit, 13f * unit, 5.2f * unit, 9.8f * unit); cubicTo(5.2f * unit, 6f * unit, 8.2f * unit, 3f * unit, 12f * unit, 3f * unit)
                cubicTo(15.8f * unit, 3f * unit, 18.8f * unit, 6f * unit, 18.8f * unit, 9.8f * unit); cubicTo(18.8f * unit, 13f * unit, 17f * unit, 15.5f * unit, 12f * unit, 21f * unit) }, color, style = Stroke(1.8f * unit, join = androidx.compose.ui.graphics.StrokeJoin.Round)); drawCircle(color, 2.4f * unit, point(12f, 9.8f), style = Stroke(1.8f * unit)) }
            CameraGlyph.CUT -> { drawCircle(color, 2.6f * unit, point(6f, 6.5f), style = Stroke(1.8f * unit)); drawCircle(color, 2.6f * unit, point(6f, 17.5f), style = Stroke(1.8f * unit)); line(8.2f, 8f, 20f, 17.5f); line(8.2f, 16f, 20f, 6.5f) }
            CameraGlyph.CLOSE -> { line(6f, 6f, 18f, 18f); line(6f, 18f, 18f, 6f) }
            CameraGlyph.PAUSE -> { line(8f, 5f, 8f, 19f); line(16f, 5f, 16f, 19f) }
            CameraGlyph.PLAY -> {
                val path = Path().apply { moveTo(8 * unit, 4 * unit); lineTo(20 * unit, 12 * unit); lineTo(8 * unit, 20 * unit); close() }
                drawPath(path, color, style = Stroke(1.8f * unit))
            }
        }
    }
}

@Composable fun CamIconButton(label: String, glyph: CameraGlyph, modifier: Modifier = Modifier,
    enabled: Boolean = true, color: Color = CamColors.Ink, action: () -> Unit) {
    Box(modifier.size(48.dp).clip(CircleShape).background(CamColors.Glass)
        .clickable(enabled = enabled, role = Role.Button, onClick = action)
        .semantics { contentDescription = label; if (!enabled) disabled() }, contentAlignment = Alignment.Center) {
        CamIcon(glyph, if (glyph == CameraGlyph.CHEVRON) Modifier else Modifier.upright(), color.copy(alpha = if (enabled) 1f else 0.4f))
    }
}

@Composable fun CaptureDeck(landscape: Boolean, interactive: Boolean, /** A photo needs less than the other controls do. */ shutterReady: Boolean, busy: Boolean, saving: Boolean,
    hasMedia: Boolean, retained: Boolean, thumbnail: Bitmap?, cameras: Int, counting: Boolean, improving: Float?, queueing: Boolean, exposures: com.precisioncam.app.camera.Exposures?,
    shutter: () -> Unit, review: () -> Unit, switch: () -> Unit, /** Holding the shutter takes one photo after the other. */ hold: () -> Boolean = { false }, release: () -> Unit = {}) {
    var turns by remember { mutableIntStateOf(0) }
    val angle by animateFloatAsState(turns * 180f, label = "Camera switch")
    val gallery: @Composable () -> Unit = {
        val galleryLabel = stringResource(if (hasMedia) R.string.review_photo else R.string.no_photos)
        // The newest photo arrives with a small jump, so that the eye sees that it is there.
        val arrival = remember { Animatable(1f) }
        LaunchedEffect(thumbnail) { if (thumbnail != null) { arrival.snapTo(0.78f); arrival.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 500f)) } }
        Box(Modifier.size(52.dp).graphicsLayer { scaleX = arrival.value; scaleY = arrival.value }.clip(CircleShape).background(CamColors.Elevated)
            .border(1.dp, CamColors.HairlineStrong, CircleShape)
            .clickable(enabled = hasMedia, role = Role.Button, onClick = review)
            .semantics { contentDescription = galleryLabel; if (!hasMedia) disabled() }, contentAlignment = Alignment.Center) {
            if (thumbnail != null) Image(thumbnail.asImageBitmap(), null, Modifier.fillMaxSize().upright(), contentScale = ContentScale.Crop)
            else CamIcon(CameraGlyph.GALLERY, Modifier.upright(), color = CamColors.Secondary)
            if (improving != null) CircularProgressIndicator({ improving }, Modifier.size(50.dp), color = CamColors.Gold, strokeWidth = 3.dp, trackColor = CamColors.Glass)
            else if (saving) CircularProgressIndicator(Modifier.size(50.dp), color = CamColors.Ink, strokeWidth = 3.dp)
            if (retained) Text("!", color = CamColors.Amber, modifier = Modifier.align(Alignment.TopEnd).background(CamColors.Base, CircleShape).padding(horizontal = 4.dp), fontWeight = FontWeight.Bold)
        }
    }
    val swap: @Composable () -> Unit = {
        if (cameras > 1) CamIconButton(stringResource(R.string.switch_camera), CameraGlyph.SWITCH,
            modifier = Modifier.size(52.dp).background(CamColors.Elevated, CircleShape).rotate(angle), enabled = interactive) { turns++; switch() }
        else Spacer(Modifier.size(52.dp))
    }
    if (landscape) Column(Modifier.width(104.dp).fillMaxHeight().padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) {
        swap(); Shutter(shutterReady || counting || queueing, busy && !queueing, counting, exposures, hold, release, shutter); gallery()
    } else Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().height(96.dp).padding(horizontal = 28.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) { gallery(); Shutter(shutterReady || counting || queueing, busy && !queueing, counting, exposures, hold, release, shutter); swap() }
    }
}

@Composable private fun Shutter(enabled: Boolean, busy: Boolean, counting: Boolean, exposures: com.precisioncam.app.camera.Exposures?, hold: () -> Boolean, release: () -> Unit, capture: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    var holding by remember { mutableStateOf(false) }; val holdLabel = stringResource(R.string.series_hold); val over by rememberUpdatedState(release)
    LaunchedEffect(pressed) { if (!pressed && holding) { holding = false; over() } }
    DisposableEffect(Unit) { onDispose { if (holding) over() } }
    val coreScale by animateFloatAsState(if (pressed) 0.88f else 1f, spring(), label = "Shutter press")
    // The ring fills with every photo of a burst: hold still until it is closed.
    val filled by animateFloatAsState(exposures?.let { (it.done + 0.5f) / it.total } ?: 0f, tween(if (exposures == null) 0 else 260), label = "Burst")
    val label = stringResource(if (busy) R.string.capture_busy else if (counting) R.string.timer_cancel else R.string.take_photo)
    Box(Modifier.size(CamMetrics.Shutter).clip(CircleShape)
        // The series itself makes the camera busy. The button must go on feeling the finger until it lets go.
        .combinedClickable(enabled = enabled || holding, interactionSource = interaction, indication = null, role = Role.Button, onLongClickLabel = holdLabel, onLongClick = { if (!counting && !busy) holding = hold() }, onClick = capture)
        .semantics { contentDescription = label; if (!enabled && !holding) disabled() }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { drawCircle(CamColors.Ink.copy(alpha = if (enabled || holding) 1f else 0.4f), radius = size.minDimension / 2 - 2.dp.toPx(), style = Stroke(3.5.dp.toPx()))
            if (filled > 0f) { val inset = 2.dp.toPx(); drawArc(CamColors.Gold, -90f, 360f * filled.coerceAtMost(1f), false, Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset), style = Stroke(3.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)) } }
        if (counting) Box(Modifier.size(30.dp).background(CamColors.Ink, RoundedCornerShape(6.dp)))
        else Box(Modifier.size(62.dp).scale(coreScale).background(CamColors.Ink.copy(alpha = if (enabled || holding) 1f else 0.35f), CircleShape))
        if (busy && !holding) CircularProgressIndicator(Modifier.size(42.dp), color = CamColors.Base, strokeWidth = 2.dp)
    }
}
private val RUNNER = listOf(listOf(13.5f, 8.5f, 10.5f, 14f), listOf(13.5f, 8.5f, 8.5f, 8f), listOf(8.5f, 8f, 6f, 11f), listOf(13.5f, 8.5f, 16f, 11.5f), listOf(16f, 11.5f, 19.5f, 11f), listOf(10.5f, 14f, 14.5f, 16.5f), listOf(14.5f, 16.5f, 13.5f, 21.5f), listOf(10.5f, 14f, 8.5f, 18f), listOf(8.5f, 18f, 4f, 18f))
