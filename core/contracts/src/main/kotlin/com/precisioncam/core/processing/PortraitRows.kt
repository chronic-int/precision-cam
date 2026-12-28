package com.precisioncam.core.processing

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/** What stands behind the people: the place itself, out of focus; the place in black and white; or a dark studio with a little light behind them. */
enum class Backdrop { BLUR, GREY, STUDIO }

/**
 * A portrait: the people stay as they were photographed, and everything else is blurred the way a wide lens would,
 * as discs in linear light. The outline and the blur are computed on a small copy; full-size rows are mixed on demand,
 * and there every pixel of the photo decides again on which side of the outline it lies, so that hair stays hair.
 */
class PortraitRows private constructor(private val source: PixelRows, private val small: Reduced, private val cut: Cut, val strength: Float, private val parallel: (Int, (Int, Int) -> Unit) -> Unit, val backdrop: Backdrop = Backdrop.BLUR) : PixelRows {
    /** The outline with what a full-size pixel needs to refine it. [ground] is how far everything lies behind the person, from 0 to 1, or null when no floor is seen. */
    internal class Cut(val person: FloatArray, /** The same outline, melting over a few pixels to both sides. */ val soft: FloatArray, /** The person's colours, continued a little beyond the outline. */ val edge: Array<FloatArray>, val slopes: Array<FloatArray>, val offset: FloatArray, /** 1 where nothing but the picture's own edges drew the outline. */ val plain: FloatArray, val ground: FloatArray?)
    internal constructor(source: PixelRows, small: Reduced, outline: FloatArray, strength: Float, turn: Int = 0, parallel: (Int, (Int, Int) -> Unit) -> Unit) : this(source, small, Outline(small, parallel).follow(outline, turn), strength, parallel)
    override val width = source.width; override val height = source.height
    private val w = small.width; private val h = small.height
    /** 0 is background and 1 a person, already following the picture's edges. */
    internal val person: FloatArray get() = cut.person
    private val radius = max(2f, max(w, h) * 0.024f * strength)
    private val blurred: Array<FloatArray> = when (backdrop) { Backdrop.BLUR -> blur(); Backdrop.GREY -> small.pixels.let { all -> FloatArray(w * h) { grey(all[it]) }.let { arrayOf(it, it, it) } }; Backdrop.STUDIO -> studio() }
    /** Where the lens would still be sharp because the floor lies as near as the feet on it. */
    private val near: FloatArray? = cut.ground?.takeIf { backdrop == Backdrop.BLUR }?.let { far -> FloatArray(far.size) { val v = (far[it] * radius / 2.5f).coerceIn(0f, 1f); 1 - v * v * (3 - 2 * v) } }
    override fun measure(top: Int, rows: Int, into: IntArray) = source.measure(top, rows, into)
    /** The same people before a background that is blurred more or less. */
    fun blurred(strength: Float) = PortraitRows(source, small, cut, strength, parallel, backdrop)
    /** The same people before something else. */
    fun before(backdrop: Backdrop, strength: Float = this.strength) = PortraitRows(source, small, cut, strength, parallel, backdrop)
    private fun grey(pixel: Int) = 0.299f * (pixel shr 16 and 255) + 0.587f * (pixel shr 8 and 255) + 0.114f * (pixel and 255)
    /** Nearly black towards the edges, with a soft light on the wall behind the people. */
    private fun studio(): Array<FloatArray> { var sum = 0.0; var sx = 0.0; var sy = 0.0; for (i in cut.person.indices) { val v = cut.person[i]; sum += v; sx += v * (i % w); sy += v * (i / w) }
        val cx = (sx / max(1.0, sum)).toFloat(); val cy = (sy / max(1.0, sum)).toFloat() * 0.8f; val reach = max(w, h) * 0.62f
        // Uneven on purpose, by less than one step, so that the wall shows no rings.
        val wall = FloatArray(w * h) { val d = sqrt(((it % w) - cx) * ((it % w) - cx) + ((it / w) - cy) * ((it / w) - cy)) / reach; 14f + 44f * exp(-2.2f * d * d) + ((it * 7919) % 17) / 17f - 0.5f }
        return arrayOf(FloatArray(w * h) { wall[it] * 0.97f }, wall, FloatArray(w * h) { wall[it] * 1.06f }) }

    override fun read(top: Int, rows: Int, into: IntArray) {
        source.read(top, rows, into)
        val columnAt = IntArray(width); val columnPart = FloatArray(width)
        for (x in 0 until width) { val p = ((x + 0.5f) * w / width - 0.5f).coerceIn(0f, w - 1f); columnAt[x] = min(p.toInt(), max(0, w - 2)); columnPart[x] = if (w == 1) 0f else p - columnAt[x] }
        val (s0, s1, s2) = cut.slopes
        parallel(rows) { start, end -> for (line in start until end) {
            val p = ((top + line + 0.5f) * h / height - 0.5f).coerceIn(0f, h - 1f); val y = min(p.toInt(), max(0, h - 2)); val ty = if (h == 1) 0f else p - y
            val a = y * w; val b = min(h - 1, y + 1) * w; val row = line * width; val step = if (w == 1) 0 else 1
            for (x in 0 until width) {
                val c = columnAt[x]; val tx = columnPart[x]
                fun at(plane: FloatArray) = (plane[a + c] * (1 - tx) + plane[a + c + step] * tx) * (1 - ty) + (plane[b + c] * (1 - tx) + plane[b + c + step] * tx) * ty
                val round = at(cut.soft); if (round > 0.998f) continue
                var keep = at(cut.person); val pixel = into[row + x]
                if (keep <= 0.004f && round <= 0.004f && near == null) { if (backdrop == Backdrop.GREY) { val g = (grey(pixel) + 0.5f).toInt(); into[row + x] = (255 shl 24) or (g shl 16) or (g shl 8) or g; continue }; into[row + x] = (255 shl 24) or ((at(blurred[0]) + 0.5f).toInt() shl 16) or ((at(blurred[1]) + 0.5f).toInt() shl 8) or (at(blurred[2]) + 0.5f).toInt(); continue }
                if (keep > 0.004f || round > 0.004f) { val own = at(cut.plain)
                    if (own > 0.01f) keep += (eased((at(s0) * (pixel shr 16 and 255) + at(s1) * (pixel shr 8 and 255) + at(s2) * (pixel and 255)) / 255f + at(cut.offset)) - keep) * own }
                if (near != null) keep = max(keep, at(near))
                // Before a dark wall a forgotten speck of the old place would shine.
                if (backdrop == Backdrop.STUDIO) keep = min(keep, max(0f, round * 1.6f - 0.25f))
                // The sharp decision keeps strands of hair, the round one lets the person end over a few pixels, as light does around an edge.
                val even = max(round, near?.let(::at) ?: 0f); val cover = max(keep * (1 - MELTING) + even * MELTING, eased(even * 1.4f - 0.2f))
                if (cover > 0.996f && keep > 0.996f) continue; val other = 1 - cover
                // What the photo shows on and just outside the border belongs to the old, sharp background. The person's own colour goes on there instead.
                val pr = pixel shr 16 and 255; val pg = pixel shr 8 and 255; val pl = pixel and 255; val own = if (backdrop == Backdrop.GREY) grey(pixel) else 0f
                val br = if (backdrop == Backdrop.GREY) own else at(blurred[0]); val bg = if (backdrop == Backdrop.GREY) own else at(blurred[1]); val bl = if (backdrop == Backdrop.GREY) own else at(blurred[2])
                var er = 0f; var eg = 0f; var el = 0f; var trust = 1f
                if (round < 0.98f || keep < 0.98f) {
                    er = at(cut.edge[0]); eg = at(cut.edge[1]); el = at(cut.edge[2])
                    val toPerson = abs(pr - er) + abs(pg - eg) + abs(pl - el); val toPlace = abs(pr - br) + abs(pg - bg) + abs(pl - bl)
                    // On the border itself a colour that is closer to the background than to the person is a remainder of it.
                    val alike = eased(2.2f * (toPlace + 4) / (toPlace + toPerson + 4)); val inside = eased(round * 2 - 1)
                    trust = eased(keep * 1.7f - 0.7f) * (alike + (1 - alike) * inside)
                }
                val r = (er + (pr - er) * trust) * cover + br * other; val g = (eg + (pg - eg) * trust) * cover + bg * other; val l = (el + (pl - el) * trust) * cover + bl * other
                into[row + x] = (255 shl 24) or ((r + 0.5f).toInt() shl 16) or ((g + 0.5f).toInt() shl 8) or (l + 0.5f).toInt()
            }
        } }
    }
    /** Every disc collects only background, so people never glow into it. Running sums keep the cost independent of a disc's width. */
    private fun blur(): Array<FloatArray> {
        val linear = FloatArray(256) { (it / 255f).toDouble().pow(2.2).toFloat() }; val person = cut.person
        val sums = Array(4) { DoubleArray((w + 1) * h) }
        parallel(h) { start, end -> for (y in start until end) for (x in 0 until w) {
            val p = small.pixels[y * w + x]; val r = linear[p shr 16 and 255]; val g = linear[p shr 8 and 255]; val b = linear[p and 255]
            // Clipped lamps were far brighter than the file can say; without some of that back their discs would vanish.
            val lamp = max(r, max(g, b)).let { it * it }.let { it * it }; val far = 1 - person[y * w + x]; val weight = far * far * (1 + 2.5f * lamp) + 1e-5f
            val at = y * (w + 1) + x
            sums[0][at + 1] = sums[0][at] + r * weight; sums[1][at + 1] = sums[1][at] + g * weight; sums[2][at + 1] = sums[2][at] + b * weight; sums[3][at + 1] = sums[3][at] + weight
        } }
        // The floor grows softer step by step with its distance; everything else has the full disc.
        val sizes = if (cut.ground == null) 1 else FLOOR_STEPS
        val halves = Array(sizes) { k -> val r = radius * (k + 1) / sizes; val reach = r.toInt(); IntArray(reach * 2 + 1) { val d = it - reach; sqrt(r * r - d * d).toInt() } }
        val out = Array(3) { FloatArray(w * h) }
        parallel(h) { start, end -> val total = DoubleArray(4); for (y in start until end) for (x in 0 until w) {
            if (person[y * w + x] > 0.999f) continue
            total.fill(0.0); val half = halves[cut.ground?.let { (it[y * w + x] * sizes).toInt().coerceAtMost(sizes - 1) } ?: 0]; val reach = half.size / 2
            for (j in max(0, y - reach)..min(h - 1, y + reach)) { val span = half[j - y + reach]; val from = j * (w + 1) + max(0, x - span); val to = j * (w + 1) + min(w, x + span + 1)
                for (k in 0..3) total[k] += sums[k][to] - sums[k][from] }
            for (k in 0..2) out[k][y * w + x] = ((total[k] / total[3]).coerceIn(0.0, 1.0).pow(1 / 2.2) * 255).toFloat()
        } }
        return out
    }

    companion object {
        /** Long side of the copy on which outline and blur are computed. */
        const val SIDE = 1024
        /** Blur of an ordinary portrait lens. */ const val USUAL = 0.75f
        /** The way photographers know it: a small number is a wide lens and a soft background. */ val APERTURES = listOf(1.0f, 1.4f, 2.0f, 2.8f, 4.0f, 5.6f)
        private const val USUAL_APERTURE = 2.8f
        /** The blur that a lens of this aperture gives, and back. */ fun strength(aperture: Float) = USUAL * USUAL_APERTURE / aperture
        fun aperture(strength: Float) = USUAL * USUAL_APERTURE / strength
        private const val FLOOR_STEPS = 24
        /** Share of the round outline in what covers a pixel; the rest is the sharp one. */ private const val MELTING = 0.6f
        internal fun eased(value: Float): Float { val v = value.coerceIn(0f, 1f); return v * v * (3 - 2 * v) }
        fun of(source: PixelRows, turn: Int, strength: Float = USUAL, network: SmallNetwork = SmallNetwork.person(), parallel: (Int, (Int, Int) -> Unit) -> Unit = { count, block -> block(0, count) }): PortraitRows? {
            val small = source.reduced(SIDE); val w = small.width; val h = small.height; val upright = turn.mod(360)
            // Blur would cut through a subject that the network has not understood.
            val person = PersonFinder(network, parallel).find(small, turn, careful = true, doubt = 0.18f) ?: return null
            val outline = FloatArray(w * h)
            parallel(h) { start, end -> for (y in start until end) for (x in 0 until w) {
                val p = (x + 0.5f) / w; val q = (y + 0.5f) / h
                outline[y * w + x] = person.at(when (upright) { 90 -> 1 - q; 180 -> 1 - p; 270 -> q; else -> p }, when (upright) { 90 -> p; 180 -> 1 - q; 270 -> 1 - p; else -> q })
            } }
            return PortraitRows(source, small, outline, strength * (1 - ((person.unsure - 0.1f) / 0.08f).coerceIn(0f, 1f) * 0.5f), upright, parallel)
        }
    }
}

/** From a coarse answer to an outline that follows the picture. */
internal class Outline(private val small: Reduced, private val parallel: (Int, (Int, Int) -> Unit) -> Unit) {
    private val w = small.width; private val h = small.height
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
    fun follow(coarse: FloatArray, turn: Int): PortraitRows.Cut {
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
        // Kept so that a full-size pixel can be put in and gives its own share of the outline.
        for (k in 0..2) for (at in 0 until n) slopes[k][at] /= 0.6f
        for (at in 0 until n) offsets[at] = (offsets[at] - 0.2f) / 0.6f
        val edge = FloatArray(n) { PortraitRows.eased(slopes[0][it] * guide[0][it] + slopes[1][it] * guide[1][it] + slopes[2][it] * guide[2][it] + offsets[it]) }
        val person = pieces(attached(small, whole(edge)))
        val melt = max(1, max(w, h) / 500); val reach = max(2, max(w, h) / 200)
        // Only what is surely the person lends its colour. Places too far from it keep the photo's own.
        val sure = FloatArray(n) { val v = person[it]; v * v * v * v }; val held = box(sure, reach)
        val colours = Array(3) { c -> box(FloatArray(n) { guide[c][it] * sure[it] }, reach).also { m -> for (at in 0 until n) m[at] = 255f * if (held[at] > 0.004f) m[at] / held[at] else guide[c][at] } }
        return PortraitRows.Cut(person, box(box(person, melt), melt), colours, slopes, offsets, FloatArray(n) { if (abs(person[it] - edge[it]) < 0.03f) 1f else 0f }, ground(person, turn))
    }
    /**
     * When the lower end of a person is seen, the floor there is as near as the person, and lies further away the higher it is in the
     * picture. A lens would show exactly that. Null for a person who is cut off by the picture's lower edge.
     */
    private fun ground(person: FloatArray, turn: Int): FloatArray? {
        val sideways = turn.mod(180) == 90; val high = if (sideways) w else h; val wide = if (sideways) h else w
        fun down(at: Int) = when (turn.mod(360)) { 90 -> at % w; 180 -> h - 1 - at / w; 270 -> w - 1 - at % w; else -> at / w }
        val rows = IntArray(high); for (at in person.indices) if (person[at] > 0.5f) rows[down(at)]++
        val foot = rows.indexOfLast { it > wide / 60 }; if (foot < 0 || foot > high * 0.96) return null
        return FloatArray(person.size) { (abs(down(it) - foot) / (high * 0.24f) - 0.04f).coerceIn(0.02f, 1f) }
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
        val grown = FloatArray(n); val last = ArrayList<Int>()
        repeat(reach) { round ->
            val next = ArrayList<Int>()
            for (at in ring) for (k in 0..3) { val to = beside(at, k); if (to < 0 || out[to] > 0.5f || room[to] < 0.08f || apart[to] < 22f || odd[to] > room[to] * 0.08f) continue; out[to] = 1f; grown[to] = 1f; next.add(to) }
            ring = next.toIntArray(); if (round == reach - 1) last.addAll(next)
        }
        // The frame of a pair of glasses may be as long, but it bends back and stays near the face.
        if (last.isNotEmpty()) { val near = box(FloatArray(n) { if (person[it] > 0.5f) 1f else 0f }, reach * 3 / 4); last.removeAll { near[it] > 0f } }
        // What is still going on where the search ends is no part of a person but a line of the place: the edge of a door, a shelf, a tile.
        while (last.isNotEmpty()) { val at = last.removeAt(last.size - 1); if (grown[at] == 0f) continue; grown[at] = 0f; out[at] = person[at]; for (k in 0..3) { val to = beside(at, k); if (to >= 0 && grown[to] != 0f) last.add(to) } }
        // What the frame of a pair of glasses encloses belongs to it as well.
        val gaps = patches(FloatArray(n) { if (out[it] < 0.5f) 1f else 0f }, max(1, n / 300))
        for (at in 0 until n) if (out[at] < 0.5f && gaps[at] == 0f) out[at] = 1f
        val soft = box(out, 1); return FloatArray(n) { max(person[it], if (out[it] > person[it] || soft[it] < 1f && person[it] < 0.5f) soft[it] else 0f) }
    }
    /**
     * The hinge of a pair of glasses or an earring before a busy background: a small patch of one colour that touches the outline, ends close to
     * it and differs from what is around it. A wall's own pattern goes on further out. Where the surroundings are full of such patches
     * themselves, as leaves are, nothing is concluded.
     */
    private fun pieces(person: FloatArray): FloatArray {
        val n = w * h; val side = max(w, h); val area = side.toFloat() * side; val least = max(6, (area * 2.2e-5f).toInt()); val most = max(20, (area * 2.8e-4f).toInt())
        val limit = max(4, side * 4 / 100); val touching = max(3, side / 180)
        // Steps from the person, as far as they matter.
        val depth = IntArray(n) { if (person[it] > 0.5f) 0 else Int.MAX_VALUE }; var ring = (0 until n).filter { depth[it] == 0 }.toIntArray()
        for (step in 1..limit * 2) { val next = ArrayList<Int>(); for (at in ring) for (k in 0..3) { val to = beside(at, k); if (to >= 0 && depth[to] == Int.MAX_VALUE) { depth[to] = step; next.add(to) } }; ring = next.toIntArray() }
        val pixels = small.pixels
        fun step(a: Int, b: Int): Int { val p = pixels[a]; val q = pixels[b]; return max(abs((p shr 16 and 255) - (q shr 16 and 255)), max(abs((p shr 8 and 255) - (q shr 8 and 255)), abs((p and 255) - (q and 255)))) }
        fun near(at: Int) = depth[at] in 1..limit * 2
        val steps = intArrayOf(5, 8, 12, 18, 26); val finds = Array(steps.size) { ArrayList<IntArray>() }; val others = Array(steps.size) { ArrayList<IntArray>() }
        parallel(steps.size) { start, end -> val queue = IntArray(n); for (pass in start until end) { val same = steps[pass]; val seen = BooleanArray(n)
            for (first in 0 until n) {
                if (seen[first] || !near(first)) continue
                var from = 0; var until = 0; queue[until++] = first; seen[first] = true; var close = Int.MAX_VALUE; var far = 0; var left = w; var right = 0
                while (from < until) { val at = queue[from++]; close = min(close, depth[at]); far = max(far, depth[at]); left = min(left, at % w); right = max(right, at % w)
                    for (k in 0..3) { val to = beside(at, k); if (to >= 0 && !seen[to] && near(to) && step(at, to) < same) { seen[to] = true; queue[until++] = to } } }
                if (until !in least..most) continue
                val patch = queue.copyOf(until); if (contrast(patch, depth) <= 32f) continue
                // A long thin strip is a joint of the wall or the edge of a shelf.
                val long = max(right - left, patch.maxOf { it / w } - patch.minOf { it / w }) + 1
                if (long >= 3.2f * sqrt(until.toFloat())) continue
                if (close > touching) others[pass].add(patch) else if (far < limit) finds[pass].add(patch)
            } } }
        val loose = FloatArray(n); val found = finds.flatMap { it }; for (list in others) for (patch in list) for (at in patch) loose[at] = 1f
        if (found.isEmpty()) return person
        val reach = limit * 2; val busy = box(loose, reach); val open = box(FloatArray(n) { if (near(it) && depth[it] > touching) 1f else 0f }, reach)
        val added = FloatArray(n); var any = false
        for (patch in found) { val middle = patch[patch.size / 2]; if (busy[middle] <= open[middle] * 0.09f) { any = true; for (at in patch) added[at] = 1f } }
        if (!any) return person
        // The dark lines between the parts of a hinge, and between it and the face, belong to it too.
        val both = FloatArray(n) { max(added[it], if (person[it] > 0.5f) 1f else 0f) }; val close = max(1, side / 350)
        val wide = box(both, close).let { v -> FloatArray(n) { if (v[it] > 0.001f) 1f else 0f } }; val shut = box(wide, close); val around = box(added, close * 2)
        val hard = FloatArray(n) { if (both[it] == 1f || shut[it] > 0.999f && around[it] > 0f) 1f else 0f }; val soft = box(hard, 1)
        return FloatArray(n) { if (around[it] > 0f) max(person[it], soft[it]) else person[it] }
    }
    /** How far the colour of [patch] lies from that of the background just around it. */
    private fun contrast(patch: IntArray, depth: IntArray): Float {
        val inside = LongArray(3); val outside = LongArray(3); var count = 0; var left = w; var right = 0; var top = h; var bottom = 0; val members = patch.copyOf().also { it.sort() }
        fun add(to: LongArray, at: Int) { val p = small.pixels[at]; to[0] += (p shr 16 and 255).toLong(); to[1] += (p shr 8 and 255).toLong(); to[2] += (p and 255).toLong() }
        for (at in patch) { add(inside, at); left = min(left, at % w); right = max(right, at % w); top = min(top, at / w); bottom = max(bottom, at / w) }
        fun member(x: Int, y: Int) = x in left..right && y in top..bottom && members.binarySearch(y * w + x) >= 0
        for (y in max(0, top - 3)..min(h - 1, bottom + 3)) for (x in max(0, left - 3)..min(w - 1, right + 3)) { val at = y * w + x
            if (depth[at] == 0 || member(x, y) || member(x - 1, y) || member(x + 1, y) || member(x, y - 1) || member(x, y + 1)) continue
            if (member(x - 3, y) || member(x + 3, y) || member(x, y - 3) || member(x, y + 3) || member(x - 2, y) || member(x + 2, y) || member(x, y - 2) || member(x, y + 2)) { add(outside, at); count++ } }
        return if (count == 0) 0f else (0..2).maxOf { abs(inside[it].toFloat() / patch.size - outside[it].toFloat() / count) }
    }
    private fun beside(at: Int, side: Int): Int = when (side) { 0 -> if (at % w > 0) at - 1 else -1; 1 -> if (at % w < w - 1) at + 1 else -1; 2 -> at - w; else -> if (at < w * h - w) at + w else -1 }
    /**
     * Near the coarse outline, and wherever the network was unsure, every pixel goes to the side whose colours it shares:
     * those of the certain person and of the certain background around it. The network's own opinion counts as well.
     */
    private fun judge(small: Reduced, coarse: FloatArray): FloatArray {
        val n = w * h; val side = max(w, h); val band = max(2, side * 24 / 1000)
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
        val fromPerson = path(calm, state, 1); val fromPlace = path(calm, state, 0)
        for (k in 0 until 512) { val from = first[k]; val until = first[k + 1]
            if ((from until until).none { state[order[it]].toInt() == 2 }) continue
            val person = around(1, from, until); val place = around(0, from, until)
            for (i in from until until) { val at = order[i]; if (state[at].toInt() != 2) continue; val c = cell(at)
                val own = person[c] / (people[c] + 1e-4f) + 0.002f; val other = place[c] / (places[c] + 1e-4f) + 0.002f; val prior = trust(coarse[at])
                // A white shirt before a white window: a colour that both sides have says little, however unevenly it is shared.
                val shared = (min(own, other) / 0.06f).coerceIn(0f, 1f); val hint = (own / other).coerceIn(1 / 40f, 40f).pow(1 - 0.7f * shared) *
                    exp(((fromPlace[at] - fromPerson[at]) / 14f).coerceIn(-2.4f, 2.4f))
                out[at] = hint * prior / (hint * prior + 1 - prior) } }
        return out
    }
    /**
     * How many steps of brightness and colour lie on the easiest way from every open place to the nearest certain one of [kind].
     * Cloth goes on without a step to where it is surely the person's, while its border with a window as white as itself is one.
     */
    private fun path(calm: Array<FloatArray>, state: ByteArray, kind: Int): FloatArray {
        val far = 1e6f; val out = FloatArray(w * h) { if (state[it].toInt() == kind) 0f else far }
        fun step(a: Int, b: Int) = max(abs(calm[0][a] - calm[0][b]), max(abs(calm[1][a] - calm[1][b]), abs(calm[2][a] - calm[2][b])))
        repeat(2) {
            for (y in 0 until h) { val row = y * w
                for (x in 0 until w) { val at = row + x; if (state[at].toInt() != 2) continue; var best = out[at]
                    if (x > 0) best = min(best, out[at - 1] + step(at, at - 1) + 0.35f); if (y > 0) { best = min(best, out[at - w] + step(at, at - w) + 0.35f)
                        if (x > 0) best = min(best, out[at - w - 1] + step(at, at - w - 1) + 0.5f); if (x < w - 1) best = min(best, out[at - w + 1] + step(at, at - w + 1) + 0.5f) }
                    out[at] = best }
                for (x in w - 2 downTo 0) { val at = row + x; if (state[at].toInt() == 2) out[at] = min(out[at], out[at + 1] + step(at, at + 1) + 0.35f) } }
            for (y in h - 1 downTo 0) { val row = y * w
                for (x in w - 1 downTo 0) { val at = row + x; if (state[at].toInt() != 2) continue; var best = out[at]
                    if (x < w - 1) best = min(best, out[at + 1] + step(at, at + 1) + 0.35f); if (y < h - 1) { best = min(best, out[at + w] + step(at, at + w) + 0.35f)
                        if (x > 0) best = min(best, out[at + w - 1] + step(at, at + w - 1) + 0.5f); if (x < w - 1) best = min(best, out[at + w + 1] + step(at, at + w + 1) + 0.5f) }
                    out[at] = best }
                for (x in 1 until w) { val at = row + x; if (state[at].toInt() == 2) out[at] = min(out[at], out[at - 1] + step(at, at - 1) + 0.35f) } }
        }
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
    private companion object {
        /** Colour differences whose square is below this do not draw an outline. */
        const val SMOOTH = 0.0004f
    }
}
