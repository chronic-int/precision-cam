package com.precisioncam.core.camera

import kotlin.math.roundToInt
import kotlin.math.tan

/** Shape of a photo: its long side divided by its short one. The sensor always gives the first of them, and the others are cut from it. */
enum class PhotoFormat(private val fixed: Double?) {
    CLASSIC(4.0 / 3), WIDE(16.0 / 9), SQUARE(1.0),
    /** As long as this phone's own screen, so that the picture fills it. */ SCREEN(null);
    fun ratio(screen: Double): Double = fixed ?: if (screen.isFinite()) screen.coerceIn(4.0 / 3, LONGEST) else 16.0 / 9
    val next: PhotoFormat get() = entries[(ordinal + 1) % entries.size]
    companion object { /** Foldable covers and split windows can be much longer than any picture should be. */ const val LONGEST = 2.4 }
}

/** The middle part of a picture that a format keeps. Places and sizes are even, because colour is stored for pairs of pixels. */
data class PhotoCut(val left: Int, val top: Int, val width: Int, val height: Int) {
    companion object {
        /** Null when the whole picture has that shape already. [ratio] is the long side divided by the short one, whichever way the picture lies. */
        fun of(width: Int, height: Int, ratio: Double): PhotoCut? {
            require(width > 0 && height > 0 && ratio >= 1.0 && ratio.isFinite())
            val long = maxOf(width, height); val short = minOf(width, height); val now = long.toDouble() / short
            if (ratio in now * 0.995..now * 1.005) return null
            val keptLong = if (ratio < now) even(short * ratio) else long and 1.inv(); val keptShort = if (ratio < now) short and 1.inv() else even(long / ratio)
            val w = if (width >= height) keptLong else keptShort; val h = if (width >= height) keptShort else keptLong
            return PhotoCut((width - w) / 2 and 1.inv(), (height - h) / 2 and 1.inv(), w, h)
        }
        private fun even(value: Double) = maxOf(2, (value / 2).roundToInt() * 2)
        /** How much of a picture's pixels a format keeps. */
        fun share(width: Int, height: Int, ratio: Double): Double = of(width, height, ratio)?.let { it.width.toDouble() * it.height / (width.toDouble() * height) } ?: 1.0
    }
}

/** One camera of the phone as far as the choice of a lens needs it. */
data class LensView(val id: String, /** Degrees across the long side. */ val angle: Double, val pixels: Long)
/** A lens that sees more than the main one. [ratio] is what the main camera's zoom would have to be for the same view. */
data class WideLens(val id: String, val ratio: Float)
object LensChoice {
    /** Sensors of two megapixels measure distance or take close-ups; what they see at a wide angle is no photograph. */
    private const val LEAST_PIXELS = 4_500_000L
    /**
     * The ultrawide lens beside [main] when the phone lists it as a camera of its own. Many phones do that instead of
     * letting the main camera zoom out to 0.5×.
     */
    fun wide(main: LensView, others: List<LensView>): WideLens? = others.filter { it.id != main.id && it.pixels >= LEAST_PIXELS }
        .map { WideLens(it.id, (half(main.angle) / half(it.angle)).toFloat()) }.filter { it.ratio in 0.3f..0.78f }.minByOrNull { it.ratio }
    private fun half(degrees: Double) = tan(Math.toRadians(degrees.coerceIn(5.0, 170.0) / 2))
}
