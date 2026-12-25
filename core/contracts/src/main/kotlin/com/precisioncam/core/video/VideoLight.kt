package com.precisioncam.core.video

import com.precisioncam.core.processing.PersonMap
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * How much every frame of a recording has to be opened, found with the whole recording at hand: the light already rises before
 * somebody steps in front of a window, and never jumps. 1 leaves a frame as it is.
 */
object LightPath {
    /** A face as bright as this needs no help. Skin of every tone lies above it in good light. */
    const val FACE = 80.0
    /** Beyond this a recording of eight bits shows more noise and steps than face. */
    const val MOST = 3.3
    /** What one frame needs. [face] is the brightness of a face in it, or null without one; [middle] the brightness that half of the picture exceeds. */
    fun need(face: Int?, middle: Int): Double {
        val scene = (78.0 / max(20, middle)).pow(0.3).coerceIn(1.0, 1.3)
        return if (face == null) scene else max((FACE / max(4, face)).pow(0.85).coerceIn(1.0, MOST), min(scene, 1.15))
    }
    /** [needs] smoothed over about a second around every frame. [times] are in microseconds. */
    fun smooth(needs: DoubleArray, times: LongArray, spread: Double = 0.4): DoubleArray {
        require(needs.size == times.size); val reach = (spread * 3e6).toLong(); var from = 0
        return DoubleArray(needs.size) { i -> while (times[i] - times[from] > reach) from++
            var sum = 0.0; var weight = 0.0; var j = from
            while (j < times.size && times[j] - times[i] <= reach) { val d = (times[j] - times[i]) / (spread * 1e6); val w = exp(-d * d / 2); sum += ln(needs[j]) * w; weight += w; j++ }
            exp(sum / weight) }
    }
    /** The brightness that [share] of the picture stays below. */
    fun level(grey: GreyFrame, share: Double): Int { val counts = IntArray(256); for (i in grey.data.indices step 7) counts[grey.data[i].toInt() and 255]++
        val wanted = counts.sum() * share; var sum = 0; for (v in 0..255) { sum += counts[v]; if (sum >= wanted) return v }; return 255 }
    /** The brightness of the face that [person] saw, in a [grey] frame that has to be turned clockwise by [turn] degrees to stand upright. */
    fun face(person: PersonMap, grey: GreyFrame, turn: Int): Int? = person.level { u, v ->
        val x = when (turn.mod(360)) { 90 -> v; 180 -> 1 - u; 270 -> 1 - v; else -> u }; val y = when (turn.mod(360)) { 90 -> 1 - u; 180 -> 1 - v; 270 -> u; else -> v }
        grey.data[min(grey.height - 1, (y * grey.height).toInt()) * grey.width + min(grey.width - 1, (x * grey.width).toInt())].toInt() and 255 }
}

/**
 * Splits a small grey frame into broad light that follows real edges and the detail on it, so that a dark face opens while the
 * window behind it stays as it is, without a bright rim between them. At every place the light is slope * brightness + offset.
 */
class LightField(val width: Int, val height: Int) {
    val slope = FloatArray(width * height); val offset = FloatArray(width * height)
    private val value = FloatArray(slope.size); private val square = FloatArray(slope.size); private val row = FloatArray(slope.size)
    private var known = false
    private fun box(p: FloatArray) {
        val r = RADIUS
        for (y in 0 until height) { val at = y * width; var sum = 0f; for (x in 0 until min(width, r)) sum += p[at + x]
            for (x in 0 until width) { if (x + r < width) sum += p[at + x + r]; if (x - r - 1 >= 0) sum -= p[at + x - r - 1]; row[at + x] = sum / (min(width - 1, x + r) - max(0, x - r) + 1) } }
        for (x in 0 until width) { var sum = 0f; for (y in 0 until min(height, r)) sum += row[y * width + x]
            for (y in 0 until height) { if (y + r < height) sum += row[(y + r) * width + x]; if (y - r - 1 >= 0) sum -= row[(y - r - 1) * width + x]; p[y * width + x] = sum / (min(height - 1, y + r) - max(0, y - r) + 1) } }
    }
    fun measure(grey: GreyFrame) {
        require(grey.width == width && grey.height == height)
        for (i in value.indices) { val v = (grey.data[i].toInt() and 255) / 255f; value[i] = v; square[i] = v * v }
        box(value); box(square)
        for (i in value.indices) { val a = max(0f, square[i] - value[i] * value[i]).let { it / (it + 0.0025f) }; square[i] = a; value[i] *= 1 - a }
        box(square); box(value)
        // What the frame before said counts as well, or noise would make the light tremble.
        val keep = if (known) 0.5f else 0f; for (i in value.indices) { slope[i] += (square[i] - slope[i]) * (1 - keep); offset[i] += (value[i] - offset[i]) * (1 - keep) }
        known = true
    }
    /** By how much a pixel of brightness [y] at place [at] is multiplied when the frame is opened by [gain]. The video program does the same. */
    fun gain(at: Int, y: Float, gain: Float): Float { val dark = (1 - (slope[at] * y + offset[at]).coerceIn(0f, 1f) / KNEE).coerceIn(0f, 1f); return gain.pow(dark.pow(1.5f)) }
    companion object { const val RADIUS = 10; /** From this light on nothing changes. */ const val KNEE = 0.62f }
}
