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
    fun need(face: Int?, middle: Int, wanted: Double = FACE): Double {
        val scene = (78.0 / max(20, middle)).pow(0.3).coerceIn(1.0, 1.3)
        return if (face == null) scene else { val more = (wanted / max(4, face)).pow(0.85)
            // [LightField.gain] gives a place the less of it the brighter it is, so a face that is only half dark has to ask for more.
            val given = (1 - face / 255.0 / LightField.KNEE).coerceIn(0.05, 1.0).pow(1.5); max(more.pow((1 / given).coerceAtMost(2.4)).coerceIn(1.0, MOST), min(scene, 1.15)) }
    }
    /**
     * How bright this person's face should be: as it is in the better lit moments of the same recording. Skin of every tone keeps its own
     * brightness that way, and turning away from the window does not turn the person into somebody else.
     */
    fun wanted(faces: List<Int>): Double = if (faces.isEmpty()) FACE else faces.sorted()[faces.size * 7 / 10].toDouble().coerceIn(FACE, 125.0)
    /**
     * The exposure of the whole frame for a face that is far from [wanted], as a factor for [EvenPath.apply], where white stays white. It goes half of the way;
     * [need] does the rest for the dark parts alone, so the scenery behind does not burn out for the face.
     */
    fun expose(face: Int, wanted: Double): Double { fun odds(v: Double) = (v / 255).coerceIn(0.01, 0.97).let { it / (1 - it) }
        val to = if (face > wanted * 1.15) wanted * 1.15 else if (face < wanted * 0.95) wanted * 0.95 else return 1.0
        return (odds(to) / odds(face.toDouble())).pow(0.55).coerceIn(0.5, 1.6) }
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

/** The colour of a face, 0..255 for each part, and how dark the darkest places of the person are. */
class FaceColour(val red: Float, val green: Float, val blue: Float, val dark: Float) {
    companion object {
        /** [pixels] is a picture of [side] x [side], [turn] what sets it upright. Null when too little of the face is seen. */
        fun of(person: PersonMap, pixels: IntArray, side: Int, turn: Int): FaceColour? {
            val n = person.side; val head = person.head; val found = IntArray(head.size / 2 + 1); var seen = 0; val body = IntArray(256); var all = 0
            for (i in head.indices step 2) { if (person.whole[i] < 0.8f) continue; val u = (i % n + 0.5f) / n; val v = (i / n + 0.5f) / n
                val x = when (turn.mod(360)) { 90 -> v; 180 -> 1 - u; 270 -> 1 - v; else -> u }; val y = when (turn.mod(360)) { 90 -> 1 - u; 180 -> 1 - v; 270 -> u; else -> v }
                val c = pixels[min(side - 1, (y * side).toInt()) * side + min(side - 1, (x * side).toInt())]; body[grey(c)]++; all++; if (head[i]) found[seen++] = c }
            if (seen < 60) return null
            // Hair and beard are the darker part of a head, reflections on glasses the brightest.
            val sorted = found.copyOf(seen).sortedBy(::grey).subList(seen * 45 / 100, seen * 85 / 100); fun middle(shift: Int) = sorted.map { it shr shift and 255 }.sorted().let { it[it.size / 2].toFloat() }
            var dark = 0; var sum = 0; while (dark < 255) { sum += body[dark]; if (sum > all / 40) break; dark++ }
            return FaceColour(middle(16), middle(8), middle(0), dark.toFloat())
        }
        private fun grey(c: Int) = ((c shr 16 and 255) * 77 + (c shr 8 and 255) * 150 + (c and 255) * 29) shr 8
    }
}

/**
 * Keeps a person's colour the same from the first to the last frame. A window behind them throws a bluish veil over the lens, which makes
 * dark things grey and skin pale. The recording itself tells how this skin looks without it.
 */
object PersonColour {
    class Plan(/** Red, green and blue that are taken away from every frame, 0..1. */ val veil: List<FloatArray>, /** Strength of warm colours after that; 1 leaves them. */ val warmth: FloatArray,
        /** How bright the skin is compared with what [LightPath.face] says, for every frame. */ val skin: FloatArray)
    /** [looks] are frames, the face that was seen there and what [LightPath.face] said about it. [even] are the factors of [EvenPath], if any. */
    fun plan(looks: List<Triple<Int, FaceColour, Int?>>, times: LongArray, even: List<FloatArray>): Plan {
        val n = times.size; val none = FloatArray(3); if (looks.isEmpty()) return Plan(List(n) { none }, FloatArray(n) { 1f }, FloatArray(n) { 1f })
        fun parts(c: FaceColour) = floatArrayOf(c.red, c.green, c.blue)
        fun light(c: FloatArray) = 0.3f * c[0] + 0.59f * c[1] + 0.11f * c[2]
        fun middle(v: List<Float>) = v.sorted()[v.size / 2]
        val skins = looks.map { (_, c, level) -> if (level == null) 1f else (light(parts(c)) / max(1, level)).coerceIn(0.6f, 1.15f) }
        val red = middle(looks.map { it.second.red / max(1f, it.second.green) }); val blue = middle(looks.map { it.second.blue / max(1f, it.second.green) })
        val usual = floatArrayOf(red, 1f, blue).let { u -> val l = light(u); FloatArray(3) { u[it] / l } }
        val known = looks.size >= 3 && red > 1.08f
        val veils = looks.map { (_, c) -> val seen = parts(c); val ratio = c.red / max(1f, c.green)
            if (!known || ratio > red * 0.95f) none else { // All of it that the darkest places allow, in the colour that leaves the skin as it usually is.
                val most = (c.dark - DEEP).coerceIn(0f, MOST); val full = light(seen) * 0.6f; val v = min(most, full) * 0.7f; val left = light(seen) - v; FloatArray(3) { ((seen[it] - left * usual[it]).coerceIn(v * 0.5f, v * 1.4f)) / 255 } } }
        fun shown(i: Int, veil: FloatArray): FloatArray { val (frame, c) = looks[i]; val g = even.getOrNull(frame); val p = parts(c); return FloatArray(3) { EvenPath.apply(((p[it] / 255 - veil[it]) / (1 - veil[it])).coerceAtLeast(0f), g?.get(it) ?: 1f).coerceIn(0.004f, 1f) } }
        val should = middle(looks.indices.map { i -> shown(i, none).let { it[0] / it[1] } })
        val warmths = looks.indices.map { i -> if (!known) 1f else { val c = shown(i, veils[i]); ((should - 1) / max(0.02f, c[0] / c[1] - 1)).coerceIn(0.88f, 1.22f) } }
        fun line(values: List<Float>): FloatArray { var k = 0; val raw = DoubleArray(n) { i -> while (k < looks.size - 1 && looks[k + 1].first <= i) k++
                val a = looks[k].first; val b = looks.getOrNull(k + 1)?.first ?: a; val f = if (b == a) 0f else ((i - a).toFloat() / (b - a)).coerceIn(0f, 1f); exp((values[k] * (1 - f) + (values.getOrNull(k + 1) ?: values[k]) * f).toDouble()) }
            return LightPath.smooth(raw, times).let { s -> FloatArray(n) { ln(s[it]).toFloat() } } }
        val lines = List(3) { k -> line(veils.map { it[k] }) }; return Plan(List(n) { i -> FloatArray(3) { lines[it][i] } }, line(warmths), line(skins))
    }
    private const val DEEP = 9f; private const val MOST = 48f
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
