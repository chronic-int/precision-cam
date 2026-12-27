package com.precisioncam.core.video

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Where one steadied frame is taken from. A place in the finished picture, measured from its centre in parts of its width,
 * is turned by [angle], enlarged by [size] and moved by ([x], [y]). Rows further down were read later,
 * so each also moves by ([rowX], [rowY]) for one picture width of distance from the middle row.
 */
data class FramePlacement(val x: Double, val y: Double, val angle: Double, val size: Double, val rowX: Double = 0.0, val rowY: Double = 0.0) {
    /**
     * Where a place of this finished frame was in the finished frame before, which was taken from [before], for something that moved by [motion]
     * in the recording: four factors of a turn and two of a shift.
     */
    fun earlier(before: FramePlacement, motion: FrameMotion): FloatArray {
        // The calm path moved only by what the correction left of the real movement.
        val turn = motion.angle - (angle - before.angle); val grow = exp(motion.scale - (ln(size) - ln(before.size))); val dx = (motion.x - (x - before.x)) / size; val dy = (motion.y - (y - before.y)) / size; val c = cos(turn) / grow; val s = sin(turn) / grow
        return floatArrayOf(c.toFloat(), s.toFloat(), -s.toFloat(), c.toFloat(), (-c * dx - s * dy).toFloat(), (s * dx - c * dy).toFloat())
    }
    companion object { val WHOLE = FramePlacement(0.0, 0.0, 0.0, 1.0) }
}
data class SteadyPlan(val placements: List<FramePlacement>,
    /** Part of the width and height that every frame gives up on each side. */ val margin: Double,
    /** How much of the time between two frames the sensor needs to read one. Negative when it reads from below. */ val readout: Double,
    /** Trembling before and after, as the typical change of speed between frames in parts of the width. */ val before: Double, val after: Double)

/**
 * Turns the measured movement of a whole recording into the path of a camera that stands still, glides or turns evenly.
 * The recording is finished when this runs, so the path knows what comes next: a pan starts smoothly instead of being dragged behind.
 */
object SteadyPath {
    /** [widest] is the largest margin that may be spent; calm recordings give up less. */
    fun plan(measured: List<FrameMotion>, aspect: Double, widest: Double, rowsReadAcross: Boolean = false): SteadyPlan {
        require(aspect > 0 && widest in 0.0..0.25)
        val motions = bridged(measured); val n = motions.size
        if (n < 3) return SteadyPlan(List(n) { FramePlacement.WHOLE }, 0.0, 0.0, 0.0, 0.0)
        fun path(value: (FrameMotion) -> Double): DoubleArray { var sum = 0.0; return DoubleArray(n) { if (it > 0) sum += value(motions[it]); sum } }
        val x = path { it.x }; val y = path { it.y }; val angle = path { it.angle }; val scale = path { it.scale }
        val speedX = speed(x); val speedY = speed(y); val readout = if (rowsReadAcross) 0.0 else readout(motions, aspect)
        val before = trembling(x, y)
        var margin = widest; var best: List<FramePlacement>? = null; var bestAfter = 0.0
        // The widest margin shows what is possible; narrower ones are taken while they come close to it.
        for (part in doubleArrayOf(1.0, 0.75, 0.55, 0.4, 0.25)) { val m = widest * part
            val (placements, after) = place(m, x, y, angle, scale, speedX, speedY, readout, aspect)
            if (best == null) bestAfter = after else if (after > max(bestAfter * 1.25, STILL)) break
            best = placements; margin = m }
        // A tripod needs no help, and cropping would only cost sharpness.
        if (before < STILL) return SteadyPlan(List(n) { FramePlacement.WHOLE }, 0.0, readout, before, before)
        return SteadyPlan(checkNotNull(best), margin, readout, before, trembling(DoubleArray(n) { x[it] - best[it].x }, DoubleArray(n) { y[it] - best[it].y }))
    }
    private fun place(margin: Double, x: DoubleArray, y: DoubleArray, angle: DoubleArray, scale: DoubleArray, speedX: DoubleArray, speedY: DoubleArray, readout: Double, aspect: Double): Pair<List<FramePlacement>, Double> {
        val n = x.size; val kept = 1 - 2 * margin; val half = aspect / 2
        // Turning the picture uses up its corners, so it may take a little under half of the margin.
        val turn = min(margin * 0.7 * min(1.0, aspect), 0.06); val smoothAngle = smooth(angle, DoubleArray(n) { turn }); val smoothScale = smooth(scale, DoubleArray(n) { min(0.02, margin * 0.25) })
        val turned = DoubleArray(n) { angle[it] - smoothAngle[it] }; val size = DoubleArray(n) { kept * exp(scale[it] - smoothScale[it]) }
        fun room(at: Int, across: Boolean): Double { val c = abs(cos(turned[at])); val s = abs(sin(turned[at])); val rows = abs(readout) * abs(if (across) speedX[at] else speedY[at]) / 2
            return max(0.0, if (across) 0.5 - size[at] * (0.5 * c + half * s) - rows else half - size[at] * (0.5 * s + half * c) - rows) }
        val roomX = DoubleArray(n) { room(it, true) }; val roomY = DoubleArray(n) { room(it, false) }
        val (smoothX, smoothY) = calm(x, y, roomX, roomY)
        val list = List(n) { FramePlacement(x[it] - smoothX[it], y[it] - smoothY[it], turned[it], size[it], readout * speedX[it] / aspect, readout * speedY[it] / aspect) }
        return list to unrest(smoothX, smoothY) + trembling(smoothX, smoothY) / 5
    }
    /**
     * The calmest path while the hand only trembles. A wild swing needs more room than there is, and a camera that stands still until
     * the room runs out and then jumps after the hand looks worse than the swing itself. There the swing is followed and only the trembling on it goes.
     */
    private fun calm(x: DoubleArray, y: DoubleArray, roomX: DoubleArray, roomY: DoubleArray): Pair<DoubleArray, DoubleArray> {
        val n = x.size; val spreads = doubleArrayOf(1.2, 1.8, 2.6, 3.8, 5.5, 8.0, 12.0, 18.0); val xs = spreads.map { mean(x, it) }; val ys = spreads.map { mean(y, it) }
        val step = DoubleArray(n) { i -> var k = spreads.size - 1.0; for (s in spreads.indices) { var most = 0.0; for (j in max(0, i - HOLD)..min(n - 1, i + HOLD)) { val near = 1 - abs(j - i) / (HOLD + 1.0) * 0.4; most = max(most, near * max(abs(x[j] - xs[s][j]) / max(1e-6, roomX[j]), abs(y[j] - ys[s][j]) / max(1e-6, roomY[j]))) }
            if (most > 0.9) { k = s - 1.0; break } }; k }
        val even = mean(step, HOLD / 2.5)
        fun mixed(path: DoubleArray, all: List<DoubleArray>) = DoubleArray(n) { val k = even[it].coerceIn(-1.0, spreads.size - 1.0); val a = kotlin.math.floor(k).toInt(); val f = k - a; val low = if (a < 0) path[it] else all[a][it]; val high = all[min(a + 1, spreads.size - 1)][it]; low * (1 - f) + high * f }
        val swingX = mixed(x, xs); val swingY = mixed(y, ys)
        val stillX = smooth(x, roomX); val stillY = smooth(y, roomY)
        fun joined(path: DoubleArray, still: DoubleArray, swing: DoubleArray, room: DoubleArray) = DoubleArray(n) { val t = ((5.5 - even[it]) / 2).coerceIn(0.0, 1.0); val w = t * t * (3 - 2 * t); (still[it] + (swing[it] - still[it]) * w).coerceIn(path[it] - room[it], path[it] + room[it]) }
        return joined(x, stillX, swingX, roomX) to joined(y, stillY, swingY, roomY)
    }
    /** Weighted mean over about [spread] frames on each side. */
    private fun mean(p: DoubleArray, spread: Double): DoubleArray { val reach = (spread * 2.5).toInt(); val weight = DoubleArray(reach + 1) { exp(-it * it / (2 * spread * spread)) }; val n = p.size
        // At both ends as many frames are taken before as after, or a movement would be dragged aside there.
        return DoubleArray(n) { i -> val r = min(reach, min(i, n - 1 - i)); var sum = p[i]; var all = 1.0; for (k in 1..r) { sum += (p[i - k] + p[i + k]) * weight[k]; all += 2 * weight[k] }; sum / all } }
    /** A frame that is only a blur says nothing about its movement. The camera did not stand still then: it went on between what came before and after. */
    private fun bridged(motions: List<FrameMotion>): List<FrameMotion> { val known = motions.indices.filter { it > 0 && motions[it].trust >= 0.3 }; if (known.isEmpty()) return motions
        return motions.mapIndexed { i, m -> if (i == 0 || m.trust >= 0.3) m else { val a = known.lastOrNull { it < i }; val b = known.firstOrNull { it > i }; if (a == null || b == null || b - a > LONGEST_GAP) m
            else { val f = (i - a).toDouble() / (b - a); FrameMotion(motions[a].x * (1 - f) + motions[b].x * f, motions[a].y * (1 - f) + motions[b].y * f, motions[a].angle * (1 - f) + motions[b].angle * f, 0.0, trust = m.trust) } } } }
    /** Speed at the moment of each frame. Two neighbours on each side keep quick trembling from being underrated. */
    private fun speed(path: DoubleArray): DoubleArray { val last = path.size - 1
        return DoubleArray(path.size) { if (it in 2..last - 2) (8 * (path[it + 1] - path[it - 1]) - path[it + 2] + path[it - 2]) / 12 else (path[min(last, it + 1)] - path[max(0, it - 1)]) / (min(last, it + 1) - max(0, it - 1)) } }
    fun trembling(x: DoubleArray, y: DoubleArray): Double { if (x.size < 3) return 0.0; var sum = 0.0
        for (i in 1 until x.size - 1) { val a = x[i + 1] - 2 * x[i] + x[i - 1]; val b = y[i + 1] - 2 * y[i] + y[i - 1]; sum += a * a + b * b }
        return sqrt(sum / (x.size - 2)) }
    /** Trembling as a viewer judges it: a few wild swings, which no margin can hold, must not decide about all the calmer moments. */
    fun unrest(x: DoubleArray, y: DoubleArray): Double { if (x.size < 3) return 0.0
        val all = DoubleArray(x.size - 2) { sqrt((x[it + 2] - 2 * x[it + 1] + x[it]).let { a -> a * a } + (y[it + 2] - 2 * y[it + 1] + y[it]).let { b -> b * b }) }; all.sort()
        val most = max(4 * all[all.size / 2], STILL); return all.sumOf { min(it, most) } / all.size }
    /** Rows read later show a later place. Between two frames that leaves a slant exactly where the movement changed speed. */
    private fun readout(motions: List<FrameMotion>, aspect: Double): Double {
        fun path(value: (FrameMotion) -> Double): DoubleArray { var sum = 0.0; return DoubleArray(motions.size) { if (it > 0) sum += value(motions[it]); sum } }; val speedX = speed(path { it.x }); val speedY = speed(path { it.y })
        var product = 0.0; var square = 0.0; var slant = 0.0; var used = 0
        for (i in 2 until motions.size) { val m = motions[i]; if (m.trust < 0.5 || m.shear == 0.0 && m.stretch == 0.0) continue
            val a = (speedX[i] - speedX[i - 1]) / aspect; val b = (speedY[i] - speedY[i - 1]) / aspect; if (a * a + b * b > 0.01) continue
            product += m.shear * a + m.stretch * b; square += a * a + b * b; slant += m.shear * m.shear + m.stretch * m.stretch; used++ }
        if (used < 30 || square < 1e-7 * used || slant <= 0) return 0.0
        val value = product / square; val explained = product * product / (square * slant)
        return if (explained < 0.04 || abs(value) < 0.1) 0.0 else value.coerceIn(-0.95, 0.95)
    }

    /**
     * The calmest path that stays within [room] of the measured one. Calm means: standing still counts most, then even speed,
     * then speed that changes evenly, each as a sum of absolute values, which leaves long perfectly still stretches
     * instead of a constant slight sway. Solved by splitting: a banded system once, then alternating with simple limits.
     */
    fun smooth(path: DoubleArray, room: DoubleArray): DoubleArray {
        val n = path.size; val unit = room.average(); if (n < 5 || unit < 1e-7) return path.copyOf()
        val target = DoubleArray(n) { path[it] / unit }; val low = DoubleArray(n) { target[it] - room[it] / unit }; val high = DoubleArray(n) { target[it] + room[it] / unit }
        val operators = arrayOf(doubleArrayOf(-1.0, 1.0), doubleArrayOf(1.0, -2.0, 1.0), doubleArrayOf(-1.0, 3.0, -3.0, 1.0)); val cost = doubleArrayOf(10.0, 1.0, 100.0); val stiff = doubleArrayOf(60.0, 60.0, 2000.0); val tie = 1.0
        val band = Array(4) { DoubleArray(n) }; for (i in 0 until n) band[0][i] = tie
        for (o in operators.indices) { val d = operators[o]; for (i in 0 until n - d.size + 1) for (a in d.indices) for (b in 0..a) band[a - b][i + b] += stiff[o] * d[a] * d[b] }
        // Banded factorisation, lower part by distance from the diagonal.
        for (i in 0 until n) { for (k in 1..min(3, i)) band[0][i] -= band[k][i - k] * band[k][i - k]; band[0][i] = sqrt(band[0][i])
            for (j in 1..min(3, n - 1 - i)) { for (k in 1..min(3 - j, i)) band[j][i] -= band[k + j][i - k] * band[k][i - k]; band[j][i] /= band[0][i] } }
        var s = start(target, low, high); val z = Array(3) { o -> DoubleArray(n - operators[o].size + 1) }; val u = Array(3) { o -> DoubleArray(z[o].size) }; val box = s.copyOf(); val v = DoubleArray(n)
        for (o in 0..2) { val d = operators[o]; for (i in z[o].indices) { var sum = 0.0; for (a in d.indices) sum += d[a] * s[i + a]; z[o][i] = sum } }
        val right = DoubleArray(n)
        repeat(ROUNDS) {
            for (i in 0 until n) right[i] = tie * (box[i] - v[i])
            for (o in 0..2) { val d = operators[o]; for (i in z[o].indices) { val t = stiff[o] * (z[o][i] - u[o][i]); for (a in d.indices) right[i + a] += d[a] * t } }
            for (i in 0 until n) { var t = right[i]; for (k in 1..min(3, i)) t -= band[k][i - k] * right[i - k]; right[i] = t / band[0][i] }
            for (i in n - 1 downTo 0) { var t = right[i]; for (k in 1..min(3, n - 1 - i)) t -= band[k][i] * right[i + k]; right[i] = t / band[0][i] }
            s = right.copyOf()
            for (i in 0 until n) { val t = s[i] + v[i]; box[i] = t.coerceIn(low[i], high[i]); v[i] = t - box[i] }
            for (o in 0..2) { val d = operators[o]; val limit = cost[o] / stiff[o] * SOFT; for (i in z[o].indices) { var t = u[o][i]; for (a in d.indices) t += d[a] * s[i + a]
                val kept = if (t > limit) t - limit else if (t < -limit) t + limit else 0.0; u[o][i] = t - kept; z[o][i] = kept } }
        }
        return DoubleArray(n) { s[it].coerceIn(low[it], high[it]) * unit }
    }
    /** An ordinary moving average within the limits, close enough to start from. */
    private fun start(path: DoubleArray, low: DoubleArray, high: DoubleArray): DoubleArray { var s = path.copyOf(); val n = s.size
        for (reach in intArrayOf(30, 15, 8)) { val sum = DoubleArray(n + 1); for (i in 0 until n) sum[i + 1] = sum[i] + s[i]
            s = DoubleArray(n) { val r = min(reach, min(it, n - 1 - it)); ((sum[it + r + 1] - sum[it - r]) / (2 * r + 1)).coerceIn(low[it], high[it]) } }
        return s }
    /** Changes of speed below this are not seen: a twentieth of a percent of the width. */
    const val STILL = 0.0003
    private const val HOLD = 20; private const val ROUNDS = 700; private const val LONGEST_GAP = 12; private const val SOFT = 0.02
}
