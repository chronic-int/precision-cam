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
    val shadowLift: Double, val highlightCut: Double, val blackPoint: Int, val whitePoint: Int, val millis: Long,
    /** Scales at which noise was removed. More than three only in a picture that was enlarged. */ val scales: Int = 3)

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
    private class Strip(size: Int, half: Int, probe: Boolean = false) {
        val luma = FloatArray(size); val chroma = Array(2) { FloatArray(half) }; val light = FloatArray(half)
        val clean = FloatArray(size); val current = FloatArray(size); val scratch = FloatArray(size); val next = FloatArray(if (probe) size else 0)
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

    /**
     * [enlarged] says how many times the picture was stretched by digital zoom, because its grain grew as much. Null when
     * nobody knows; the picture is then judged by its noise.
     */
    fun enhance(source: PixelRows, output: OutputStream, quality: Int = 95, look: PhotoLook = PhotoLook.AUTOMATIC, enlarged: Float? = null, progress: (Float) -> Unit = {}, cancelled: () -> Boolean = { false }): EnhanceReport =
        enhance(Pixels(source), output, quality, look, enlarged, progress, cancelled)

    fun enhance(source: PlanarRows, output: OutputStream, quality: Int = 95, look: PhotoLook = PhotoLook.AUTOMATIC, enlarged: Float? = null, progress: (Float) -> Unit = {}, cancelled: () -> Boolean = { false }): EnhanceReport {
        val started = System.nanoTime(); val width = source.width; val height = source.height; val half = (width + 1) / 2
        fun checkpoint() { if (cancelled() || Thread.currentThread().isInterrupted) throw CancellationException("Enhancement cancelled") }
        // Noise, light and colour are judged once for the whole picture, so strips cannot differ visibly.
        val grain = grain(source, enlarged, ::checkpoint); val margin = MARGIN[grain.scales - SCALES]
        val rows = (stripPixels / width / 16 * 16).coerceIn(16, max(16, (height + 15) / 16 * 16))
        val deepest = min(height, rows + 2 * margin); val strip = Strip(width * deepest, half * ((deepest + 1) / 2))
        checkpoint()
        val tone = PhotoTone(source.overview(), look, grain.level(0, 1 + grain.shift)); val colour = ColourCurve(look)
        val writer = JpegStripWriter(output, width, height, quality, ::parallel)
        var top = 0
        while (top < height) {
            checkpoint()
            val count = min(rows, height - top); val from = max(0, top - margin); val until = min(height, top + count + margin)
            load(source, strip, from, until - from)
            finish(strip, width, height, from, top - from, count, until - from, grain, look, tone, colour)
            writer.write(strip.clean, strip.chroma[0], strip.chroma[1], top - from, count, halved = true)
            top += count; progress(top.toFloat() / height)
        }
        writer.finish()
        return EnhanceReport(width, height, threads, grain.level(0, 0).toDouble(), grain.level(0, 1).toDouble(), tone.shadowLift, tone.highlightCut, tone.black, tone.white, (System.nanoTime() - started) / 1_000_000, grain.scales)
    }

    /** Writes the picture as it is, for one that only had to be cut. */
    fun copy(source: PixelRows, output: OutputStream, quality: Int) {
        val picture = Pixels(source); val width = source.width; val height = source.height; val half = (width + 1) / 2
        val rows = (stripPixels / width / 16 * 16).coerceIn(16, max(16, (height + 15) / 16 * 16)).coerceAtMost(256); val strip = min(rows, height)
        val luma = FloatArray(width * strip); val blue = FloatArray(half * ((strip + 1) / 2)); val red = FloatArray(blue.size); val writer = JpegStripWriter(output, width, height, quality, ::parallel)
        for (top in 0 until height step rows) { val count = min(rows, height - top); picture.read(top, count, luma, blue, red, ::rows); writer.write(luma, blue, red, 0, count, halved = true) }
        writer.finish()
    }

    private fun load(source: PlanarRows, strip: Strip, top: Int, count: Int) = source.read(top, count, strip.luma, strip.chroma[0], strip.chroma[1], ::rows)

    /** One row of the 1-4-6-4-1 filter with holes of [step]. */
    private fun across(from: FloatArray, row: Int, to: FloatArray, out: Int, width: Int, step: Int) {
        fun at(x: Int) = from[row + x.coerceIn(0, width - 1)]
        for (x in 0 until min(2 * step, width)) to[out + x] = (at(x - 2 * step) + at(x + 2 * step) + 4 * (at(x - step) + at(x + step)) + 6 * at(x)) * 0.0625f
        val a = row - 2 * step; val b = row - step; val d = row + step; val e = row + 2 * step
        for (x in 2 * step until width - 2 * step) to[out + x] = (from[a + x] + from[e + x] + 4 * (from[b + x] + from[d + x]) + 6 * from[row + x]) * 0.0625f
        for (x in max(2 * step, width - 2 * step) until width) to[out + x] = (at(x - 2 * step) + at(x + 2 * step) + 4 * (at(x - step) + at(x + step)) + 6 * at(x)) * 0.0625f
    }
    /** Separable 1-4-6-4-1 filter with holes of [step]. */
    private fun blur(from: FloatArray, to: FloatArray, scratch: FloatArray, width: Int, height: Int, step: Int) {
        rows(height) { start, end -> for (y in start until end) across(from, y * width, scratch, y * width, width, step) }
        rows(height) { start, end -> for (y in start until end) {
            val a = max(0, y - 2 * step) * width; val b = max(0, y - step) * width; val c = y * width; val d = min(height - 1, y + step) * width; val e = min(height - 1, y + 2 * step) * width
            for (x in 0 until width) to[c + x] = (scratch[a + x] + scratch[e + x] + 4 * (scratch[b + x] + scratch[d + x]) + 6 * scratch[c + x]) * 0.0625f
        } }
    }

    /** Detail energy and brightness of blocks. */
    private class Samples { val energy = mutableListOf<Double>(); val light = mutableListOf<Float>()
        /** The quietest fifth of a photograph shows its noise, not its texture. */
        private val measured: Float by lazy { energy.sorted().let { if (it.isEmpty()) 0f else it[it.size / 5].toFloat() }.coerceAtMost(12f) }
        var limit = Float.MAX_VALUE
        val level: Float get() = min(measured, limit)
        /** Noise at every brightness. Shadows, which the phone has already brightened, usually carry more of it. */
        fun byLight(most: Float = 2.5f): FloatArray {
            val found = (0 until BANDS).map { band -> energy.indices.filter { (light[it] * BANDS / 256).toInt() == band }.map { energy[it] }.sorted().let { if (it.size < 24) null else it[if (most > 2.5f) it.size / 2 else it.size / 5].toFloat().coerceIn(level * 0.6f, level * most).coerceAtMost(if (most > 2.5f) 24f else 12f) } }
            val known = found.indices.filter { found[it] != null }; if (known.isEmpty()) return FloatArray(256) { level }
            fun band(at: Int) = found[known.minByOrNull { kotlin.math.abs(it - at) }!!]!!
            return FloatArray(256) { val p = ((it + 0.5f) * BANDS / 256 - 0.5f).coerceIn(0f, BANDS - 1f); val i = min(p.toInt(), BANDS - 2); band(i) * (1 - (p - i)) + band(i + 1) * (p - i) }
        }
    }
    /** [shift] is how many scales the finest real detail moved up when the picture was enlarged. */
    private class Grain(private val samples: Array<Array<Samples>>, val scales: Int) {
        val shift = scales - SCALES
        fun level(plane: Int, scale: Int) = samples[plane][scale].level
        /**
         * Almost without light, black hides noise and everything else is full of it, so the quietest places say nothing about
         * the rest. Colour noise proves it, because texture has none. A daylight picture with noisy shadows is not such a scene. Its grains are also single and far stronger than its average.
         */
        val dark = samples[0][0].light.let { seen -> seen.count { it < 48f } > seen.size / 2 } && (1..2).all { plane -> samples[plane][0].let { it.level > 0.04f && it.byLight(6f).max() > it.level * 2 } } && samples[0][0].byLight(6f).max() > level(0, 0) * 2
        val rough = dark || level(1, 1) + level(2, 1) > 2.6f
        /** Fine texture and noise look alike at one brightness, so only colour and enlarged pictures are judged by brightness. */
        val tables = Array(3) { plane -> Array(scales) { scale -> if (plane > 0 || shift > 0 || dark) samples[plane][scale].byLight(if (dark) 6f else 2.5f) else FloatArray(256) { level(0, scale) } } }
    }
    private fun grain(source: PlanarRows, enlarged: Float?, checkpoint: () -> Unit): Grain {
        val width = source.width; val height = source.height; val half = (width + 1) / 2
        val most = if (enlarged != null && enlarged < 1.3f) SCALES else MOST
        val probe = min(height, if (most > SCALES) 256 else 128); val strip = Strip(width * probe, half * ((probe + 1) / 2), probe = true)
        val samples = Array(3) { Array(most) { Samples() } }
        for (part in listOf(0.15, 0.4, 0.65, 0.9)) {
            checkpoint()
            source.measure(((height - probe) * part).toInt() and 1.inv(), probe, strip.luma, strip.chroma[0], strip.chroma[1], ::rows)
            halve(strip.luma, strip.light, width, probe)
            for (plane in 0..2) {
                val w = if (plane == 0) width else half; val h = if (plane == 0) probe else (probe + 1) / 2
                (if (plane == 0) strip.luma else strip.chroma[plane - 1]).copyInto(strip.current, 0, 0, w * h); var fine = strip.current; var broad = strip.next
                for (scale in 0 until most) {
                    blur(fine, broad, strip.scratch, w, h, 1 shl scale)
                    blockNoise(fine, broad, if (plane == 0) strip.luma else strip.light, w, h, 16 shl max(0, scale - 2), samples[plane][scale]); val last = fine; fine = broad; broad = last
                }
            }
        }
        // Grain has one peak over the scales. What grows again beyond it is texture, and is not cleaned as if it were grain.
        val peak = (0 until most).first { it == most - 1 || samples[0][it + 1].level < samples[0][it].level }
        val wanted = when {
            // The peak also tells how far the grain was really stretched: some phones zoom by reading more of the sensor's own pixels.
            enlarged != null -> min(peak, if (enlarged < 1.3f) 0 else if (enlarged < 2.2f) 1 else 2)
            // A camera's own noise is strongest in the finest scale. Noise that grows with the scale, in colour too, was stretched.
            else -> { val fine = samples[0][0].level; val coarse = samples[0][2].level; val colour = min(samples[1][2].level, samples[2][2].level)
                if (coarse < 0.8f || colour < 0.4f || coarse < fine * 1.2f) 0 else if (coarse < fine * 2) 1 else 2 }
        }
        // Coarse scales need wide margins, which must not outweigh the strip itself on a phone with little memory.
        val scales = (SCALES + wanted downTo SCALES).first { it == SCALES || stripPixels / width >= MARGIN[it - SCALES] }
        if (scales > SCALES) for (plane in samples) { var fallen = false
            for (scale in 1 until most) { if (plane[scale].level < plane[scale - 1].level) fallen = true; if (fallen) plane[scale].limit = plane[scale - 1].level } }
        return Grain(samples, scales)
    }
    private fun halve(from: FloatArray, to: FloatArray, width: Int, height: Int) { val half = (width + 1) / 2
        rows((height + 1) / 2) { start, end -> for (y in start until end) { val a = y * 2 * width; val b = min(y * 2 + 1, height - 1) * width
            for (x in 0 until half) { val x1 = min(x * 2 + 1, width - 1); to[y * half + x] = (from[a + x * 2] + from[a + x1] + from[b + x * 2] + from[b + x1]) / 4 } } } }

    private fun blockNoise(fine: FloatArray, coarse: FloatArray, light: FloatArray, width: Int, height: Int, side: Int, into: Samples) {
        val stride = max(side, width / 160 / 16 * 16); val lines = (8..height - side - 8 step side).toList(); val found = arrayOfNulls<DoubleArray>(lines.size)
        parallel(lines.size) { index -> val y = lines[index]; val row = DoubleArray(((width - side - 16) / stride + 1).coerceAtLeast(0) * 2); var n = 0
            for (x in 8..width - side - 8 step stride) {
                var energy = 0.0; var mean = 0f; var bright = 0f
                for (j in 0 until side) for (i in 0 until side) { val at = (y + j) * width + x + i; val d = fine[at] - coarse[at]; energy += d * d; mean += fine[at]; bright += light[at] }
                // Clipped blocks have no noise to measure.
                val area = side * side; if (mean / area in 6f..249f) { row[n++] = sqrt(energy / area); row[n++] = (bright / area).coerceIn(0f, 255f).toDouble() }
            }
            found[index] = row.copyOf(n) }
        for (row in found) for (i in row!!.indices step 2) { into.energy += row[i]; into.light += row[i + 1].toFloat() }
    }

    /**
     * Takes one scale out of [from]: its cleaned detail is added to [into] and the smoother picture is left in [to]. How much of
     * a detail survives depends on the energy of its neighbourhood against the measured noise: edges and texture stand together,
     * noise stands alone. [noise] gives the noise for each brightness, which is read from [light], or from the smoother picture itself.
     *
     * Every worker carries its own few rows through all the steps at once, because fetching a large picture from memory
     * again for each step takes a phone far longer than the arithmetic.
     */
    private fun separate(from: FloatArray, to: FloatArray, into: FloatArray, width: Int, height: Int, step: Int, noise: FloatArray, light: FloatArray, strength: Float, boost: Float, lone: Boolean = false, rest: Float = 0f) {
        val floors = FloatArray(256) { noise[it] * noise[it] * strength }; val reach = if (lone) 2 * step else step
        rows(height) { start, end ->
            val across = 4 * step + 1; val wide = FloatArray(across * width); val kept = 2 * reach + 1; val band = FloatArray(kept * width)
            val spare = FloatArray(width); val columns = FloatArray(width); val lines = IntArray(5)
            var ready = max(0, start - reach - 2 * step); var next = max(0, start - reach)
            for (y in start until end) {
                while (next <= min(height - 1, y + reach)) {
                    while (ready <= min(height - 1, next + 2 * step)) { across(from, ready * width, wide, ready % across * width, width, step); ready++ }
                    for (k in 0..4) lines[k] = (next + (k - 2) * step).coerceIn(0, height - 1) % across * width
                    // Rows of a neighbouring worker are needed for the surroundings only; it writes them itself.
                    val own = next in start until end; val smooth = if (own) to else spare; val at = if (own) next * width else 0; val row = next * width; val b = next % kept * width
                    val l0 = lines[0]; val l1 = lines[1]; val l2 = lines[2]; val l3 = lines[3]; val l4 = lines[4]
                    for (x in 0 until width) smooth[at + x] = (wide[l0 + x] + wide[l4 + x] + 4 * (wide[l1 + x] + wide[l3 + x]) + 6 * wide[l2 + x]) * 0.0625f
                    for (x in 0 until width) band[b + x] = from[row + x] - smooth[at + x]
                    next++
                }
                val up = max(0, y - step) % kept * width; val middle = y % kept * width; val down = min(height - 1, y + step) % kept * width; val row = y * width
                for (x in 0 until width) { val a = band[up + x]; val b = band[middle + x]; val c = band[down + x]; columns[x] = a * a + 2 * b * b + c * c }
                // Nearly all of a picture lies away from its edges, where nothing has to be asked.
                val plain = !lone && width > 4 * step; var x = 0
                while (x < width) {
                    if (plain && x == step) {
                        while (x < width - step) {
                            val value = band[middle + x]; val shade = light[row + x].toInt(); val floor = floors[if (shade < 0) 0 else if (shade > 255) 255 else shade]
                            val energy = (columns[x - step] + 2 * columns[x] + columns[x + step]) * 0.0625f + 0.01f
                            val keep = if (energy <= floor) 0f else 1 - floor / energy; var more = if (floor == 0f) boost * value else boost * value * keep * keep
                            if (more > 12f) more = 12f else if (more < -12f) more = -12f
                            into[row + x] += value * (rest + (1 - rest) * keep) + more; x++
                        }
                        continue
                    }
                    val value = if (lone) supported(band, kept, width, height, x, y, step) else band[middle + x]; val floor = floors[light[row + x].toInt().coerceIn(0, 255)]
                    if (floor == 0f) { into[row + x] += value + (boost * value).coerceIn(-12f, 12f); x++; continue }
                    val energy = (columns[if (x < step) 0 else x - step] + 2 * columns[x] + columns[if (x + step >= width) width - 1 else x + step]) * 0.0625f + 0.01f
                    val keep = if (energy <= floor) 0f else (energy - floor) / energy; val part = rest + (1 - rest) * keep
                    // Extra contrast uses only detail that clearly rises above the noise, and is bounded against halos.
                    into[row + x] += value * part + (boost * value * keep * keep).coerceIn(-12f, 12f); x++
                }
            }
        }
    }

    /**
     * Edges and lines go on to both sides of a point; a grain that zoom has stretched stands alone, even where it sits
     * on an edge and shares its energy. So a point may only be as strong as its best supported direction, and a little more.
     * [band] holds the last [kept] rows, each at its number modulo that.
     */
    private fun supported(band: FloatArray, kept: Int, width: Int, height: Int, x: Int, y: Int, step: Int): Float {
        val value = band[y % kept * width + x]; val size = kotlin.math.abs(value); if (size < 1f) return value
        val side = if (value < 0) -1f else 1f; var best = 0f
        for (k in ACROSS.indices) {
            val dx = ACROSS[k] * step; val dy = DOWN[k] * step
            val a = band[(y + dy).coerceIn(0, height - 1) % kept * width + (x + dx).coerceIn(0, width - 1)] * side; if (a <= best) continue
            val b = band[(y - dy).coerceIn(0, height - 1) % kept * width + (x - dx).coerceIn(0, width - 1)] * side
            best = max(best, min(a, b)); if (best >= size) return value
        }
        return side * min(size, best * 1.15f + size * 0.2f)
    }

    private fun finish(strip: Strip, width: Int, height: Int, from: Int, first: Int, count: Int, depth: Int, grain: Grain, look: PhotoLook, tone: PhotoTone, colour: ColourCurve) {
        // Each scale is separated, cleaned and added up in turn, so only one scale is ever held in memory.
        val size = width * depth
        strip.clean.fill(0f, 0, size); var rough = strip.luma; var smooth = strip.current
        val shift = grain.shift
        for (scale in 0 until grain.scales) {
            // Below the finest scale that holds real detail there is only stretched noise and the smoothness of edges.
            separate(rough, smooth, strip.clean, width, depth, 1 shl scale, grain.tables[0][scale], smooth,
                (if (scale < shift) STRETCHED else LUMA_FLOOR[scale - shift]) * look.denoise * (if (grain.dark) DARK else 1f), if (scale < shift || grain.dark && scale == 0) 0f else DETAIL[scale - shift] * look.detail, lone = shift > 0 && scale <= shift || grain.rough && scale < 2, rest = if (shift > 0 || grain.rough) 0f else REST * look.denoise.coerceAtMost(1f))
            val last = rough; rough = smooth; smooth = last
        }
        halve(rough, strip.light, width, depth); val base = rough
        val half = (width + 1) / 2; val halfDepth = (depth + 1) / 2
        // Brightness before the tone change decides the colour gain, so keep it at half size.
        rows((count + 1) / 2) { start, end ->
            val slopes = FloatArray(width); val offsets = FloatArray(width)
            for (line in start until end) for (part in 0..1) {
                val y = first + line * 2 + part; if (y >= first + count) continue
                val row = y * width; tone.base(from + y, width, height, slopes, offsets)
                val fromCentre = (from + y + 0.5f) / height - 0.5f
                for (x in 0 until width) {
                    val value = strip.clean[row + x] + base[row + x]; val broad = slopes[x] * value + offsets[x]
                    // Beside a strong edge the slope is close to one, and more contrast there would only draw a glow along it.
                    val texture = 1 - slopes[x] * slopes[x]; val place = tone.place(broad); val boost = tone.detail(place) * (1 + look.clarity)
                    var result = tone.level(place) + (value - broad) * (if (boost > 1) 1 + (boost - 1) * texture else boost)
                    if (look.vignette != 0f) { val across = (x + 0.5f) / width - 0.5f; result *= 1 - look.vignette * 1.6f * (across * across + fromCentre * fromCentre) }
                    strip.scratch[row + x] = value; strip.clean[row + x] = result.coerceIn(0f, 255f)
                }
            }
        }
        for (plane in 0..1) {
            val data = strip.chroma[plane]; val area = half * halfDepth
            strip.luma.fill(0f, 0, area); rough = data; smooth = strip.current
            for (scale in 0 until grain.scales) {
                separate(rough, smooth, strip.luma, half, halfDepth, 1 shl scale, grain.tables[plane + 1][scale], strip.light, CHROMA_FLOOR[max(0, scale - shift)] * look.denoise * (if (grain.dark) DARK else if (grain.rough) 1.2f else 1f), 0f, lone = shift > 0 && scale <= shift || grain.rough)
                val last = rough; rough = smooth; smooth = last
            }
            val rest = rough; rows(halfDepth) { start, end -> for (i in start * half until end * half) data[i] = strip.luma[i] + rest[i] }
        }
        val (blue, red) = strip.chroma
        rows((count + 1) / 2) { start, end -> for (line in start until end) {
            val y = first / 2 + line; val row = y * half; val above = (first + line * 2) * width
            for (x in 0 until half) {
                val before = strip.scratch[above + x * 2]; val after = strip.clean[above + x * 2]
                // Colour follows the light, a little less than proportionally.
                val gain = if (before < 4f) 1f else (1 + (after / before - 1) * 0.8f).coerceIn(0.6f, 1.8f)
                val b = blue[row + x] - 128; val r = red[row + x] - 128; val strength = gain * colour.gain(b, r) * (if (grain.dark) (strip.light[row + x] / 28f).coerceIn(0.25f, 1f) else 1f); 
                // A clipped light has no colour left to correct: shifting it would only tint it.
                val share = if (look.saturation == -1f) 0f else before / 255f * ((250f - before) / 30f).coerceIn(0f, 1f)
                blue[row + x] = (128 + b * strength + tone.blueShift * share).coerceIn(0f, 255f); red[row + x] = (128 + r * strength + tone.redShift * share).coerceIn(0f, 255f)
            }
        } }
    }
    private companion object {
        const val SCALES = 3
        /** With the two scales that only enlarged pictures use. */
        const val MOST = 5
        /** Covers the filters' reach with three, four and five scales: twice every step and the last one again, doubled for half-size chroma. */
        val MARGIN = intArrayOf(48, 80, 160)
        const val BANDS = 8
        /** Share of the finest structure that always stays: without any, cloth and skin look like plastic. */
        const val REST = 0.18f
        const val STRETCHED = 3f
        const val DARK = 2f
        /** Half of the ring two steps away; the other half is opposite. */
        val ACROSS = intArrayOf(2, 2, 2, 1, 0, -1, -2, -2); val DOWN = intArrayOf(0, 1, 2, 2, 2, 2, 2, 1)
        /** Digital zoom and the phone's own smoothing move noise to coarser scales, so each scale is measured and cleaned. */
        val LUMA_FLOOR = floatArrayOf(1.6f, 1.4f, 1.2f)
        val CHROMA_FLOOR = floatArrayOf(2.8f, 2.6f, 2.2f)
        val DETAIL = floatArrayOf(0.55f, 0.35f, 0.12f)
    }
}
