package com.precisioncam.core.processing

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Corners of a sheet, clockwise from the one nearest to the top left, in parts of the picture's width and height. */
data class PageCorners(val x: List<Double>, val y: List<Double>) { init { require(x.size == 4 && y.size == 4) } }

/**
 * Finds a sheet of paper in a photo. A sheet is lighter and less coloured than what it lies on, but how much is never known,
 * so many limits are tried, and the outline with the clearest edges along all four sides wins.
 */
object DocumentScan {
    const val SIDE = 480
    fun find(picture: Reduced): PageCorners? {
        val w = picture.width; val h = picture.height; if (w < 64 || h < 64) return null
        val paper = FloatArray(w * h) { val p = picture.pixels[it]; val r = p shr 16 and 255; val g = p shr 8 and 255; val b = p and 255; 0.3f * r + 0.59f * g + 0.11f * b - 0.5f * (max(r, max(g, b)) - min(r, min(g, b))) }
        val calm = smooth(paper, w, h); val sorted = calm.sortedArray(); var best: List<Double>? = null; var clearest = LEAST
        val low = sorted[sorted.size / 20]; val high = sorted[sorted.size * 19 / 20]; if (high - low < 12) return null
        for (step in 1..14) { val quad = outline(calm, w, h, low + (high - low) * step / 15) ?: continue; val score = clear(calm, w, h, quad); if (score > clearest) { clearest = score; best = quad } }
        return best?.let { q -> PageCorners(List(4) { (q[it * 2] + 0.5) / w }, List(4) { (q[it * 2 + 1] + 0.5) / h }) }
    }
    private fun smooth(from: FloatArray, w: Int, h: Int): FloatArray { val across = FloatArray(w * h); val out = FloatArray(w * h)
        for (y in 0 until h) for (x in 0 until w) { var s = 0f; for (k in -2..2) s += from[y * w + (x + k).coerceIn(0, w - 1)] * KERNEL[k + 2]; across[y * w + x] = s }
        for (y in 0 until h) for (x in 0 until w) { var s = 0f; for (k in -2..2) s += across[(y + k).coerceIn(0, h - 1) * w + x] * KERNEL[k + 2]; out[y * w + x] = s }
        return out }
    /** The largest light area, as four straight sides, or null when it has another shape. */
    private fun outline(light: FloatArray, w: Int, h: Int, limit: Float): List<Double>? {
        val label = IntArray(w * h); val stack = IntArray(w * h); var most = 0; var chosen = 0; var next = 0
        for (start in light.indices) { if (label[start] != 0 || light[start] < limit) continue; next++; var top = 0; var size = 0; stack[top++] = start; label[start] = next
            while (top > 0) { val at = stack[--top]; size++; val x = at % w; val y = at / w
                if (x > 0 && label[at - 1] == 0 && light[at - 1] >= limit) { label[at - 1] = next; stack[top++] = at - 1 }; if (x < w - 1 && label[at + 1] == 0 && light[at + 1] >= limit) { label[at + 1] = next; stack[top++] = at + 1 }
                if (y > 0 && label[at - w] == 0 && light[at - w] >= limit) { label[at - w] = next; stack[top++] = at - w }; if (y < h - 1 && label[at + w] == 0 && light[at + w] >= limit) { label[at + w] = next; stack[top++] = at + w } }
            if (size > most) { most = size; chosen = next } }
        if (most < w * h / 8) return null
        val rows = (0 until h).mapNotNull { y -> var a = 0; while (a < w && label[y * w + a] != chosen) a++; if (a == w) null else { var b = w - 1; while (label[y * w + b] != chosen) b--; Triple(y, a, b) } }
        val hull = hull(rows.flatMap { (y, a, b) -> listOf(a.toDouble() to y.toDouble(), b.toDouble() to y.toDouble()) }); if (hull.size < 4) return null
        val whole = area(hull); val corners = hull.toMutableList()
        // The corner whose loss changes the shape least goes first, until four are left. Its neighbours close the gap.
        while (corners.size > 4) { var least = Double.MAX_VALUE; var drop = 0; for (i in corners.indices) { val a = corners[(i + corners.size - 1) % corners.size]; val b = corners[i]; val c = corners[(i + 1) % corners.size]
            val lost = abs((b.first - a.first) * (c.second - a.second) - (b.second - a.second) * (c.first - a.first)); if (lost < least) { least = lost; drop = i } }; corners.removeAt(drop) }
        val quad = straighten(corners, hull) ?: return null; val size = area(quad); if (size < w * h * 0.14 || whole / size !in 0.93..1.05) return null
        for (i in 0..3) { val a = quad[(i + 3) % 4]; val b = quad[i]; val c = quad[(i + 1) % 4]; val ux = a.first - b.first; val uy = a.second - b.second; val vx = c.first - b.first; val vy = c.second - b.second
            val length = hypot(ux, uy) * hypot(vx, vy); if (length < 1 || abs(ux * vx + uy * vy) / length > 0.6 || b.first !in -0.04 * w..1.04 * w || b.second !in -0.04 * h..1.04 * h) return null }
        val first = quad.indices.minByOrNull { quad[it].first / w + quad[it].second / h } ?: 0
        return (0..3).flatMap { quad[(first + it) % 4].let { p -> listOf(p.first.coerceIn(0.0, w - 1.0), p.second.coerceIn(0.0, h - 1.0)) } }
    }
    /** Rounded or folded corners must not tilt the sides, so each side is laid through the outline's points near it. */
    private fun straighten(corners: List<Pair<Double, Double>>, hull: List<Pair<Double, Double>>): List<Pair<Double, Double>>? {
        val dense = hull.indices.flatMap { i -> val a = hull[i]; val b = hull[(i + 1) % hull.size]; val n = max(1, hypot(b.first - a.first, b.second - a.second).toInt()); (0 until n).map { k -> (a.first + (b.first - a.first) * k / n) to (a.second + (b.second - a.second) * k / n) } }
        val lines = (0..3).map { i -> val a = corners[i]; val b = corners[(i + 1) % 4]; val dx = b.first - a.first; val dy = b.second - a.second; val length = hypot(dx, dy); if (length < 8) return null
            val near = dense.filter { val t = ((it.first - a.first) * dx + (it.second - a.second) * dy) / (length * length); t in 0.12..0.88 && abs((it.first - a.first) * dy - (it.second - a.second) * dx) / length < 0.03 * length + 1.5 }; if (near.size < 6) return null
            val mx = near.sumOf { it.first } / near.size; val my = near.sumOf { it.second } / near.size; val xx = near.sumOf { (it.first - mx) * (it.first - mx) }; val yy = near.sumOf { (it.second - my) * (it.second - my) }; val xy = near.sumOf { (it.first - mx) * (it.second - my) }
            val angle = 0.5 * kotlin.math.atan2(2 * xy, xx - yy); doubleArrayOf(mx, my, kotlin.math.cos(angle), kotlin.math.sin(angle)) }
        return (0..3).map { i -> val p = lines[(i + 3) % 4]; val q = lines[i]; val cross = p[2] * q[3] - p[3] * q[2]; if (abs(cross) < 0.3) return null
            val t = ((q[0] - p[0]) * q[3] - (q[1] - p[1]) * q[2]) / cross; (p[0] + p[2] * t) to (p[1] + p[3] * t) }
    }
    private fun hull(points: List<Pair<Double, Double>>): List<Pair<Double, Double>> { val sorted = points.distinct().sortedWith(compareBy({ it.first }, { it.second })); if (sorted.size < 3) return sorted
        fun half(list: List<Pair<Double, Double>>): MutableList<Pair<Double, Double>> { val out = mutableListOf<Pair<Double, Double>>()
            for (p in list) { while (out.size > 1) { val a = out[out.size - 2]; val b = out.last(); if ((b.first - a.first) * (p.second - a.second) - (b.second - a.second) * (p.first - a.first) <= 0) out.removeAt(out.size - 1) else break }; out += p }
            out.removeAt(out.size - 1); return out }
        return half(sorted) + half(sorted.reversed()) }
    private fun area(p: List<Pair<Double, Double>>) = abs(p.indices.sumOf { val a = p[it]; val b = p[(it + 1) % p.size]; a.first * b.second - b.first * a.second }) / 2
    /** How much lighter it is just inside each side than just outside, on the weakest side. Sides on the picture's border cannot tell. */
    private fun clear(light: FloatArray, w: Int, h: Int, q: List<Double>): Double { val cx = (0..3).sumOf { q[it * 2] } / 4; val cy = (0..3).sumOf { q[it * 2 + 1] } / 4; var weakest = Double.MAX_VALUE; var border = 0
        for (i in 0..3) { val ax = q[i * 2]; val ay = q[i * 2 + 1]; val bx = q[(i + 1) % 4 * 2]; val by = q[(i + 1) % 4 * 2 + 1]; val length = hypot(bx - ax, by - ay); var nx = (by - ay) / length; var ny = -(bx - ax) / length; if ((cx - ax) * nx + (cy - ay) * ny < 0) { nx = -nx; ny = -ny }
            var sum = 0.0; var clear = 0; var n = 0; for (k in 2..38) { val x = ax + (bx - ax) * k / 40; val y = ay + (by - ay) * k / 40; val ox = (x - nx * 4).roundToInt(); val oy = (y - ny * 4).roundToInt(); if (ox !in 0 until w || oy !in 0 until h) continue
                val d = light[(y + ny * 4).roundToInt().coerceIn(0, h - 1) * w + (x + nx * 4).roundToInt().coerceIn(0, w - 1)] - light[oy * w + ox]; sum += min(d, 80f); if (d > 5) clear++; n++ }
            if (n < 12) { border++; continue }; weakest = min(weakest, sum / n * clear / n) }
        return if (border > 1) 0.0 else weakest }
    private const val LEAST = 6.0
    private val KERNEL = floatArrayOf(0.0625f, 0.25f, 0.375f, 0.25f, 0.0625f)
}

/** The sheet seen from straight above, in even light. [source] is the whole photo, [width] wide. Without [corners] only the light is evened. */
class DocumentRows(private val source: IntArray, private val sourceWidth: Int, private val sourceHeight: Int, corners: PageCorners?) : PixelRows {
    override val width: Int; override val height: Int
    private val map: DoubleArray
    private val columns: Int; private val lines: Int; private val gains: FloatArray
    init {
        require(source.size >= sourceWidth * sourceHeight)
        val x = DoubleArray(4) { (corners?.x?.get(it) ?: OPEN_X[it]) * sourceWidth }; val y = DoubleArray(4) { (corners?.y?.get(it) ?: OPEN_Y[it]) * sourceHeight }
        fun side(a: Int, b: Int) = hypot(x[a] - x[b], y[a] - y[b])
        val across = max(side(0, 1), side(3, 2)); val down = max(side(1, 2), side(0, 3)); var shape = shape(x, y) ?: (across / down)
        if (corners != null) for (usual in listOf(1 / sqrt(2.0), sqrt(2.0))) if (abs(shape / usual - 1) < 0.05) shape = usual
        val pixels = across * down; var wide = sqrt(pixels * shape); var high = wide / shape; val shrink = min(1.0, sqrt(source.size / (wide * high))); wide *= shrink; high *= shrink
        width = max(32, wide.roundToInt()); height = max(32, high.roundToInt()); map = projection(x, y)
        // The paper's own brightness, tile by tile: writing is darker, so the light part of each tile is the sheet.
        columns = max(3, width * 24 / max(width, height)); lines = max(3, height * 24 / max(width, height)); val paper = FloatArray(columns * lines * 3); val sample = IntArray(256)
        for (line in 0 until lines) for (column in 0 until columns) { val values = Array(3) { sample.copyOf() }; for (j in 0 until 16) for (i in 0 until 16) { val p = at((column + (i + 0.5) / 16) * width / columns, (line + (j + 0.5) / 16) * height / lines); values[0][i * 16 + j] = p shr 16 and 255; values[1][i * 16 + j] = p shr 8 and 255; values[2][i * 16 + j] = p and 255 }
            for (c in 0..2) { values[c].sort(); paper[(line * columns + column) * 3 + c] = values[c][215].toFloat() } }
        // A dark photo or heading that fills whole tiles takes the brightness of the paper around it.
        val light = FloatArray(columns * lines) { 0.3f * paper[it * 3] + 0.59f * paper[it * 3 + 1] + 0.11f * paper[it * 3 + 2] }; val filled = paper.copyOf()
        for (line in 0 until lines) for (column in 0 until columns) { var best = line * columns + column; val own = light[best]; for (j in -3..3) for (i in -3..3) { val l = line + j; val c = column + i; if (l in 0 until lines && c in 0 until columns && light[l * columns + c] > light[best]) best = l * columns + c }
            if (own < light[best] * 0.42f) for (c in 0..2) filled[(line * columns + column) * 3 + c] = paper[best * 3 + c] }
        gains = FloatArray(filled.size) { val at = it / 3; val all = (0.3f * filled[at * 3] + 0.59f * filled[at * 3 + 1] + 0.11f * filled[at * 3 + 2]).coerceAtLeast(1f); val gain = (WHITE / all).coerceIn(0.9f, 3.2f)
            // Coloured paper keeps most of its colour; only the tint of the light goes.
            gain * (all / filled[it].coerceAtLeast(1f)).coerceIn(0.85f, 1.18f) }
    }
    /** Width by height of a flat rectangle, from how perspective narrows it. Null when the numbers make no sense. */
    private fun shape(px: DoubleArray, py: DoubleArray): Double? { val u = sourceWidth / 2.0; val v = sourceHeight / 2.0; val x = DoubleArray(4) { px[it] - u }; val y = DoubleArray(4) { py[it] - v }
        // Corners: 0 = m1, 1 = m2, 3 = m3, 2 = m4, after Zhang and He, "Whiteboard scanning and image enhancement".
        fun det(a: Int, b: Int, c: Int) = (y[a] - y[b]) * x[c] - (x[a] - x[b]) * y[c] + x[a] * y[b] - y[a] * x[b]
        val k2 = det(0, 2, 3) / det(1, 2, 3).let { if (abs(it) < 1e-6) return null else it }; val k3 = det(0, 2, 1) / det(3, 2, 1).let { if (abs(it) < 1e-6) return null else it }
        val n2 = doubleArrayOf(k2 * x[1] - x[0], k2 * y[1] - y[0], k2 - 1); val n3 = doubleArrayOf(k3 * x[3] - x[0], k3 * y[3] - y[0], k3 - 1); val diagonal = hypot(sourceWidth.toDouble(), sourceHeight.toDouble())
        // Unless both directions converge clearly the picture cannot tell the lens's angle, and that of an ordinary phone camera is assumed.
        val measured = if (abs(n2[2] * n3[2]) < 2e-3) 0.0 else -(n2[0] * n3[0] + n2[1] * n3[1]) / (n2[2] * n3[2]); val squared = if (measured > 0 && sqrt(measured) / diagonal in 0.45..1.2) measured else 0.62 * 0.62 * diagonal * diagonal
        val result = sqrt(((n2[0] * n2[0] + n2[1] * n2[1]) / squared + n2[2] * n2[2]) / ((n3[0] * n3[0] + n3[1] * n3[1]) / squared + n3[2] * n3[2])); return result.takeIf { it in 0.15..6.0 } }
    /** From the unit square to the four corners. */
    private fun projection(x: DoubleArray, y: DoubleArray): DoubleArray { val dx1 = x[1] - x[2]; val dx2 = x[3] - x[2]; val dx3 = x[0] - x[1] + x[2] - x[3]; val dy1 = y[1] - y[2]; val dy2 = y[3] - y[2]; val dy3 = y[0] - y[1] + y[2] - y[3]
        val d = dx1 * dy2 - dx2 * dy1; val g = (dx3 * dy2 - dx2 * dy3) / d; val h = (dx1 * dy3 - dx3 * dy1) / d
        return doubleArrayOf(x[1] - x[0] + g * x[1], x[3] - x[0] + h * x[3], x[0], y[1] - y[0] + g * y[1], y[3] - y[0] + h * y[3], y[0], g, h) }
    private fun at(px: Double, py: Double): Int { val a = px / width; val b = py / height; val d = map[6] * a + map[7] * b + 1; val x = ((map[0] * a + map[1] * b + map[2]) / d - 0.5).coerceIn(0.0, sourceWidth - 1.001); val y = ((map[3] * a + map[4] * b + map[5]) / d - 0.5).coerceIn(0.0, sourceHeight - 1.001)
        val ix = x.toInt(); val iy = y.toInt(); val fx = ((x - ix) * 256).toInt(); val fy = ((y - iy) * 256).toInt(); val i = iy * sourceWidth + ix; val p = source[i]; val q = source[i + 1]; val r = source[i + sourceWidth]; val s = source[i + sourceWidth + 1]
        fun mix(shift: Int): Int { val top = (p shr shift and 255) * (256 - fx) + (q shr shift and 255) * fx; val low = (r shr shift and 255) * (256 - fx) + (s shr shift and 255) * fx; return (top * (256 - fy) + low * fy + 32768) shr 16 }
        return (mix(16) shl 16) or (mix(8) shl 8) or mix(0) }
    override fun read(top: Int, rows: Int, into: IntArray) {
        for (row in 0 until rows) { val gy = ((top + row + 0.5f) * lines / height - 0.5f).coerceIn(0f, lines - 1.001f); val y0 = gy.toInt(); val ty = gy - y0
            for (x in 0 until width) { val gx = ((x + 0.5f) * columns / width - 0.5f).coerceIn(0f, columns - 1.001f); val x0 = gx.toInt(); val tx = gx - x0; val g = (y0 * columns + x0) * 3; val p = at(x + 0.5, top + row + 0.5); var out = 255 shl 24
                for (c in 0..2) { val gain = (gains[g + c] * (1 - tx) + gains[g + 3 + c] * tx) * (1 - ty) + (gains[g + columns * 3 + c] * (1 - tx) + gains[g + columns * 3 + 3 + c] * tx) * ty; val shift = 16 - 8 * c
                    val v = (p shr shift and 255) * gain; out = out or ((if (v > 236) 236 + (v - 236) * 19 / (v - 236 + 19) else v).toInt().coerceIn(0, 255) shl shift) }
                into[row * width + x] = out } }
    }
    private companion object { const val WHITE = 238f; val OPEN_X = doubleArrayOf(0.0, 1.0, 1.0, 0.0); val OPEN_Y = doubleArrayOf(0.0, 0.0, 1.0, 1.0) }
}
