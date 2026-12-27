package com.precisioncam.core.video

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** One small grey picture of a video frame, rows from the top. */
class GreyFrame(val width: Int, val height: Int, val data: ByteArray) {
    init { require(width >= 48 && height >= 48 && data.size == width * height) }
    companion object {
        const val SIDE = 320
        /** The size at which a [width] x [height] video is measured. Widths divide by four, because four grey values travel in one texel. */
        fun size(width: Int, height: Int): Pair<Int, Int> { val scale = SIDE.toDouble() / max(width, height)
            return max(48, Math.round(width * scale / 4).toInt() * 4) to max(48, Math.round(height * scale / 2).toInt() * 2) }
    }
}

/**
 * How the picture moved since the frame before, measured about its centre. Distances are parts of the picture's width.
 * [shear] and [stretch] are what a sensor that reads its rows one after the other adds to a movement that changes.
 */
data class FrameMotion(val x: Double, val y: Double, val angle: Double = 0.0, val scale: Double = 0.0, val shear: Double = 0.0, val stretch: Double = 0.0,
    /** Part of the followed places that agree, 0 when nothing could be followed. */ val trust: Double = 1.0,
    /** Middle difference between the two aligned pictures in grey levels: noise and little else. */ val noise: Double = 0.0) {
    companion object { val NONE = FrameMotion(0.0, 0.0, trust = 0.0) }
}

/**
 * Places that were followed from one frame to the next, about the middle of the picture in pixels of the small grey frame.
 * A corner says how far it moved in every direction; an edge, often all that a bare wall has, only across itself. [sureXX],
 * [sureXY] and [sureYY] hold how much each place knows about each direction, from 0 to 1.
 */
class Tracks internal constructor(val width: Int, val height: Int, most: Int) {
    val x = FloatArray(most); val y = FloatArray(most); val moveX = FloatArray(most); val moveY = FloatArray(most); val miss = FloatArray(most)
    val sureXX = FloatArray(most); val sureXY = FloatArray(most); val sureYY = FloatArray(most); var count = 0; internal set
}

/**
 * Follows more than a hundred places from frame to frame. [MotionFit] then finds the movement that they share. Pictures are the only
 * source, because many phones have no gyroscope.
 */
class MotionMeter {
    internal class Level(val w: Int, val h: Int, val p: FloatArray)
    /** A frame made ready for comparing. Every frame is compared twice, with the one before it and the one after. */
    class Prepared internal constructor(internal val levels: List<Level>)
    private var before: Prepared? = null
    private val columns = 16; private val lines = 10

    fun reset() { before = null }
    fun next(frame: GreyFrame): FrameMotion { val now = ready(frame); val last = before; before = now; return between(last, now) }
    /** The movement from [last] to [now], whatever this meter saw before. One call at a time for each meter. */
    fun between(last: Prepared?, now: Prepared): FrameMotion = tracks(last, now)?.let { MotionFit.whole(it) } ?: FrameMotion.NONE
    /** Null for a first frame. */
    fun tracks(last: Prepared?, now: Prepared): Tracks? {
        val a = last?.levels; val b = now.levels
        if (a == null || a[0].w != b[0].w || a[0].h != b[0].h) return null
        val (sx, sy) = coarse(a.last(), b.last()); return follow(a, b, sx, sy)
    }
    /** One shift for the whole picture at its smallest size, which a fast pan needs as a start. */
    private fun coarse(a: Level, b: Level): Pair<Int, Int> {
        // The two may differ in brightness while the camera adapts, so means are compared apart.
        val ma = a.p.average().toFloat(); val mb = b.p.average().toFloat(); var bestX = 0; var bestY = 0; var best = Float.MAX_VALUE
        val rx = a.w / 4; val ry = a.h / 4
        for (dy in -ry..ry) for (dx in -rx..rx) { var sum = 0f; var n = 0
            for (y in max(0, -dy) until min(a.h, a.h - dy)) { val ra = y * a.w; val rb = (y + dy) * a.w + dx
                for (x in max(0, -dx) until min(a.w, a.w - dx)) { sum += abs(b.p[rb + x] - mb - a.p[ra + x] + ma); n++ } }
            val cost = sum / n + 0.02f * (abs(dx) + abs(dy)); if (cost < best) { best = cost; bestX = dx; bestY = dy } }
        return bestX to bestY
    }
    private fun at(l: Level, x: Float, y: Float): Float {
        val cx = x.coerceIn(0f, l.w - 1.001f); val cy = y.coerceIn(0f, l.h - 1.001f); val ix = cx.toInt(); val iy = cy.toInt(); val fx = cx - ix; val fy = cy - iy; val o = iy * l.w + ix; val p = l.p
        return (p[o] * (1 - fx) + p[o + 1] * fx) * (1 - fy) + (p[o + l.w] * (1 - fx) + p[o + l.w + 1] * fx) * fy
    }
    /** [side] x [side] places from ([x], [y]) on, one pixel apart. They all lie equally far between pixels, so that is worked out once. */
    private fun patch(l: Level, x: Float, y: Float, side: Int, into: FloatArray) {
        if (x < 0 || y < 0 || x + side > l.w - 1.01f || y + side > l.h - 1.01f) { for (j in 0 until side) for (i in 0 until side) into[j * side + i] = at(l, x + i, y + j); return }
        val ix = x.toInt(); val iy = y.toInt(); val fx = x - ix; val fy = y - iy; val a = (1 - fx) * (1 - fy); val b = fx * (1 - fy); val c = (1 - fx) * fy; val d = fx * fy; val p = l.p
        for (j in 0 until side) { val o = (iy + j) * l.w + ix; val u = o + l.w; val to = j * side; for (i in 0 until side) into[to + i] = p[o + i] * a + p[o + i + 1] * b + p[u + i] * c + p[u + i + 1] * d }
    }
    private fun follow(a: List<Level>, b: List<Level>, sx: Int, sy: Int): Tracks {
        val base = a[0]; val out = Tracks(base.w, base.h, columns * lines); var count = 0
        val side = 2 * REACH + 1; val value = FloatArray(side * side); val gx = FloatArray(side * side); val gy = FloatArray(side * side); val seen = FloatArray(side * side); val wide = side + 2; val around = FloatArray(wide * wide)
        for (line in 0 until lines) for (column in 0 until columns) {
            // The clearest corner of each field, or else its clearest edge; flat fields cannot be followed.
            val x0 = max(REACH + 2, column * base.w / columns); val x1 = min(base.w - REACH - 2, (column + 1) * base.w / columns); val y0 = max(REACH + 2, line * base.h / lines); val y1 = min(base.h - REACH - 2, (line + 1) * base.h / lines)
            var cx = 0; var cy = 0; var clearest = CLEAR; var ex = 0; var ey = 0; var steepest = STEEP
            for (y in y0 until y1 step 3) for (x in x0 until x1 step 3) { var xx = 0f; var xy = 0f; var yy = 0f
                for (j in -2..2 step 2) for (i in -2..2 step 2) { val o = (y + j) * base.w + x + i; val dx = base.p[o + 1] - base.p[o - 1]; val dy = base.p[o + base.w] - base.p[o - base.w]; xx += dx * dx; xy += dx * dy; yy += dy * dy }
                val weaker = (xx + yy - sqrt((xx - yy) * (xx - yy) + 4 * xy * xy)) / 2; if (weaker > clearest) { clearest = weaker; cx = x; cy = y }; if (xx + yy > steepest) { steepest = xx + yy; ex = x; ey = y } }
            if (cx == 0) { cx = ex; cy = ey }; if (cx == 0) continue
            var ux = sx.toFloat(); var uy = sy.toFloat(); var error = 0f; var lost = false; var knownXX = 0f; var knownXY = 0f; var knownYY = 0f
            for (level in a.indices.reversed()) {
                val la = a[level]; val lb = b[level]; if (level < a.size - 1) { ux *= 2; uy *= 2 }
                val scale = 1f / (1 shl level); val ox = (cx + 0.5f) * scale - 0.5f; val oy = (cy + 0.5f) * scale - 0.5f
                var xx = 0f; var xy = 0f; var yy = 0f; var mean = 0f; var k = 0
                patch(la, ox - REACH - 1, oy - REACH - 1, wide, around)
                for (j in 1..side) for (i in 1..side) { val o = j * wide + i; val v = around[o]; value[k] = v; mean += v
                    val dx = (around[o + 1] - around[o - 1]) / 2; val dy = (around[o + wide] - around[o - wide]) / 2; gx[k] = dx; gy[k] = dy; xx += dx * dx; xy += dx * dy; yy += dy * dy; k++ }
                knownXX = xx; knownXY = xy; knownYY = yy; mean /= k; val damp = 0.5f + (xx + yy) * 0.002f; val determinant = (xx + damp) * (yy + damp) - xy * xy; if (determinant < 1f) { lost = lost || level == 0; continue }
                for (pass in 0 until 6) {
                    var bx = 0f; var by = 0f; var other = 0f; patch(lb, ox - REACH + ux, oy - REACH + uy, side, seen); for (v in seen) other += v
                    val light = other / value.size - mean; error = 0f
                    for (n in seen.indices) { var d = seen[n] - light - value[n]; if (d > 40f) d = 40f else if (d < -40f) d = -40f; bx -= d * gx[n]; by -= d * gy[n]; error += abs(d) }
                    val stepX = ((yy + damp) * bx - xy * by) / determinant; val stepY = ((xx + damp) * by - xy * bx) / determinant
                    ux += stepX.coerceIn(-2f, 2f); uy += stepY.coerceIn(-2f, 2f); if (abs(stepX) + abs(stepY) < 0.015f) break
                }
            }
            if (lost || cx + ux !in 1f..base.w - 2f || cy + uy !in 1f..base.h - 2f) continue
            // A place that looks different afterwards was covered, or only seemed to be found again.
            val off = error / value.size; val fits = 1f / (1f + (off / 6f) * (off / 6f))
            // Both directions of the place, each as sure as its light changes along it.
            val half = (knownXX + knownYY) / 2; val apart = sqrt((knownXX - knownYY) * (knownXX - knownYY) / 4 + knownXY * knownXY); val s1 = (half + apart) / (half + apart + KNOWN) * fits; val s2 = max(0f, half - apart).let { it / (it + KNOWN) } * fits
            val c = if (apart < 1e-3f) 0f else (knownXX - knownYY) / 2 / apart; val s = if (apart < 1e-3f) 0f else knownXY / apart
            out.x[count] = cx + 0.5f - base.w / 2f; out.y[count] = cy + 0.5f - base.h / 2f; out.moveX[count] = ux; out.moveY[count] = uy; out.miss[count] = off
            out.sureXX[count] = (s1 + s2) / 2 + (s1 - s2) / 2 * c; out.sureYY[count] = (s1 + s2) / 2 - (s1 - s2) / 2 * c; out.sureXY[count] = (s1 - s2) / 2 * s; count++
        }
        out.count = count; return out
    }
    companion object { private const val REACH = 5; private const val CLEAR = 60f; private const val STEEP = 300f; private const val KNOWN = 400f
        /** Frames can be made ready on several cores at once. */
        fun ready(frame: GreyFrame): Prepared = Prepared(levels(frame))
        private fun levels(frame: GreyFrame): List<Level> {
            val list = mutableListOf(soften(Level(frame.width, frame.height, FloatArray(frame.data.size) { (frame.data[it].toInt() and 255).toFloat() })))
            while (list.size < 4 && min(list.last().w, list.last().h) >= 40) { val a = list.last(); val w = a.w / 2; val h = a.h / 2; val p = FloatArray(w * h)
                for (y in 0 until h) for (x in 0 until w) { val at = y * 2 * a.w + x * 2; p[y * w + x] = (a.p[at] + a.p[at + 1] + a.p[at + a.w] + a.p[at + a.w + 1]) / 4 }
                list += Level(w, h, p) }
            return list
        }
        private fun soften(a: Level): Level { val w = a.w; val h = a.h; val t = FloatArray(w * h); val p = FloatArray(w * h)
            for (y in 0 until h) for (x in 0 until w) { val r = y * w; t[r + x] = (a.p[r + max(0, x - 1)] + 2 * a.p[r + x] + a.p[r + min(w - 1, x + 1)]) / 4 }
            for (y in 0 until h) { val u = max(0, y - 1) * w; val r = y * w; val d = min(h - 1, y + 1) * w; for (x in 0 until w) p[r + x] = (t[u + x] + 2 * t[r + x] + t[d + x]) / 4 }
            return Level(w, h, p) }
    }
}
