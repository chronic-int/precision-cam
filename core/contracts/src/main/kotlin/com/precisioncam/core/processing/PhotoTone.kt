package com.precisioncam.core.processing

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** A small version of the whole picture in YCbCr, from which light and colour are judged once for all strips. */
class Overview(val width: Int, val height: Int, val luma: FloatArray, val blue: FloatArray, val red: FloatArray) {
    init { require(width > 0 && height > 0 && luma.size == width * height && blue.size == luma.size && red.size == luma.size) }
    fun pixels() = Reduced(width, height, IntArray(luma.size) { val y = luma[it]; val b = blue[it] - 128; val r = red[it] - 128; fun part(v: Float) = v.toInt().coerceIn(0, 255)
        (255 shl 24) or (part(y + 1.402f * r) shl 16) or (part(y - 0.344136f * b - 0.714136f * r) shl 8) or part(y + 1.772f * b) })
    companion object {
        const val SIDE = 256
        fun of(width: Int, height: Int, pixels: IntArray): Overview {
            val y = FloatArray(width * height); val cb = FloatArray(y.size); val cr = FloatArray(y.size)
            for (i in y.indices) { val p = pixels[i]; val r = p shr 16 and 255; val g = p shr 8 and 255; val b = p and 255
                y[i] = 0.299f * r + 0.587f * g + 0.114f * b; cb[i] = 128 - 0.168736f * r - 0.331264f * g + 0.5f * b; cr[i] = 128 + 0.5f * r - 0.418688f * g - 0.081312f * b }
            return Overview(width, height, y, cb, cr)
        }
    }
}

/**
 * Light and colour of one picture.
 *
 * Local light uses a guided filter: at every point the picture is split into a smooth base that follows real edges and
 * the detail on top of it. Only the base is remapped, so shadows open and bright areas come back without
 * flattening texture and without halos around edges.
 */
class PhotoTone(private val picture: Overview, look: PhotoLook, noise: Float) {
    private val slope = FloatArray(picture.luma.size); private val offset = FloatArray(picture.luma.size)
    /** Maps a base level to the new one, and to the strength of the texture on it. So finely divided that nothing has to be calculated in between. */
    private val levels: FloatArray; private val details: FloatArray
    val black: Int; val white: Int; val shadowLift: Double; val highlightCut: Double
    /** Colour offsets at full brightness; they shrink with the pixel's own light, as a change of illuminant does. */
    val blueShift: Float; val redShift: Float

    init {
        guided(); val curve = FloatArray(1025); val detailGain = FloatArray(1025)
        val sorted = picture.luma.copyOf().apply { sort() }
        fun percentile(share: Double) = sorted[((sorted.size - 1) * share).toInt()] / 255.0
        val median = percentile(0.5); val dark = sorted.count { it < 60 } / sorted.size.toDouble(); val bright = sorted.count { it > 225 } / sorted.size.toDouble()
        val light = look.light.toDouble()
        // Opening shadows also opens their noise, so a noisy picture gets less of it.
        // Against a bright window the middle of the picture says nothing about its shadows; only their share does.
        val against = ((dark - 0.06) / 0.2).coerceIn(0.0, 1.0) * ((median - 0.2) / 0.15).coerceIn(0.0, 1.0)
        shadowLift = ((((0.42 - median) / 0.3).coerceIn(0.0, 1.0) * 0.75 + (dark - 0.15).coerceIn(0.0, 0.5) * 0.9 + against * 0.75) * light / (1 + noise / 3) + look.shadows * 0.8).coerceIn(-0.8, 1.6)
        // What is already clipped holds nothing to bring back, and must not darken the rest of the picture.
        val recoverable = sorted.count { it > 225 && it < 250 } / sorted.size.toDouble()
        highlightCut = ((recoverable - 0.02).coerceIn(0.0, 0.3) * 1.6 * light - look.highlights * 0.6).coerceIn(-0.6, 0.6)
        val open = (1 - ((0.36 - median) / 0.24)).coerceIn(0.0, 1.0)
        val lowest = min(percentile(0.004), 0.04 * open * (1 - against)) * min(1.0, light)
        // A picture that already has large bright areas must not have them pushed further.
        val highest = 1 - (1 - max(percentile(0.998), 0.9)) * min(1.0, light) * (1 - bright / 0.05).coerceIn(0.0, 1.0)
        black = (lowest * 255).toInt(); white = (highest * 255).toInt()
        val exposure = 2.0.pow(look.exposure * 1.5); val automatic = 0.12 * light * open; val contrast = look.contrast * 0.9 + automatic
        fun map(level: Double): Double {
            var v = ((level - lowest) / (highest - lowest)).coerceIn(0.0, 1.0)
            // Exposure acts on light, not on the encoded value, and rolls off instead of clipping.
            if (look.exposure != 0f) {
                val linear = v.pow(2.2) * exposure
                v = (if (exposure > 1) linear * (1 + linear / (exposure * exposure)) / (1 + linear) else linear).coerceIn(0.0, 1.0).pow(1 / 2.2)
            }
            val r = 1 - v
            v += shadowLift * v * r * r * r
            v -= highlightCut * v * v * v * r
            // An S curve around the middle, zero at both ends.
            v += (if (v < 0.5) contrast - automatic * (0.5 + 0.5 * against) else contrast) * v * (1 - v) * (v - 0.5) * 1.6
            return v.coerceIn(0.0, 1.0)
        }
        var last = 0.0
        for (i in curve.indices) { last = max(last, map(i / 1024.0)); curve[i] = (last * 255).toFloat() }
        for (i in curve.indices) {
            val from = max(0, i - 8); val to = min(1024, i + 8)
            // Texture follows the light around it, less than proportionally, so opened shadows keep their depth.
            val local = (curve[to] - curve[from]) / ((to - from) / 1024f * 255f); val lifted = if (i < 32) 1f else (curve[i] / (i / 1024f * 255f))
            detailGain[i] = (0.5f * local + 0.5f * lifted).coerceIn(0.7f, 1.5f)
        }
        fun fine(table: FloatArray) = FloatArray(FINE + 1) { val i = min(1023, it / 4); table[i] + (table[i + 1] - table[i]) * (it - i * 4) / 4 }
        levels = fine(curve); details = fine(detailGain)
        val (kb, kr) = illuminant()
        blueShift = kb * look.whiteBalance.coerceAtMost(1f) - look.warmth * 26 + look.tint * -7; redShift = kr * look.whiteBalance.coerceAtMost(1f) + look.warmth * 22 + look.tint * 16
    }

    /**
     * What is left of the light's colour after the phone's own correction, judged from pixels that are nearly grey.
     * It is only partly removed and tightly bounded: a sunset or a coloured wall is not an error.
     */
    private fun illuminant(): Pair<Float, Float> {
        var weight = 0.0; var b = 0.0; var r = 0.0
        for (i in picture.luma.indices) {
            val y = picture.luma[i]; if (y < 40 || y > 235) continue
            val cb = (picture.blue[i] - 128) * 255 / y; val cr = (picture.red[i] - 128) * 255 / y
            val w = exp(-(cb * cb + cr * cr) / 450.0); weight += w; b += cb * w; r += cr * w
        }
        if (weight < picture.luma.size * 0.12) return 0f to 0f
        fun bounded(value: Double) = (-value / weight * 0.55).coerceIn(-7.0, 7.0).toFloat()
        return bounded(b) to bounded(r)
    }

    private fun box(values: FloatArray, radius: Int): FloatArray {
        val w = picture.width; val h = picture.height; val across = FloatArray(values.size); val out = FloatArray(values.size)
        for (y in 0 until h) { var sum = 0.0; val row = y * w
            for (x in -radius..radius) sum += values[row + x.coerceIn(0, w - 1)]
            for (x in 0 until w) { across[row + x] = (sum / (2 * radius + 1)).toFloat(); sum += values[row + min(w - 1, x + radius + 1)] - values[row + max(0, x - radius)] } }
        for (x in 0 until w) { var sum = 0.0
            for (y in -radius..radius) sum += across[y.coerceIn(0, h - 1) * w + x]
            for (y in 0 until h) { out[y * w + x] = (sum / (2 * radius + 1)).toFloat(); sum += across[min(h - 1, y + radius + 1) * w + x] - across[max(0, y - radius) * w + x] } }
        return out
    }
    private fun guided() {
        val radius = max(2, max(picture.width, picture.height) / 16); val y = picture.luma
        val mean = box(y, radius); val square = box(FloatArray(y.size) { y[it] * y[it] }, radius)
        val a = FloatArray(y.size) { val variance = max(0f, square[it] - mean[it] * mean[it]); variance / (variance + 520f) }
        val b = FloatArray(y.size) { mean[it] * (1 - a[it]) }
        box(a, radius).copyInto(slope); box(b, radius).copyInto(offset)
    }

    /** Local base for one full-size row: a line through the pixel's own value, interpolated between overview points. */
    fun base(row: Int, width: Int, height: Int, slopes: FloatArray, offsets: FloatArray) {
        val w = picture.width; val fy = ((row + 0.5f) * picture.height / height - 0.5f).coerceIn(0f, picture.height - 1f)
        val y0 = fy.toInt(); val y1 = min(picture.height - 1, y0 + 1); val ty = fy - y0; val step = w.toFloat() / width
        // Between two points of the overview both are straight lines, so one step to the side is one addition.
        val a = y0 * w; val b = y1 * w; fun at(p: FloatArray, x: Int) = p[a + x] + (p[b + x] - p[a + x]) * ty
        var x = 0
        for (cell in 0 until w) {
            val next = min(w - 1, cell + 1); val s = at(slope, cell); val ds = at(slope, next) - s; val o = at(offset, cell); val d = at(offset, next) - o
            while (x < width) { val fx = (x + 0.5f) * step - 0.5f - cell; if (fx >= 1f && cell < w - 1) break; val t = if (fx < 0f) 0f else fx; slopes[x] = s + ds * t; offsets[x] = o + d * t; x++ }
        }
    }
    fun place(base: Float): Int { val p = (base * (FINE / 255f) + 0.5f).toInt(); return if (p < 0) 0 else if (p > FINE) FINE else p }
    fun level(place: Int): Float = levels[place]
    fun detail(place: Int): Float = details[place]
    private companion object { const val FINE = 4096 }
}

/** Colour strength of one pixel, from its distance to grey. */
internal class ColourCurve(look: PhotoLook) {
    /** Cheap sensors give pale colours. What is already strong, and skin, gains little from this. */
    private val vibrance = look.vibrance + NATURAL * look.light.coerceIn(0f, 1f); private val saturation = 1 + look.saturation
    val active = vibrance != 0f || look.saturation != 0f
    fun gain(blue: Float, red: Float): Float {
        if (!active) return 1f
        if (saturation == 0f) return 0f
        val strength = abs(blue) + abs(red)
        // Skin of every tone lies in a narrow band of hue; extra colour there looks like sunburn.
        val skin = if (red > 4f && blue < -2f && red < -blue * 2.6f && red > -blue * 0.45f) 0.3f else 1f
        // Close to grey there is mostly noise and the light's own colour, and neither should grow.
        return saturation * (1 + vibrance * skin * (1 - strength / 110f).coerceIn(0f, 1f) * (strength / 14f).coerceAtMost(1f))
    }
    private companion object { const val NATURAL = 0.22f }
}
