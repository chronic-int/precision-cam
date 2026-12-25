package com.precisioncam.core.processing

import kotlin.math.abs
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

    private fun box(from: FloatArray, radius: Int, w: Int = this.w, h: Int = this.h): FloatArray {
        val across = FloatArray(from.size); val to = FloatArray(from.size)
        parallel(h) { start, end -> for (y in start until end) { val row = y * w; var sum = 0.0; for (x in 0 until min(w, radius)) sum += from[row + x]
            for (x in 0 until w) { if (x + radius < w) sum += from[row + x + radius]; if (x - radius - 1 >= 0) sum -= from[row + x - radius - 1]; across[row + x] = (sum / (min(w - 1, x + radius) - max(0, x - radius) + 1)).toFloat() } } }
        parallel(w) { start, end -> for (x in start until end) { var sum = 0.0; for (y in 0 until min(h, radius)) sum += across[y * w + x]
            for (y in 0 until h) { if (y + radius < h) sum += across[(y + radius) * w + x]; if (y - radius - 1 >= 0) sum -= across[(y - radius - 1) * w + x]; to[y * w + x] = (sum / (min(h - 1, y + radius) - max(0, y - radius) + 1)).toFloat() } } }
        return to
    }
    /**
     * The coarse outline moves onto the edges that the picture itself has, such as hair and shoulders. All three colours
     * guide it, because a dark curtain can be as dark as hair. What stays apart from the person is background again.
     */
    private fun follow(small: Reduced, coarse: FloatArray): FloatArray {
        val n = w * h; val radius = max(2, max(w, h) / 150); val outline = box(judge(small, coarse), 1)
        val guide = Array(3) { c -> val shift = 16 - c * 8; FloatArray(n) { (small.pixels[it] shr shift and 255) / 255f } }
        val mean = Array(3) { box(guide[it], radius) }; val target = box(outline, radius)
        // Upper half of the 3x3 matrix of colour variation, and how the outline varies with each colour.
        val pairs = arrayOf(0 to 0, 0 to 1, 0 to 2, 1 to 1, 1 to 2, 2 to 2)
        val spread = Array(6) { k -> val (i, j) = pairs[k]; box(FloatArray(n) { guide[i][it] * guide[j][it] }, radius).also { m -> for (at in 0 until n) m[at] -= mean[i][at] * mean[j][at] } }
        val along = Array(3) { c -> box(FloatArray(n) { guide[c][it] * outline[it] }, radius).also { m -> for (at in 0 until n) m[at] -= mean[c][at] * target[at] } }
        val offset = FloatArray(n)
        parallel(h) { start, end -> for (at in start * w until end * w) {
            val a = spread[0][at] + SMOOTH; val b = spread[1][at]; val c = spread[2][at]; val d = spread[3][at] + SMOOTH; val e = spread[4][at]; val f = spread[5][at] + SMOOTH
            val x = along[0][at]; val y = along[1][at]; val z = along[2][at]
            val p = d * f - e * e; val q = c * e - b * f; val r = b * e - c * d; val whole = a * p + b * q + c * r
            val s0 = (p * x + q * y + r * z) / whole; val s1 = (q * x + (a * f - c * c) * y + (b * c - a * e) * z) / whole; val s2 = (r * x + (b * c - a * e) * y + (a * d - b * b) * z) / whole
            along[0][at] = s0; along[1][at] = s1; along[2][at] = s2; offset[at] = target[at] - s0 * mean[0][at] - s1 * mean[1][at] - s2 * mean[2][at]
        } }
        val slopes = Array(3) { box(along[it], radius) }; val offsets = box(offset, radius)
        val edge = FloatArray(n) { val v = ((slopes[0][it] * guide[0][it] + slopes[1][it] * guide[1][it] + slopes[2][it] * guide[2][it] + offsets[it] - 0.2f) / 0.6f).coerceIn(0f, 1f); v * v * (3 - 2 * v) }
        return attached(small, whole(edge))
    }
    /**
     * Glasses, a pencil or a strand of hair stand out from the outline that a coarse network draws. Over a calm background
     * whatever differs from it and touches the person belongs to the person. Over a busy one nothing can be said, and nothing changes.
     */
    private fun attached(small: Reduced, person: FloatArray): FloatArray {
        val n = w * h; val reach = max(3, max(w, h) * 45 / 1000)
        val away = FloatArray(n) { if (person[it] < 0.02f) 1f else 0f }; val room = box(away, reach)
        val planes = Array(3) { c -> FloatArray(n) { (small.pixels[it] shr (16 - c * 8) and 255).toFloat() } }
        val usual = Array(3) { c -> box(FloatArray(n) { planes[c][it] * away[it] }, reach) }
        val apart = FloatArray(n) { at -> if (room[at] < 0.08f) 0f else (0..2).maxOf { abs(planes[it][at] - usual[it][at] / room[at]) } }
        val odd = box(FloatArray(n) { if (away[it] > 0 && apart[it] > 16f) 1f else 0f }, reach)
        val out = person.copyOf(); var ring = (0 until n).filter { person[it] > 0.5f && (0..3).any { k -> beside(it, k).let { b -> b >= 0 && person[b] <= 0.5f } } }.toIntArray()
        repeat(reach) {
            val next = ArrayList<Int>()
            for (at in ring) for (k in 0..3) { val to = beside(at, k); if (to < 0 || out[to] > 0.5f || room[to] < 0.08f || apart[to] < 22f || odd[to] > room[to] * 0.08f) continue; out[to] = 1f; next.add(to) }
            ring = next.toIntArray()
        }
        // What the frame of a pair of glasses encloses belongs to it as well.
        val gaps = patches(FloatArray(n) { if (out[it] < 0.5f) 1f else 0f }, max(1, n / 300))
        for (at in 0 until n) if (out[at] < 0.5f && gaps[at] == 0f) out[at] = 1f
        val soft = box(out, 1); return FloatArray(n) { max(person[it], if (out[it] > person[it] || soft[it] < 1f && person[it] < 0.5f) soft[it] else 0f) }
    }
    private fun beside(at: Int, side: Int): Int = when (side) { 0 -> if (at % w > 0) at - 1 else -1; 1 -> if (at % w < w - 1) at + 1 else -1; 2 -> at - w; else -> if (at < w * h - w) at + w else -1 }
    /**
     * Near the coarse outline, and wherever the network was unsure, every pixel goes to the side whose colours it shares:
     * those of the certain person and of the certain background around it. The network's own opinion counts as well.
     */
    private fun judge(small: Reduced, coarse: FloatArray): FloatArray {
        val n = w * h; val side = max(w, h); val band = max(2, side * 22 / 1000)
        val inside = box(FloatArray(n) { if (coarse[it] > 0.8f) 1f else 0f }, band); val touched = box(FloatArray(n) { if (coarse[it] > 0.2f) 1f else 0f }, band)
        // 1 is certainly a person, 0 certainly background, 2 open.
        val state = ByteArray(n) { if (inside[it] > 0.999f) 1 else if (touched[it] < 0.001f) 0 else 2 }
        val calm = Array(3) { c -> box(FloatArray(n) { (small.pixels[it] shr (16 - c * 8) and 255).toFloat() }, 1) }
        fun bin(at: Int) = (calm[0][at].toInt() shr 5) * 64 + (calm[1][at].toInt() shr 5) * 8 + (calm[2][at].toInt() shr 5)
        val first = IntArray(513); for (at in 0 until n) first[bin(at) + 1]++
        for (k in 1..512) first[k] += first[k - 1]
        val fill = first.copyOf(); val order = IntArray(n); for (at in 0 until n) order[fill[bin(at)]++] = at
        // Colours are counted in cells of 4x4 pixels, which are fine enough for so wide a neighbourhood.
        val cw = (w + 3) / 4; val ch = (h + 3) / 4; val reach = max(2, side * 7 / 400)
        fun cell(at: Int) = at / w / 4 * cw + at % w / 4
        fun around(value: Int, from: Int, until: Int): FloatArray { val count = FloatArray(cw * ch); for (k in from until until) if (state[order[k]].toInt() == value) count[cell(order[k])]++; return box(count, reach, cw, ch) }
        // A sure network needs far more contradiction than a wavering one.
        fun trust(seen: Float): Float { val v = seen.coerceIn(0f, 1f); val firm = v * v * (3 - 2 * v); return firm * 0.96f + 0.02f }
        val people = around(1, 0, n); val places = around(0, 0, n)
        val out = FloatArray(n) { if (state[it].toInt() == 1) 1f else 0f }
        for (k in 0 until 512) { val from = first[k]; val until = first[k + 1]
            if ((from until until).none { state[order[it]].toInt() == 2 }) continue
            val person = around(1, from, until); val place = around(0, from, until)
            for (i in from until until) { val at = order[i]; if (state[at].toInt() != 2) continue; val c = cell(at)
                val own = person[c] / (people[c] + 1e-4f) + 0.002f; val other = place[c] / (places[c] + 1e-4f) + 0.002f; val prior = trust(coarse[at])
                out[at] = own * prior / (own * prior + other * (1 - prior)) } }
        return out
    }
    /** Fragments beside a person and holes inside one come from surroundings of the same colour. Neither is real. */
    private fun whole(person: FloatArray): FloatArray {
        val reach = max(2, max(w, h) / 200)
        // Narrow bridges are cut first, so that a fragment touching the hair counts as apart from it.
        val core = box(person, reach); val body = patches(FloatArray(core.size) { if (core[it] > 0.6f) 1f else 0f }, max(1, w * h / 400))
        val near = box(body, reach * 2)
        val kept = FloatArray(person.size) { person[it] * (near[it] * 8).coerceIn(0f, 1f) }
        val gaps = patches(FloatArray(kept.size) { if (kept[it] < 0.5f) 1f else 0f }, max(1, w * h / 1500))
        return FloatArray(kept.size) { if (kept[it] < 0.5f && gaps[it] == 0f) 1f else kept[it] }
    }
    /** Connected areas of [mask] with at least [least] pixels. */
    private fun patches(mask: FloatArray, least: Int): FloatArray {
        val out = FloatArray(mask.size); val seen = BooleanArray(mask.size); val queue = IntArray(mask.size)
        for (first in mask.indices) { if (seen[first] || mask[first] == 0f) continue
            var from = 0; var until = 0; queue[until++] = first; seen[first] = true
            while (from < until) { val at = queue[from++]; val x = at % w
                fun visit(next: Int) { if (!seen[next] && mask[next] != 0f) { seen[next] = true; queue[until++] = next } }
                if (x > 0) visit(at - 1); if (x < w - 1) visit(at + 1); if (at >= w) visit(at - w); if (at < mask.size - w) visit(at + w) }
            if (until >= least) for (k in 0 until until) out[queue[k]] = 1f }
        return out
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
        /** Colour differences whose square is below this do not draw an outline. */
        private const val SMOOTH = 0.0004f
        /** Null when no person was found: a portrait without a subject would only be a blurred photo. [turn] is the clockwise turn, in degrees, that sets the picture upright. */
        fun of(source: PixelRows, turn: Int, strength: Float = 1f, network: SmallNetwork = SmallNetwork.person(), parallel: (Int, (Int, Int) -> Unit) -> Unit = { count, block -> block(0, count) }): PortraitRows? {
            val small = source.reduced(SIDE); val w = small.width; val h = small.height; val side = network.width
            val upright = turn.mod(360)
            // Position in the lying picture of a position in the upright one, both from 0 to 1.
            fun lying(u: Float, v: Float, x: Boolean) = when (upright) { 90 -> if (x) v else 1 - u; 180 -> if (x) 1 - u else 1 - v; 270 -> if (x) 1 - v else u; else -> if (x) u else v }
            val half = max(1, max(w, h) / side / 2)
            // The network also sees the mirrored picture. Where its two answers differ it is guessing, and the colours decide.
            val found = FloatArray(side * side)
            for (mirrored in listOf(false, true)) {
                val input = FloatArray(side * side * 3)
                for (y in 0 until side) for (x in 0 until side) {
                    val u = ((if (mirrored) side - 1 - x else x) + 0.5f) / side; val v = (y + 0.5f) / side; val cx = (lying(u, v, true) * w).toInt(); val cy = (lying(u, v, false) * h).toInt(); var r = 0; var g = 0; var b = 0; var n = 0
                    for (j in max(0, cy - half)..min(h - 1, cy + half)) for (i in max(0, cx - half)..min(w - 1, cx + half)) { val p = small.pixels[j * w + i]; r += p shr 16 and 255; g += p shr 8 and 255; b += p and 255; n++ }
                    val at = (y * side + x) * 3; val scale = 1f / (255 * max(1, n)); input[at] = r * scale; input[at + 1] = g * scale; input[at + 2] = b * scale
                }
                val answer = network.run(input, parallel)
                for (y in 0 until side) for (x in 0 until side) found[y * side + x] += answer[y * side + if (mirrored) side - 1 - x else x] / 2
            }
            if (found.count { it > 0.6f } < found.size / 50) return null
            // A network that is guessing over much of the subject has not understood it. Blur would cut through the subject there.
            val unsure = found.count { it in 0.2f..0.8f }.toFloat() / found.count { it > 0.5f }
            if (unsure > 0.18f) return null
            val outline = FloatArray(w * h)
            for (y in 0 until h) for (x in 0 until w) {
                val p = (x + 0.5f) / w; val q = (y + 0.5f) / h
                val u = when (upright) { 90 -> 1 - q; 180 -> 1 - p; 270 -> q; else -> p }; val v = when (upright) { 90 -> p; 180 -> 1 - q; 270 -> 1 - p; else -> q }
                val fx = (u * side - 0.5f).coerceIn(0f, side - 1.001f); val fy = (v * side - 0.5f).coerceIn(0f, side - 1.001f); val i = fx.toInt(); val j = fy.toInt(); val tx = fx - i; val ty = fy - j
                outline[y * w + x] = (found[j * side + i] * (1 - tx) + found[j * side + i + 1] * tx) * (1 - ty) + (found[(j + 1) * side + i] * (1 - tx) + found[(j + 1) * side + i + 1] * tx) * ty
            }
            return PortraitRows(source, small, outline, strength * (1 - ((unsure - 0.1f) / 0.08f).coerceIn(0f, 1f) * 0.5f), parallel)
        }
    }
}
