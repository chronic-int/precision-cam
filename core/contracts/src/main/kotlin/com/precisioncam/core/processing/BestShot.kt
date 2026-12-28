package com.precisioncam.core.processing

import kotlin.math.abs
import kotlin.math.roundToInt

/** Finds the photo of a series that somebody would keep: the sharpest one in which nobody blinks. */
object BestShot {
    /** Where the eyes of one face are, in pixels of the measured picture. */
    data class Eyes(val x: Float, val y: Float, val distance: Float)
    /** [open] holds one value for each face, from [openness]. */
    class Shot(val detail: Double, val open: List<Double> = emptyList())
    /** Closed eyes cost as much as a clearly softer picture. */ private const val BLINK = 0.55

    /**
     * How much the eyes stand out: an open eye has a dark iris between bright whites, a closed one is skin with a thin line.
     * Only a comparison between pictures of the same face means anything.
     */
    fun openness(y: ByteArray, width: Int, height: Int, eyes: Eyes): Double {
        fun one(side: Float): Double {
            val middle = eyes.x + side * eyes.distance / 2; val wide = eyes.distance * 0.2f; val high = eyes.distance * 0.13f
            var sum = 0L; var count = 0; var change = 0L
            for (r in (eyes.y - high).roundToInt()..(eyes.y + high).roundToInt()) for (c in (middle - wide).roundToInt()..(middle + wide).roundToInt()) {
                if (r !in 1 until height - 1 || c !in 1 until width - 1) continue
                val at = r * width + c; sum += y[at].toInt() and 255; count++
                // Across the eye only: the line of the lashes lies along it and says nothing.
                change += abs((y[at + 1].toInt() and 255) - (y[at - 1].toInt() and 255))
            }
            return if (count < 12) 0.0 else change.toDouble() / count / (sum.toDouble() / count + 16) * 100
        }
        return minOf(one(-1f), one(1f))
    }
    /** The index of the best one. */
    fun pick(shots: List<Shot>): Int {
        require(shots.isNotEmpty())
        val sharpest = shots.maxOf { it.detail }.coerceAtLeast(1e-6); val faces = shots.maxOf { it.open.size }
        // The same face is compared with itself; a photo in which one was not found at all counts as if it looked away.
        val widest = List(faces) { face -> shots.maxOf { it.open.getOrElse(face) { 0.0 } }.coerceAtLeast(1e-6) }
        fun value(shot: Shot): Double { val eyes = widest.indices.minOfOrNull { (shot.open.getOrElse(it) { 0.0 } / widest[it] / 0.8).coerceAtMost(1.0) } ?: 1.0
            return shot.detail / sharpest * (BLINK + (1 - BLINK) * eyes) }
        return shots.indices.maxByOrNull { value(shots[it]) } ?: 0
    }
}
