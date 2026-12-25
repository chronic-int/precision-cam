package com.precisioncam.core.video

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max

/**
 * Finds out how the camera itself changed light and colour from one frame to the next. Both frames are laid over each other with
 * their measured movement, so the same things are compared: a white wall that comes into the picture is no change, a camera that reacts to it is.
 * Everything is counted in steps of ln(v / (1 - v)), where brightening a picture without burning its white is a plain addition.
 */
class EvenMeter {
    private var before: FloatArray? = null
    /** [colours] are SIDE x SIDE places in red, green and blue, 0..255, rows from the top. [aspect] is height by width. Null when nothing can be said. */
    fun next(colours: ByteArray, motion: FrameMotion, aspect: Double): FloatArray? {
        require(colours.size == SIDE * SIDE * 3)
        val now = FloatArray(colours.size) { val v = colours[it].toInt() and 255; if (v in LOWEST..HIGHEST) STEPS[v] else Float.NaN }
        val last = before; before = now
        if (last == null || motion.trust < 0.3) return null
        val found = Array(3) { FloatArray(SIDE * SIDE) }; var n = 0
        for (y in 0 until SIDE) for (x in 0 until SIDE) {
            val px = (x + 0.5) / SIDE - 0.5; val py = ((y + 0.5) / SIDE - 0.5) * aspect
            val u = (px + motion.x + motion.scale * px - motion.angle * py + 0.5) * SIDE - 0.5; val v = ((py + motion.y + motion.angle * px + motion.scale * py) / aspect + 0.5) * SIDE - 0.5
            if (u < 0 || v < 0 || u >= SIDE - 1 || v >= SIDE - 1) continue
            val iu = u.toInt(); val iv = v.toInt(); val fu = (u - iu).toFloat(); val fv = (v - iv).toFloat(); val at = (iv * SIDE + iu) * 3; val from = (y * SIDE + x) * 3; var good = true
            for (c in 0..2) { val a = now[at + c] * (1 - fu) + now[at + 3 + c] * fu; val b = now[at + SIDE * 3 + c] * (1 - fu) + now[at + SIDE * 3 + 3 + c] * fu; val d = a * (1 - fv) + b * fv - last[from + c]
                if (d.isNaN()) { good = false; break }; found[c][n] = d }
            if (good) n++
        }
        if (n < SIDE * SIDE / 12) return null
        return FloatArray(3) { found[it].sort(0, n); val k = n / 4; var sum = 0f; for (i in k until n - k) sum += found[it][i]; (sum / (n - 2 * k)).coerceIn(-MOST_STEP, MOST_STEP) }
    }
    companion object {
        const val SIDE = 40; private const val LOWEST = 14; private const val HIGHEST = 238; private const val MOST_STEP = 0.5f
        private val STEPS = FloatArray(256) { val v = it.coerceIn(1, 254) / 255.0; ln(v / (1 - v)).toFloat() }
    }
}

/**
 * Takes the pumping out of a recording: light follows a change of scene over seconds instead of jumping, and colours hardly move at all.
 * The whole recording is known, so the change begins before the camera's own.
 */
object EvenPath {
    /** One factor for red, green and blue of every frame, for [apply]. [changes] come from an [EvenMeter], [times] are in microseconds. */
    fun plan(changes: List<FloatArray?>, times: LongArray): List<FloatArray> {
        require(changes.size == times.size); val n = times.size; if (n < 3) return List(n) { floatArrayOf(1f, 1f, 1f) }
        fun path(value: (FloatArray) -> Double): DoubleArray { var sum = 0.0; return DoubleArray(n) { if (it > 0) changes[it]?.let { c -> sum += value(c) }; sum } }
        fun light(c: FloatArray) = 0.3 * c[0] + 0.59 * c[1] + 0.11 * c[2]
        val light = held(path(::light), times, LIGHT_SECONDS, MOST_LIGHT); val red = held(path { it[0] - light(it) }, times, COLOUR_SECONDS, MOST_COLOUR); val blue = held(path { it[2] - light(it) }, times, COLOUR_SECONDS, MOST_COLOUR)
        // Green goes against the other two, so that evening the colours leaves the light alone.
        return List(n) { val green = -(0.3 * red[it] + 0.11 * blue[it]) / 0.59; floatArrayOf(exp(light[it] + red[it]).toFloat(), exp(light[it] + green).toFloat(), exp(light[it] + blue[it]).toFloat()) }
    }
    /** What has to be added to [path] to make it calm. */
    private fun held(path: DoubleArray, times: LongArray, seconds: Double, most: Double): DoubleArray {
        val calm = smooth(smooth(path, times, seconds * 0.7), times, seconds * 0.7)
        // A large correction bends into its limit; stopping there at once would be seen.
        return DoubleArray(path.size) { val d = calm[it] - path[it]; most * kotlin.math.tanh(d / most) }
    }
    /** Weighted by time. At both ends the line goes on as it came, so a recording's first second is not pulled aside. */
    private fun smooth(path: DoubleArray, times: LongArray, seconds: Double): DoubleArray {
        val reach = seconds * 3e6; var from = 0; val n = path.size
        return DoubleArray(n) { i -> while (times[i] - times[from] > reach) from++
            var w0 = 0.0; var w1 = 0.0; var w2 = 0.0; var s0 = 0.0; var s1 = 0.0; var j = from
            while (j < n && times[j] - times[i] <= reach) { val t = (times[j] - times[i]) / (seconds * 1e6); val w = exp(-t * t / 2); w0 += w; w1 += w * t; w2 += w * t * t; s0 += w * path[j]; s1 += w * t * path[j]; j++ }
            val whole = w0 * w2 - w1 * w1; val slope = if (whole > 1e-9) (w0 * s1 - w1 * s0) / whole else 0.0
            // Only half of the way: a full line would carry a jump at the very end on.
            (s0 - slope * w1 * 0.5) / w0 }
    }
    /** The video program does the same with every pixel; white stays white. */
    fun apply(v: Float, gain: Float): Float = gain * v / (1 + (gain - 1) * v)
    /** Whether anybody would see it. */
    fun worth(gains: List<FloatArray>) = gains.any { g -> max(abs(g[0] - 1), max(abs(g[1] - 1), abs(g[2] - 1))) > 0.012f }
    private const val LIGHT_SECONDS = 1.1; private const val COLOUR_SECONDS = 3.0; private const val MOST_LIGHT = 0.75; private const val MOST_COLOUR = 0.24
}
