package com.precisioncam.core.processing

import java.util.concurrent.Callable
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Tightly packed 8-bit 4:2:0 planes with even dimensions. Full-range luma, chroma centred on 128. */
class YuvFrame(override val width: Int, override val height: Int, val y: ByteArray, val u: ByteArray, val v: ByteArray,
    /** Luma with four more bits, present only in fusion results; averaging earns that precision and finishing uses it. */ val fine: ShortArray? = null) : PlanarRows {
    override fun read(top: Int, rows: Int, luma: FloatArray, blue: FloatArray, red: FloatArray, parallel: (Int, (Int, Int) -> Unit) -> Unit) {
        val half = width / 2
        parallel((rows + 1) / 2) { start, end -> for (line in start until end) {
            for (row in line * 2 until minOf(line * 2 + 2, rows)) { val from = (top + row) * width; val to = row * width
                if (fine != null) for (x in 0 until width) luma[to + x] = fine[from + x] * 0.0625f else for (x in 0 until width) luma[to + x] = y.at(from + x).toFloat() }
            val from = (top / 2 + line) * half; val to = line * half
            for (x in 0 until half) { blue[to + x] = u.at(from + x).toFloat(); red[to + x] = v.at(from + x).toFloat() }
        } }
    }
    override fun overview(): Overview {
        val shrink = maxOf(2, (maxOf(width, height) + Overview.SIDE - 1) / Overview.SIDE / 2 * 2); val w = width / shrink; val h = height / shrink
        val a = FloatArray(w * h); val b = FloatArray(w * h); val c = FloatArray(w * h); val step = maxOf(1, shrink / 8)
        for (oy in 0 until h) for (ox in 0 until w) {
            var luma = 0; var blue = 0; var red = 0; var n = 0
            for (j in 0 until shrink step step) for (i in 0 until shrink step step) { luma += y.at((oy * shrink + j) * width + ox * shrink + i)
                val at = (oy * shrink + j) / 2 * (width / 2) + (ox * shrink + i) / 2; blue += u.at(at); red += v.at(at); n++ }
            val at = oy * w + ox; a[at] = luma / n.toFloat(); b[at] = blue / n.toFloat(); c[at] = red / n.toFloat()
        }
        return Overview(w, h, a, b, c)
    }
    /** A copy of one part. Everything is even. */
    fun part(left: Int, top: Int, width: Int, height: Int): YuvFrame {
        require(left % 2 == 0 && top % 2 == 0 && left >= 0 && top >= 0 && left + width <= this.width && top + height <= this.height)
        val out = allocate(width, height)
        for (row in 0 until height) y.copyInto(out.y, row * width, (top + row) * this.width + left, (top + row) * this.width + left + width)
        for (row in 0 until height / 2) { val from = (top / 2 + row) * (this.width / 2) + left / 2
            u.copyInto(out.u, row * (width / 2), from, from + width / 2); v.copyInto(out.v, row * (width / 2), from, from + width / 2) }
        return out
    }
    init {
        require(width >= 32 && height >= 32 && width % 2 == 0 && height % 2 == 0)
        require(y.size == width * height && u.size == y.size / 4 && v.size == y.size / 4 && (fine == null || fine.size == y.size))
    }
    companion object {
        fun allocate(width: Int, height: Int) =
            YuvFrame(width, height, ByteArray(width * height), ByteArray(width * height / 4), ByteArray(width * height / 4))
        /** The same planes from a decoded photo, read in bands of [band] rows. An odd last row or column is left out. */
        fun of(source: PixelRows, band: Int = 64): YuvFrame {
            require(band >= 2 && band % 2 == 0)
            val width = source.width and 1.inv(); val height = source.height and 1.inv(); val out = allocate(width, height); val pixels = IntArray(source.width * band)
            fun byte(value: Float) = (value + 0.5f).toInt().coerceIn(0, 255).toByte()
            for (top in 0 until height step band) { val rows = min(band, height - top); source.read(top, rows, pixels)
                for (line in 0 until rows step 2) for (x in 0 until width step 2) { var r = 0; var g = 0; var b = 0
                    for (j in 0..1) for (i in 0..1) { val p = pixels[(line + j) * source.width + x + i]; val pr = p shr 16 and 255; val pg = p shr 8 and 255; val pb = p and 255; r += pr; g += pg; b += pb
                        out.y[(top + line + j) * width + x + i] = byte(0.299f * pr + 0.587f * pg + 0.114f * pb) }
                    val at = (top + line) / 2 * (width / 2) + x / 2
                    out.u[at] = byte(128 + (-0.168736f * r - 0.331264f * g + 0.5f * b) / 4); out.v[at] = byte(128 + (0.5f * r - 0.418688f * g - 0.081312f * b) / 4) } }
            return out
        }
    }
}

data class BurstReport(
    val frames: Int, val anchor: Int, val threads: Int,
    /** Average number of frames that really contributed to a pixel; 1 means the anchor alone. */
    val effectiveFrames: Double,
    /** Luma noise of one frame, measured between two frames of this burst, in 8-bit levels. */
    val measuredNoise: Double, val largestMotionPixels: Int, val shadowLift: Double, val millis: Long,
)
enum class BurstFallback { TOO_FEW_FRAMES, NO_CONSISTENT_CONTENT }
sealed interface BurstOutcome {
    val anchor: YuvFrame
    data class Fused(val output: YuvFrame, override val anchor: YuvFrame, val report: BurstReport,
        /** The rebuilt picture, made while it is read. It holds on to the frames. */ val rebuilt: PlanarRows? = null) : BurstOutcome
    /** The caller keeps the untouched anchor. Fusion never publishes a result it could not support. */
    data class UseOriginal(override val anchor: YuvFrame, val reason: BurstFallback) : BurstOutcome
}
data class FinishSettings(val sharpen: Double = 0.6, val maximumShadowLift: Double = 0.5) {
    init { require(sharpen in 0.0..2.0 && maximumShadowLift in 0.0..1.0) }
    companion object { val NONE = FinishSettings(0.0, 0.0) }
}
/** The part of the frame that is kept, and the size it is rebuilt at. Everything is even. */
data class Reconstruction(val left: Int, val top: Int, val width: Int, val height: Int, val outputWidth: Int, val outputHeight: Int) {
    init { require(listOf(left, top, width, height, outputWidth, outputHeight).all { it >= 0 && it % 2 == 0 } && outputWidth in width..width * MOST && outputHeight in height..height * MOST) }
    /** How many times the picture is stretched. */
    val scale: Float get() = outputWidth.toFloat() / width
    companion object {
        const val MOST = 12
        /** A burst resolves about this much more than one frame; beyond it a picture only grows. */
        const val RESOLVED = 1.5f
        /** The middle of a [width] x [height] frame that zoom shows, rebuilt at the given size. */
        fun zoomed(width: Int, height: Int, zoom: Float, outputWidth: Int, outputHeight: Int): Reconstruction {
            val w = (width / zoom).toInt() / 2 * 2; val h = (height / zoom).toInt() / 2 * 2
            return Reconstruction((width - w) / 4 * 2, (height - h) / 4 * 2, w, h, outputWidth, outputHeight)
        }
    }
}

/**
 * Same-exposure burst fusion on the CPU, spread over [threads] rows workers.
 *
 * Every output pixel is a weighted mean of captured samples: nothing is generated. Frames are aligned
 * in tiles, noise is measured from the burst itself, and content that disagrees with the anchor by more
 * than that noise (movement, occlusion, failed alignment) keeps the anchor. Results are independent of
 * the thread count. Instances are single-use at a time and must be closed.
 */
class BurstFusion(private val threads: Int) : AutoCloseable {
    init { require(threads in 1..64) }
    private val pool = if (threads == 1) null else Executors.newFixedThreadPool(threads) { Thread(it, "burst-fusion") }
    override fun close() { pool?.shutdownNow() }

    /** [onDemand] leaves the rebuilding to whoever reads the result, for pictures that would not fit into memory. */
    fun fuse(frames: List<YuvFrame>, finish: FinishSettings = FinishSettings(), rebuild: Reconstruction? = null, onDemand: Boolean = false, cancelled: () -> Boolean = { false }): BurstOutcome {
        require(frames.isNotEmpty())
        val width = frames[0].width; val height = frames[0].height
        require(frames.all { it.width == width && it.height == height })
        require(rebuild == null || finish == FinishSettings.NONE && rebuild.left + rebuild.width <= width && rebuild.top + rebuild.height <= height)
        if (frames.size < 2) return BurstOutcome.UseOriginal(frames[0], BurstFallback.TOO_FEW_FRAMES)
        val started = System.nanoTime()
        fun checkpoint() { if (cancelled() || Thread.currentThread().isInterrupted) throw CancellationException("Burst cancelled") }
        // The least blurred of the first frames, so the picture stays close to the shutter press.
        val anchorIndex = (0 until min(3, frames.size)).maxByOrNull { sharpness(frames[it]) } ?: 0
        val anchor = frames[anchorIndex]
        val others = frames.filterIndexed { index, _ -> index != anchorIndex }
        checkpoint()
        val anchorPyramid = pyramid(anchor)
        val ceiling = internalNoise(anchor) * 3 + 1
        val fields = others.map { checkpoint(); align(anchorPyramid, pyramid(it)) }
        val calm = smooth(anchor); val calmOther = ByteArray(calm.size)
        val shifts = others.indices.map { checkpoint(); refine(calm, smooth(others[it], calmOther), width, height, fields[it]) }
        // The best aligned neighbour describes the noise with the least influence from movement.
        val calibration = each(others.size) { noise(anchor, others[it], fields[it], ceiling) }.minByOrNull { it.average } ?: error("No neighbour")
        val weights = others.indices.map { checkpoint(); weigh(anchor, others[it], fields[it], calibration) }
        checkpoint()
        var weightTotal = 0L
        for (map in weights) for (value in map) weightTotal += value
        val effective = 1 + weightTotal.toDouble() / ANCHOR_WEIGHT / anchor.u.size
        if (effective < MIN_EFFECTIVE_FRAMES) return BurstOutcome.UseOriginal(anchor, BurstFallback.NO_CONSISTENT_CONTENT)
        val luma = ShortArray(width * height)
        val output = YuvFrame(width, height, ByteArray(width * height), ByteArray(width * height / 4), ByteArray(width * height / 4), if (finish == FinishSettings.NONE) luma else null)
        for (n in others.indices) fit(fields[n], shifts[n], calibration.average)
        merge(anchor, others, fields, shifts, weights, calibration, luma, output)
        checkpoint()
        val lift = finish(luma, output, finish, calibration, effective)
        checkpoint(); val rebuilt = rebuild?.let { Rebuilt(it, anchor, others, fields, shifts, weights, calibration, luma, output) }; val result = if (rebuilt == null || onDemand) output else rebuilt.frame(::rows)
        val motion = fields.maxOf { field -> field.dx.indices.maxOf { max(abs(field.dx[it]), abs(field.dy[it])) } }
        return BurstOutcome.Fused(result, anchor, BurstReport(frames.size, anchorIndex, threads, effective,
            calibration.average, motion, lift, (System.nanoTime() - started) / 1_000_000), rebuilt.takeIf { onDemand })
    }

    /** Part of a single frame at another size, so that a burst which could not be merged still gives the requested picture. */
    fun enlarge(frame: YuvFrame, area: Reconstruction): YuvFrame = stretched(frame, area).frame(::rows)
    fun enlarged(frame: YuvFrame, area: Reconstruction): PlanarRows = stretched(frame, area)
    private fun stretched(frame: YuvFrame, area: Reconstruction): Rebuilt {
        require(area.left + area.width <= frame.width && area.top + area.height <= frame.height)
        val luma = ShortArray(frame.y.size) { (frame.y.at(it) * 16).toShort() }
        return Rebuilt(area, frame, emptyList(), emptyList(), emptyList(), emptyList(), Noise(DoubleArray(16) { 2.0 }, DoubleArray(16) { 2.0 }, 2.0, 2.0), luma, frame)
    }

    /** One result for every index, made side by side. */
    private fun <T> each(count: Int, make: (Int) -> T): List<T> {
        val workers = pool ?: return List(count, make)
        try { return workers.invokeAll((0 until count).map { Callable { make(it) } }).map { it.get() } }
        catch (error: ExecutionException) { throw error.cause ?: error }
        catch (_: InterruptedException) { Thread.currentThread().interrupt(); throw CancellationException("Burst cancelled") }
    }
    private fun rows(count: Int, block: (Int, Int) -> Unit) {
        val workers = pool
        if (workers == null || count < threads * 2) { block(0, count); return }
        val bands = threads * 4
        val tasks = (0 until bands).map { band ->
            Callable { val from = (count.toLong() * band / bands).toInt(); val to = (count.toLong() * (band + 1) / bands).toInt(); if (from < to) block(from, to) }
        }
        try { workers.invokeAll(tasks).forEach { it.get() } }
        catch (error: ExecutionException) { throw error.cause ?: error }
        catch (_: InterruptedException) { Thread.currentThread().interrupt(); throw CancellationException("Burst cancelled") }
    }

    private class Plane(val width: Int, val height: Int, val data: ByteArray)
    private class Field(val columns: Int, val tile: Int, val dx: IntArray, val dy: IntArray) { fun index(x: Int, y: Int) = y / tile * columns + x / tile }

    private fun pyramid(frame: YuvFrame): List<Plane> {
        val levels = mutableListOf(Plane(frame.width, frame.height, frame.y))
        while (levels.size < 5 && min(levels.last().width, levels.last().height) >= 96) {
            val from = levels.last(); val w = from.width / 2; val h = from.height / 2
            val data = ByteArray(w * h)
            rows(h) { start, end -> for (y in start until end) {
                var top = y * 2 * from.width; var bottom = top + from.width
                for (x in 0 until w) {
                    data[y * w + x] = ((from.data.at(top) + from.data.at(top + 1) + from.data.at(bottom) + from.data.at(bottom + 1) + 2) shr 2).toByte()
                    top += 2; bottom += 2
                }
            } }
            levels += Plane(w, h, data)
        }
        return levels
    }

    private fun sharpness(frame: YuvFrame): Long {
        var total = 0L
        for (y in 2 until frame.height - 2 step 4) {
            val row = y * frame.width
            for (x in 2 until frame.width - 2 step 4) {
                val dx = frame.y.at(row + x + 2) - frame.y.at(row + x - 2)
                val dy = frame.y.at(row + x + 2 * frame.width) - frame.y.at(row + x - 2 * frame.width)
                total += dx * dx + dy * dy
            }
        }
        return total
    }

    private fun align(anchor: List<Plane>, other: List<Plane>): Field {
        var parent: Field? = null
        for (level in anchor.indices.reversed()) {
            val a = anchor[level]; val b = other[level]
            val tile = if (level == 0) TILE else TILE / 2
            val columns = (a.width + tile - 1) / tile; val lines = (a.height + tile - 1) / tile
            val field = Field(columns, tile, IntArray(columns * lines), IntArray(columns * lines))
            val above = parent
            val radius = if (above == null) 4 else if (level == 0) 1 else 2
            rows(lines) { start, end -> for (ty in start until end) for (tx in 0 until columns) {
                val x0 = tx * tile; val y0 = ty * tile; val x1 = min(x0 + tile, a.width); val y1 = min(y0 + tile, a.height)
                var bestX = 0; var bestY = 0; var best = cost(a, b, x0, y0, x1, y1, 0, 0, level, Int.MAX_VALUE)
                if (above != null) {
                    val px = min((x0 + x1) / 4, anchor[level + 1].width - 1); val py = min((y0 + y1) / 4, anchor[level + 1].height - 1)
                    val near = above.tile / 2
                    for (c in 0 until 5) {
                        val cx = (px + if (c == 1) -near else if (c == 2) near else 0).coerceIn(0, anchor[level + 1].width - 1)
                        val cy = (py + if (c == 3) -near else if (c == 4) near else 0).coerceIn(0, anchor[level + 1].height - 1)
                        val at = above.index(cx, cy); val mx = above.dx[at] * 2; val my = above.dy[at] * 2
                        if (mx == bestX && my == bestY) continue
                        val value = cost(a, b, x0, y0, x1, y1, mx, my, level, best)
                        if (value < best) { best = value; bestX = mx; bestY = my }
                    }
                }
                // Flat tiles must not chase noise: a step away has to earn a quarter level per pixel.
                val penalty = (x1 - x0) * (y1 - y0) / (if (level == 0) 8 else 4)
                val centreX = bestX; val centreY = bestY; var score = best
                for (my in -radius..radius) for (mx in -radius..radius) {
                    if (mx == 0 && my == 0) continue
                    val value = cost(a, b, x0, y0, x1, y1, centreX + mx, centreY + my, level, score - penalty)
                    if (value + penalty < score) { score = value + penalty; bestX = centreX + mx; bestY = centreY + my }
                }
                field.dx[ty * columns + tx] = bestX; field.dy[ty * columns + tx] = bestY
            } }
            parent = field
        }
        return checkNotNull(parent)
    }

    private fun cost(a: Plane, b: Plane, x0: Int, y0: Int, x1: Int, y1: Int, dx: Int, dy: Int, level: Int, limit: Int): Int {
        var total = 0
        val step = if (level == 0) 2 else 1
        val inside = x0 + dx >= 0 && x1 + dx <= b.width && y0 + dy >= 0 && y1 + dy <= b.height
        var y = y0
        while (y < y1) {
            val rowA = y * a.width
            val rowB = (y + dy).coerceIn(0, b.height - 1) * b.width
            if (inside) for (x in x0 until x1) total += abs(a.data.at(rowA + x) - b.data.at(rowB + x + dx))
            else for (x in x0 until x1) total += abs(a.data.at(rowA + x) - b.data.at(rowB + (x + dx).coerceIn(0, b.width - 1)))
            if (total >= limit) return total
            y += step
        }
        return total
    }

    /** [pixel] is the luma sigma per brightness bin; the others are local means of differences between two frames. */
    private class Noise(val pixel: DoubleArray, val lumaMean: DoubleArray, val chromaMean: Double, val average: Double)

    /** Diagonal second difference of one frame. Texture raises it, so it bounds noise that movement may imitate. */
    private fun internalNoise(frame: YuvFrame): Double {
        val histogram = IntArray(1024); val w = frame.width; val d = frame.y
        for (y in 1 until frame.height - 1 step 3) for (x in 1 until w - 1 step 3) {
            val at = y * w + x
            val value = 4 * d.at(at) - 2 * (d.at(at - 1) + d.at(at + 1) + d.at(at - w) + d.at(at + w)) + d.at(at - w - 1) + d.at(at - w + 1) + d.at(at + w - 1) + d.at(at + w + 1)
            histogram[min(1023, abs(value))]++
        }
        return sigma(histogram, 6.0, 1)
    }

    private fun noise(anchor: YuvFrame, other: YuvFrame, field: Field, ceiling: Double): Noise {
        val single = Array(BINS) { IntArray(1024) }; val local = Array(BINS) { IntArray(1024) }; val chroma = IntArray(1024)
        val difference = Differences(anchor, other, field)
        val w = anchor.width / 2; val h = anchor.height / 2
        val stride = max(1, sqrt(w.toDouble() * h / 60_000).toInt())
        for (y in 1 until h - 1 step stride) for (x in 1 until w - 1 step stride) {
            var luma = 0; var du = 0; var dv = 0
            for (j in -1..1) for (i in -1..1) { luma += difference.luma(x + i, y + j); du += difference.u(x + i, y + j); dv += difference.v(x + i, y + j) }
            val level = anchor.y.at(y * 2 * anchor.width + x * 2); val bin = level * BINS / 256
            single[bin][min(1023, abs(difference.pixel(x * 2, y * 2)) * 8)]++
            // luma() sums four pixels, u()/v() are quarter levels: both box sums are 36 units per level.
            local[bin][min(1023, abs(luma) * 32 / 36)]++
            chroma[min(1023, abs(du) * 32 / 36)]++; chroma[min(1023, abs(dv) * 32 / 36)]++
        }
        val pixel = fill(single, ceiling) { sigma(it, 8.0, 8) / sqrt(2.0) }
        val mean = fill(local, ceiling) { sigma(it, 32.0, 1) }
        var weighted = 0.0; var count = 0
        for (bin in 0 until BINS) { val samples = single[bin].sum(); weighted += pixel[bin] * samples; count += samples }
        return Noise(pixel, mean, sigma(chroma, 32.0, 1).coerceIn(0.15, min(6.0, ceiling)), weighted / max(1, count))
    }
    /** A brightness that only a moving object has would measure the movement, so no bin may stray far from the whole. */
    private fun fill(histograms: Array<IntArray>, ceiling: Double, value: (IntArray) -> Double): DoubleArray {
        val overall = value(IntArray(1024) { index -> histograms.sumOf { it[index] } })
        val cap = min(ceiling, max(0.3, overall * 1.5)).coerceIn(0.3, 25.0)
        val known = histograms.indices.filter { histograms[it].sum() >= 200 }
        val measured = known.associateWith { value(histograms[it]) }
        return DoubleArray(histograms.size) { bin -> (known.minByOrNull { abs(it - bin) }?.let(measured::getValue) ?: overall).coerceIn(0.3, cap) }
    }
    /** Median absolute deviation: movement in under half of the samples does not inflate it. */
    private fun sigma(histogram: IntArray, unitsPerLevel: Double, quantum: Int): Double {
        val half = histogram.sum() / 2.0; var seen = 0.0
        for (value in histogram.indices) {
            val count = histogram[value]
            if (count > 0 && seen + count >= half) {
                // Samples of |difference| = k represent [k-0.5, k+0.5); zero is a half-width cell.
                val width = if (value == 0) quantum / 2.0 else quantum.toDouble()
                val low = if (value == 0) 0.0 else value - quantum / 2.0
                return (low + width * (half - seen) / count) / unitsPerLevel / 0.6745
            }
            seen += count
        }
        return 0.0
    }

    /** Aligned differences on the chroma grid. Odd luma motion samples chroma halfway between its pixels. */
    private class Differences(private val a: YuvFrame, private val b: YuvFrame, private val field: Field) {
        private val w = a.width; private val h = a.height; private val cw = w / 2; private val ch = h / 2
        fun pixel(x: Int, y: Int): Int {
            val at = field.index(x, y)
            return b.y.at((y + field.dy[at]).coerceIn(0, h - 1) * w + (x + field.dx[at]).coerceIn(0, w - 1)) - a.y.at(y * w + x)
        }
        fun luma(x: Int, y: Int): Int {
            val at = field.index(x * 2, y * 2); val dx = field.dx[at]; val dy = field.dy[at]
            val x0 = (x * 2 + dx).coerceIn(0, w - 1); val x1 = (x * 2 + 1 + dx).coerceIn(0, w - 1)
            val top = (y * 2 + dy).coerceIn(0, h - 1) * w; val bottom = (y * 2 + 1 + dy).coerceIn(0, h - 1) * w
            val row = y * 2 * w + x * 2
            return b.y.at(top + x0) + b.y.at(top + x1) + b.y.at(bottom + x0) + b.y.at(bottom + x1) -
                a.y.at(row) - a.y.at(row + 1) - a.y.at(row + w) - a.y.at(row + w + 1)
        }
        fun u(x: Int, y: Int) = chroma(b.u, x, y) - 4 * a.u.at(y * cw + x)
        fun v(x: Int, y: Int) = chroma(b.v, x, y) - 4 * a.v.at(y * cw + x)
        /** One row of [luma], [u] and [v], one after the other. Within a tile the movement is the same, so it is looked up once. */
        fun row(y: Int, into: IntArray) {
            val first = field.index(0, y * 2); val span = field.tile / 2; val a0 = y * 2 * w; val a1 = a0 + w
            for (tx in 0 until field.columns) { val from = tx * span; val to = min(from + span, cw); if (from >= to) break
                val dx = field.dx[first + tx]; val dy = field.dy[first + tx]
                if (from * 2 + dx < 0 || to * 2 + dx > w) for (x in from until to) into[x] = luma(x, y)
                else { val top = (y * 2 + dy).coerceIn(0, h - 1) * w + dx; val bottom = (y * 2 + 1 + dy).coerceIn(0, h - 1) * w + dx; val p = b.y; val q = a.y
                    for (x in from until to) { val i = x * 2; into[x] = p.at(top + i) + p.at(top + i + 1) + p.at(bottom + i) + p.at(bottom + i + 1) - q.at(a0 + i) - q.at(a0 + i + 1) - q.at(a1 + i) - q.at(a1 + i + 1) } }
            }
            chroma(b.u, y, into, cw); chroma(b.v, y, into, 2 * cw); val row = y * cw
            for (x in 0 until cw) into[cw + x] -= 4 * a.u.at(row + x)
            for (x in 0 until cw) into[2 * cw + x] -= 4 * a.v.at(row + x)
        }
        /** One row of [chroma], written from [out] on. */
        fun chroma(plane: ByteArray, y: Int, into: IntArray, out: Int) {
            val first = field.index(0, y * 2); val span = field.tile / 2
            for (tx in 0 until field.columns) { val from = tx * span; val to = min(from + span, cw); if (from >= to) break
                val dx = field.dx[first + tx]; val dy = field.dy[first + tx]; val left = dx shr 1; val right = (dx + 1) shr 1
                if (from + left < 0 || to + right > cw) { for (x in from until to) into[out + x] = chroma(plane, x, y); continue }
                val y0 = (y + (dy shr 1)).coerceIn(0, ch - 1) * cw; val y1 = (y + ((dy + 1) shr 1)).coerceIn(0, ch - 1) * cw
                if (left == right && y0 == y1) for (x in from until to) into[out + x] = 4 * plane.at(y0 + left + x)
                else for (x in from until to) into[out + x] = plane.at(y0 + left + x) + plane.at(y0 + right + x) + plane.at(y1 + left + x) + plane.at(y1 + right + x)
            }
        }
        /** Four times the aligned sample. */
        fun chroma(plane: ByteArray, x: Int, y: Int): Int {
            val at = field.index(x * 2, y * 2); val dx = field.dx[at]; val dy = field.dy[at]
            val x0 = (x + (dx shr 1)).coerceIn(0, cw - 1); val x1 = (x + ((dx + 1) shr 1)).coerceIn(0, cw - 1)
            val y0 = (y + (dy shr 1)).coerceIn(0, ch - 1) * cw; val y1 = (y + ((dy + 1) shr 1)).coerceIn(0, ch - 1) * cw
            return plane.at(y0 + x0) + plane.at(y0 + x1) + plane.at(y1 + x0) + plane.at(y1 + x1)
        }
    }

    /** One weight (0..[ANCHOR_WEIGHT]) per chroma sample: full inside measured noise, zero well outside it. */
    private fun weigh(anchor: YuvFrame, other: YuvFrame, field: Field, noise: Noise): ByteArray {
        val w = anchor.width / 2; val h = anchor.height / 2
        val difference = Differences(anchor, other, field)
        val result = ByteArray(w * h)
        val lumaLow = IntArray(BINS) { (noise.lumaMean[it] * 2.5 * 36 + 9).toInt() }
        val lumaHigh = IntArray(BINS) { (noise.lumaMean[it] * 5 * 36 + 36).toInt() }
        val chromaLow = (noise.chromaMean * 2.5 * 36 + 9).toInt(); val chromaHigh = (noise.chromaMean * 5 * 36 + 36).toInt()
        val wide = Wide((w + CELL - 1) / CELL, (h + CELL - 1) / CELL)
        rows(wide.lines) { first, last -> val start = first * CELL; val end = min(last * CELL, h)
            // Column sums of three rows, kept per plane, make the 3x3 mean cheap.
            val rowsOf = Array(3) { IntArray(w * 3) }
            fun load(y: Int, into: IntArray) = difference.row(y.coerceIn(0, h - 1), into)
            load(start - 1, rowsOf[0]); load(start, rowsOf[1])
            for (y in start until end) {
                load(y + 1, rowsOf[2])
                val (r0, r1, r2) = rowsOf; val cells = y / CELL * wide.columns
                for (x in 0 until w) {
                    val l = if (x == 0) 0 else x - 1; val r = if (x == w - 1) x else x + 1
                    val bin = anchor.y.at(y * 2 * anchor.width + x * 2) * BINS / 256
                    val dy = abs(r0[l] + r0[x] + r0[r] + r1[l] + r1[x] + r1[r] + r2[l] + r2[x] + r2[r])
                    val du = abs(r0[w + l] + r0[w + x] + r0[w + r] + r1[w + l] + r1[w + x] + r1[w + r] + r2[w + l] + r2[w + x] + r2[w + r])
                    val o = 2 * w
                    val dv = abs(r0[o + l] + r0[o + x] + r0[o + r] + r1[o + l] + r1[o + x] + r1[o + r] + r2[o + l] + r2[o + x] + r2[o + r])
                    val weight = min(ramp(dy, lumaLow[bin], lumaHigh[bin]), ramp(max(du, dv), chromaLow, chromaHigh)); result[y * w + x] = weight.toByte()
                    val cell = cells + x / CELL; wide.light[cell] += r1[x]; wide.blue[cell] += r1[w + x]; wide.red[cell] += r1[o + x]; wide.kept[cell] += weight; wide.count[cell]++
                }
                val recycled = rowsOf[0]; rowsOf[0] = rowsOf[1]; rowsOf[1] = rowsOf[2]; rowsOf[2] = recycled
            }
        }
        val trust = trust(wide, field, noise)
        rows(h) { start, end -> for (y in start until end) {
            val py = ((y + 0.5f) / CELL - 0.5f).coerceIn(0f, wide.lines - 1f); val y0 = py.toInt(); val top = y0 * wide.columns; val bottom = min(wide.lines - 1, y0 + 1) * wide.columns; val ty = py - y0
            for (x in 0 until w) { val at = y * w + x; if (result[at].toInt() == 0) continue
                val px = ((x + 0.5f) / CELL - 0.5f).coerceIn(0f, wide.columns - 1f); val x0 = px.toInt(); val x1 = min(wide.columns - 1, x0 + 1); val tx = px - x0
                val part = (trust[top + x0] * (1 - tx) + trust[top + x1] * tx) * (1 - ty) + (trust[bottom + x0] * (1 - tx) + trust[bottom + x1] * tx) * ty
                if (part < 1f) result[at] = (result[at] * part + 0.5f).toInt().toByte() }
        } }
        return result
    }
    /** Sums of the differences over cells of [CELL] chroma samples. */
    private class Wide(val columns: Int, val lines: Int) { val light = IntArray(columns * lines); val blue = IntArray(columns * lines); val red = IntArray(columns * lines); val kept = IntArray(columns * lines); val count = IntArray(columns * lines) }
    /**
     * How far a frame may be believed around each cell, 0..1. On blurred skin the wrong place differs by no more than the noise of a few pixels, and
     * then the edges of the tiles show. Over a wider area noise cancels out and that difference remains, so it is judged again there. Where neighbouring
     * tiles moved apart something moves by itself, and less is forgiven. The answer changes slowly, so that no border can be seen.
     */
    private fun trust(wide: Wide, field: Field, noise: Noise): FloatArray {
        val columns = wide.columns; val lines = wide.lines; val size = columns * lines
        val light = FloatArray(size); val tint = FloatArray(size); val kept = FloatArray(size); val moving = FloatArray(size)
        val tiles = FloatArray(field.dx.size) { at -> val tx = at % field.columns; val ty = at / field.columns; var most = 0
            for (j in max(0, ty - 1)..min(field.dx.size / field.columns - 1, ty + 1)) for (i in max(0, tx - 1)..min(field.columns - 1, tx + 1)) { val to = j * field.columns + i; most = max(most, max(abs(field.dx[to] - field.dx[at]), abs(field.dy[to] - field.dy[at]))) }
            ((most - 1) / 3f).coerceIn(0f, 1f) }
        // A lamp that flickers changes everything a little, which is not movement.
        val drift = FloatArray(size) { wide.light[it] / 4f / max(1, wide.count[it]) }.also { it.sort() }[size / 2].coerceIn(-3f, 3f)
        rows(lines) { start, end -> for (y in start until end) for (x in 0 until columns) { var l = 0; var b = 0; var r = 0; var k = 0; var n = 0
            for (j in max(0, y - 1)..min(lines - 1, y + 1)) for (i in max(0, x - 1)..min(columns - 1, x + 1)) { val at = j * columns + i; l += wide.light[at]; b += wide.blue[at]; r += wide.red[at]; k += wide.kept[at]; n += wide.count[at] }
            val at = y * columns + x; light[at] = abs(l / 4f / n - drift); tint[at] = max(abs(b), abs(r)) / 4f / n; kept[at] = k.toFloat() / n / ANCHOR_WEIGHT
            moving[at] = tiles[min(y * CELL * 2 / field.tile * field.columns + min(x * CELL * 2 / field.tile, field.columns - 1), tiles.size - 1)] } }
        fun spread(values: FloatArray, most: Double) = (FloatArray((size + 2) / 3) { values[it * 3] }.also { it.sort() }.let { it[it.size / 2] } / 0.6745).coerceIn(0.2, max(0.25, most))
        val lightNoise = spread(light, noise.lumaMean.average() * 0.5); val tintNoise = spread(tint, noise.chromaMean * 0.5)
        val answer = FloatArray(size) { at -> val strict = 1 - 0.65 * moving[at]
            fun part(value: Float, sigma: Double) = ((sigma * 3.8 + 0.8 - value / strict) / (sigma * 1.8 + 0.5)).coerceIn(0.0, 1.0)
            // Where most of the surroundings had to be refused, the rest agrees by chance.
            (part(light[at], lightNoise) * part(tint[at], tintNoise) * ((kept[at] - 0.3) / 0.35).coerceIn(0.0, 1.0)).toFloat() }
        return answer
    }
    private fun ramp(value: Int, low: Int, high: Int) = when { value <= low -> ANCHOR_WEIGHT; value >= high -> 0; else -> ANCHOR_WEIGHT * (high - value) / (high - low) }

    /** Luma keeps four fractional bits, so averaging gains tonal precision that finishing can use. */
    private fun merge(anchor: YuvFrame, others: List<YuvFrame>, fields: List<Field>, shifts: List<Shift>, weights: List<ByteArray>, noise: Noise, luma: ShortArray, output: YuvFrame) {
        val w = anchor.width; val h = anchor.height; val cw = w / 2
        val limit = IntArray(256) { (noise.pixel[it * BINS / 256] * sqrt(2.0) * 4 + 1.5).toInt() }
        val enough = min(others.size + 1, 5) * ANCHOR_WEIGHT; val calm = IntArray(BINS) { (noise.pixel[it] * 2 + 1).toInt() }; val calmTint = (noise.chromaMean * 3 + 1).toInt()
        rows(h / 2) { start, end ->
            val sum = IntArray(w); val total = IntArray(w)
            val su = IntArray(cw); val sv = IntArray(cw); val st = IntArray(cw); val u = IntArray(cw); val v = IntArray(cw)
            for (cy in start until end) {
                for (y in cy * 2..cy * 2 + 1) {
                    val row = y * w
                    for (x in 0 until w) { sum[x] = anchor.y.at(row + x) * ANCHOR_WEIGHT; total[x] = ANCHOR_WEIGHT }
                    for (n in others.indices) {
                        val field = fields[n]; val map = weights[n]; val data = others[n].y; val line = y / field.tile * field.columns
                        for (tx in 0 until field.columns) {
                            val fit = shifts[n].fit[line + tx]; val dx = field.dx[line + tx]; val rowB = (y + field.dy[line + tx]).coerceIn(0, h - 1) * w
                            val from = tx * field.tile; val to = min(from + field.tile, w); if (fit == 0) continue
                            if (from + dx >= 0 && to + dx <= w) for (x in from until to) {
                                val weight = map[cy * cw + (x shr 1)] * fit shr 4; val value = data.at(rowB + x + dx); val reference = anchor.y.at(row + x); val apart = value - reference
                                if (weight != 0 && (if (apart < 0) -apart else apart) <= limit[reference]) { sum[x] += value * weight; total[x] += weight }
                            } else for (x in from until to) {
                                val weight = map[cy * cw + (x shr 1)] * fit shr 4
                                if (weight == 0) continue
                                val value = data.at(rowB + (x + dx).coerceIn(0, w - 1)); val reference = anchor.y.at(row + x)
                                if (abs(value - reference) > limit[reference]) continue
                                sum[x] += value * weight; total[x] += weight
                            }
                        }
                    }
                    for (x in 0 until w) { val merged = (sum[x] * 16 + total[x] / 2) / total[x]
                        luma[row + x] = (if (total[x] >= enough) merged else quiet(anchor.y, w, h, x, y, merged, calm[anchor.y.at(row + x) * BINS / 256], (enough - total[x]).toFloat() / enough)).toShort() }
                }
                val row = cy * cw
                for (x in 0 until cw) { su[x] = anchor.u.at(row + x) * 4 * ANCHOR_WEIGHT; sv[x] = anchor.v.at(row + x) * 4 * ANCHOR_WEIGHT; st[x] = ANCHOR_WEIGHT }
                for (n in others.indices) {
                    val difference = Differences(anchor, others[n], fields[n]); val map = weights[n]; difference.chroma(others[n].u, cy, u, 0); difference.chroma(others[n].v, cy, v, 0)
                    for (x in 0 until cw) { val weight = map[row + x].toInt(); su[x] += u[x] * weight; sv[x] += v[x] * weight; st[x] += weight }
                }
                for (x in 0 until cw) {
                    var u = (su[x] * 4 + st[x] / 2) / st[x]; var v = (sv[x] * 4 + st[x] / 2) / st[x]
                    if (st[x] < enough) { val part = (enough - st[x]).toFloat() / enough; u = quiet(anchor.u, cw, h / 2, x, cy, u, calmTint, part); v = quiet(anchor.v, cw, h / 2, x, cy, v, calmTint, part) }
                    output.u[row + x] = (u + 8 shr 4).coerceAtMost(255).toByte(); output.v[row + x] = (v + 8 shr 4).coerceAtMost(255).toByte()
                }
            }
        }
    }

    /**
     * Where something moved only the anchor speaks, and its grain would stand out beside parts that many frames made clean. There its own
     * surroundings help instead, as far as they look the same. [merged] and the answer have four fractional bits; [part] says how much is missing.
     */
    private fun quiet(plane: ByteArray, w: Int, h: Int, x: Int, y: Int, merged: Int, tolerance: Int, part: Float): Int {
        if (x < 4 || y < 4 || x >= w - 4 || y >= h - 4) return merged
        val at = y * w + x; var middle = 0
        for (j in -1..1) for (i in -1..1) middle += plane.at(at + j * w + i)
        middle = (middle * 2 + 9) / 18; var sum = 0; var count = 0
        for (j in -4..4 step 2) for (i in -4..4 step 2) { val value = plane.at(at + j * w + i); if (abs(value - middle) <= tolerance) { sum += value; count++ } }
        return if (count < 4) merged else (merged + (sum * 16f / count - merged) * part).toInt()
    }

    /** Opens shadows of dark pictures and restores edge contrast, both bounded by the noise that is left. */
    private fun finish(luma: ShortArray, output: YuvFrame, settings: FinishSettings, noise: Noise, effective: Double): Double {
        val w = output.width; val h = output.height
        val histogram = IntArray(256)
        var sampled = 0
        for (index in luma.indices step 7) { histogram[luma[index].toInt() shr 4]++; sampled++ }
        var median = 0; var seen = 0
        while (median < 255) { seen += histogram[median]; if (seen * 2 >= sampled) break; median++ }
        // No lift from a median of 90; and never amplify shadows by more than fusion quietened them.
        val darkness = ((90 - median) / 60.0).coerceIn(0.0, 1.0)
        val lift = settings.maximumShadowLift * darkness * ((sqrt(effective) - 1) / 1.0).coerceIn(0.0, 1.0)
        val curve = IntArray(MAX_LUMA + 1) { val v = it.toDouble() / MAX_LUMA; val r = 1 - v; (it * (1 + lift * r * r * r)).toInt().coerceAtMost(MAX_LUMA) }
        val residual = DoubleArray(BINS) { noise.pixel[it] / sqrt(effective) * 16 }
        val core = DoubleArray(BINS) { val s = max(4.0, residual[it] * 2); s * s }
        rows(h) { start, end -> for (y in start until end) {
            val up = max(0, y - 1) * w; val row = y * w; val down = min(h - 1, y + 1) * w
            for (x in 0 until w) {
                val value = luma[row + x].toInt()
                var result = value
                if (settings.sharpen > 0) {
                    val l = if (x == 0) 0 else x - 1; val r = if (x == w - 1) x else x + 1
                    val blur = luma[up + l] + luma[up + r] + luma[down + l] + luma[down + r] +
                        2 * (luma[up + x] + luma[down + x] + luma[row + l] + luma[row + r]) + 4 * value
                    val detail = value - blur / 16.0; val energy = detail * detail
                    result = (value + (settings.sharpen * detail * energy / (energy + core[value * BINS / (MAX_LUMA + 1)])).coerceIn(-160.0, 160.0)).toInt().coerceIn(0, MAX_LUMA)
                }
                output.y[row + x] = ((curve[result] + 8) shr 4).coerceAtMost(255).toByte()
            }
        } }
        if (lift > 0) { val cw = w / 2; rows(h / 2) { start, end -> for (y in start until end) for (x in 0 until cw) {
            val value = luma[y * 2 * w + x * 2].toInt(); val gain = if (value < 16) 1.0 else 1 + (curve[value].toDouble() / value - 1) * 0.8
            val at = y * cw + x
            output.u[at] = (128 + (output.u.at(at) - 128) * gain + 0.5).toInt().coerceIn(0, 255).toByte()
            output.v[at] = (128 + (output.v.at(at) - 128) * gain + 0.5).toInt().coerceIn(0, 255).toByte()
        } } }
        return lift
    }

    /** Slopes of the finest texture cannot be measured from neighbouring pixels, so movement is judged on a slightly softer picture. */
    private fun smooth(frame: YuvFrame, into: ByteArray = ByteArray(frame.y.size)): ByteArray {
        val w = frame.width; val h = frame.height; val y = frame.y
        rows(h) { start, end -> val columns = IntArray(w); for (line in start until end) {
            val up = max(0, line - 1) * w; val row = line * w; val down = min(h - 1, line + 1) * w
            for (x in 0 until w) columns[x] = y.at(up + x) + 2 * y.at(row + x) + y.at(down + x)
            into[row] = y[row]; into[row + w - 1] = y[row + w - 1]
            for (x in 1 until w - 1) into[row + x] = (columns[x - 1] + 2 * columns[x] + columns[x + 1] + 8 shr 4).toByte()
        } }
        return into
    }

    /** The part of each tile's movement that whole pixels leave out, from the slope of the anchor's own edges. */
    private class Shift(size: Int) {
        val x = FloatArray(size); val y = FloatArray(size)
        /** Mean squared slope of the tile. */ val texture = FloatArray(size)
        /** 0..16: how well whole pixels of this tile may stand for the anchor's. */ val fit = IntArray(size)
    }
    /** Also corrects whole-pixel matches that noise or repeating texture pushed to a neighbour. */
    private fun refine(anchor: ByteArray, other: ByteArray, w: Int, h: Int, field: Field): Shift {
        val columns = field.columns; val lines = field.dx.size / columns; val result = Shift(field.dx.size); val cost = FloatArray(field.dx.size)
        rows(lines) { start, end -> val found = Solution(); for (at in start * columns until end * columns) {
            solve(anchor, other, w, h, at % columns, at / columns, field.dx[at], field.dy[at], found); keep(at, field, result, cost, found)
        } }
        // Repeating texture matches itself one period away. The hand moves neighbouring tiles alike, so their middle value is tried too.
        val x = FloatArray(field.dx.size) { field.dx[it] + result.x[it] }; val y = FloatArray(field.dx.size) { field.dy[it] + result.y[it] }
        rows(lines) { start, end -> val found = Solution(); val nearX = FloatArray(25); val nearY = FloatArray(25)
            for (at in start * columns until end * columns) { val tx = at % columns; val ty = at / columns; var n = 0
                for (j in max(0, ty - 2)..min(lines - 1, ty + 2)) for (i in max(0, tx - 2)..min(columns - 1, tx + 2)) { nearX[n] = x[j * columns + i]; nearY[n++] = y[j * columns + i] }
                nearX.sort(0, n); nearY.sort(0, n); val mx = nearX[n / 2]; val my = nearY[n / 2]
                if (abs(mx - x[at]) < 0.25f && abs(my - y[at]) < 0.25f) continue
                solve(anchor, other, w, h, tx, ty, Math.round(mx), Math.round(my), found)
                if (found.cost <= cost[at] * 1.05f) keep(at, field, result, cost, found)
            }
        }
        return result
    }
    private class Solution { var dx = 0; var dy = 0; var x = 0f; var y = 0f; var texture = 0f; var cost = 0f }
    private fun keep(at: Int, field: Field, shift: Shift, cost: FloatArray, found: Solution) {
        field.dx[at] = found.dx; field.dy[at] = found.dy; shift.x[at] = found.x; shift.y[at] = found.y; shift.texture[at] = found.texture; cost[at] = found.cost
    }
    private fun solve(anchor: ByteArray, other: ByteArray, w: Int, h: Int, tx: Int, ty: Int, startX: Int, startY: Int, into: Solution) {
        var dx = startX; var dy = startY
        for (attempt in 0..3) {
            // A window wider than the tile steadies the estimate; its neighbours move almost alike.
            val x0 = max(1 + max(0, -dx), tx * TILE - TILE / 4); val x1 = min(w - 1 - max(0, dx), (tx + 1) * TILE + TILE / 4)
            val y0 = max(1 + max(0, -dy), ty * TILE - TILE / 4); val y1 = min(h - 1 - max(0, dy), (ty + 1) * TILE + TILE / 4)
            var xx = 0; var xy = 0; var yy = 0; var bx = 0; var by = 0; var square = 0; var count = 1
            for (y in y0 until y1 step 2) { val a = y * w; val b = (y + dy) * w + dx
                for (x in x0 until x1) {
                    val difference = (other.at(b + x) - anchor.at(a + x)).coerceIn(-60, 60)
                    // Slopes of both pictures together keep noise from pulling the estimate towards zero.
                    val gx = anchor.at(a + x + 1) - anchor.at(a + x - 1) + other.at(b + x + 1) - other.at(b + x - 1) shr 1
                    val gy = anchor.at(a + x + w) - anchor.at(a + x - w) + other.at(b + x + w) - other.at(b + x - w) shr 1
                    xx += gx * gx; xy += gx * gy; yy += gy * gy; bx -= gx * difference; by -= gy * difference; square += difference * difference; count++
                } }
            // Along a single straight edge only the movement across it can be known, so the other direction is damped.
            val damp = (xx + yy) * 0.01 + 1; val a = (xx + damp) / 4; val d = (yy + damp) / 4; val c = xy / 4.0; val determinant = a * d - c * c
            val mx = ((d * bx / 2 - c * by / 2) / determinant).coerceIn(-1.4, 1.4); val my = ((a * by / 2 - c * bx / 2) / determinant).coerceIn(-1.4, 1.4)
            val wholeX = Math.round(mx).toInt(); val wholeY = Math.round(my).toInt()
            if (attempt < 3 && (wholeX != 0 || wholeY != 0) && abs(dx + wholeX - startX) <= 2 && abs(dy + wholeY - startY) <= 2) { dx += wholeX; dy += wholeY; continue }
            into.dx = dx; into.dy = dy; into.x = mx.coerceIn(-0.6, 0.6).toFloat(); into.y = my.coerceIn(-0.6, 0.6).toFloat()
            into.texture = ((xx + yy) / 4.0 / count).toFloat(); into.cost = (max(0.0, square - (mx * bx + my * by) / 2) / count).toFloat(); return
        }
    }
    /** Smooth areas take every frame. Fine texture would be blurred by samples half a pixel away, so those count less. */
    private fun fit(field: Field, shift: Shift, sigma: Double) {
        for (at in field.dx.indices) {
            val texture = ((shift.texture[at] / (sigma * sigma * 0.06 + 0.05) - 2) / 4).coerceIn(0.0, 1.0)
            val distance = shift.x[at] * shift.x[at] + shift.y[at] * shift.y[at]
            shift.fit[at] = Math.round(ANCHOR_WEIGHT * (1 - texture * (1 - kotlin.math.exp(-distance / (2 * 0.3 * 0.3))))).toInt()
        }
    }

    /**
     * Rebuilds part of the picture on a finer grid. An unsteady hand shifts every frame by a different fraction of a
     * pixel, so together the frames have sampled places that no single frame has. Each output pixel collects the
     * samples that really fell next to it; the enlarged fusion result fills in where there are none and
     * bounds what a sample may say. Rows are made when they are read, so the size of the result costs time but no memory.
     */
    private class Rebuilt(private val area: Reconstruction, private val anchor: YuvFrame, private val others: List<YuvFrame>, private val fields: List<Field>, private val shifts: List<Shift>, private val weights: List<ByteArray>,
        noise: Noise, private val merged: ShortArray, private val colour: YuvFrame) : PlanarRows {
        override val width = area.outputWidth; override val height = area.outputHeight
        private val sx = area.width.toFloat() / width; private val sy = area.height.toFloat() / height
        // A sample's say falls with its distance from the output pixel's centre, in 1/64 pixel steps.
        private val near = FloatArray(65) { val d = it / 64f; kotlin.math.exp(-d * d / (2 * 0.3f * 0.3f)) }
        private val tolerance = FloatArray(16) { ((noise.pixel[it] * 2.5 + 1.5) * 16).toFloat() }
        private fun cubic(t: Float) = floatArrayOf(((-0.5f * t + 1f) * t - 0.5f) * t, (1.5f * t - 2.5f) * t * t + 1f, ((-1.5f * t + 2f) * t + 0.5f) * t, (0.5f * t - 0.5f) * t * t)
        private val columnAt = IntArray(width); private val columnPart = Array(width) { x -> val p = (x + 0.5f) * sx - 0.5f + area.left; val i = kotlin.math.floor(p).toInt(); columnAt[x] = i; cubic(p - i) }
        private class Work(width: Int, source: Int) { val base = FloatArray(width); val sum = FloatArray(width); val total = FloatArray(width); val slack = FloatArray(width); val told = FloatArray(width); val lines = FloatArray(source) }

        override fun read(top: Int, rows: Int, luma: FloatArray, blue: FloatArray, red: FloatArray, parallel: (Int, (Int, Int) -> Unit) -> Unit) = parallel((rows + 1) / 2) { start, end ->
            val work = Work(width, anchor.width)
            for (pair in start until end) { for (row in pair * 2 until min(pair * 2 + 2, rows)) light(top + row, work, luma, row * width); tint(top / 2 + pair, blue, red, pair * (width / 2)) } }
        /** Judged on the merged frame, which shows the same at a fraction of the work. */
        override fun overview(): Overview = (if (area.width == colour.width && area.height == colour.height) colour else colour.part(area.left, area.top, area.width, area.height)).overview()
        fun frame(parallel: (Int, (Int, Int) -> Unit) -> Unit): YuvFrame {
            val fine = ShortArray(width * height); val result = YuvFrame(width, height, ByteArray(width * height), ByteArray(width * height / 4), ByteArray(width * height / 4), fine); val half = width / 2
            parallel(height / 2) { start, end -> val work = Work(width, anchor.width); val line = FloatArray(width); val blue = FloatArray(half); val red = FloatArray(half)
                for (pair in start until end) {
                    for (y in pair * 2..pair * 2 + 1) { light(y, work, line, 0); for (x in 0 until width) { val v = (line[x] * 16 + 0.5f).toInt(); fine[y * width + x] = v.toShort(); result.y[y * width + x] = ((v + 8) shr 4).coerceAtMost(255).toByte() } }
                    tint(pair, blue, red, 0); for (x in 0 until half) { result.u[pair * half + x] = (blue[x] + 0.5f).toInt().toByte(); result.v[pair * half + x] = (red[x] + 0.5f).toInt().toByte() } } }
            return result
        }
        private fun light(y: Int, work: Work, into: FloatArray, to: Int) {
            val w = anchor.width; val h = anchor.height; val ow = width; val base = work.base; val sum = work.sum; val total = work.total; val slack = work.slack; val told = work.told; val lines = work.lines
            val py = (y + 0.5f) * sy - 0.5f + area.top; val iy = kotlin.math.floor(py).toInt(); val cy = cubic(py - iy)
            val from = (area.left - 3).coerceAtLeast(0); val until = (area.left + area.width + 3).coerceAtMost(w)
            for (x in from until until) { var v = 0f; for (k in 0..3) v += cy[k] * merged[(iy - 1 + k).coerceIn(0, h - 1) * w + x]; lines[x] = v }
            for (x in 0 until ow) { val i = columnAt[x]; val c = columnPart[x]
                val a = lines[(i - 1).coerceIn(0, w - 1)]; val b = lines[i.coerceIn(0, w - 1)]; val d = lines[(i + 1).coerceIn(0, w - 1)]; val e = lines[(i + 2).coerceIn(0, w - 1)]
                val value = c[0] * a + c[1] * b + c[2] * d + c[3] * e; base[x] = value; sum[x] = value * BASE_WEIGHT; total[x] = BASE_WEIGHT; told[x] = 0f
                val top = merged[iy.coerceIn(0, h - 1) * w + i.coerceIn(0, w - 1)]; val below = merged[(iy + 1).coerceIn(0, h - 1) * w + i.coerceIn(0, w - 1)]
                // Near an edge a sample between two pixels may differ from both, up to the size of the step.
                slack[x] = tolerance[(value / 256).toInt().coerceIn(0, 15)] + 0.8f * (abs(b - d) + abs(top - below)) }
            for (n in -1 until others.size) {
                val data = if (n < 0) anchor.y else others[n].y; val field = if (n < 0) null else fields[n]; val map = if (n < 0) null else weights[n]; val shift = if (n < 0) null else shifts[n]
                val ay = py.toInt().coerceIn(0, h - 1); val tileRow = ay / TILE * (field?.columns ?: 0); val mapRow = ay / 2 * (w / 2)
                for (x in 0 until ow) {
                    val px = (x + 0.5f) * sx - 0.5f + area.left; val ax = px.toInt().coerceIn(0, w - 1)
                    var qx = px; var qy = py; var trust = 1f
                    if (field != null) { trust = map!![mapRow + ax / 2] * (1f / ANCHOR_WEIGHT); if (trust == 0f) continue
                        val at = tileRow + ax / TILE; qx += field.dx[at] + shift!!.x[at]; qy += field.dy[at] + shift.y[at]; told[x] += trust }
                    val ix = (qx + 0.5f).toInt(); val jy = (qy + 0.5f).toInt(); if (qx < 0 || qy < 0 || ix >= w || jy >= h) continue
                    val value = data.at(jy * w + ix) * 16f; if (abs(value - base[x]) > slack[x]) continue
                    val weight = trust * near[(abs(ix - qx) * 64).toInt()] * near[(abs(jy - qy) * 64).toInt()]
                    sum[x] += value * weight; total[x] += weight
                }
            }
            // Few frames agreed here: the anchor's single samples would bring back the grain that the merged picture no longer has.
            val enough = min(others.size, 4)
            for (x in 0 until ow) if (told[x] < enough) { val more = (enough - told[x]) * 0.5f; sum[x] += base[x] * more; total[x] += more }
            for (x in 0 until ow) into[to + x] = (sum[x] / total[x]).coerceIn(0f, MAX_LUMA.toFloat()) * 0.0625f
        }
        private fun tint(y: Int, blue: FloatArray, red: FloatArray, to: Int) { val cw = anchor.width / 2; val ch = anchor.height / 2
            val qy = ((y + 0.5f) * sy - 0.5f + area.top / 2f).coerceIn(0f, ch - 1f); val c0 = qy.toInt(); val c1 = min(ch - 1, c0 + 1); val ty = qy - c0
            for (x in 0 until width / 2) { val qx = ((x + 0.5f) * sx - 0.5f + area.left / 2f).coerceIn(0f, cw - 1f); val x0 = qx.toInt(); val x1 = min(cw - 1, x0 + 1); val tx = qx - x0
                fun mix(p: ByteArray): Float { val a = p.at(c0 * cw + x0) * (1 - tx) + p.at(c0 * cw + x1) * tx; val b = p.at(c1 * cw + x0) * (1 - tx) + p.at(c1 * cw + x1) * tx; return a * (1 - ty) + b * ty }
                blue[to + x] = mix(colour.u); red[to + x] = mix(colour.v) }
        }
    }

    private companion object {
        /** How much the enlarged fusion result counts against one perfectly placed sample. */
        const val BASE_WEIGHT = 0.4f
        const val TILE = 32
        /** Side of the cells, in chroma samples, on which agreement over a wider area is judged. */ const val CELL = 4
        const val BINS = 16
        const val ANCHOR_WEIGHT = 16
        const val MAX_LUMA = 255 * 16
        const val MIN_EFFECTIVE_FRAMES = 1.25
    }
}

@Suppress("NOTHING_TO_INLINE") private inline fun ByteArray.at(index: Int): Int = this[index].toInt() and 0xff
