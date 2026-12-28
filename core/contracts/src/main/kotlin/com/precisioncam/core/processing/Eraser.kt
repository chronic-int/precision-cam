package com.precisioncam.core.processing

import java.util.Random
import java.util.concurrent.CancellationException
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** One stroke of a finger over something that shall go: places as parts of the photo's sides as it is seen, and half the finger's width as a part of the longer side. */
data class Wipe(val radius: Float, val places: List<Pair<Float, Float>>) { init { require(radius > 0f && radius <= 0.25f && places.isNotEmpty()) } }
/** A part of a picture that was drawn anew. [cover] says for every pixel how much of it counts. */
class Patch(val left: Int, val top: Int, val width: Int, val height: Int, /** How many pixels of the picture one of these is wide. */ val scale: Int, val pixels: IntArray, val cover: FloatArray)

/** A file's picture the way it is seen: after a [turn] clockwise and then perhaps a [mirror]. */
class SeenArea(private val file: PixelArea, private val turn: Int, private val mirror: Boolean) : PixelArea {
    private val lying = turn % 180 != 0; override val width = if (lying) file.height else file.width; override val height = if (lying) file.width else file.height
    /** Where a rectangle of the seen picture lies in the file. */
    private fun place(left: Int, top: Int, w: Int, h: Int): IntArray { val l = if (mirror) width - left - w else left; return when (turn) { 90 -> intArrayOf(top, file.height - l - w, h, w); 180 -> intArrayOf(file.width - l - w, file.height - top - h, w, h); 270 -> intArrayOf(file.width - top - h, l, h, w); else -> intArrayOf(l, top, w, h) } }
    /** For each pixel of a seen rectangle its place in the file's. */
    private fun at(x: Int, y: Int, w: Int, h: Int): Int { val u = if (mirror) w - 1 - x else x; return when (turn) { 90 -> (w - 1 - u) * h + y; 180 -> (h - 1 - y) * w + w - 1 - u; 270 -> u * h + h - 1 - y; else -> y * w + u } }
    override fun hold(left: Int, top: Int, width: Int, height: Int) { val (l, t, w, h) = place(left, top, width, height); file.hold(l, t, w, h) }
    override fun read(left: Int, top: Int, width: Int, height: Int, into: IntArray) { val (l, t, w, h) = place(left, top, width, height); if (turn == 0 && !mirror) { file.read(l, t, w, h, into); return }
        val held = IntArray(w * h); file.read(l, t, w, h, held); for (y in 0 until height) for (x in 0 until width) into[y * width + x] = held[at(x, y, width, height)] }
    override fun reduced(side: Int): Reduced { val small = file.reduced(side); if (turn == 0 && !mirror) return small; val w = if (lying) small.height else small.width; val h = if (lying) small.width else small.height; return Reduced(w, h, IntArray(w * h) { small.pixels[at(it % w, it / w, w, h)] }) }
    /** A patch that was drawn on the seen picture, for the file. */
    fun inFile(p: Patch): Patch { val (l, t) = place(p.left, p.top, p.width * p.scale, p.height * p.scale); val w = if (lying) p.height else p.width; val h = if (lying) p.width else p.height; val pixels = IntArray(w * h); val cover = FloatArray(w * h)
        for (y in 0 until p.height) for (x in 0 until p.width) { val to = at(x, y, p.width, p.height); pixels[to] = p.pixels[y * p.width + x]; cover[to] = p.cover[y * p.width + x] }; return Patch(l, t, w, h, p.scale, pixels, cover) }
}

/** The picture with its patches. */
class MendedArea(private val source: PixelArea, private val patches: List<Patch>) : PixelArea {
    override val width = source.width; override val height = source.height
    override fun hold(left: Int, top: Int, width: Int, height: Int) = source.hold(left, top, width, height)
    override fun read(left: Int, top: Int, width: Int, height: Int, into: IntArray) { source.read(left, top, width, height, into); for (patch in patches) lay(patch, left, top, width, height, into) }
    private fun lay(p: Patch, left: Int, top: Int, width: Int, height: Int, into: IntArray) { val k = p.scale
        for (y in max(0, p.top - top) until min(height, p.top + p.height * k - top)) for (x in max(0, p.left - left) until min(width, p.left + p.width * k - left)) { val at = (y + top - p.top) / k * p.width + (x + left - p.left) / k; val c = p.cover[at]; if (c <= 0f) continue
            val i = y * width + x; val new = if (k == 1) p.pixels[at] else ShapedRows.soft(p.pixels, p.width, p.height, (x + left - p.left + 0.5) / k - 0.5, (y + top - p.top + 0.5) / k - 0.5); into[i] = if (c >= 1f) new else Eraser.mix(into[i], new, c) } }
    override fun reduced(side: Int): Reduced { val small = source.reduced(side); val pixels = small.pixels.copyOf(); val kx = width.toDouble() / small.width; val ky = height.toDouble() / small.height
        for (p in patches) { val along = max(1, (kx / p.scale).toInt()); for (y in max(0, (p.top / ky).toInt()) until min(small.height, ceil((p.top + p.height * p.scale) / ky).toInt())) for (x in max(0, (p.left / kx).toInt()) until min(small.width, ceil((p.left + p.width * p.scale) / kx).toInt())) {
            // Averaged over what one small pixel stands for, like the rest of the small picture.
            var r = 0f; var g = 0f; var b = 0f; var n = 0; val px = ((x * kx - p.left) / p.scale).toInt(); val py = ((y * ky - p.top) / p.scale).toInt(); var c = 0f
            for (j in 0 until along step max(1, along / 4)) for (i in 0 until along step max(1, along / 4)) { val u = px + i; val v = py + j; n++; if (u !in 0 until p.width || v !in 0 until p.height) continue; val at = v * p.width + u; val w = p.cover[at]; val q = p.pixels[at]; c += w; r += w * (q shr 16 and 255); g += w * (q shr 8 and 255); b += w * (q and 255) }
            if (c > 0f) { val new = (255 shl 24) or ((r / c + 0.5f).toInt() shl 16) or ((g / c + 0.5f).toInt() shl 8) or (b / c + 0.5f).toInt(); pixels[y * small.width + x] = Eraser.mix(pixels[y * small.width + x], new, c / n) } } }
        return Reduced(small.width, small.height, pixels) }
}

/**
 * Takes something out of a picture and closes the hole with what lies around it. The place is searched on a small copy, always of the same size, for pieces of
 * the surroundings that continue each other best; the finished pixels are then taken from the picture at full size, so that they are as sharp and as grainy as their neighbours.
 */
object Eraser {
    /** Long side of the copy on which pieces are searched. */ private const val SIDE = 360
    private const val R = 3 // Pieces of seven by seven pixels.
    private const val MOST_PIXELS = 6_000_000L

    /** Where the pixels of a hole come from. It is told in parts of the photo, so that what was found on a small copy also draws the whole file, and both look alike. */
    class Plan internal constructor(internal val wipe: Wipe, internal val left: Double, internal val top: Double, internal val right: Double, internal val bottom: Double, internal val w: Int, internal val h: Int, internal val from: IntArray, internal val light: Array<FloatArray>)

    /** The picture without what the strokes cover. Each stroke may lie over an earlier one. */
    fun mend(source: PixelArea, wipes: List<Wipe>, cancelled: () -> Boolean = { false }): PixelArea = wipes.fold(source) { area, wipe -> plan(area, wipe, cancelled)?.let { MendedArea(area, listOf(draw(area, it, cancelled))) } ?: area }
    /** The same for a file: the pieces are searched on [copy], which is the picture as it is seen and the one that was shown before. */
    fun mend(file: PixelArea, copy: PixelArea, turn: Int, mirror: Boolean, wipes: List<Wipe>, cancelled: () -> Boolean = { false }): PixelArea { var small = copy; val patches = ArrayList<Patch>()
        for (wipe in wipes) { val plan = plan(small, wipe, cancelled) ?: continue; small = MendedArea(small, listOf(draw(small, plan, cancelled))); val seen = SeenArea(MendedArea(file, patches.toList()), turn, mirror); patches += seen.inFile(draw(seen, plan, cancelled)) }
        return if (patches.isEmpty()) file else MendedArea(file, patches) }

    /** Null when the stroke covers so much that nothing is left to take from. */
    fun plan(source: PixelArea, wipe: Wipe, cancelled: () -> Boolean = { false }): Plan? {
        val w = source.width; val h = source.height; val reach = wipe.radius * max(w, h); val xs = wipe.places.map { it.first * w }; val ys = wipe.places.map { it.second * h }
        val hl = (xs.min() - reach).coerceIn(0f, w.toFloat()); val hr = (xs.max() + reach).coerceIn(0f, w.toFloat()); val ht = (ys.min() - reach).coerceIn(0f, h.toFloat()); val hb = (ys.max() + reach).coerceIn(0f, h.toFloat()); if (hr - hl < 2 || hb - ht < 2) return null
        // As much of the surroundings on every side as the hole is large.
        val around = max(max(hr - hl, hb - ht) * 0.9f, max(w, h) * 0.06f); val left = max(0, (hl - around).toInt()); val top = max(0, (ht - around).toInt()); val right = min(w, ceil(hr + around).toInt()); val bottom = min(h, ceil(hb + around).toInt()); val bw = right - left; val bh = bottom - top
        val shrink = max(1.0, max(bw, bh).toDouble() / SIDE); val sw = max(1, (bw / shrink).toInt()); val sh = max(1, (bh / shrink).toInt()); if (min(sw, sh) < 24) return null
        source.hold(left, top, bw, bh); val small = small(source, left, top, bw, bh, sw, sh)
        val mask = BooleanArray(sw * sh); val r = reach / shrink; for (i in wipe.places.indices) { val bx = (xs[i] - left) / shrink; val by = (ys[i] - top) / shrink; val ax = if (i == 0) bx else (xs[i - 1] - left) / shrink; val ay = if (i == 0) by else (ys[i - 1] - top) / shrink; stroke(mask, sw, sh, ax, ay, bx, by, r) }
        val from = search(small, mask, sw, sh, cancelled) ?: return null
        return Plan(wipe, left.toDouble() / w, top.toDouble() / h, right.toDouble() / w, bottom.toDouble() / h, sw, sh, from, light(small, mask, from, sw, sh))
    }
    fun draw(source: PixelArea, plan: Plan, cancelled: () -> Boolean = { false }): Patch {
        val w = source.width; val h = source.height; val wipe = plan.wipe; val reach = wipe.radius * max(w, h); val xs = wipe.places.map { it.first * w }; val ys = wipe.places.map { it.second * h }; val sw = plan.w; val sh = plan.h; val from = plan.from
        val left = Math.round(plan.left * w).toInt(); val top = Math.round(plan.top * h).toInt(); val bw = (Math.round(plan.right * w).toInt() - left).coerceIn(1, w - left); val bh = (Math.round(plan.bottom * h).toInt() - top).coerceIn(1, h - top)
        val hl = (xs.min() - reach).coerceIn(left.toFloat(), (left + bw).toFloat()); val hr = (xs.max() + reach).coerceIn(left.toFloat(), (left + bw).toFloat()); val ht = (ys.min() - reach).coerceIn(top.toFloat(), (top + bh).toFloat()); val hb = (ys.max() + reach).coerceIn(top.toFloat(), (top + bh).toFloat()); source.hold(left, top, bw, bh)
        // A very large place is drawn at half the size or less, because all of it has to be in memory at once.
        var k = 1; while (bw.toLong() / k * (bh / k) > MOST_PIXELS) k++; val fw = bw / k; val fh = bh / k; val whole = if (k == 1) IntArray(fw * fh).also { source.read(left, top, fw, fh, it) } else small(source, left, top, fw * k, fh * k, fw, fh).pixels
        val px = ((hl - left) / k).toInt().coerceIn(0, fw - 1) ; val py = ((ht - top) / k).toInt().coerceIn(0, fh - 1); val pw = min(fw - px, ceil((hr - hl) / k).toInt() + 1); val ph = min(fh - py, ceil((hb - ht) / k).toInt() + 1); val out = IntArray(pw * ph); val cover = FloatArray(pw * ph)
        val toSmallX = sw.toDouble() / fw; val toSmallY = sh.toDouble() / fh; val feather = max(1.5f, reach / k * 0.12f)
        for (y in 0 until ph) { if (cancelled()) throw CancellationException("Erasing cancelled"); for (x in 0 until pw) { val fx = px + x; val fy = py + y; val inside = inside(xs, ys, reach, left + (fx + 0.5f) * k, top + (fy + 0.5f) * k) / k; if (inside <= 0f) continue; cover[y * pw + x] = min(1f, inside / feather)
            // The nearest four small pixels each know a place to take from. Where they agree the copy is exact, and where they differ it melts.
            val u = (fx + 0.5) * toSmallX - 0.5; val v = (fy + 0.5) * toSmallY - 0.5; val u0 = floor(u).toInt(); val v0 = floor(v).toInt(); var red = 0.0; var green = 0.0; var blue = 0.0; var sum = 0.0
            for (j in 0..1) for (i in 0..1) { val a = (u0 + i).coerceIn(0, sw - 1); val b = (v0 + j).coerceIn(0, sh - 1); val weight = (if (i == 0) 1 - (u - u0) else u - u0) * (if (j == 0) 1 - (v - v0) else v - v0); if (weight <= 0.0) continue; val at = b * sw + a; val to = from[at]
                val sx = (fx + Math.round((to % sw - a) / toSmallX).toInt()).coerceIn(0, fw - 1); val sy = (fy + Math.round((to / sw - b) / toSmallY).toInt()).coerceIn(0, fh - 1); val p = whole[sy * fw + sx]
                red += weight * ((p shr 16 and 255) + plan.light[0][at]); green += weight * ((p shr 8 and 255) + plan.light[1][at]); blue += weight * ((p and 255) + plan.light[2][at]); sum += weight }
            out[y * pw + x] = (255 shl 24) or ((red / sum + 0.5).toInt().coerceIn(0, 255) shl 16) or ((green / sum + 0.5).toInt().coerceIn(0, 255) shl 8) or (blue / sum + 0.5).toInt().coerceIn(0, 255) } }
        return Patch(left + px * k, top + py * k, pw, ph, k, out, cover)
    }
    /** How much lighter or darker each piece has to become so that the hole has the light of its surroundings and no seams: the differences between neighbours stay, the levels follow the edge. */
    private fun light(picture: Reduced, hole: BooleanArray, from: IntArray, w: Int, h: Int): Array<FloatArray> { val asked = hole.indices.filter { hole[it] }; val steps = intArrayOf(-1, 1, -w, w)
        return Array(3) { k -> val c = FloatArray(w * h) { (picture.pixels[it] shr (16 - 8 * k) and 255).toFloat() }; val now = FloatArray(w * h) { c[from[it]] }; val slope = FloatArray(asked.size * 4); val there = BooleanArray(asked.size * 4)
            fun step(at: Int, by: Int): Float? { val to = from[at] + by; return if (to in c.indices && !hole[to]) c[from[at]] - c[to] else null }
            for (n in asked.indices) { val at = asked[n]; val x = at % w; val y = at / w; for (s in 0..3) { if (s == 0 && x == 0 || s == 1 && x == w - 1 || s == 2 && y == 0 || s == 3 && y == h - 1) continue; val q = at + steps[s]; val a = step(at, steps[s]); val b = if (hole[q]) step(q, -steps[s])?.let { -it } else null
                there[n * 4 + s] = true; slope[n * 4 + s] = if (a != null && b != null) (a + b) / 2 else a ?: b ?: 0f } }
            repeat(220) { for (n in asked.indices) { val at = asked[n]; var sum = 0f; var count = 0; for (s in 0..3) if (there[n * 4 + s]) { sum += now[at + steps[s]] + slope[n * 4 + s]; count++ }; if (count > 0) now[at] += 1.85f * (sum / count - now[at]) } }
            FloatArray(w * h) { if (hole[it]) (now[it] - c[from[it]]).coerceIn(-45f, 45f) else 0f } } }
    internal fun mix(a: Int, b: Int, c: Float): Int { fun part(s: Int) = ((a shr s and 255) + ((b shr s and 255) - (a shr s and 255)) * c + 0.5f).toInt().coerceIn(0, 255)
        return (255 shl 24) or (part(16) shl 16) or (part(8) shl 8) or part(0) }
    /** How far a place lies inside the stroke; negative outside. */
    private fun inside(xs: List<Float>, ys: List<Float>, r: Float, x: Float, y: Float): Float { var best = Float.MAX_VALUE; for (i in xs.indices) best = min(best, away(xs[max(0, i - 1)], ys[max(0, i - 1)], xs[i], ys[i], x, y)); return r - sqrt(best) }
    private fun away(ax: Float, ay: Float, bx: Float, by: Float, x: Float, y: Float): Float { val dx = bx - ax; val dy = by - ay; val long = dx * dx + dy * dy; val t = if (long <= 0f) 0f else (((x - ax) * dx + (y - ay) * dy) / long).coerceIn(0f, 1f); val ex = x - ax - t * dx; val ey = y - ay - t * dy; return ex * ex + ey * ey }
    private fun stroke(mask: BooleanArray, w: Int, h: Int, ax: Double, ay: Double, bx: Double, by: Double, r: Double) { for (y in max(0, floor(min(ay, by) - r).toInt())..min(h - 1, ceil(max(ay, by) + r).toInt())) for (x in max(0, floor(min(ax, bx) - r).toInt())..min(w - 1, ceil(max(ax, bx) + r).toInt()))
        if (away(ax.toFloat(), ay.toFloat(), bx.toFloat(), by.toFloat(), x + 0.5f, y + 0.5f) <= (r + 0.5) * (r + 0.5)) mask[y * w + x] = true }
    /** A rectangle of the source averaged down, read in bands. */
    private fun small(source: PixelArea, left: Int, top: Int, bw: Int, bh: Int, sw: Int, sh: Int): Reduced { val out = IntArray(sw * sh); val deep = ceil(bh.toDouble() / sh).toInt() + 1; val band = IntArray(bw * deep)
        for (y in 0 until sh) { val t = (y.toLong() * bh / sh).toInt(); val rows = max(1, ((y + 1L) * bh / sh).toInt() - t); source.read(left, top + t, bw, rows, band)
            for (x in 0 until sw) { val l = (x.toLong() * bw / sw).toInt(); val r = max(l + 1, ((x + 1L) * bw / sw).toInt()); var a = 0; var b = 0; var c = 0; val n = (r - l) * rows; for (j in 0 until rows) for (i in l until r) { val p = band[j * bw + i]; a += p shr 16 and 255; b += p shr 8 and 255; c += p and 255 }; out[y * sw + x] = (255 shl 24) or (a / n shl 16) or (b / n shl 8) or (c / n) } }
        return Reduced(sw, sh, out) }

    /** For every pixel of the hole the pixel outside it that shall take its place; every other pixel stands for itself. */
    private fun search(picture: Reduced, hole: BooleanArray, w: Int, h: Int, cancelled: () -> Boolean): IntArray? {
        class Level(val w: Int, val h: Int, val c: Array<FloatArray>, val hole: BooleanArray)
        val levels = ArrayList<Level>(); levels += Level(w, h, Array(3) { k -> FloatArray(w * h) { (picture.pixels[it] shr (16 - 8 * k) and 255).toFloat() } }, hole)
        // Down to where the hole is only a few pieces wide.
        while (min(levels.last().w, levels.last().h) >= 48 && thick(levels.last().hole, levels.last().w, levels.last().h) > 5) { val b = levels.last(); val nw = b.w / 2; val nh = b.h / 2; val c = Array(3) { FloatArray(nw * nh) }; val gone = BooleanArray(nw * nh)
            for (y in 0 until nh) for (x in 0 until nw) { var n = 0; for (j in 0..1) for (i in 0..1) { val at = (2 * y + j) * b.w + 2 * x + i; if (!b.hole[at]) { n++; for (k in 0..2) c[k][y * nw + x] += b.c[k][at] } }; if (n < 3) gone[y * nw + x] = true; if (n > 0) for (k in 0..2) c[k][y * nw + x] /= n.toFloat() }
            levels += Level(nw, nh, c, gone) }
        var map: IntArray? = null; val random = Random(7)
        for (step in levels.indices.reversed()) { val v = levels[step]; val lw = v.w; val lh = v.h
            // Whole pieces that do not touch the hole; only they may be taken from.
            val sums = IntArray((lw + 1) * (lh + 1)); for (y in 0 until lh) for (x in 0 until lw) sums[(y + 1) * (lw + 1) + x + 1] = sums[y * (lw + 1) + x + 1] + sums[(y + 1) * (lw + 1) + x] - sums[y * (lw + 1) + x] + if (v.hole[y * lw + x]) 1 else 0
            val good = IntArray(lw * lh).let { all -> var n = 0; for (y in R until lh - R) for (x in R until lw - R) if (sums[(y + R + 1) * (lw + 1) + x + R + 1] - sums[(y - R) * (lw + 1) + x + R + 1] - sums[(y + R + 1) * (lw + 1) + x - R] + sums[(y - R) * (lw + 1) + x - R] == 0) all[n++] = y * lw + x; all.copyOf(n) }
            if (good.size < 40) return null; val may = BooleanArray(lw * lh); for (at in good) may[at] = true
            // Pieces around the hole have to be known as well, since they reach into it.
            val asked = ArrayList<Int>(); for (y in 0 until lh) for (x in 0 until lw) { var near = false; loop@ for (j in max(0, y - R)..min(lh - 1, y + R)) for (i in max(0, x - R)..min(lw - 1, x + R)) if (v.hole[j * lw + i]) { near = true; break@loop }; if (near) asked += y * lw + x }
            val before = map; val now = IntArray(lw * lh) { -1 }
            if (before == null) { peel(v.c, v.hole, lw, lh); for (at in asked) now[at] = good[random.nextInt(good.size)] }
            else { val b = levels[step + 1]; for (at in asked) { val x = at % lw; val y = at / lw; val bx = min(b.w - 1, x / 2); val by = min(b.h - 1, y / 2); val was = before[by * b.w + bx].let { if (it < 0) by * b.w + bx else it }; val sx = (was % b.w - bx) * 2 + x; val sy = (was / b.w - by) * 2 + y
                now[at] = if (sx in 0 until lw && sy in 0 until lh && may[sy * lw + sx]) sy * lw + sx else good[random.nextInt(good.size)] }
                vote(v.c, v.hole, now, asked, null, lw, lh) }
            val cost = FloatArray(lw * lh); val rounds = if (step == 0) 3 else if (step == 1) 5 else 10
            for (round in 0 until rounds) { if (cancelled()) throw CancellationException("Erasing cancelled")
                for (at in asked) cost[at] = away(at, now[at], lw, lh) + apart(v.c, v.hole, at, now[at], lw, lh, Float.MAX_VALUE)
                for (pass in 0 until 3) { val back = pass % 2 == 1; val d = if (back) 1 else -1
                    for (n in asked.indices) { val at = asked[if (back) asked.size - 1 - n else n]; val x = at % lw; val y = at / lw; var best = now[at]; var least = cost[at]
                        fun offer(sx: Int, sy: Int) { if (sx !in 0 until lw || sy !in 0 until lh) return; val to = sy * lw + sx; if (!may[to] || to == best) return; val away = away(at, to, lw, lh); if (away >= least) return; val c = away + apart(v.c, v.hole, at, to, lw, lh, least); if (c < least) { least = c; best = to } }
                        if (x + d in 0 until lw) now[at + d].let { if (it >= 0) offer(it % lw - d, it / lw) }; if (y + d in 0 until lh) now[at + d * lw].let { if (it >= 0) offer(it % lw, it / lw - d) }
                        var far = max(lw, lh); while (far >= 1) { offer(best % lw + random.nextInt(2 * far + 1) - far, best / lw + random.nextInt(2 * far + 1) - far); far /= 2 }
                        now[at] = best; cost[at] = least } }
                vote(v.c, v.hole, now, asked, cost, lw, lh) }
            map = now }
        val found = checkNotNull(map); return IntArray(w * h) { if (hole[it]) found[it] else it }
    }
    /** How many times one pixel has to be taken from the hole's edge until nothing is left, up to a few more than matter. */
    private fun thick(hole: BooleanArray, w: Int, h: Int): Int { var now = hole; var n = 0; while (n < 200) { if (now.none { it }) return n; val old = now; now = BooleanArray(w * h) { at -> val x = at % w; val y = at / w; old[at] && (x == 0 || old[at - 1]) && (x == w - 1 || old[at + 1]) && (y == 0 || old[at - w]) && (y == h - 1 || old[at + w]) }; n++; if (now.contentEquals(old)) return 200 }; return n }
    /** A first guess: from the edge inwards every pixel is the average of its known neighbours. */
    private fun peel(c: Array<FloatArray>, hole: BooleanArray, w: Int, h: Int) { val open = hole.copyOf(); while (open.any { it }) { val ring = ArrayList<Int>(); val values = ArrayList<FloatArray>()
        for (at in open.indices) if (open[at]) { val x = at % w; val y = at / w; var n = 0; val sum = FloatArray(3); for (j in max(0, y - 1)..min(h - 1, y + 1)) for (i in max(0, x - 1)..min(w - 1, x + 1)) { val to = j * w + i; if (!open[to]) { n++; for (k in 0..2) sum[k] += c[k][to] } }; if (n > 0) { ring += at; values += FloatArray(3) { sum[it] / n } } }
        if (ring.isEmpty()) return; for (i in ring.indices) { open[ring[i]] = false; for (k in 0..2) c[k][ring[i]] = values[i][k] } } }
    /** Difference of two pieces. What is known for certain counts more than what was only guessed. */
    private fun apart(c: Array<FloatArray>, hole: BooleanArray, a: Int, b: Int, w: Int, h: Int, most: Float): Float { val ax = a % w; val ay = a / w; val bx = b % w; val by = b / w; var sum = 0f; var weight = 0f; val (r, g, l) = c
        for (j in -R..R) { val y = ay + j; if (y < 0 || y >= h) continue; for (i in -R..R) { val x = ax + i; if (x < 0 || x >= w) continue; val p = y * w + x; val q = (by + j) * w + bx + i; val k = if (hole[p]) 0.4f else 1f; val d0 = r[p] - r[q]; val d1 = g[p] - g[q]; val d2 = l[p] - l[q]; sum += k * (d0 * d0 + d1 * d1 + d2 * d2); weight += k }
            if (sum / 49f > most) return Float.MAX_VALUE }
        return sum / weight }
    /** Water continues in water and sky in sky: what lies at the same height is more likely the right piece than something equally plain above it. */
    private fun away(a: Int, b: Int, w: Int, h: Int): Float { val side = max(w, h); val dx = (a % w - b % w).toFloat() / side; val dy = (a / w - b / w).toFloat() / side; return 90f * dx * dx + 1_600f * dy * dy }
    /** Every piece says what the pixels under it should look like, the better ones louder. */
    private fun vote(c: Array<FloatArray>, hole: BooleanArray, from: IntArray, asked: List<Int>, cost: FloatArray?, w: Int, h: Int) {
        val typical = if (cost == null) 1f else FloatArray(asked.size) { cost[asked[it]] }.also { it.sort() }[asked.size * 3 / 4].coerceAtLeast(4f); val sums = Array(3) { FloatArray(w * h) }; val weights = FloatArray(w * h)
        for (at in asked) { val to = from[at]; val k = if (cost == null) 1f else kotlin.math.exp(-cost[at] / (2 * typical)) + 1e-4f; val x = at % w; val y = at / w; val sx = to % w; val sy = to / w
            for (j in -R..R) for (i in -R..R) { val px = x + i; val py = y + j; if (px !in 0 until w || py !in 0 until h) continue; val p = py * w + px; if (!hole[p]) continue; val q = (sy + j) * w + sx + i; val near = k * (1f + (if (i == 0 && j == 0) 2f else 0f)); for (n in 0..2) sums[n][p] += near * c[n][q]; weights[p] += near } }
        for (p in hole.indices) if (hole[p] && weights[p] > 0f) for (n in 0..2) c[n][p] = sums[n][p] / weights[p]
    }
}
