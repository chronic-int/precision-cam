package com.precisioncam.core.processing

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * What a picture says about itself, without a perfect one to compare it with. It decides between two photos of the same thing, and it
 * warns when a change of the engine makes the result worse. Values are only comparable between pictures of about the same size.
 */
object PictureMeasure {
    private const val TILE = 16
    /** All in steps of 0 to 255; [burnt] and [black] are shares of the picture. */
    data class Reading(val noise: Double, val detail: Double, val burnt: Double, val black: Double) {
        /** Higher is better. Detail counts for what stands out of the noise, and white without drawing is lost for good. */
        val score: Double get() = detail / (noise + 1.5) * (1 - (burnt * 2).coerceAtMost(0.8)) * (1 - (black * 0.6).coerceAtMost(0.5))
    }
    fun read(y: ByteArray, width: Int, height: Int): Reading {
        require(width >= TILE * 3 && height >= TILE * 3 && y.size >= width * height)
        val noises = ArrayList<Double>(); val edges = ArrayList<Double>(); var white = 0L; var dark = 0L
        for (top in 1..height - TILE - 2 step TILE) for (left in 1..width - TILE - 2 step TILE) {
            var grain = 0L; var edge = 0L; var sum = 0L
            for (r in top until top + TILE) for (c in left until left + TILE) {
                val at = r * width + c; val here = y[at].toInt() and 255
                fun v(dr: Int, dc: Int) = y[at + dr * width + dc].toInt() and 255
                // This pattern is blind to flat areas, slopes and straight edges, so what is left is mostly grain.
                grain += abs(v(-1, -1) - 2 * v(-1, 0) + v(-1, 1) - 2 * v(0, -1) + 4 * here - 2 * v(0, 1) + v(1, -1) - 2 * v(1, 0) + v(1, 1))
                edge += max(abs(v(0, 1) - v(0, -1)), abs(v(1, 0) - v(-1, 0))); sum += here
                if (here >= 250) white++ else if (here <= 6) dark++
            }
            val area = TILE * TILE; val mean = sum / area
            if (mean in 14..240) noises += grain * sqrt(Math.PI / 2) / 6 / area
            edges += edge.toDouble() / area
        }
        val tiles = edges.size.coerceAtLeast(1); noises.sort(); edges.sortDescending()
        // The quietest places show the grain alone; the liveliest quarter shows what the picture resolves.
        val noise = if (noises.isEmpty()) 0.0 else noises.subList(0, (noises.size / 5).coerceAtLeast(1)).average()
        val detail = (edges.subList(0, (edges.size / 4).coerceAtLeast(1)).average() - noise * 1.4).coerceAtLeast(0.0)
        return Reading(noise, detail, white.toDouble() / (tiles * TILE * TILE), dark.toDouble() / (tiles * TILE * TILE))
    }
}
