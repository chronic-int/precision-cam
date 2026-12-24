package com.precisioncam.core.processing

import com.precisioncam.core.camera.PhotoDimensions
import com.precisioncam.core.performance.ThermalState

/** What this phone can do right now. Speed is measured by running the engine, never inferred from a brand or model. */
data class BurstDevice(val cores: Int, val freeHeapBytes: Long, val nanosPerPixelFrame: Double, val thermal: ThermalState) {
    init { require(cores >= 1 && freeHeapBytes >= 0 && nanosPerPixelFrame > 0 && nanosPerPixelFrame.isFinite()) }
}
data class BurstPlan(val size: PhotoDimensions, val frames: Int, val threads: Int, val estimatedMillis: Long, val peakBytes: Long)

/** Spends the available processor on more frames and pixels, within live memory, time and temperature limits. */
object BurstPlanner {
    const val MAX_FRAMES = 12
    /** All live arrays: frames, weights, pyramids, 16-bit luma and the output. */
    fun peakBytes(pixels: Long, frames: Int): Long = pixels * (7L * frames + 20) / 4

    fun threads(device: BurstDevice): Int {
        val usable = if (device.cores <= 2) device.cores else device.cores - 1 // Leave one for the viewfinder.
        return if (device.thermal == ThermalState.MODERATE) maxOf(1, usable / 2) else usable.coerceAtMost(8)
    }
    /** Null means that the ordinary single photograph is the right choice. */
    fun plan(device: BurstDevice, profile: PhotoProfile, available: List<PhotoDimensions>): BurstPlan? {
        if (profile == PhotoProfile.NATURAL || device.thermal == ThermalState.SEVERE || device.thermal == ThermalState.CRITICAL) return null
        val maximum = profile == PhotoProfile.MAXIMUM_QUALITY
        var millis = if (maximum) 12_000.0 else 4_000.0
        if (device.thermal == ThermalState.MODERATE || device.thermal == ThermalState.UNKNOWN) millis /= 2
        val memory = device.freeHeapBytes / 10 * 7
        val wanted = if (maximum) 4 else 3
        fun candidate(size: PhotoDimensions): BurstPlan? {
            var frames = if (maximum) MAX_FRAMES else 8
            while (frames >= 2 && (peakBytes(size.pixels, frames) > memory || estimate(device, size, frames) > millis)) frames--
            return if (frames < 2) null else BurstPlan(size, frames, threads(device), estimate(device, size, frames).toLong(), peakBytes(size.pixels, frames))
        }
        val candidates = available.distinct().sortedByDescending { it.pixels }.mapNotNull(::candidate)
        // Prefer resolution once enough frames fit; otherwise the largest noise reduction that does.
        return candidates.firstOrNull { it.frames >= wanted } ?: candidates.maxWithOrNull(compareBy({ it.frames }, { it.size.pixels }))
    }
    private fun estimate(device: BurstDevice, size: PhotoDimensions, frames: Int) = size.pixels.toDouble() * frames * device.nanosPerPixelFrame / 1_000_000
}
