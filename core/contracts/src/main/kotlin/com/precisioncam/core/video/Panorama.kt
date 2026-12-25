package com.precisioncam.core.video

import com.precisioncam.core.processing.PixelRows
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** One frame that contributes to the panorama. [along] and [across] are the place of its centre in parts of the frame's length in the direction of the sweep. */
data class PanoramaView(val frame: Int, val along: Double, val across: Double, val angle: Double)
data class PanoramaPlan(/** The camera was turned up or down instead of sideways. */ val upright: Boolean, val views: List<PanoramaView>,
    /** Length of the whole picture in parts of one frame's length. */ val length: Double) 

/** Chooses the frames of a sweep. Movements are in the picture as it is seen, not as the sensor stores it. */
object PanoramaPlanner {
    /** Between two chosen frames the camera moved this part of the picture, so that seams stay near the middle, where lenses distort least. */
    const val STEP = 0.12
    /** [aspect] is height by width. Returns null when the camera hardly turned. */
    fun plan(motions: List<FrameMotion>, aspect: Double): PanoramaPlan? {
        if (motions.size < 5) return null
        var x = 0.0; var y = 0.0; var angle = 0.0; val xs = DoubleArray(motions.size); val ys = DoubleArray(motions.size); val angles = DoubleArray(motions.size)
        // The scene moves against the camera.
        for ((i, m) in motions.withIndex()) { x -= m.x; y -= m.y; angle -= m.angle; xs[i] = x; ys[i] = y; angles[i] = angle }
        val wide = xs.max() - xs.min(); val high = (ys.max() - ys.min()) / aspect; val upright = high > wide
        val along = if (upright) DoubleArray(ys.size) { ys[it] / aspect } else xs; val across = if (upright) DoubleArray(xs.size) { xs[it] / aspect } else ys
        // Only the way that most of the sweep took; the hand settling before and after it adds nothing.
        val forward = along.last() >= along.first(); val sign = if (forward) 1 else -1; val first = along.indices.minByOrNull { along[it] * sign } ?: 0
        val views = mutableListOf(PanoramaView(first, 0.0, across[first], angles[first])); var place = along[first] * sign
        for (i in first + 1 until along.size) if (along[i] * sign - place >= STEP) { place = along[i] * sign; views += PanoramaView(i, along[i] - along[first], across[i], angles[i]) }
        if (views.size < 4) return null
        // An evenly slanted sweep is straightened, and the rest is centred on the picture.
        val n = views.size; val meanX = views.sumOf { it.along } / n; val meanY = views.sumOf { it.across } / n
        val slope = views.sumOf { (it.along - meanX) * (it.across - meanY) } / views.sumOf { (it.along - meanX) * (it.along - meanX) }.coerceAtLeast(1e-9)
        val meanAngle = views.sumOf { it.angle } / n; val low = views.minOf { it.along }
        val placed = views.map { PanoramaView(it.frame, it.along - low, it.across - meanY - slope * (it.along - meanX), it.angle - meanAngle) }.sortedBy { it.along }
        return PanoramaPlan(upright, placed, placed.last().along + 1)
    }
}

/**
 * Joins strips to one picture. Neighbours overlap, and the seam runs where they differ least, so it goes around people
 * and edges instead of through them. Pixels are ARGB; an alpha of zero marks what no frame has seen.
 */
class PanoramaCanvas(val length: Int, val breadth: Int) {
    /** Rows run along the sweep's breadth. */ private val pixels = IntArray(length * breadth)
    private var begun = -1
    private var filled = 0
    private var gain = floatArrayOf(1f, 1f, 1f)

    /** [strip] is [width] wide and starts at column [left]. Strips come in order along the sweep. */
    fun add(strip: IntArray, width: Int, left: Int) {
        require(strip.size >= width * breadth); val from = max(0, left); val until = min(length, left + width); if (until <= from) return; if (begun < 0) begun = from
        val overlap = (min(filled, until) - from).coerceAtLeast(0)
        val seam = if (overlap < 4) IntArray(breadth) { from } else { match(strip, width, left, from, overlap); seam(strip, width, left, from, overlap) }
        for (row in 0 until breadth) { val s = seam[row]
            for (column in from until until) { val value = strip[row * width + column - left]; if (value ushr 24 == 0) continue
                val at = row * length + column; val held = pixels[at]; val share = if (overlap < 4 || held ushr 24 == 0) 1f else ((column - s + SOFT) / (2f * SOFT)).coerceIn(0f, 1f); if (share == 0f) continue
                var result = 255 shl 24
                for (c in 0..2) { val shift = 16 - 8 * c; val new = (value shr shift and 255) * gain[c]; result = result or ((((held shr shift and 255) * (1 - share) + new * share) + 0.5f).toInt().coerceIn(0, 255) shl shift) }
                pixels[at] = result } }
        filled = max(filled, until)
    }
    /** The camera adapts to light and white while it turns. Each strip follows the one before, and slowly returns to its own values. */
    private fun match(strip: IntArray, width: Int, left: Int, from: Int, overlap: Int) {
        val a = DoubleArray(3); val b = DoubleArray(3); var n = 0
        for (row in 0 until breadth step 5) for (column in from until from + overlap step 3) { val p = pixels[row * length + column]; val q = strip[row * width + column - left]; if (p ushr 24 == 0 || q ushr 24 == 0) continue
            val light = (q shr 8 and 255); if (light !in 12..240) continue; for (c in 0..2) { a[c] += (p shr (16 - 8 * c) and 255).toDouble(); b[c] += (q shr (16 - 8 * c) and 255).toDouble() }; n++ }
        gain = if (n < 50) floatArrayOf(1f, 1f, 1f) else FloatArray(3) { c -> val ratio = (a[c] / b[c].coerceAtLeast(1.0)).toFloat().coerceIn(0.6f, 1.6f); 1 + (ratio - 1) * 0.97f }
    }
    private fun seam(strip: IntArray, width: Int, left: Int, from: Int, overlap: Int): IntArray {
        val cost = Array(breadth) { FloatArray(overlap) }; val inner = min(SOFT, overlap / 4)
        fun light(p: Int) = 0.3f * (p shr 16 and 255) + 0.59f * (p shr 8 and 255) + 0.11f * (p and 255)
        val match = 0.3f * gain[0] + 0.59f * gain[1] + 0.11f * gain[2]
        for (row in 0 until breadth) for (x in 0 until overlap) { val p = pixels[row * length + from + x]; val q = strip[row * width + from + x - left]
            val outside = p ushr 24 == 0 || q ushr 24 == 0; val edge = if (x < inner || x >= overlap - inner) 60f else 0f
            cost[row][x] = edge + if (outside) 0f else abs(light(p) - light(q) * match) + 0.02f * abs(x - overlap / 2) }
        for (row in 1 until breadth) for (x in 0 until overlap) { val above = cost[row - 1]; cost[row][x] += min(above[x], min(above[max(0, x - 1)], above[min(overlap - 1, x + 1)]) + 0.5f) }
        val path = IntArray(breadth); var x = cost[breadth - 1].indices.minByOrNull { cost[breadth - 1][it] } ?: 0; path[breadth - 1] = from + x
        for (row in breadth - 2 downTo 0) { var best = x; for (k in max(0, x - 1)..min(overlap - 1, x + 1)) if (cost[row][k] < cost[row][best]) best = k; x = best; path[row] = from + x }
        return path
    }
    /** The largest band that every column fills, as a finished picture. [upright] sweeps are turned back. */
    fun picture(upright: Boolean): PixelRows? {
        val count = filled - begun; if (begun < 0 || count < 32) return null
        val tops = IntArray(count) { column -> var row = 0; while (row < breadth && pixels[row * length + begun + column] ushr 24 == 0) row++; row }; val ends = IntArray(count) { column -> var row = breadth; while (row > 0 && pixels[(row - 1) * length + begun + column] ushr 24 == 0) row--; row }
        var first = 0; var last = 0; var top = 0; var end = 0; var best = 0L
        // The lens leaves the outer corners empty: either the ends go or some height does, whichever keeps more. A single bad column must not cost the height of the whole picture.
        val high = tops.sortedArray(); val low = ends.sortedArray()
        for (share in SHARES) {
            val t = high[((count - 1) * share).toInt()]; val e = low[((count - 1) * (1 - share)).toInt()]
            var a = 0; while (a < count && (tops[a] > t || ends[a] < e)) a++; var b = count; while (b > a && (tops[b - 1] > t || ends[b - 1] < e)) b--
            if (b - a < 32) continue
            val inner = ((b - a - 1) * 0.99).toInt(); val from = tops.copyOfRange(a, b).also { it.sort() }[inner]; val until = ends.copyOfRange(a, b).also { it.sort() }[b - a - 1 - inner]
            val area = (until - from).coerceAtLeast(0).toLong() * (b - a); if (area > best) { best = area; first = a; last = b; top = from; end = until }
        }
        if (end - top < 32 || last - first < 32) return null
        val start = top; val begin = begun + first; val finish = begun + last
        return if (upright) object : PixelRows { override val width = end - start; override val height = finish - begin
            override fun read(top: Int, rows: Int, into: IntArray) { for (r in 0 until rows) for (x in 0 until width) into[r * width + x] = pixels[(start + x) * length + begin + top + r] or (255 shl 24) } }
        else object : PixelRows { override val width = finish - begin; override val height = end - start
            override fun read(top: Int, rows: Int, into: IntArray) { for (r in 0 until rows) for (x in 0 until width) into[r * width + x] = pixels[(start + top + r) * length + begin + x] or (255 shl 24) } }
    }
    private companion object { const val SOFT = 6; val SHARES = doubleArrayOf(0.99, 0.97, 0.94, 0.9, 0.85, 0.8, 0.7, 0.6) }
}
