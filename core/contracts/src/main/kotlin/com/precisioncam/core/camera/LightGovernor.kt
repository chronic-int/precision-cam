package com.precisioncam.core.camera

import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** What the viewfinder shows, in levels from 0 to 255 and shares from 0 to 1. */
data class SceneReading(/** Brightness of a face, or null when nobody is seen. */ val face: Int?, val middle: Int, /** Brightness in the centre of the picture. */ val centre: Int,
    val clipped: Double, /** How crisp the crispest edges are; blur of any kind lowers it. */ val crisp: Double, /** How much changed since the reading before. */ val change: Double,
    /** Share of the picture in which there are edges: high for a landscape or a room, low for one thing before a plain ground. */ val spread: Double = 0.0)

/**
 * Automatic exposure measures the whole picture, so a person before a window becomes a silhouette. This moves the phone's own exposure
 * compensation step by step until the person can be seen, and gives it back as soon as it is no longer needed. It only looks at the result,
 * so it works on every phone that has the compensation, whatever that phone does with it. Not thread safe.
 */
class LightGovernor {
    /** Range and step of the phone's compensation. [most] is the brightening, in exposure steps, that the mode allows. */
    data class Reach(val lowest: Int, val highest: Int, val step: Double, val most: Double, /** Brightness that a face should reach. */ val target: Double = TARGET,
        /** The largest change at once, in exposure steps. */ val pace: Double = MOST_AT_ONCE) { init { require(step > 0 && lowest <= highest) } }
    /** Index that is wanted now; 0 is the phone's own decision. */
    var index = 0; private set
    private var changedAt = Long.MIN_VALUE / 2
    private var seenAt = Long.MIN_VALUE / 2
    fun reset() { index = 0; changedAt = Long.MIN_VALUE / 2; seenAt = Long.MIN_VALUE / 2 }

    /** Returns true when [index] changed. */
    fun next(reading: SceneReading, reach: Reach, nowMillis: Long): Boolean {
        // A phone needs a moment until its picture shows what was asked for.
        if (nowMillis - changedAt < SETTLE_MILLIS) return false
        val now = index * reach.step; val face = reading.face
        // White that is gone cannot be brought back, while a face that is a little dark can still be opened afterwards. So the more of the picture burns, the less is asked.
        val target = reach.target * (1 - 0.35 * ((reading.clipped - 0.12) / 0.14).coerceIn(0.0, 1.0)); val dark = target * 0.75; val bright = target * 1.34
        val wish = if (face != null) { seenAt = nowMillis
            when {
                face < dark -> min(reach.pace, log2(target / max(4, face)) * 1.1)
                face > BURNT -> -min(reach.pace, log2(face / 185.0) * 2.2 + 0.2)
                // Good again with help: take back only what is too much.
                now > 0 && face > bright -> -min(min(now, reach.pace), log2(face / target) * 0.9)
                now < 0 && face < target -> min(-now, 0.4)
                else -> 0.0
            }
        } else if (nowMillis - seenAt < LOST_MILLIS) 0.0
        else when {
            // Nobody there: a dark subject in the middle before something bright, or a picture that burns out.
            reading.centre < 42 && reading.clipped > 0.05 && now < 0.7 -> 0.35
            // White that burnt out stays white, while the finishing of a photo opens what is only dark. So a photo gives way earlier than a video.
            reading.clipped > (if (reach.most < 1) 0.09 else 0.24) && reading.centre > (if (reach.most < 1) 62 else 120) && now > -0.95 -> -0.35
            now > 0 && (now > 0.7 || reading.centre > 80 || reading.clipped < 0.01) -> -min(now, min(0.7, reach.pace))
            now < 0 && (reading.clipped < 0.03 || reading.centre < 45) -> min(-now, 0.35)
            else -> 0.0
        }
        if (wish == 0.0) return false
        val wanted = (now + wish).coerceIn(-1.0, reach.most)
        var next = (wanted / reach.step).roundToInt().coerceIn(max(reach.lowest, -99), max(reach.lowest, min(reach.highest, (reach.most / reach.step + 1e-9).toInt())))
        // Coarse steps must not swallow a wish that is still too small for one.
        if (next == index && abs(wish) >= reach.step * 0.5) next = (index + if (wish > 0) 1 else -1).takeIf { it * reach.step <= reach.most + 1e-9 && it * reach.step >= -1.0 - 1e-9 && it in reach.lowest..reach.highest } ?: index
        if (next == index) return false
        index = next; changedAt = nowMillis; return true
    }
    companion object {
        const val DARK = 66; const val BRIGHT = 118; const val BURNT = 205; const val TARGET = 88.0
        const val SETTLE_MILLIS = 380L; const val LOST_MILLIS = 1_200L; private const val MOST_AT_ONCE = 0.8
        /** While a video is recorded every change can be seen, so the light glides instead of jumping. */ const val RECORDING_PACE = 0.34
        const val VIDEO = 2.0
        /** A photo is finished right afterwards, where the shadows are opened without costing the sky, so less is needed at the camera. */ const val PHOTO = 0.8; const val PHOTO_TARGET = 74.0
    }
}

/**
 * Notices that the lens stays wrong after the camera was turned to something else, which many phones do not notice themselves while the
 * light changes at the same moment, and asks for one new search. Not thread safe.
 */
class FocusWatch {
    private var softSince: Long? = null
    private var searchedAt = Long.MIN_VALUE / 2
    private var best = 0.0
    private var moved = true
    fun reset() { softSince = null; best = 0.0; moved = true }
    /** True when a new search should start. A [recording] shows every search, so it gets fewer. */
    fun next(reading: SceneReading, phase: FocusPhase, recording: Boolean, nowMillis: Long): Boolean {
        // While the camera moves, blur says nothing about the lens.
        if (reading.change > STILL) { softSince = null; moved = true; best = 0.0; return false }
        best = max(best * 0.995, reading.crisp)
        val soft = phase == FocusPhase.MISSED || phase != FocusPhase.SEARCHING && moved && reading.crisp < SOFT || phase != FocusPhase.SEARCHING && best > SOFT && reading.crisp < best * 0.62
        if (!soft) { softSince = null; if (reading.crisp >= SOFT) moved = false; return false }
        val since = softSince ?: nowMillis.also { softSince = it }
        if (nowMillis - since < PATIENCE_MILLIS || nowMillis - searchedAt < if (recording) 6_000 else 3_000) return false
        // One search per view: if it finds nothing sharp, there is nothing sharp to find.
        searchedAt = nowMillis; softSince = null; moved = false; best = 0.0; return true
    }
    companion object { const val STILL = 9.0; const val SOFT = 0.42; const val PATIENCE_MILLIS = 700L }
}

/** Reads one small upright picture of the viewfinder. */
class SceneMeter(private val side: Int) {
    private var before: IntArray? = null
    fun reset() { before = null }
    fun read(pixels: IntArray, face: Int?): SceneReading {
        require(pixels.size == side * side)
        val light = IntArray(pixels.size) { val p = pixels[it]; ((p shr 16 and 255) * 77 + (p shr 8 and 255) * 150 + (p and 255) * 29) shr 8 }
        val all = IntArray(256); val inner = IntArray(256); val low = side / 4; val high = side - low
        for (i in light.indices) { all[light[i]]++; if (i % side in low until high && i / side in low until high) inner[light[i]]++ }
        fun middle(counts: IntArray): Int { val half = counts.sum() / 2; var sum = 0; for (v in 0..255) { sum += counts[v]; if (sum > half) return v }; return 255 }
        // Edges: the step to the next pixel compared with the step across four. A crisp edge is all in one step.
        val near = IntArray(256); val far = IntArray(256); var n = 0
        for (y in 2 until side - 6 step 2) for (x in 2 until side - 6) { val at = y * side + x
            val wide = abs(light[at + 4] - light[at]); if (wide < 24) continue
            near[maxOf(abs(light[at + 1] - light[at]), abs(light[at + 2] - light[at + 1]), abs(light[at + 3] - light[at + 2]), abs(light[at + 4] - light[at + 3])).coerceAtMost(255)]++; far[wide]++; n++ }
        // The most contrasting third of all edges speaks for the lens. Without edges nothing can be said.
        fun upper(counts: IntArray): Double { var left = max(1, n / 3); var sum = 0.0; val of = left; for (v in 255 downTo 0) { val take = min(left, counts[v]); sum += take.toDouble() * v; left -= take; if (left == 0) break }; return sum / of }
        val crisp = if (n < side) 1.0 else upper(near) / upper(far)
        // Sixty-four fields, each with or without edges.
        var filled = 0; val field = side / 8
        for (row in 0 until 8) for (column in 0 until 8) { var edges = 0
            for (y in row * field until row * field + field step 2) for (x in column * field until column * field + field - 2 step 2) { val at = y * side + x; if (abs(light[at + 2] - light[at]) > 14) edges++ }
            if (edges > field * field / 4 / 12) filled++ }
        val last = before; var change = 0.0; if (last != null) { val shift = light.average() - last.average(); for (i in light.indices step 5) change += abs(light[i] - last[i] - shift); change /= (light.size + 4) / 5 }
        before = light
        return SceneReading(face, middle(all), middle(inner), (all.drop(248).sum()).toDouble() / light.size, crisp, if (last == null) 99.0 else change, filled / 64.0)
    }
}

/**
 * Evens out the light of the viewfinder from place to place: dark corners are opened and glaring ones held back, the way the finished
 * photo will be. Gives one factor for each of [SIDE] x [SIDE] fields, which change slowly so that nothing flickers. Not thread safe.
 */
class ViewfinderBalance {
    private var gains: FloatArray? = null
    fun reset() { gains = null }
    fun next(pixels: IntArray, side: Int): FloatArray {
        require(side % SIDE == 0 && pixels.size == side * side); val field = side / SIDE; val sums = FloatArray(SIDE * SIDE)
        for (i in pixels.indices) { val p = pixels[i]; sums[i / side / field * SIDE + i % side / field] += (((p shr 16 and 255) * 77 + (p shr 8 and 255) * 150 + (p and 255) * 29) shr 8).toFloat() }
        val dark = sums.count { it / (field * field) < 60 }.toFloat() / sums.size
        // Night should look like night: where nearly everything is dark, little is opened.
        val strength = 1 - ((dark - 0.6f) / 0.35f).coerceIn(0f, 1f) * 0.7f; val before = this.gains
        // Neighbours share their light and then their gain, so that no edge of a field shows.
        fun shared(of: FloatArray) = FloatArray(of.size) { i -> val x = i % SIDE; val y = i / SIDE; var sum = 0f; var weight = 0f
            for (b in max(0, y - 1)..min(SIDE - 1, y + 1)) for (a in max(0, x - 1)..min(SIDE - 1, x + 1)) { val w = if (a == x && b == y) 2f else 1f; sum += of[b * SIDE + a] * w; weight += w }; sum / weight }
        val level = shared(sums); val gains = shared(FloatArray(level.size) { i -> val v = level[i] / (field * field)
            if (v < MIDDLE) 1 + strength * MOST * (1 - v / MIDDLE) * min(1f, v / 10f) else 1 - ((v - 200) / 55f).coerceIn(0f, 1f) * 0.10f })
        return FloatArray(gains.size) { i -> val gain = gains[i]
            before?.let { it[i] + (gain - it[i]) * 0.35f } ?: gain }.also { this.gains = it }
    }
    companion object { const val SIDE = 16; private const val MIDDLE = 100f; /** The most that a dark field gains. */ const val MOST = 0.75f }
}
