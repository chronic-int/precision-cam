package com.precisioncam.core.processing

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** What the instruments of the Pro modes read from one small copy of the viewfinder. */
class AidReading(/** Height of each bar, from dark to bright, between 0 and 1. */ val bars: FloatArray, /** Part of the picture that has lost its shadows, and its lights. */ val black: Float, val white: Float,
    /** Pixels in ARGB to lay over the picture, or null when nothing has to be marked. */ val marks: IntArray?, val width: Int, val height: Int)
object ProAids {
    const val BARS = 64
    private const val BURNT = 250; private const val GONE = 4
    /** Gold is a colour that hardly any subject has on all of its edges. */ private const val SHARP = 0xFFFFD60A.toInt()
    private const val STRIPE = 0xD8FF453A.toInt()
    /** [step] moves the stripes on, so that burnt parts are told from a red cloth. */
    fun read(pixels: IntArray, width: Int, height: Int, histogram: Boolean, burnt: Boolean, focus: Boolean, step: Int = 0): AidReading {
        require(pixels.size == width * height && width > 4 && height > 4); val light = IntArray(pixels.size); val counts = IntArray(BARS); var black = 0; var white = 0; val lost = BooleanArray(pixels.size)
        for (i in pixels.indices) { val p = pixels[i]; val r = p shr 16 and 255; val g = p shr 8 and 255; val b = p and 255; val y = (r * 77 + g * 150 + b * 29) shr 8; light[i] = y; counts[y * BARS shr 8]++
            // One colour alone may be full in a saturated flower. A burnt place has lost at least two.
            val full = (if (r >= BURNT) 1 else 0) + (if (g >= BURNT) 1 else 0) + if (b >= BURNT) 1 else 0; if (full >= 2) { lost[i] = true; white++ } else if (y <= GONE) black++ }
        val bars = if (!histogram) FloatArray(0) else { val highest = max(1, counts.copyOfRange(1, BARS - 1).max()); FloatArray(BARS) { sqrt((counts[it].toFloat() / highest).coerceAtMost(1f)) } }
        val marks = if (!burnt && !focus) null else IntArray(pixels.size)
        if (marks != null && burnt) for (y in 0 until height) for (x in 0 until width) if (lost[y * width + x] && (x + y + step) % 8 < 3) marks[y * width + x] = STRIPE
        if (marks != null && focus) edges(light, width, height, marks)
        return AidReading(bars, black.toFloat() / pixels.size, white.toFloat() / pixels.size, marks, width, height)
    }
    /**
     * Marks where the picture is sharpest. A blurred edge is strong as well but wide, so what counts is how much of the change happens
     * within one pixel compared to three. The limit follows the noise, or a dark room would glitter all over.
     */
    private fun edges(light: IntArray, width: Int, height: Int, marks: IntArray) {
        val changes = IntArray(256); for (y in 3 until height - 3 step 3) for (x in 3 until width - 3 step 3) { val i = y * width + x; changes[abs(light[i] - light[i + 1])]++ }
        val all = changes.sum(); var seen = 0; var middle = 0; while (middle < 255 && seen + changes[middle] <= all / 2) seen += changes[middle++]
        val least = max(14, middle * 6)
        for (y in 2 until height - 2) for (x in 2 until width - 2) { val i = y * width + x
            val across = abs(light[i + 1] - light[i - 1]); val down = abs(light[i + width] - light[i - width]); val near = max(across, down); if (near < least) continue
            val far = if (across >= down) abs(light[i + 2] - light[i - 2]) else abs(light[i + 2 * width] - light[i - 2 * width])
            if (near * 10 >= far * 8) marks[i] = SHARP }
    }
}
