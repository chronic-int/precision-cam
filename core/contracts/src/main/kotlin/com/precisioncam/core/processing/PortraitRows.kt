package com.precisioncam.core.processing

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * A portrait: the people stay as they were photographed, and everything else is blurred the way a wide lens would,
 * as discs in linear light. The outline and the blur are computed on a small copy; full-size rows are mixed on demand.
 */
class PortraitRows internal constructor(private val source: PixelRows, small: Reduced, outline: FloatArray, strength: Float, private val parallel: (Int, (Int, Int) -> Unit) -> Unit) : PixelRows {
    override val width = source.width; override val height = source.height
    private val w = small.width; private val h = small.height
    /** 0 is background and 1 a person, already following the picture's edges. */
    internal val person: FloatArray = follow(small, outline)
    private val blurred: Array<FloatArray> = blur(small, strength)
    override fun measure(top: Int, rows: Int, into: IntArray) = source.measure(top, rows, into)

    override fun read(top: Int, rows: Int, into: IntArray) {
        source.read(top, rows, into)
        val columnAt = IntArray(width); val columnPart = FloatArray(width)
        for (x in 0 until width) { val p = ((x + 0.5f) * w / width - 0.5f).coerceIn(0f, w - 1f); columnAt[x] = min(p.toInt(), max(0, w - 2)); columnPart[x] = if (w == 1) 0f else p - columnAt[x] }
        parallel(rows) { start, end -> for (line in start until end) {
            val p = ((top + line + 0.5f) * h / height - 0.5f).coerceIn(0f, h - 1f); val y = min(p.toInt(), max(0, h - 2)); val ty = if (h == 1) 0f else p - y
            val a = y * w; val b = min(h - 1, y + 1) * w; val row = line * width; val step = if (w == 1) 0 else 1
            for (x in 0 until width) {
                val c = columnAt[x]; val tx = columnPart[x]
                fun at(plane: FloatArray) = (plane[a + c] * (1 - tx) + plane[a + c + step] * tx) * (1 - ty) + (plane[b + c] * (1 - tx) + plane[b + c + step] * tx) * ty
                val keep = at(person); if (keep > 0.996f) continue
                val pixel = into[row + x]; val other = 1 - keep
                val r = (pixel shr 16 and 255) * keep + at(blurred[0]) * other; val g = (pixel shr 8 and 255) * keep + at(blurred[1]) * other; val l = (pixel and 255) * keep + at(blurred[2]) * other
                into[row + x] = (255 shl 24) or ((r + 0.5f).toInt() shl 16) or ((g + 0.5f).toInt() shl 8) or (l + 0.5f).toInt()
            }
        } }
    }

    private fun box(from: FloatArray, radius: Int): FloatArray {
        val across = FloatArray(from.size); val to = FloatArray(from.size)
        parallel(h) { start, end -> for (y in start until end) { val row = y * w; var sum = 0.0; for (x in 0 until min(w, radius)) sum += from[row + x]
            for (x in 0 until w) { if (x + radius < w) sum += from[row + x + radius]; if (x - radius - 1 >= 0) sum -= from[row + x - radius - 1]; across[row + x] = (sum / (min(w - 1, x + radius) - max(0, x - radius) + 1)).toFloat() } } }
        parallel(w) { start, end -> for (x in start until end) { var sum = 0.0; for (y in 0 until min(h, radius)) sum += across[y * w + x]
            for (y in 0 until h) { if (y + radius < h) sum += across[(y + radius) * w + x]; if (y - radius - 1 >= 0) sum -= across[(y - radius - 1) * w + x]; to[y * w + x] = (sum / (min(h - 1, y + radius) - max(0, y - radius) + 1)).toFloat() } } }
        return to
    }
    /** Guided filter: the coarse outline moves onto the edges that the picture itself has, such as hair and shoulders. */
    private fun follow(small: Reduced, outline: FloatArray): FloatArray {
        val guide = FloatArray(w * h) { val p = small.pixels[it]; (0.299f * (p shr 16 and 255) + 0.587f * (p shr 8 and 255) + 0.114f * (p and 255)) / 255 }
        val radius = max(2, max(w, h) / 100)
        val mean = box(guide, radius); val target = box(outline, radius)
        val square = box(FloatArray(guide.size) { guide[it] * guide[it] }, radius); val cross = box(FloatArray(guide.size) { guide[it] * outline[it] }, radius)
        val slope = FloatArray(guide.size) { (cross[it] - mean[it] * target[it]) / (square[it] - mean[it] * mean[it] + 0.0006f) }
        val offset = FloatArray(guide.size) { target[it] - slope[it] * mean[it] }
        val slopes = box(slope, radius); val offsets = box(offset, radius)
        return FloatArray(guide.size) { val v = ((slopes[it] * guide[it] + offsets[it] - 0.2f) / 0.6f).coerceIn(0f, 1f); v * v * (3 - 2 * v) }
    }
    /** Every disc collects only background, so people never glow into it. Running sums keep the cost independent of a disc's width. */
    private fun blur(small: Reduced, strength: Float): Array<FloatArray> {
        val linear = FloatArray(256) { (it / 255f).toDouble().pow(2.2).toFloat() }
        val radius = max(2f, max(w, h) * 0.024f * strength); val reach = radius.toInt()
        val sums = Array(4) { DoubleArray((w + 1) * h) }
        parallel(h) { start, end -> for (y in start until end) for (x in 0 until w) {
            val p = small.pixels[y * w + x]; val r = linear[p shr 16 and 255]; val g = linear[p shr 8 and 255]; val b = linear[p and 255]
            // Clipped lamps were far brighter than the file can say; without some of that back their discs would vanish.
            val lamp = max(r, max(g, b)).let { it * it }.let { it * it }; val far = 1 - person[y * w + x]; val weight = far * far * (1 + 2.5f * lamp) + 1e-5f
            val at = y * (w + 1) + x
            sums[0][at + 1] = sums[0][at] + r * weight; sums[1][at + 1] = sums[1][at] + g * weight; sums[2][at + 1] = sums[2][at] + b * weight; sums[3][at + 1] = sums[3][at] + weight
        } }
        val half = IntArray(reach * 2 + 1) { val d = it - reach; sqrt(radius * radius - d * d).toInt() }
        val out = Array(3) { FloatArray(w * h) }
        parallel(h) { start, end -> val total = DoubleArray(4); for (y in start until end) for (x in 0 until w) {
            if (person[y * w + x] > 0.999f) continue
            total.fill(0.0)
            for (j in max(0, y - reach)..min(h - 1, y + reach)) { val span = half[j - y + reach]; val from = j * (w + 1) + max(0, x - span); val to = j * (w + 1) + min(w, x + span + 1)
                for (k in 0..3) total[k] += sums[k][to] - sums[k][from] }
            for (k in 0..2) out[k][y * w + x] = ((total[k] / total[3]).coerceIn(0.0, 1.0).pow(1 / 2.2) * 255).toFloat()
        } }
        return out
    }

    companion object {
        /** Long side of the copy on which outline and blur are computed. */
        const val SIDE = 1024
        /** Null when no person was found: a portrait without a subject would only be a blurred photo. [turn] is the clockwise turn, in degrees, that sets the picture upright. */
        fun of(source: PixelRows, turn: Int, strength: Float = 1f, network: SmallNetwork = SmallNetwork.person(), parallel: (Int, (Int, Int) -> Unit) -> Unit = { count, block -> block(0, count) }): PortraitRows? {
            val small = source.reduced(SIDE); val w = small.width; val h = small.height; val side = network.width
            val upright = turn.mod(360)
            // Position in the lying picture of a position in the upright one, both from 0 to 1.
            fun lying(u: Float, v: Float, x: Boolean) = when (upright) { 90 -> if (x) v else 1 - u; 180 -> if (x) 1 - u else 1 - v; 270 -> if (x) 1 - v else u; else -> if (x) u else v }
            val input = FloatArray(side * side * 3); val half = max(1, max(w, h) / side / 2)
            for (y in 0 until side) for (x in 0 until side) {
                val u = (x + 0.5f) / side; val v = (y + 0.5f) / side; val cx = (lying(u, v, true) * w).toInt(); val cy = (lying(u, v, false) * h).toInt(); var r = 0; var g = 0; var b = 0; var n = 0
                for (j in max(0, cy - half)..min(h - 1, cy + half)) for (i in max(0, cx - half)..min(w - 1, cx + half)) { val p = small.pixels[j * w + i]; r += p shr 16 and 255; g += p shr 8 and 255; b += p and 255; n++ }
                val at = (y * side + x) * 3; val scale = 1f / (255 * max(1, n)); input[at] = r * scale; input[at + 1] = g * scale; input[at + 2] = b * scale
            }
            val found = network.run(input, parallel)
            if (found.count { it > 0.6f } < found.size / 50) return null
            val outline = FloatArray(w * h)
            for (y in 0 until h) for (x in 0 until w) {
                val p = (x + 0.5f) / w; val q = (y + 0.5f) / h
                val u = when (upright) { 90 -> 1 - q; 180 -> 1 - p; 270 -> q; else -> p }; val v = when (upright) { 90 -> p; 180 -> 1 - q; 270 -> 1 - p; else -> q }
                val fx = (u * side - 0.5f).coerceIn(0f, side - 1.001f); val fy = (v * side - 0.5f).coerceIn(0f, side - 1.001f); val i = fx.toInt(); val j = fy.toInt(); val tx = fx - i; val ty = fy - j
                outline[y * w + x] = (found[j * side + i] * (1 - tx) + found[j * side + i + 1] * tx) * (1 - ty) + (found[(j + 1) * side + i] * (1 - tx) + found[(j + 1) * side + i + 1] * tx) * ty
            }
            return PortraitRows(source, small, outline, strength, parallel)
        }
    }
}
