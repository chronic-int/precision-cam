package com.precisioncam.core.processing

import java.io.OutputStream
import java.util.concurrent.Callable
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Random access to rows of an opaque sRGB picture, packed as 0xAARRGGBB. Called from one thread. */
interface PixelRows {
    val width: Int
    val height: Int
    fun read(top: Int, rows: Int, into: IntArray)
    /** The rows as the sensor gave them, for judging noise. Differs from [read] only where a source has changed the picture. */
    fun measure(top: Int, rows: Int, into: IntArray) = read(top, rows, into)
    /** The whole picture averaged down by a whole number, with its long side at most [side]. */
    fun reduced(side: Int): Reduced {
        val shrink = max(1, (max(width, height) + side - 1) / side); val w = max(1, width / shrink); val h = max(1, height / shrink)
        val out = IntArray(w * h); val lines = IntArray(width * min(shrink, 4))
        for (y in 0 until h) { val rows = min(shrink, 4); read(y * shrink + (shrink - rows) / 2, rows, lines)
            for (x in 0 until w) { var r = 0; var g = 0; var b = 0; val n = rows * shrink
                for (j in 0 until rows) for (i in 0 until shrink) { val p = lines[j * width + x * shrink + i]; r += p shr 16 and 255; g += p shr 8 and 255; b += p and 255 }
                out[y * w + x] = (255 shl 24) or (r / n shl 16) or (g / n shl 8) or (b / n) } }
        return Reduced(w, h, out)
    }
    /** A small version of the whole picture. Sources that can make one faster than by reading rows should override this. */
    fun overview(): Overview = reduced(Overview.SIDE).let { Overview.of(it.width, it.height, it.pixels) }
}
class Reduced(val width: Int, val height: Int, val pixels: IntArray)
/** YCbCr rows with chroma at half size, for sources that already have them. [top] is always even. */
interface PlanarRows {
    val width: Int
    val height: Int
    fun read(top: Int, rows: Int, luma: FloatArray, blue: FloatArray, red: FloatArray, parallel: (Int, (Int, Int) -> Unit) -> Unit)
    fun measure(top: Int, rows: Int, luma: FloatArray, blue: FloatArray, red: FloatArray, parallel: (Int, (Int, Int) -> Unit) -> Unit) = read(top, rows, luma, blue, red, parallel)
    fun overview(): Overview
}
data class EnhanceReport(val width: Int, val height: Int, val threads: Int, val fineNoise: Double, val coarseNoise: Double,
    val shadowLift: Double, val highlightCut: Double, val blackPoint: Int, val whitePoint: Int, val millis: Long)

/**
 * Finishes a photograph of any size in horizontal strips: measured noise reduction at several scales, detail, local
 * light, and colour. It only reweights what is already in the picture and never invents texture.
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

    /** One strip with its margins. [base] keeps the smoothest luma version, from which local light is read. */
    private class Strip(size: Int, half: Int) {
        val luma = FloatArray(size); val chroma = Array(2) { FloatArray(half) }
        val clean = FloatArray(size); val current = FloatArray(size); val next = FloatArray(size); val scratch = FloatArray(size)
    }
    private class Pixels(private val source: PixelRows) : PlanarRows {
        override val width = source.width; override val height = source.height
        private var pixels = IntArray(0)
        override fun overview() = source.overview()
        override fun read(top: Int, rows: Int, luma: FloatArray, blue: FloatArray, red: FloatArray, parallel: (Int, (Int, Int) -> Unit) -> Unit) = convert(rows, luma, blue, red, parallel) { source.read(top, rows, it) }
        override fun measure(top: Int, rows: Int, luma: FloatArray, blue: FloatArray, red: FloatArray, parallel: (Int, (Int, Int) -> Unit) -> Unit) = convert(rows, luma, blue, red, parallel) { source.measure(top, rows, it) }
        private fun convert(rows: Int, luma: FloatArray, blue: FloatArray, red: FloatArray, parallel: (Int, (Int, Int) -> Unit) -> Unit, fill: (IntArray) -> Unit) {
            if (pixels.size < width * rows) pixels = IntArray(width * rows)
            fill(pixels); val data = pixels; val half = (width + 1) / 2
            parallel((rows + 1) / 2) { start, end -> for (line in start until end) {
                val a = line * 2 * width; val b = min(line * 2 + 1, rows - 1) * width
                for (row in intArrayOf(a, b)) for (x in 0 until width) { val p = data[row + x]; luma[row + x] = 0.299f * (p shr 16 and 255) + 0.587f * (p shr 8 and 255) + 0.114f * (p and 255) }
                for (x in 0 until half) { val x0 = x * 2; val x1 = min(x0 + 1, width - 1); var r = 0; var g = 0; var l = 0
                    for (at in intArrayOf(a + x0, a + x1, b + x0, b + x1)) { val p = data[at]; r += p shr 16 and 255; g += p shr 8 and 255; l += p and 255 }
                    blue[line * half + x] = 128 + (-0.168736f * r - 0.331264f * g + 0.5f * l) / 4; red[line * half + x] = 128 + (0.5f * r - 0.418688f * g - 0.081312f * l) / 4 }
            } }
        }
    }

    fun enhance(source: PixelRows, output: OutputStream, quality: Int = 95, look: PhotoLook = PhotoLook.AUTOMATIC, progress: (Float) -> Unit = {}, cancelled: () -> Boolean = { false }): EnhanceReport =
        enhance(Pixels(source), output, quality, look, progress, cancelled)

    fun enhance(source: PlanarRows, output: OutputStream, quality: Int = 95, look: PhotoLook = PhotoLook.AUTOMATIC, progress: (Float) -> Unit = {}, cancelled: () -> Boolean = { false }): EnhanceReport {
        val started = System.nanoTime(); val width = source.width; val height = source.height; val half = (width + 1) / 2
        val rows = (stripPixels / width / 16 * 16).coerceIn(16, max(16, (height + 15) / 16 * 16))
        val deepest = min(height, rows + 2 * MARGIN); val strip = Strip(width * deepest, half * ((deepest + 1) / 2))
        fun checkpoint() { if (cancelled() || Thread.currentThread().isInterrupted) throw CancellationException("Enhancement cancelled") }
        // Noise, light and colour are judged once for the whole picture, so strips cannot differ visibly.
        val levels = Array(3) { Array(SCALES) { mutableListOf<Double>() } }
        val probe = min(height, min(rows + 2 * MARGIN, 128))
        for (part in listOf(0.15, 0.4, 0.65, 0.9)) {
            checkpoint()
            source.measure(((height - probe) * part).toInt() and 1.inv(), probe, strip.luma, strip.chroma[0], strip.chroma[1], ::rows)
            for (plane in 0..2) {
                val w = if (plane == 0) width else half; val h = if (plane == 0) probe else (probe + 1) / 2
                (if (plane == 0) strip.luma else strip.chroma[plane - 1]).copyInto(strip.current, 0, 0, w * h)
                for (scale in 0 until SCALES) {
                    blur(strip.current, strip.next, strip.scratch, w, h, 1 shl scale)
                    blockNoise(strip.current, strip.next, w, h, levels[plane][scale]); strip.next.copyInto(strip.current, 0, 0, w * h)
                }
            }
        }
        val noise = Array(3) { plane -> FloatArray(SCALES) { level -> levels[plane][level].apply { sort() }.let { if (it.isEmpty()) 0f else it[it.size / 5].toFloat() }.coerceAtMost(12f) } }
        checkpoint()
        val tone = PhotoTone(source.overview(), look, noise[0][1]); val colour = ColourCurve(look)
        val writer = JpegStripWriter(output, width, height, quality, ::parallel)
        var top = 0
        while (top < height) {
            checkpoint()
            val count = min(rows, height - top); val from = max(0, top - MARGIN); val until = min(height, top + count + MARGIN)
            load(source, strip, from, until - from)
            finish(strip, width, height, from, top - from, count, until - from, noise, look, tone, colour)
            writer.write(strip.clean, strip.chroma[0], strip.chroma[1], top - from, count, halved = true)
            top += count; progress(top.toFloat() / height)
        }
        writer.finish()
        return EnhanceReport(width, height, threads, noise[0][0].toDouble(), noise[0][1].toDouble(), tone.shadowLift, tone.highlightCut, tone.black, tone.white, (System.nanoTime() - started) / 1_000_000)
    }

    private fun load(source: PlanarRows, strip: Strip, top: Int, count: Int) = source.read(top, count, strip.luma, strip.chroma[0], strip.chroma[1], ::rows)

    /** Separable 1-4-6-4-1 filter with holes of [step]. */
    private fun blur(from: FloatArray, to: FloatArray, scratch: FloatArray, width: Int, height: Int, step: Int) {
        rows(height) { start, end -> for (y in start until end) { val row = y * width
            fun at(x: Int) = from[row + x.coerceIn(0, width - 1)]
            for (x in 0 until min(2 * step, width)) scratch[row + x] = (at(x - 2 * step) + at(x + 2 * step) + 4 * (at(x - step) + at(x + step)) + 6 * at(x)) * 0.0625f
            for (x in 2 * step until width - 2 * step) { val i = row + x; scratch[i] = (from[i - 2 * step] + from[i + 2 * step] + 4 * (from[i - step] + from[i + step]) + 6 * from[i]) * 0.0625f }
            for (x in max(2 * step, width - 2 * step) until width) scratch[row + x] = (at(x - 2 * step) + at(x + 2 * step) + 4 * (at(x - step) + at(x + step)) + 6 * at(x)) * 0.0625f
        } }
        rows(height) { start, end -> for (y in start until end) {
            val a = max(0, y - 2 * step) * width; val b = max(0, y - step) * width; val c = y * width; val d = min(height - 1, y + step) * width; val e = min(height - 1, y + 2 * step) * width
            for (x in 0 until width) to[c + x] = (scratch[a + x] + scratch[e + x] + 4 * (scratch[b + x] + scratch[d + x]) + 6 * scratch[c + x]) * 0.0625f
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

    /**
     * Adds one scale to [into] and moves on to the next smoother picture. How much of a detail survives depends on the
     * energy of its neighbourhood against the measured noise: edges and texture stand together, noise stands alone.
     */
    private fun shrink(current: FloatArray, smooth: FloatArray, band: FloatArray, into: FloatArray, width: Int, height: Int, step: Int, sigma: Float, strength: Float, boost: Float) {
        rows(height) { start, end -> for (i in start * width until end * width) { band[i] = current[i] - smooth[i]; current[i] = smooth[i] } }
        val floor = sigma * sigma * strength
        rows(height) { start, end ->
            val columns = FloatArray(width)
            for (y in start until end) {
                val up = max(0, y - step) * width; val row = y * width; val down = min(height - 1, y + step) * width
                for (x in 0 until width) { val a = band[up + x]; val b = band[row + x]; val c = band[down + x]; columns[x] = a * a + 2 * b * b + c * c }
                for (x in 0 until width) {
                    val value = band[row + x]
                    if (floor == 0f) { into[row + x] += value + (boost * value).coerceIn(-12f, 12f); continue }
                    val energy = (columns[if (x < step) 0 else x - step] + 2 * columns[x] + columns[if (x + step >= width) width - 1 else x + step]) * 0.0625f + 0.01f
                    val keep = if (energy <= floor) 0f else (energy - floor) / energy
                    // Extra contrast uses only detail that clearly rises above the noise, and is bounded against halos.
                    into[row + x] += value * keep + (boost * value * keep * keep).coerceIn(-12f, 12f)
                }
            }
        }
    }

    private fun finish(strip: Strip, width: Int, height: Int, from: Int, first: Int, count: Int, depth: Int, noise: Array<FloatArray>, look: PhotoLook, tone: PhotoTone, colour: ColourCurve) {
        // Each scale is separated, cleaned and added up in turn, so only one scale is ever held in memory.
        val size = width * depth
        strip.luma.copyInto(strip.current, 0, 0, size); strip.clean.fill(0f, 0, size)
        for (scale in 0 until SCALES) {
            blur(strip.current, strip.next, strip.scratch, width, depth, 1 shl scale)
            shrink(strip.current, strip.next, strip.scratch, strip.clean, width, depth, 1 shl scale, noise[0][scale], LUMA_FLOOR[scale] * look.denoise, DETAIL[scale] * look.detail)
        }
        val half = (width + 1) / 2; val halfDepth = (depth + 1) / 2
        // Brightness before the tone change decides the colour gain, so keep it at half size.
        rows((count + 1) / 2) { start, end ->
            val slopes = FloatArray(width); val offsets = FloatArray(width)
            for (line in start until end) for (part in 0..1) {
                val y = first + line * 2 + part; if (y >= first + count) continue
                val row = y * width; tone.base(from + y, width, height, slopes, offsets)
                val fromCentre = (from + y + 0.5f) / height - 0.5f
                for (x in 0 until width) {
                    val value = strip.clean[row + x] + strip.current[row + x]; val base = slopes[x] * value + offsets[x]
                    // Beside a strong edge the slope is close to one, and more contrast there would only draw a glow along it.
                    val texture = 1 - slopes[x] * slopes[x]; val boost = tone.detail(base) * (1 + look.clarity)
                    var result = tone.level(base) + (value - base) * (if (boost > 1) 1 + (boost - 1) * texture else boost)
                    if (look.vignette != 0f) { val across = (x + 0.5f) / width - 0.5f; result *= 1 - look.vignette * 1.6f * (across * across + fromCentre * fromCentre) }
                    strip.scratch[row + x] = value; strip.clean[row + x] = result.coerceIn(0f, 255f)
                }
            }
        }
        for (plane in 0..1) {
            val data = strip.chroma[plane]; val area = half * halfDepth
            data.copyInto(strip.current, 0, 0, area); data.fill(0f, 0, area)
            for (scale in 0 until SCALES) {
                blur(strip.current, strip.next, strip.luma, half, halfDepth, 1 shl scale)
                shrink(strip.current, strip.next, strip.luma, data, half, halfDepth, 1 shl scale, noise[plane + 1][scale], CHROMA_FLOOR[scale] * look.denoise, 0f)
            }
            for (i in 0 until area) data[i] += strip.current[i]
        }
        val (blue, red) = strip.chroma
        rows((count + 1) / 2) { start, end -> for (line in start until end) {
            val y = first / 2 + line; val row = y * half; val above = (first + line * 2) * width
            for (x in 0 until half) {
                val before = strip.scratch[above + x * 2]; val after = strip.clean[above + x * 2]
                // Colour follows the light, a little less than proportionally.
                val gain = if (before < 4f) 1f else (1 + (after / before - 1) * 0.8f).coerceIn(0.6f, 1.8f)
                val b = blue[row + x] - 128; val r = red[row + x] - 128; val strength = gain * colour.gain(b, r); val share = if (look.saturation == -1f) 0f else before / 255f
                blue[row + x] = (128 + b * strength + tone.blueShift * share).coerceIn(0f, 255f); red[row + x] = (128 + r * strength + tone.redShift * share).coerceIn(0f, 255f)
            }
        } }
    }
    private companion object {
        /** Covers the filters' reach at every scale: three times 4 and twice 1+2 pixels, doubled for half-size chroma. */
        const val MARGIN = 48
        const val SCALES = 3
        /** Digital zoom and the phone's own smoothing move noise to coarser scales, so each scale is measured and cleaned. */
        val LUMA_FLOOR = floatArrayOf(1.6f, 1.4f, 1.2f)
        val CHROMA_FLOOR = floatArrayOf(3.4f, 3.2f, 2.8f)
        val DETAIL = floatArrayOf(0.55f, 0.35f, 0.12f)
    }
}
