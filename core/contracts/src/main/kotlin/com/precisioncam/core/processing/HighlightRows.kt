package com.precisioncam.core.processing

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * A picture whose burnt-out places come from a darker photo of the same moment. A sensor cannot hold a room and the street before its
 * window at once; two exposures can. Everything darker stays exactly as it was, and the brightest part of the scale is compressed so
 * that what was recovered fits into it.
 */
class HighlightRows private constructor(private val source: PlanarRows, private val dark: YuvFrame, private val levels: FloatArray, private val dx: Float, private val dy: Float, /** Mean light of the bright surroundings, on a grid of [SHRINK] pixels of the darker photo. */ private val around: FloatArray, /** Brightest recovered level, on a scale where 255 is where the ordinary photo ends. */ val brightest: Float) : PlanarRows {
    override val width = source.width; override val height = source.height
    private val sx = dark.width.toFloat() / width; private val sy = dark.height.toFloat() / height
    private val bend = (brightest - KNEE) / (TOP - KNEE) - 1
    /** The brighter of the two scales, fitted into what a file can hold. Straight below [KNEE] and without a corner there. */
    private fun fitted(value: Float): Float { if (value <= KNEE) return value; val t = min(1f, (value - KNEE) / (brightest - KNEE)); return KNEE + (TOP - KNEE) * t * (1 + bend) / (1 + bend * t) }
    /** Only the light of a whole area is compressed, and less of the drawing in it: clouds stay clouds. */
    private fun shown(value: Float, x: Float, y: Float): Float {
        val plain = fitted(value); if (value <= FROM) return plain
        val gw = dark.width / SHRINK; val gh = dark.height / SHRINK; val px = (x / SHRINK - 0.5f).coerceIn(0f, gw - 1.001f); val py = (y / SHRINK - 0.5f).coerceIn(0f, gh - 1.001f); val i = px.toInt(); val j = py.toInt(); val tx = px - i; val ty = py - j; val at = j * gw + i
        val base = (around[at] * (1 - tx) + around[at + 1] * tx) * (1 - ty) + (around[at + gw] * (1 - tx) + around[at + gw + 1] * tx) * ty; if (base <= FROM) return plain
        val low = min(HEAD, fitted(base)); val step = (value - base) * DRAWING; val room = 255f - low; val drawn = max(KNEE, low + if (step > 0) step * room / (step + room) else step); return plain + (drawn - plain) * min(1f, (value - FROM) / 30f)
    }
    private fun share(level: Float, seen: Float): Float {
        // Something that has moved away meanwhile is not as bright in the darker photo as it should be, and is left out.
        if (level <= FROM || seen < 205f) return 0f
        val v = min(1f, (level - FROM) / (UNTIL - FROM)); return v * v * (3 - 2 * v) * min(1f, (seen - 205f) / 20f)
    }
    override fun read(top: Int, rows: Int, luma: FloatArray, blue: FloatArray, red: FloatArray, parallel: (Int, (Int, Int) -> Unit) -> Unit) {
        source.read(top, rows, luma, blue, red, parallel); val half = (width + 1) / 2
        parallel((rows + 1) / 2) { start, end -> for (line in start until end) {
            for (x in 0 until half) { val at = line * 2 * width + x * 2; val level = luma[at]; if (level <= KNEE) continue
                val qx = (x * 2 + 1f) * sx - 0.5f + dx; val qy = (top + line * 2 + 1f) * sy - 0.5f + dy; val seen = levels[(sample(dark.y, dark.width, dark.height, qx, qy) + 0.5f).toInt()]; val own = share(level, seen)
                val whole = level + (max(seen, level * 0.9f) - level) * own; val less = shown(whole, qx, qy) / whole; val c = line * half + x; val darkness = sample(dark.y, dark.width, dark.height, qx, qy)
                fun tint(plane: ByteArray, old: Float) = 128 + ((old - 128) * (1 - own) + (sample(plane, dark.width / 2, dark.height / 2, qx / 2 - 0.25f, qy / 2 - 0.25f) - 128) * min(4f, seen / max(1f, darkness)) * own) * less
                blue[c] = tint(dark.u, blue[c]); red[c] = tint(dark.v, red[c]) }
            for (row in line * 2 until min(line * 2 + 2, rows)) { val to = row * width; val qy = (top + row + 0.5f) * sy - 0.5f + dy
                for (x in 0 until width) { val level = luma[to + x]; if (level <= KNEE) continue
                    val seen = if (level <= FROM) 0f else level(sample(dark.y, dark.width, dark.height, (x + 0.5f) * sx - 0.5f + dx, qy)); luma[to + x] = shown(level + (max(seen, level * 0.9f) - level) * share(level, seen), (x + 0.5f) * sx - 0.5f + dx, qy) } }
        } }
    }
    override fun measure(top: Int, rows: Int, luma: FloatArray, blue: FloatArray, red: FloatArray, parallel: (Int, (Int, Int) -> Unit) -> Unit) = source.measure(top, rows, luma, blue, red, parallel)
    override fun overview(): Overview {
        val whole = source.overview(); val luma = whole.luma.copyOf(); val fx = dark.width.toFloat() / whole.width; val fy = dark.height.toFloat() / whole.height
        for (i in luma.indices) { val v = luma[i]; if (v <= KNEE) continue; val seen = level(average(((i % whole.width + 0.5f) * fx + dx).toInt(), ((i / whole.width + 0.5f) * fy + dy).toInt(), (fx / 2).toInt())); luma[i] = shown(v + (max(seen, v * 0.9f) - v) * share(v, seen), (i % whole.width + 0.5f) * fx + dx, (i / whole.width + 0.5f) * fy + dy) }
        return Overview(whole.width, whole.height, luma, whole.blue, whole.red)
    }
    private fun average(x: Int, y: Int, reach: Int): Float { var sum = 0; var n = 0
        for (b in max(0, y - reach)..min(dark.height - 1, y + reach) step max(1, reach / 2)) for (a in max(0, x - reach)..min(dark.width - 1, x + reach) step max(1, reach / 2)) { sum += dark.y[b * dark.width + a].toInt() and 255; n++ }; return if (n == 0) 0f else sum.toFloat() / n }
    private fun level(value: Float): Float { val i = value.toInt().coerceIn(0, 254); return levels[i] + (levels[i + 1] - levels[i]) * (value - i) }

    companion object {
        /** Up to here nothing changes at all. */ private const val KNEE = 196f
        private const val TOP = 253f
        /** Room above an area's own light for what stands out in it. */ private const val HEAD = 234f; private const val DRAWING = 0.5f
        /** From here on the ordinary photo is trusted less and less. */ private const val FROM = 226f; private const val UNTIL = 249f
        private fun sample(plane: ByteArray, w: Int, h: Int, x: Float, y: Float): Float {
            val px = x.coerceIn(0f, w - 1.001f); val py = y.coerceIn(0f, h - 1.001f); val i = px.toInt(); val j = py.toInt(); val tx = px - i; val ty = py - j; val a = j * w + i; val b = a + w
            return ((plane[a].toInt() and 255) * (1 - tx) + (plane[a + 1].toInt() and 255) * tx) * (1 - ty) + ((plane[b].toInt() and 255) * (1 - tx) + (plane[b + 1].toInt() and 255) * tx) * ty
        }
        /**
         * [bright] is an ordinary photo of the size of [dark], with the same view as [source]. Null when the darker one cannot help: too
         * little is burnt out, nothing more is seen there, or the two do not fit together.
         */
        fun of(source: PlanarRows, bright: YuvFrame, dark: YuvFrame): HighlightRows? {
            require(bright.width == dark.width && bright.height == dark.height)
            val a = small(bright); val b = small(dark); val w = bright.width / SHRINK; val h = bright.height / SHRINK; val n = w * h
            if (a.count { it > 243 } < n * 0.01) return null
            if (w <= REACH * 3 || h <= REACH * 3) return null
            var levels = levels(a, b) ?: return null; val stride = max(2, kotlin.math.sqrt(n / 4_000.0).toInt())
            // Where one photo has long reached its end the two cannot be compared.
            fun apart(dx: Int, dy: Int, every: Int = 2): Double { var sum = 0.0; var count = 0
                for (y in REACH until h - REACH step every) for (x in REACH until w - REACH step every) { val p = a[y * w + x]; if (p > 236) continue; sum += min(40f, abs(levels[b[(y + dy) * w + x + dx]] - p)); count++ }
                return if (count < 200) Double.MAX_VALUE else sum / count }
            // Every place is tried: a pattern that repeats would hold a search that only follows the slope. Between two repetitions the nearer one is right.
            var bx = 0; var by = 0; var best = apart(0, 0, stride)
            for (dy in -REACH..REACH) for (dx in -REACH..REACH) { val value = apart(dx, dy, stride) + (abs(dx) + abs(dy)) * 0.2; if (value < best) { best = value; bx = dx; by = dy } }
            // Now that the same places are known in both, they tell the levels themselves.
            levels = paired(a, b, w, h, bx, by) ?: return null; best = apart(bx, by)
            if (best > 9) return null
            val (x, y) = pixel(bright, dark, levels, bx * SHRINK, by * SHRINK)
            val burnt = ArrayList<Float>(); for (j in REACH until h - REACH) for (i in REACH until w - REACH) if (a[j * w + i] > 243) burnt += levels[b[(j + by) * w + i + bx]]
            if (burnt.size < 20) return null
            burnt.sort(); val brightest = burnt[(burnt.size - 1) * 49 / 50]
            // All of it burnt out in the darker photo too, or there was never more to see.
            if (brightest < 268f) return null
            return HighlightRows(source, dark, levels, x.toFloat(), y.toFloat(), around(b, levels, w, h), max(brightest, 270f))
        }
        /** The shift to the pixel, near a roughly known one: a frame around a window must not become two. */
        private fun pixel(bright: YuvFrame, dark: YuvFrame, levels: FloatArray, aboutX: Int, aboutY: Int): Pair<Int, Int> {
            val w = bright.width; val h = bright.height; val edge = SHRINK * (REACH + 1) + 1; val every = max(1, kotlin.math.sqrt(w.toDouble() * h / 30_000).toInt()) or 1
            // Only places with an edge say anything, and what burnt out says nothing.
            val places = ArrayList<Int>(); for (y in edge until h - edge step every) for (x in edge until w - edge step every) { val at = y * w + x; val v = bright.y[at].toInt() and 255
                if (v in 24..232 && abs((bright.y[at + 2].toInt() and 255) - (bright.y[at - 2].toInt() and 255)) + abs((bright.y[at + 2 * w].toInt() and 255) - (bright.y[at - 2 * w].toInt() and 255)) > 14) places += at }
            if (places.size < 100) return aboutX to aboutY
            var bx = aboutX; var by = aboutY; var best = Long.MAX_VALUE
            for (dy in aboutY - SHRINK..aboutY + SHRINK) for (dx in aboutX - SHRINK..aboutX + SHRINK) { var sum = 0L; val shift = dy * w + dx
                for (at in places) { sum += min(50f, abs(levels[dark.y[at + shift].toInt() and 255] - (bright.y[at].toInt() and 255))).toLong(); if (sum >= best) break }
                if (sum < best) { best = sum; bx = dx; by = dy } }
            return bx to by
        }
        private const val SHRINK = 8; private const val REACH = 12
        private fun small(frame: YuvFrame): IntArray { val w = frame.width / SHRINK; val h = frame.height / SHRINK
            return IntArray(w * h) { var sum = 0; for (j in 1 until SHRINK step 2) for (i in 1 until SHRINK step 2) sum += frame.y[(it / w * SHRINK + j) * frame.width + it % w * SHRINK + i].toInt() and 255; sum / (SHRINK * SHRINK / 4) } }
        /** Dark neighbours do not count, so no glow is drawn along a window's frame. */
        private fun around(dark: IntArray, levels: FloatArray, w: Int, h: Int): FloatArray {
            val radius = max(2, max(w, h) / 40); var sum = FloatArray(w * h) { levels[dark[it]].takeIf { v -> v > FROM } ?: 0f }; var count = FloatArray(w * h) { if (sum[it] > 0) 1f else 0f }
            fun box(of: FloatArray, step: Int, line: Int, lines: Int, length: Int): FloatArray { val out = FloatArray(of.size)
                for (k in 0 until lines) { var total = 0f; for (i in 0 until min(radius, length)) total += of[k * line + i * step]
                    for (i in 0 until length) { if (i + radius < length) total += of[k * line + (i + radius) * step]; if (i - radius - 1 >= 0) total -= of[k * line + (i - radius - 1) * step]; out[k * line + i * step] = total } }; return out }
            sum = box(box(sum, 1, w, h, w), w, 1, w, h); count = box(box(count, 1, w, h, w), w, 1, w, h)
            return FloatArray(w * h) { if (count[it] < 0.5f) 0f else sum[it] / count[it] }
        }
        /** The level that each level of the darker photo has in the brighter one, read from how many pixels lie below each. Beyond the end of the brighter one it goes on in proportion. */
        private fun levels(bright: IntArray, dark: IntArray): FloatArray? {
            val a = IntArray(256); val b = IntArray(256); for (v in bright) a[v]++; for (v in dark) b[v]++
            val out = FloatArray(256); var at = 0; var below = 0; var sum = 0; var last = -1; val open = (0..232).sumOf { a[it] } * 0.9
            for (v in 0..255) { sum += b[v]; if (sum > open) break; while (at < 255 && below + a[at] < sum) below += a[at++]; out[v] = at.toFloat(); last = v }
            return extended(out, last)
        }
        /** The same from places that both photos show: the middle of what the brighter one has wherever the darker one has a level. */
        private fun paired(bright: IntArray, dark: IntArray, w: Int, h: Int, dx: Int, dy: Int): FloatArray? {
            val seen = Array(256) { IntArray(256) }; val count = IntArray(256); var all = 0
            for (y in REACH until h - REACH) for (x in REACH until w - REACH) { val v = dark[(y + dy) * w + x + dx]; seen[v][bright[y * w + x]]++; count[v]++; all++ }
            val out = FloatArray(256); var last = -1; var before = -1
            for (v in 0..255) { if (count[v] < max(4, all / 4_000)) continue
                var sum = 0; var middle = 0; while (sum + seen[v][middle] <= count[v] / 2) sum += seen[v][middle++]
                if (middle > 232) break
                val value = max(middle.toFloat(), if (before < 0) 0f else out[before])
                for (between in before + 1..v) out[between] = if (before < 0) value * between / max(1, v) else out[before] + (value - out[before]) * (between - before) / (v - before)
                before = v; last = v }
            return extended(out, last)
        }
        private fun extended(out: FloatArray, last: Int): FloatArray? {
            if (last < 12 || last > 215 || out[last] < 60) return null
            // Beyond that, both photos hold the same light in proportion: encoded values of two exposures differ by one factor.
            val from = max(1, last * 3 / 4); var factor = 0f; for (v in from..last) factor += out[v] / v; factor = (factor / (last - from + 1)).coerceIn(1f, 4f)
            for (v in last + 1..255) out[v] = max(out[last], v * factor)
            return out
        }
    }
}
