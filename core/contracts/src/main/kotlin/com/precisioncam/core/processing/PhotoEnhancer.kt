package com.precisioncam.core.processing

import java.io.OutputStream
import java.util.concurrent.Callable
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Random access to rows of an opaque sRGB picture, packed as 0xAARRGGBB. Called from one thread. */
interface PixelRows {
    val width: Int
    val height: Int
    fun read(top: Int, rows: Int, into: IntArray)
}
data class EnhanceReport(val width: Int, val height: Int, val threads: Int, val fineNoise: Double, val coarseNoise: Double,
    val shadowLift: Double, val blackPoint: Int, val whitePoint: Int, val millis: Long)

/**
 * Improves a finished photograph of any size in horizontal strips: measured noise reduction, edge contrast
 * and tone. It only reweights detail that is already in the picture and never invents texture.
 */
class PhotoEnhancer(private val threads: Int, private val stripPixels: Int = 8_000_000) : AutoCloseable {
    init { require(threads in 1..64 && stripPixels >= 65_536) }
    private val pool = if (threads == 1) null else Executors.newFixedThreadPool(threads) { Thread(it, "photo-enhancer") }
    override fun close() { pool?.shutdownNow() }

    private fun parallel(count: Int, block: (Int) -> Unit) {
        val workers = pool
        if (workers == null || count < 2) { for (index in 0 until count) block(index); return }
        try { workers.invokeAll((0 until count).map { Callable { block(it) } }).forEach { it.get() } }
        catch (error: ExecutionException) { throw error.cause ?: error }
        catch (_: InterruptedException) { Thread.currentThread().interrupt(); throw CancellationException("Enhancement cancelled") }
    }
    private fun rows(count: Int, block: (Int, Int) -> Unit) {
        val bands = min(count, threads * 3)
        parallel(bands) { band -> block((count.toLong() * band / bands).toInt(), (count.toLong() * (band + 1) / bands).toInt()) }
    }

    /** One strip with its margins, in YCbCr, plus the two smoothed versions of each plane. */
    private class Strip(size: Int) {
        val pixels = IntArray(size); val planes = Array(3) { FloatArray(size) }
        val smooth = Array(3) { FloatArray(size) }; val base = Array(3) { FloatArray(size) }; val scratch = FloatArray(size)
    }

    fun enhance(source: PixelRows, output: OutputStream, quality: Int = 95, progress: (Float) -> Unit = {}, cancelled: () -> Boolean = { false }): EnhanceReport {
        val started = System.nanoTime(); val width = source.width; val height = source.height
        val rows = (stripPixels / width / 16 * 16).coerceIn(16, max(16, (height + 15) / 16 * 16))
        val strip = Strip(width * min(height, rows + 2 * MARGIN))
        fun checkpoint() { if (cancelled() || Thread.currentThread().isInterrupted) throw CancellationException("Enhancement cancelled") }
        // Tone and noise are measured once for the whole picture, so strips cannot differ visibly.
        val histogram = IntArray(256); val levels = Array(3) { Array(2) { mutableListOf<Double>() } }
        val probe = min(height, min(rows + 2 * MARGIN, 96))
        for (part in listOf(0.15, 0.4, 0.65, 0.9)) {
            checkpoint()
            load(source, strip, ((height - probe) * part).toInt(), probe)
            for (index in 0 until width * probe step 5) histogram[strip.planes[0][index].toInt().coerceIn(0, 255)]++
            for (plane in 0..2) { blockNoise(strip.planes[plane], strip.smooth[plane], width, probe, levels[plane][0]); blockNoise(strip.smooth[plane], strip.base[plane], width, probe, levels[plane][1]) }
        }
        val noise = Array(3) { plane -> FloatArray(2) { level -> levels[plane][level].apply { sort() }.let { if (it.isEmpty()) 0f else it[it.size / 5].toFloat() }.coerceAtMost(12f) } }
        val total = histogram.sum()
        fun percentile(share: Double): Int { var seen = 0; for (value in 0..255) { seen += histogram[value]; if (seen >= total * share) return value }; return 255 }
        val white = max(percentile(0.998), 236); val median = percentile(0.5); val dark = ((92 - median) / 60.0).coerceIn(0.0, 1.0)
        // A dark picture is opened, never pushed further into black.
        val black = min(percentile(0.002), (14 * (1 - dark)).toInt())
        // Less lift when the shadows are noisy.
        val lift = 0.7 * dark / (1 + noise[0][1] / 2)
        val curve = FloatArray(1025) { val v = ((it / 4.0 - black) / (white - black)).coerceIn(0.0, 1.0); val r = 1 - v; (255 * min(1.0, v * (1 + lift * r * r * r))).toFloat() }
        val writer = JpegStripWriter(output, width, height, quality, ::parallel)
        var top = 0
        while (top < height) {
            checkpoint()
            val count = min(rows, height - top); val from = max(0, top - MARGIN); val until = min(height, top + count + MARGIN)
            load(source, strip, from, until - from)
            finish(strip, width, top - from, count, noise, curve)
            writer.write(strip.planes[0], strip.planes[1], strip.planes[2], (top - from) * width, count)
            top += count; progress(top.toFloat() / height)
        }
        writer.finish()
        return EnhanceReport(width, height, threads, noise[0][0].toDouble(), noise[0][1].toDouble(), lift, black, white, (System.nanoTime() - started) / 1_000_000)
    }

    private fun load(source: PixelRows, strip: Strip, top: Int, count: Int) {
        val width = source.width
        source.read(top, count, strip.pixels)
        val (luma, blue, red) = strip.planes
        rows(count) { start, end -> for (index in start * width until end * width) {
            val p = strip.pixels[index]; val r = p shr 16 and 255; val g = p shr 8 and 255; val b = p and 255
            luma[index] = 0.299f * r + 0.587f * g + 0.114f * b
            blue[index] = 128 - 0.168736f * r - 0.331264f * g + 0.5f * b
            red[index] = 128 + 0.5f * r - 0.418688f * g - 0.081312f * b
        } }
        for (plane in 0..2) { blur(strip.planes[plane], strip.smooth[plane], strip.scratch, width, count, 1); blur(strip.smooth[plane], strip.base[plane], strip.scratch, width, count, 2) }
    }

    /** Separable 1-4-6-4-1 filter with holes of [step]. */
    private fun blur(from: FloatArray, to: FloatArray, scratch: FloatArray, width: Int, height: Int, step: Int) {
        rows(height) { start, end -> for (y in start until end) { val row = y * width
            fun at(x: Int) = from[row + x.coerceIn(0, width - 1)]
            for (x in 0 until min(2 * step, width)) scratch[row + x] = (at(x - 2 * step) + at(x + 2 * step) + 4 * (at(x - step) + at(x + step)) + 6 * at(x)) / 16
            for (x in 2 * step until width - 2 * step) { val i = row + x; scratch[i] = (from[i - 2 * step] + from[i + 2 * step] + 4 * (from[i - step] + from[i + step]) + 6 * from[i]) / 16 }
            for (x in max(2 * step, width - 2 * step) until width) scratch[row + x] = (at(x - 2 * step) + at(x + 2 * step) + 4 * (at(x - step) + at(x + step)) + 6 * at(x)) / 16
        } }
        rows(height) { start, end -> for (y in start until end) {
            val a = max(0, y - 2 * step) * width; val b = max(0, y - step) * width; val c = y * width; val d = min(height - 1, y + step) * width; val e = min(height - 1, y + 2 * step) * width
            for (x in 0 until width) to[c + x] = (scratch[a + x] + scratch[e + x] + 4 * (scratch[b + x] + scratch[d + x]) + 6 * scratch[c + x]) / 16
        } }
    }

    /** Detail energy of small blocks. The quietest fifth of a photograph shows its noise, not its texture. */
    private fun blockNoise(fine: FloatArray, coarse: FloatArray, width: Int, height: Int, into: MutableList<Double>) {
        val stride = max(16, width / 160 / 16 * 16)
        for (y in 8..height - 24 step 16) for (x in 8..width - 24 step stride) {
            var energy = 0.0; var mean = 0f
            for (j in 0 until 16) for (i in 0 until 16) { val at = (y + j) * width + x + i; val d = fine[at] - coarse[at]; energy += d * d; mean += fine[at] }
            // Clipped blocks have no noise to measure.
            if (mean / 256 in 6f..249f) into += sqrt(energy / 256)
        }
    }

    private fun finish(strip: Strip, width: Int, first: Int, count: Int, noise: Array<FloatArray>, curve: FloatArray) {
        val (luma, blue, red) = strip.planes
        fun energy(value: Float, factor: Float) = (value * factor).let { it * it } + 0.02f
        val l1 = energy(noise[0][0], 2.2f); val l2 = energy(noise[0][1], 1.6f)
        val b1 = energy(noise[1][0], 4f); val b2 = energy(noise[1][1], 3f); val r1 = energy(noise[2][0], 4f); val r2 = energy(noise[2][1], 3f)
        rows(count) { start, end -> for (index in (first + start) * width until (first + end) * width) {
            fun shrink(value: Float, floor: Float): Float { val square = value * value; return value * square / (square + floor) }
            val fine = luma[index] - strip.smooth[0][index]; val coarse = strip.smooth[0][index] - strip.base[0][index]
            val clean = strip.base[0][index] + shrink(fine, l1) + shrink(coarse, l2)
            // Extra edge contrast uses only detail that survived noise reduction, and is bounded against halos.
            val detail = (0.7f * shrink(fine, l1 * 2) + 0.35f * shrink(coarse, l2 * 2)).coerceIn(-14f, 14f)
            val value = (clean + detail).coerceIn(0f, 255f)
            val position = value * 4; val low = position.toInt().coerceAtMost(1023); val toned = curve[low] + (curve[low + 1] - curve[low]) * (position - low)
            val gain = if (value < 4f) 1f else (1 + (toned / value - 1) * 0.8f).coerceIn(0.8f, 1.6f)
            luma[index] = toned
            blue[index] = (128 + gain * (strip.base[1][index] - 128 + shrink(blue[index] - strip.smooth[1][index], b1) + shrink(strip.smooth[1][index] - strip.base[1][index], b2))).coerceIn(0f, 255f)
            red[index] = (128 + gain * (strip.base[2][index] - 128 + shrink(red[index] - strip.smooth[2][index], r1) + shrink(strip.smooth[2][index] - strip.base[2][index], r2))).coerceIn(0f, 255f)
        } }
    }
    private companion object { const val MARGIN = 16 }
}
