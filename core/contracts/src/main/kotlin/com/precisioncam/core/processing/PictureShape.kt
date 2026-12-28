package com.precisioncam.core.processing

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * What is left of a photo that was levelled, cut, turned and mirrored. It is told for the photo as it is seen and in parts of its sides, so that
 * one shape fits the small copy in the editor and the whole file. [x] and [y] are the middle of the frame, which stands at an angle in the
 * photo when that was turned by [degrees], clockwise. The quarter [turns] and then the mirror come last and cost no quality at all.
 */
data class PictureShape(val x: Float = 0.5f, val y: Float = 0.5f, val width: Float = 1f, val height: Float = 1f, val degrees: Float = 0f, val turns: Int = 0, val mirrored: Boolean = false) {
    init { require(x in 0f..1f && y in 0f..1f && width > 0 && width <= 2f && height > 0 && height <= 2f && degrees in -MOST..MOST && turns in 0..3) }
    val whole get() = !cuts && turns == 0 && !mirrored
    /** Whether anything but the mark on the file has to change. */
    val cuts get() = degrees != 0f || width < 0.9995f || height < 0.9995f || x != 0.5f || y != 0.5f
    fun turned(clockwise: Boolean = true) = copy(turns = (turns + if (clockwise != mirrored) 1 else 3) % 4)
    fun mirrored() = copy(mirrored = !mirrored)
    /** The same place and format, made smaller until no corner of it lies outside a photo of [w] by [h]. */
    fun fitted(w: Float, h: Float): PictureShape { val c = cos(degrees * RAD); val s = sin(degrees * RAD); val cx = x * w; val cy = y * h; var most = 1.0
        for (i in -1..1 step 2) for (j in -1..1 step 2) { val a = i * width * w / 2; val b = j * height * h / 2; val px = c * a + s * b; val py = -s * a + c * b
            if (px > 0) most = min(most, (w - cx) / px) else if (px < 0) most = min(most, cx / -px)
            if (py > 0) most = min(most, (h - cy) / py) else if (py < 0) most = min(most, cy / -py) }
        return if (most >= 0.99999) this else copy(width = (width * most).toFloat().coerceAtLeast(0.001f), height = (height * most).toFloat().coerceAtLeast(0.001f)) }
    fun fits(w: Float, h: Float) = fitted(w, h) === this
    /** The frame in the pixels of a file whose picture is seen after a turn of [turn] degrees clockwise and, if [mirror], a mirror. */
    fun inFile(fileWidth: Int, fileHeight: Int, turn: Int, mirror: Boolean): PlacedFrame { val quarter = turn.mod(360); val px = if (mirror) 1 - x else x
        val (u, v) = when (quarter) { 90 -> y to 1 - px; 180 -> 1 - px to 1 - y; 270 -> 1 - y to px; else -> px to y }; val lying = quarter % 180 == 90
        fun even(value: Float) = max(16, (value / 2).toInt() * 2)
        return PlacedFrame(u.toDouble() * fileWidth, v.toDouble() * fileHeight, even((if (lying) height else width) * fileWidth + 0.01f), even((if (lying) width else height) * fileHeight + 0.01f), if (mirror) -degrees else degrees) }
    /** The mark for the finished file: this shape's turn and mirror on top of those that the photo had. */
    fun placed(turn: Int, mirror: Boolean): Pair<Int, Boolean> = (turn + (if (mirror) -90 else 90) * turns).mod(360) to (mirror != mirrored)
    companion object {
        /** A photo that hangs further than this was meant to. */ const val MOST = 20f
        val WHOLE = PictureShape(); internal const val RAD = PI / 180
        /** The largest frame of [ratio], width by height as it is finally seen, around the middle that the frame has now. Null is the photo's own format. */
        fun of(ratio: Float?, now: PictureShape, w: Float, h: Float): PictureShape { val turned = now.turns % 2 == 1; val wanted = if (ratio == null) w / h else if (turned) 1 / ratio else ratio
            val inside = PictureShape(now.x, now.y, 1f, 1f, now.degrees, now.turns, now.mirrored); val wide = if (wanted > w / h) w else h * wanted; val tall = wide / wanted
            // Around the middle of the photo there is most room, so the frame moves there as far as it gains from it.
            val here = inside.copy(width = wide / w, height = tall / h).fitted(w, h); val centre = inside.copy(x = 0.5f, y = 0.5f, width = wide / w, height = tall / h).fitted(w, h)
            return if (here.width >= centre.width * 0.98f) here else centre }
    }
}
/** A frame in a file's own pixels: its middle, its even size and how far the picture in it is turned. */
data class PlacedFrame(val x: Double, val y: Double, val width: Int, val height: Int, val degrees: Float)

/** A picture from which any rectangle can be read. */
interface PixelArea {
    val width: Int; val height: Int
    /** The rectangles that follow lie in this one. Sources that have to decode do so now. */
    fun hold(left: Int, top: Int, width: Int, height: Int) {}
    fun read(left: Int, top: Int, width: Int, height: Int, into: IntArray)
    /** The whole picture small, its long side at most [side]. */
    fun reduced(side: Int): Reduced
}
/** A picture that lies in memory already. */
class HeldPixels(override val width: Int, override val height: Int, val pixels: IntArray) : PixelArea, PixelRows {
    override fun read(left: Int, top: Int, width: Int, height: Int, into: IntArray) { for (y in 0 until height) { val at = (top + y) * this.width + left; pixels.copyInto(into, y * width, at, at + width) } }
    override fun read(top: Int, rows: Int, into: IntArray) { pixels.copyInto(into, 0, top * width, (top + rows) * width) }
    override fun reduced(side: Int): Reduced = super<PixelRows>.reduced(side)
}

/** The part of a picture inside [frame], turned upright. A level frame is copied as it is; any other is drawn anew from the sixteen nearest pixels. */
class ShapedRows(private val source: PixelArea, private val frame: PlacedFrame) : PixelRows {
    override val width = frame.width; override val height = frame.height
    private val level = frame.degrees == 0f; private val c = cos(frame.degrees * PictureShape.RAD); private val s = sin(frame.degrees * PictureShape.RAD)
    private val left = (frame.x - width / 2.0).roundToInt().coerceIn(0, max(0, source.width - width)); private val top = (frame.y - height / 2.0).roundToInt().coerceIn(0, max(0, source.height - height))
    init { require(!level || width <= source.width && height <= source.height) }
    private fun px(x: Double, y: Double) = frame.x + c * (x - width / 2.0) + s * (y - height / 2.0)
    private fun py(x: Double, y: Double) = frame.y - s * (x - width / 2.0) + c * (y - height / 2.0)
    /** The upright rectangle of the source that a rectangle of this picture needs. */
    private fun box(x: Int, y: Int, w: Int, h: Int): IntArray { val xs = doubleArrayOf(px(x.toDouble(), y.toDouble()), px((x + w).toDouble(), y.toDouble()), px(x.toDouble(), (y + h).toDouble()), px((x + w).toDouble(), (y + h).toDouble()))
        val ys = doubleArrayOf(py(x.toDouble(), y.toDouble()), py((x + w).toDouble(), y.toDouble()), py(x.toDouble(), (y + h).toDouble()), py((x + w).toDouble(), (y + h).toDouble()))
        val l = (floor(xs.min()).toInt() - 3).coerceIn(0, source.width - 1); val t = (floor(ys.min()).toInt() - 3).coerceIn(0, source.height - 1)
        return intArrayOf(l, t, (ceil(xs.max()).toInt() + 3).coerceIn(l + 1, source.width) - l, (ceil(ys.max()).toInt() + 3).coerceIn(t + 1, source.height) - t) }
    override fun read(top: Int, rows: Int, into: IntArray) {
        if (level) { source.hold(left, this.top + top, width, rows); source.read(left, this.top + top, width, rows, into); return }
        box(0, top, width, rows).let { source.hold(it[0], it[1], it[2], it[3]) }; var held = IntArray(0)
        for (y0 in top until top + rows step TILE) for (x0 in 0 until width step TILE) { val w = min(TILE, width - x0); val h = min(TILE, top + rows - y0); val (l, t, bw, bh) = box(x0, y0, w, h)
            if (held.size < bw * bh) held = IntArray(bw * bh); source.read(l, t, bw, bh, held)
            for (y in 0 until h) for (x in 0 until w) into[(y0 - top + y) * width + x0 + x] = sharp(held, bw, bh, px(x0 + x + 0.5, y0 + y + 0.5) - l - 0.5, py(x0 + x + 0.5, y0 + y + 0.5) - t - 0.5) }
    }
    override fun reduced(side: Int): Reduced {
        val shrink = max(1.0, max(width, height).toDouble() / side); val w = max(1, (width / shrink).toInt()); val h = max(1, (height / shrink).toInt())
        val all = source.reduced((max(source.width, source.height) / shrink).toInt().coerceIn(side, 2_048)); val ax = all.width.toDouble() / source.width; val ay = all.height.toDouble() / source.height
        return Reduced(w, h, IntArray(w * h) { val x = (it % w + 0.5) * width / w; val y = (it / w + 0.5) * height / h
            val u = if (level) left + x else px(x, y); val v = if (level) top + y else py(x, y); soft(all.pixels, all.width, all.height, u * ax - 0.5, v * ay - 0.5) })
    }
    internal companion object {
        private const val TILE = 96
        private fun weight(d: Double): Double { val x = abs(d); return if (x < 1) (1.5 * x - 2.5) * x * x + 1 else if (x < 2) ((-0.5 * x + 2.5) * x - 4) * x + 2 else 0.0 }
        fun sharp(of: IntArray, w: Int, h: Int, x: Double, y: Double): Int { val x0 = floor(x).toInt(); val y0 = floor(y).toInt(); val fx = x - x0; val fy = y - y0; var r = 0.0; var g = 0.0; var b = 0.0
            val a0 = weight(fx + 1); val a1 = weight(fx); val a2 = weight(1 - fx); val a3 = weight(2 - fx)
            for (j in -1..2) { val row = (y0 + j).coerceIn(0, h - 1) * w; val k = weight(j - fy)
                val p = of[row + (x0 - 1).coerceIn(0, w - 1)]; val q = of[row + x0.coerceIn(0, w - 1)]; val s = of[row + (x0 + 1).coerceIn(0, w - 1)]; val t = of[row + (x0 + 2).coerceIn(0, w - 1)]
                r += k * (a0 * (p shr 16 and 255) + a1 * (q shr 16 and 255) + a2 * (s shr 16 and 255) + a3 * (t shr 16 and 255)); g += k * (a0 * (p shr 8 and 255) + a1 * (q shr 8 and 255) + a2 * (s shr 8 and 255) + a3 * (t shr 8 and 255)); b += k * (a0 * (p and 255) + a1 * (q and 255) + a2 * (s and 255) + a3 * (t and 255)) }
            return (255 shl 24) or ((r + 0.5).toInt().coerceIn(0, 255) shl 16) or ((g + 0.5).toInt().coerceIn(0, 255) shl 8) or (b + 0.5).toInt().coerceIn(0, 255) }
        fun soft(of: IntArray, w: Int, h: Int, x: Double, y: Double): Int { val x0 = floor(x).toInt(); val y0 = floor(y).toInt(); val fx = x - x0; val fy = y - y0
            val l = x0.coerceIn(0, w - 1); val m = (x0 + 1).coerceIn(0, w - 1); val t = y0.coerceIn(0, h - 1) * w; val u = (y0 + 1).coerceIn(0, h - 1) * w; val a = of[t + l]; val b = of[t + m]; val c = of[u + l]; val d = of[u + m]
            fun part(shift: Int) = ((((a shr shift and 255) * (1 - fx) + (b shr shift and 255) * fx) * (1 - fy) + ((c shr shift and 255) * (1 - fx) + (d shr shift and 255) * fx) * fy) + 0.5).toInt()
            return (255 shl 24) or (part(16) shl 16) or (part(8) shl 8) or part(0) }
    }
}

/** How a photo has to be turned so that its horizon, or its walls, stand straight. */
object Upright {
    /** Degrees clockwise, or null when the photo has no lines that agree with each other, or stands straight already. */
    fun find(picture: Reduced): Float? {
        val w = picture.width; val h = picture.height; if (min(w, h) < 48) return null
        val luma = FloatArray(w * h) { val p = picture.pixels[it]; 0.299f * (p shr 16 and 255) + 0.587f * (p shr 8 and 255) + 0.114f * (p and 255) }
        // Only edges that are nearly level or nearly upright can say anything. Each counts about the same, or one bright lamp would decide.
        val xs = ArrayList<Float>(); val ys = ArrayList<Float>(); val kinds = ArrayList<Boolean>(); val most = kotlin.math.tan(28 * PictureShape.RAD).toFloat()
        for (y in 2 until h - 2) for (x in 2 until w - 2) { val i = y * w + x
            val gx = 2 * (luma[i + 1] - luma[i - 1]) + luma[i + 1 - w] - luma[i - 1 - w] + luma[i + 1 + w] - luma[i - 1 + w]; val gy = 2 * (luma[i + w] - luma[i - w]) + luma[i + w - 1] - luma[i - w - 1] + luma[i + w + 1] - luma[i - w + 1]
            val ax = abs(gx); val ay = abs(gy); if (max(ax, ay) < 70) continue
            // The crest of an edge alone, so that a soft one is not counted many times.
            if (ay * most > ax) { if (abs(luma[i + w] - luma[i - w]) >= abs(luma[i + 2 * w] - luma[i]) && abs(luma[i + w] - luma[i - w]) > abs(luma[i] - luma[i - 2 * w])) { xs += x - w / 2f; ys += y - h / 2f; kinds += true } }
            else if (ax * most > ay && abs(luma[i + 1] - luma[i - 1]) >= abs(luma[i + 2] - luma[i]) && abs(luma[i + 1] - luma[i - 1]) > abs(luma[i] - luma[i - 2])) { xs += x - w / 2f; ys += y - h / 2f; kinds += false } }
        if (xs.size < (w + h) / 4) return null
        val reach = w + h; val level = FloatArray(reach * 2); val upright = FloatArray(reach * 2)
        /** Lines that lie along the direction gather in few places, and their squares grow. */
        fun gathered(degrees: Float): Double { level.fill(0f); upright.fill(0f); val c = cos(degrees * PictureShape.RAD).toFloat(); val s = sin(degrees * PictureShape.RAD).toFloat()
            for (i in xs.indices) { val on = if (kinds[i]) s * xs[i] + c * ys[i] else c * xs[i] - s * ys[i]; val at = floor(on).toInt(); val part = on - at; val into = if (kinds[i]) level else upright; into[reach + at] += 1 - part; into[reach + at + 1] += part }
            var sum = 0.0; for (v in level) sum += v.toDouble() * v * v; // Trees lean and walls seen from below meet, a horizon does neither.
            for (v in upright) sum += v.toDouble() * v * v * 0.35; return sum }
        val steps = (RANGE * 4).toInt(); val scores = DoubleArray(steps * 2 + 1) { gathered((it - steps) / 4f) }; val best = scores.indices.maxBy { scores[it] }; if (best == 0 || best == scores.lastIndex) return null
        // Something that looks equally straight in many directions is not a line.
        if (scores[best] < scores.sorted()[scores.size / 2] * 2.9) return null
        var angle = (best - steps) / 4f; var score = scores[best]; for (k in -5..5) { val near = (best - steps) / 4f + k * 0.05f; val now = gathered(near); if (now > score) { score = now; angle = near } }
        return if (abs(angle) < 0.25f) null else (angle * 10).roundToInt() / 10f
    }
    private const val RANGE = 12f
}
