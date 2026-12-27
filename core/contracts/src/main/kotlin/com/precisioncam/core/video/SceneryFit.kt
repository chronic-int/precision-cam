package com.precisioncam.core.video

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Lays the scenery of two frames over each other as a whole. A bare wall has hardly a corner to follow, but its soft edges and
 * shadows together say where it went. Every place counts, except where [hidden] says that a person stands before it.
 *
 * What nothing in the picture can tell is not guessed: that part of the movement stays zero, and trust says so.
 */
class SceneryFit {
    private var gx = FloatArray(0); private var gy = FloatArray(0); private var errors = FloatArray(0); private var picked = IntArray(0)
    private val a = Array(6) { DoubleArray(6) }; private val b = DoubleArray(6); private val m = DoubleArray(6)
    private var count = 0; private var spread = 0.0; private var shared = 0.0

    /** [hidden] has one value for every place of the frame at half its size, rows from the top. [guesses] are movements to start from. */
    fun fit(before: MotionMeter.Prepared, now: MotionMeter.Prepared, hidden: BooleanArray?, guesses: List<FrameMotion>): FrameMotion {
        val last = before.levels; val next = now.levels; val w = last[0].w
        // At the smallest size every start is tried; only the best one is worth refining.
        val top = last.size - 1; val best = DoubleArray(6); var least = Double.MAX_VALUE; prepare(last[top], hidden, w, top); if (count < FEWEST) return FrameMotion.NONE
        val small = last[top].w; val starts = mutableListOf(FrameMotion(0.0, 0.0))
        // Two starts within half a pixel of each other lead to the same place.
        for (g in guesses) if (g.trust > 0 && starts.none { abs(it.x - g.x) * small < 0.5 && abs(it.y - g.y) * small < 0.5 && abs(it.angle - g.angle) * small < 1.5 }) starts += g
        for (guess in starts) {
            start(guess, small); for (round in 0 until 5) if (!step(last[top], next[top], true)) break
            step(last[top], next[top], false)
            // Standing still is preferred when a wall fits anywhere.
            val value = spread / max(0.25, shared) + 0.02 * (abs(m[2]) + abs(m[3])); if (value < least) { least = value; m.copyInto(best) }
        }
        if (least == Double.MAX_VALUE) return FrameMotion.NONE
        best.copyInto(m); var sure = 0.0
        for (level in top - 1 downTo 1) {
            m[2] *= last[level].w.toDouble() / last[level + 1].w; m[3] *= last[level].w.toDouble() / last[level + 1].w; prepare(last[level], hidden, w, level); if (count < FEWEST) return FrameMotion.NONE
            for (round in 0 until 4) if (!step(last[level], next[level], true)) break
            if (level == 1) sure = known()
        }
        val wide = last[1].w.toDouble()
        if (abs(m[0]) > 0.15 * wide / 3 || abs(m[1]) > 0.2 * wide / 3 || shared < 0.3) return FrameMotion.NONE
        return FrameMotion(m[2] / wide, m[3] / wide, m[1] / (wide / 3), m[0] / (wide / 3), trust = min(1.0, shared) * sure, noise = spread)
    }
    private fun start(guess: FrameMotion, w: Int) { m.fill(0.0); m[0] = guess.scale * w / 3; m[1] = guess.angle * w / 3; m[2] = guess.x * w; m[3] = guess.y * w }
    /** Slopes of the earlier frame, once for each size, and the list of places that may count. */
    private fun prepare(l: MotionMeter.Level, hidden: BooleanArray?, full: Int, level: Int) {
        val n = l.w * l.h; if (gx.size < n) { gx = FloatArray(n); gy = FloatArray(n); errors = FloatArray(n); picked = IntArray(n) }
        val half = full / 2; count = 0; val stride = if (level == 1) 2 else 1; val p = l.p
        for (y in 1 until l.h - 1) { var x = 1 + if (stride == 2) y % 2 else 0
            while (x < l.w - 1) { val at = y * l.w + x
                val seen = hidden == null || !hidden[min(hidden.size / half - 1, if (level == 0) y / 2 else y shl (level - 1)) * half + min(half - 1, if (level == 0) x / 2 else x shl (level - 1))]
                if (seen) { gx[at] = (p[at + 1] - p[at - 1]) / 2; gy[at] = (p[at + l.w] - p[at - l.w]) / 2; picked[count++] = at }
                x += stride } }
    }
    /** One step towards the best cover, counted in pixels of this size. The last pass only measures. */
    private fun step(l: MotionMeter.Level, n: MotionMeter.Level, move: Boolean): Boolean {
        val w = l.w; val h = l.h; val radius = w / 3f; val half = w / 2f; val high = h / 2f; val p = l.p; val q = n.p
        val m0 = (m[0] / radius).toFloat(); val m1 = (m[1] / radius).toFloat(); val m2 = m[2].toFloat(); val m3 = m[3].toFloat(); val gain = (1 + m[4]).toFloat(); val bias = m[5].toFloat(); var inside = 0; var sum = 0.0
        for (k in 0 until count) { val at = picked[k]; val cx = at % w + 0.5f - half; val cy = at / w + 0.5f - high; val sx = at % w + m0 * cx - m1 * cy + m2; val sy = at / w + m1 * cx + m0 * cy + m3
            if (sx < 1 || sy < 1 || sx >= w - 2 || sy >= h - 2) { errors[k] = Float.NaN; continue }
            val ix = sx.toInt(); val iy = sy.toInt(); val fx = sx - ix; val fy = sy - iy; val o = iy * w + ix
            val v = (q[o] * (1 - fx) + q[o + 1] * fx) * (1 - fy) + (q[o + w] * (1 - fx) + q[o + w + 1] * fx) * fy
            errors[k] = v - p[at] * gain - bias; inside++; sum += min(12f, abs(errors[k])) }
        if (inside < FEWEST) { shared = 0.0; return false }
        // Typical difference without the places that something else covers: twice taken, each time without the far ones.
        var typical = max(0.4, sum / inside); repeat(2) { var s = 0.0; var c = 0; for (k in 0 until count) { val e = abs(errors[k]); if (e < 2.5 * typical) { s += e; c++ } }; typical = max(0.4, s / max(1, c)) }
        spread = typical; val limit = (4.5 * typical).toFloat(); for (row in a) row.fill(0.0); b.fill(0.0); var agreed = 0.0
        val r = FloatArray(6)
        var s00 = 0.0; var s01 = 0.0; var s02 = 0.0; var s03 = 0.0; var s04 = 0.0; var s05 = 0.0; var s11 = 0.0; var s12 = 0.0; var s13 = 0.0; var s14 = 0.0; var s15 = 0.0; var s22 = 0.0; var s23 = 0.0; var s24 = 0.0; var s25 = 0.0; var s33 = 0.0; var s34 = 0.0; var s35 = 0.0; var s44 = 0.0; var s45 = 0.0; var s55 = 0.0
        var b0 = 0.0; var b1 = 0.0; var b2 = 0.0; var b3 = 0.0; var b4 = 0.0; var b5 = 0.0
        for (k in 0 until count) { val e = errors[k]; if (!(abs(e) < limit)) continue; val at = picked[k]; val t = e / limit; val u = (1 - t * t) * (1 - t * t); agreed += u
            val px = (at % w + 0.5f - half) / radius; val py = (at / w + 0.5f - high) / radius; val x = gx[at]; val y = gy[at]
            val r0 = x * px + y * py; val r1 = y * px - x * py; val r4 = -(p[at] - 128f) / 64f; val r5 = -1f
            s00 += u * r0 * r0; s01 += u * r0 * r1; s02 += u * r0 * x; s03 += u * r0 * y; s04 += u * r0 * r4; s05 += u * r0 * r5; s11 += u * r1 * r1; s12 += u * r1 * x; s13 += u * r1 * y; s14 += u * r1 * r4; s15 += u * r1 * r5
            s22 += u * x * x; s23 += u * x * y; s24 += u * x * r4; s25 += u * x * r5; s33 += u * y * y; s34 += u * y * r4; s35 += u * y * r5; s44 += u * r4 * r4; s45 += u * r4 * r5; s55 += u
            val d = u * e; b0 -= d * r0; b1 -= d * r1; b2 -= d * x; b3 -= d * y; b4 -= d * r4; b5 -= d * r5 }
        val all = doubleArrayOf(s00, s01, s02, s03, s04, s05, s11, s12, s13, s14, s15, s22, s23, s24, s25, s33, s34, s35, s44, s45, s55); var i = 0
        for (y in 0..5) for (x in y..5) { a[y][x] = all[i]; a[x][y] = all[i]; i++ }; b[0] = b0; b[1] = b1; b[2] = b2; b[3] = b3; b[4] = b4; b[5] = b5
        shared = agreed / inside / 0.72
        if (!move) return true
        // A little hold keeps a direction that nothing speaks about where it is.
        val hold = typical * typical; r[0] = 0f; val left = Array(6) { a[it].copyOf() }; for (k in 0..3) left[k][k] += hold * if (k < 2) 40 else 8; left[4][4] += 1.0; left[5][5] += 0.01
        val d = Small.solve(left, b); if (d.any { it.isNaN() }) return false
        for (k in 0..1) m[k] += d[k].coerceIn(-3.0, 3.0); for (k in 2..3) m[k] += d[k].coerceIn(-3.0, 3.0)
        // Light is counted about the middle grey.
        val g = d[4] / 64; m[4] = (m[4] + g).coerceIn(-0.3, 0.3); m[5] += d[5] - 128 * g
        return abs(d[0]) + abs(d[1]) + abs(d[2]) + abs(d[3]) > FINE
    }
    /** Takes back what nothing in the picture speaks about, and says how much was known. */
    private fun known(): Double {
        // What light alone would explain does not speak about movement.
        val light = arrayOf(doubleArrayOf(a[4][4] + 1e-3, a[4][5]), doubleArrayOf(a[5][4], a[5][5] + 1e-3)); val det = light[0][0] * light[1][1] - light[0][1] * light[1][0]; val left = Array(4) { DoubleArray(4) }
        for (y in 0..3) for (x in 0..3) { val u = (light[1][1] * a[4][x] - light[0][1] * a[5][x]) / det; val v = (light[0][0] * a[5][x] - light[1][0] * a[4][x]) / det; left[y][x] = a[y][4] * u + a[y][5] * v; left[y][x] = a[y][x] - left[y][x] }
        val (values, vectors) = Small.own(left); val part = DoubleArray(4); var least = 1.0
        for (k in 0..3) { // Neighbouring places repeat each other, so far fewer than all of them really count.
            val unsure = spread * 1.25 * sqrt(REPEATED / max(1e-6, values[k])); val sure = ((VAGUE - unsure) / (VAGUE - CLEAR)).coerceIn(0.0, 1.0)
            var along = 0.0; for (i in 0..3) along += vectors[i][k] * m[i]; for (i in 0..3) part[i] += vectors[i][k] * along * sure
            least = min(least, 1 - (1 - sure) * (vectors[2][k] * vectors[2][k] + vectors[3][k] * vectors[3][k]) * 0.6) }
        for (i in 0..3) m[i] = part[i]; return least
    }
    private companion object { const val FEWEST = 60; /** Pixels, below which another round changes nothing that counts. */ const val FINE = 0.02; const val REPEATED = 25.0; /** Uncertainty in pixels at half size. */ const val VAGUE = 0.6; const val CLEAR = 0.2 }
}

/** Small symmetric tables. */
internal object Small {
    fun solve(a: Array<DoubleArray>, b: DoubleArray): DoubleArray { val n = b.size; val l = Array(n) { DoubleArray(n) }; val y = DoubleArray(n)
        for (i in 0 until n) { for (j in 0..i) { var s = a[i][j]; for (k in 0 until j) s -= l[i][k] * l[j][k]; l[i][j] = if (i == j) sqrt(max(s, 1e-9)) else s / l[j][j] }; var s = b[i]; for (k in 0 until i) s -= l[i][k] * y[k]; y[i] = s / l[i][i] }
        for (i in n - 1 downTo 0) { var s = y[i]; for (k in i + 1 until n) s -= l[k][i] * y[k]; y[i] = s / l[i][i] }; return y }
    /** Values and vectors, by turning the largest corners away. */
    fun own(from: Array<DoubleArray>): Pair<DoubleArray, Array<DoubleArray>> { val n = from.size; val a = Array(n) { from[it].copyOf() }; val v = Array(n) { i -> DoubleArray(n) { if (it == i) 1.0 else 0.0 } }
        repeat(8) { for (p in 0 until n - 1) for (q in p + 1 until n) { if (abs(a[p][q]) < 1e-12) continue; val theta = (a[q][q] - a[p][p]) / (2 * a[p][q]); val t = (if (theta >= 0) 1 else -1) / (abs(theta) + sqrt(theta * theta + 1)); val c = 1 / sqrt(t * t + 1); val s = t * c
            for (k in 0 until n) { val x = a[k][p]; val y = a[k][q]; a[k][p] = c * x - s * y; a[k][q] = s * x + c * y }; for (k in 0 until n) { val x = a[p][k]; val y = a[q][k]; a[p][k] = c * x - s * y; a[q][k] = s * x + c * y }
            for (k in 0 until n) { val x = v[k][p]; val y = v[k][q]; v[k][p] = c * x - s * y; v[k][q] = s * x + c * y } } }
        return DoubleArray(n) { max(1e-9, a[it][it]) } to v }
}
