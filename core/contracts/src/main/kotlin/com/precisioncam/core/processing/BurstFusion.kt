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
class YuvFrame(val width: Int, val height: Int, val y: ByteArray, val u: ByteArray, val v: ByteArray) {
    init {
        require(width >= 32 && height >= 32 && width % 2 == 0 && height % 2 == 0)
        require(y.size == width * height && u.size == y.size / 4 && v.size == y.size / 4)
    }
    companion object {
        fun allocate(width: Int, height: Int) =
            YuvFrame(width, height, ByteArray(width * height), ByteArray(width * height / 4), ByteArray(width * height / 4))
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
    data class Fused(val output: YuvFrame, override val anchor: YuvFrame, val report: BurstReport) : BurstOutcome
    /** The caller keeps the untouched anchor. Fusion never publishes a result it could not support. */
    data class UseOriginal(override val anchor: YuvFrame, val reason: BurstFallback) : BurstOutcome
}
data class FinishSettings(val sharpen: Double = 0.6, val maximumShadowLift: Double = 0.5) {
    init { require(sharpen in 0.0..2.0 && maximumShadowLift in 0.0..1.0) }
    companion object { val NONE = FinishSettings(0.0, 0.0) }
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

    fun fuse(frames: List<YuvFrame>, finish: FinishSettings = FinishSettings(), cancelled: () -> Boolean = { false }): BurstOutcome {
        require(frames.isNotEmpty())
        val width = frames[0].width; val height = frames[0].height
        require(frames.all { it.width == width && it.height == height })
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
        // The best aligned neighbour describes the noise with the least influence from movement.
        val calibration = others.indices.map { noise(anchor, others[it], fields[it], ceiling) }.minByOrNull { it.average } ?: error("No neighbour")
        val weights = others.indices.map { checkpoint(); weigh(anchor, others[it], fields[it], calibration) }
        checkpoint()
        var weightTotal = 0L
        for (map in weights) for (value in map) weightTotal += value
        val effective = 1 + weightTotal.toDouble() / ANCHOR_WEIGHT / anchor.u.size
        if (effective < MIN_EFFECTIVE_FRAMES) return BurstOutcome.UseOriginal(anchor, BurstFallback.NO_CONSISTENT_CONTENT)
        val luma = ShortArray(width * height)
        val output = YuvFrame.allocate(width, height)
        merge(anchor, others, fields, weights, calibration, luma, output)
        checkpoint()
        val lift = finish(luma, output, finish, calibration, effective)
        val motion = fields.maxOf { field -> field.dx.indices.maxOf { max(abs(field.dx[it]), abs(field.dy[it])) } }
        return BurstOutcome.Fused(output, anchor, BurstReport(frames.size, anchorIndex, threads, effective,
            calibration.average, motion, lift, (System.nanoTime() - started) / 1_000_000))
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
        rows(h) { start, end ->
            // Column sums of three rows, kept per plane, make the 3x3 mean cheap.
            val rowsOf = Array(3) { IntArray(w * 3) }
            fun load(y: Int, into: IntArray) { val line = y.coerceIn(0, h - 1); for (x in 0 until w) { into[x] = difference.luma(x, line); into[w + x] = difference.u(x, line); into[2 * w + x] = difference.v(x, line) } }
            load(start - 1, rowsOf[0]); load(start, rowsOf[1])
            for (y in start until end) {
                load(y + 1, rowsOf[2])
                val (r0, r1, r2) = rowsOf
                for (x in 0 until w) {
                    val l = if (x == 0) 0 else x - 1; val r = if (x == w - 1) x else x + 1
                    val bin = anchor.y.at(y * 2 * anchor.width + x * 2) * BINS / 256
                    val dy = abs(r0[l] + r0[x] + r0[r] + r1[l] + r1[x] + r1[r] + r2[l] + r2[x] + r2[r])
                    val du = abs(r0[w + l] + r0[w + x] + r0[w + r] + r1[w + l] + r1[w + x] + r1[w + r] + r2[w + l] + r2[w + x] + r2[w + r])
                    val o = 2 * w
                    val dv = abs(r0[o + l] + r0[o + x] + r0[o + r] + r1[o + l] + r1[o + x] + r1[o + r] + r2[o + l] + r2[o + x] + r2[o + r])
                    result[y * w + x] = min(ramp(dy, lumaLow[bin], lumaHigh[bin]), ramp(max(du, dv), chromaLow, chromaHigh)).toByte()
                }
                val recycled = rowsOf[0]; rowsOf[0] = rowsOf[1]; rowsOf[1] = rowsOf[2]; rowsOf[2] = recycled
            }
        }
        return result
    }
    private fun ramp(value: Int, low: Int, high: Int) = when { value <= low -> ANCHOR_WEIGHT; value >= high -> 0; else -> ANCHOR_WEIGHT * (high - value) / (high - low) }

    /** Luma keeps four fractional bits, so averaging gains tonal precision that finishing can use. */
    private fun merge(anchor: YuvFrame, others: List<YuvFrame>, fields: List<Field>, weights: List<ByteArray>, noise: Noise, luma: ShortArray, output: YuvFrame) {
        val w = anchor.width; val h = anchor.height; val cw = w / 2
        val limit = IntArray(256) { (noise.pixel[it * BINS / 256] * sqrt(2.0) * 4 + 1.5).toInt() }
        rows(h / 2) { start, end ->
            val sum = IntArray(w); val total = IntArray(w)
            val su = IntArray(cw); val sv = IntArray(cw); val st = IntArray(cw)
            for (cy in start until end) {
                for (y in cy * 2..cy * 2 + 1) {
                    val row = y * w
                    for (x in 0 until w) { sum[x] = anchor.y.at(row + x) * ANCHOR_WEIGHT; total[x] = ANCHOR_WEIGHT }
                    for (n in others.indices) {
                        val field = fields[n]; val map = weights[n]; val data = others[n].y; val line = y / field.tile * field.columns
                        for (tx in 0 until field.columns) {
                            val dx = field.dx[line + tx]; val rowB = (y + field.dy[line + tx]).coerceIn(0, h - 1) * w
                            for (x in tx * field.tile until min((tx + 1) * field.tile, w)) {
                                val weight = map[cy * cw + (x shr 1)].toInt()
                                if (weight == 0) continue
                                val value = data.at(rowB + (x + dx).coerceIn(0, w - 1)); val reference = anchor.y.at(row + x)
                                if (abs(value - reference) > limit[reference]) continue
                                sum[x] += value * weight; total[x] += weight
                            }
                        }
                    }
                    for (x in 0 until w) luma[row + x] = ((sum[x] * 16 + total[x] / 2) / total[x]).toShort()
                }
                val row = cy * cw
                for (x in 0 until cw) { su[x] = anchor.u.at(row + x) * 4 * ANCHOR_WEIGHT; sv[x] = anchor.v.at(row + x) * 4 * ANCHOR_WEIGHT; st[x] = ANCHOR_WEIGHT }
                for (n in others.indices) {
                    val difference = Differences(anchor, others[n], fields[n]); val map = weights[n]
                    for (x in 0 until cw) {
                        val weight = map[row + x].toInt(); if (weight == 0) continue
                        su[x] += difference.chroma(others[n].u, x, cy) * weight; sv[x] += difference.chroma(others[n].v, x, cy) * weight; st[x] += weight
                    }
                }
                for (x in 0 until cw) {
                    output.u[row + x] = ((su[x] + st[x] * 2) / (st[x] * 4)).toByte(); output.v[row + x] = ((sv[x] + st[x] * 2) / (st[x] * 4)).toByte()
                }
            }
        }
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

    private companion object {
        const val TILE = 32
        const val BINS = 16
        const val ANCHOR_WEIGHT = 16
        const val MAX_LUMA = 255 * 16
        const val MIN_EFFECTIVE_FRAMES = 1.25
    }
}

@Suppress("NOTHING_TO_INLINE") private inline fun ByteArray.at(index: Int): Int = this[index].toInt() and 0xff
