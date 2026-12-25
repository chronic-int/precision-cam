package com.precisioncam.core.processing

import kotlin.math.max
import kotlin.math.min

/**
 * What the network says about a picture that stands upright, squeezed into a square of [side] places. A second look at the
 * part with the people, [close], sees them larger. [ratio] is the upright picture's height divided by its width.
 */
class PersonMap internal constructor(val side: Int, val ratio: Double, val whole: FloatArray, private val area: FloatArray?, private val close: FloatArray?) {
    /** Part of the subject over which the network is guessing. */
    val unsure: Float by lazy { val seen = if (close == null) whole else FloatArray(side * side) { at((it % side + 0.5f) / side, (it / side + 0.5f) / side) }
        seen.count { it in 0.2f..0.8f }.toFloat() / max(1, seen.count { it > 0.5f }) }
    private fun sample(map: FloatArray, u: Float, v: Float): Float {
        val fx = (u * side - 0.5f).coerceIn(0f, side - 1.001f); val fy = (v * side - 0.5f).coerceIn(0f, side - 1.001f); val i = fx.toInt(); val j = fy.toInt(); val tx = fx - i; val ty = fy - j
        return (map[j * side + i] * (1 - tx) + map[j * side + i + 1] * tx) * (1 - ty) + (map[(j + 1) * side + i] * (1 - tx) + map[(j + 1) * side + i + 1] * tx) * ty
    }
    /** The answer at a place of the upright picture, both from 0 to 1. */
    fun at(u: Float, v: Float): Float {
        val first = sample(whole, u, v); val part = area ?: return first; val second = close ?: return first
        val p = (u - part[0]) / (part[2] - part[0]); val q = (v - part[1]) / (part[3] - part[1])
        // Towards a border that cuts through the picture the closer look knows less than the first one.
        fun inner(t: Float, low: Boolean, high: Boolean) = min(if (low) t / 0.06f else 1f, if (high) (1 - t) / 0.06f else 1f)
        val trust = min(inner(p, part[0] > 0, part[2] < 1), inner(q, part[1] > 0, part[3] < 1)).coerceIn(0f, 1f) * 0.6f
        return if (trust <= 0) first else first * (1 - trust) + sample(second, p, q) * trust
    }
    /** The head, or the upper end of whatever is seen of the person: as high as it is wide with a little of the neck. */
    val head: BooleanArray by lazy {
        val rows = IntArray(side) { y -> (0 until side).count { whole[y * side + it] > 0.6f } }; val out = BooleanArray(side * side); val top = rows.indexOfFirst { it > side / 25 }
        if (top >= 0) { val widths = rows.copyOfRange(top, min(side, top + side / 10)).sorted(); val high = max(side / 25, (widths[widths.size / 2] * 1.7 / ratio).toInt())
            for (y in top until min(side, top + high)) for (x in 0 until side) out[y * side + x] = whole[y * side + x] > 0.6f }
        out
    }
    /** How bright the face is, from 0 to 255: above the middle of the head, because hair and beard are part of it. Null when too little of it is seen. */
    fun level(light: (Float, Float) -> Int): Int? {
        val counts = IntArray(256); var seen = 0
        for (i in head.indices step 3) if (head[i]) { counts[light((i % side + 0.5f) / side, (i / side + 0.5f) / side).coerceIn(0, 255)]++; seen++ }
        if (seen < 40) return null
        var sum = 0; for (v in 0..255) { sum += counts[v]; if (sum >= seen * 0.65) return v }
        return 255
    }
}

/** Looks for people with the small network. Not thread safe. */
class PersonFinder(private val network: SmallNetwork = SmallNetwork.person(), private val parallel: (Int, (Int, Int) -> Unit) -> Unit = { count, block -> block(0, count) }) {
    val side get() = network.width
    /**
     * Null when nobody was found, or when the network is guessing over more than [doubt] of the subject. [turn] is the clockwise turn,
     * in degrees, that sets the picture upright, and [ratio] its height divided by its width then, for a picture that was squeezed. A [careful] search also looks at the mirrored picture, and at the people from closer up.
     */
    fun find(small: Reduced, turn: Int = 0, careful: Boolean = false, doubt: Float = 0.25f, ratio: Double = if (turn.mod(180) == 90) small.width.toDouble() / small.height else small.height.toDouble() / small.width): PersonMap? {
        val whole = look(small, turn, floatArrayOf(0f, 0f, 1f, 1f), careful); if (whole.count { it > 0.6f } < whole.size / 50) return null
        val first = PersonMap(side, ratio, whole, null, null)
        // A network that is guessing over much of the subject has not understood it.
        // From closer up it may still do so.
        if (first.unsure > if (careful) doubt * 2 else doubt) return null
        fun sure(map: PersonMap) = map.takeIf { it.unsure <= doubt }
        if (!careful) return first
        var left = side; var right = 0; var top = side; var bottom = 0
        for (i in whole.indices) if (whole[i] > 0.5f) { left = min(left, i % side); right = max(right, i % side + 1); top = min(top, i / side); bottom = max(bottom, i / side + 1) }
        val roomX = max(8, (right - left) / 8); val roomY = max(8, (bottom - top) / 8); fun edge(v: Int) = if (v < side / 25) 0f else if (v > side - side / 25) 1f else v.toFloat() / side
        val area = floatArrayOf(edge(left - roomX), edge(top - roomY), edge(right + roomX), edge(bottom + roomY))
        if ((area[2] - area[0]) * (area[3] - area[1]) > 0.85f) return sure(first)
        val close = look(small, turn, area, true)
        // Both looks must be about the same person.
        var both = 0; var either = 0
        for (y in 0 until side step 2) for (x in 0 until side step 2) { val u = (x + 0.5f) / side; val v = (y + 0.5f) / side; val a = close[y * side + x] > 0.5f; val b = first.at(area[0] + u * (area[2] - area[0]), area[1] + v * (area[3] - area[1])) > 0.5f; if (a && b) both++; if (a || b) either++ }
        return sure(if (both < either * 0.7) first else PersonMap(side, ratio, whole, area, close).takeIf { it.unsure < first.unsure + 0.01f } ?: first)
    }
    /** The network's answer for the part [area] of the upright picture: left, top, right and bottom from 0 to 1. */
    private fun look(small: Reduced, turn: Int, area: FloatArray, mirrorToo: Boolean): FloatArray {
        val w = small.width; val h = small.height; val upright = turn.mod(360); val wide = area[2] - area[0]; val high = area[3] - area[1]
        // Position in the lying picture of a position in the upright one, both from 0 to 1.
        fun lying(u: Float, v: Float, x: Boolean) = when (upright) { 90 -> if (x) v else 1 - u; 180 -> if (x) 1 - u else 1 - v; 270 -> if (x) 1 - v else u; else -> if (x) u else v }
        val half = (max(w * (if (upright % 180 == 0) wide else high), h * (if (upright % 180 == 0) high else wide)) / side / 2).toInt(); val found = FloatArray(side * side); val times = if (mirrorToo) 2 else 1
        // The network also sees the mirrored picture. Where its two answers differ it is guessing.
        for (mirrored in listOf(false, true).take(times)) {
            val input = FloatArray(side * side * 3)
            for (y in 0 until side) for (x in 0 until side) {
                val u = area[0] + ((if (mirrored) side - 1 - x else x) + 0.5f) / side * wide; val v = area[1] + (y + 0.5f) / side * high
                val cx = min(w - 1, (lying(u, v, true) * w).toInt()); val cy = min(h - 1, (lying(u, v, false) * h).toInt()); var r = 0; var g = 0; var b = 0; var n = 0
                for (j in max(0, cy - half)..min(h - 1, cy + half)) for (i in max(0, cx - half)..min(w - 1, cx + half)) { val p = small.pixels[j * w + i]; r += p shr 16 and 255; g += p shr 8 and 255; b += p and 255; n++ }
                val at = (y * side + x) * 3; val scale = 1f / (255 * max(1, n)); input[at] = r * scale; input[at + 1] = g * scale; input[at + 2] = b * scale
            }
            val answer = network.run(input, parallel)
            for (y in 0 until side) for (x in 0 until side) found[y * side + x] += answer[y * side + if (mirrored) side - 1 - x else x] / times
        }
        return found
    }
    /** How bright the face in [small] is, from 0 to 255, or null without a face. */
    fun level(small: Reduced, person: PersonMap, turn: Int = 0): Int? = person.level { u, v ->
        val x = when (turn.mod(360)) { 90 -> v; 180 -> 1 - u; 270 -> 1 - v; else -> u }; val y = when (turn.mod(360)) { 90 -> 1 - u; 180 -> 1 - v; 270 -> u; else -> v }
        light(small.pixels[min(small.height - 1, (y * small.height).toInt()) * small.width + min(small.width - 1, (x * small.width).toInt())]) }
    /** [look] with the shadows opened as far as a face in [small] needs it. A person before a window is what the photo is about, not the window. */
    fun lit(look: PhotoLook, small: Reduced, turn: Int): PhotoLook {
        if (look.light <= 0) return look; val face = find(small, turn)?.let { level(small, it, turn) } ?: return look
        return look.copy(shadows = (look.shadows + ((92 - face) / 60f).coerceIn(0f, 1f) * 0.95f).coerceAtMost(1f))
    }
    companion object { fun light(p: Int) = ((p shr 16 and 255) * 77 + (p shr 8 and 255) * 150 + (p and 255) * 29) shr 8 }
}
