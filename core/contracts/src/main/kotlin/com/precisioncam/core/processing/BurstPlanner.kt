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
    /** Longest work after a Maximum photo. It runs in the background, but the next burst waits for it. */
    const val MAXIMUM_MILLIS = 8_000L
    /** Frames that Maximum still takes on a slow phone, up to three times its budget, because the work no longer holds the camera. */
    private const val LEAST = 3
    /**
     * New stored speed after one burst took [measured]. A faster result counts at once. A slower one counts only in part:
     * the first run of freshly installed code or a busy moment says little about the phone.
     */
    fun learned(stored: Double, measured: Double): Double = if (measured <= stored) measured else stored * 0.7 + minOf(measured, stored * 4) * 0.3
    /** All live arrays: frames, weights, pyramids, softened copies, 16-bit luma, the output, and a larger rebuilt picture. */
    fun peakBytes(pixels: Long, frames: Int, rebuiltPixels: Long = 0): Long = pixels * (7L * frames + 28) / 4 + rebuiltPixels * 7 / 2

    fun threads(device: BurstDevice): Int {
        val usable = if (device.cores <= 2) device.cores else device.cores - 1 // Leave one for the viewfinder.
        return if (device.thermal == ThermalState.MODERATE) maxOf(1, usable / 2) else usable.coerceAtMost(8)
    }
    /** Frames that are worth taking. Bright scenes have little noise to average away, so fewer frames give the same picture sooner. */
    fun usefulFrames(iso: Int?): Int = when { iso == null -> 8; iso <= 125 -> 6; iso <= 400 -> 8; else -> MAX_FRAMES }
    /** Null means that the ordinary single photograph is the right choice. [most] bounds the frames and [budget] the time; [rebuiltPixels] is the size of a larger picture made from them, and [share] the part of each frame that is merged at all. */
    fun plan(device: BurstDevice, profile: PhotoProfile, available: List<PhotoDimensions>, most: Int = MAX_FRAMES, budget: Long = MAXIMUM_MILLIS, rebuiltPixels: Long = 0, share: Double = 1.0): BurstPlan? {
        require(share in 0.0..1.0)
        if (profile == PhotoProfile.NATURAL || device.thermal == ThermalState.SEVERE || device.thermal == ThermalState.CRITICAL) return null
        val maximum = profile == PhotoProfile.MAXIMUM_QUALITY
        var millis = if (maximum) budget.toDouble() else 4_000.0
        if (device.thermal == ThermalState.MODERATE || device.thermal == ThermalState.UNKNOWN) millis /= 2
        val memory = device.freeHeapBytes / 10 * 7
        val wanted = if (maximum) 4 else 3
        fun candidate(size: PhotoDimensions): BurstPlan? {
            var frames = if (maximum) minOf(most, MAX_FRAMES) else 8
            fun allowed(count: Int) = if (maximum && count <= LEAST) millis * 3 else millis
            while (frames >= 2 && (peakBytes(size.pixels, frames, rebuiltPixels) > memory || estimate(device, size, frames) * share > allowed(frames))) frames--
            return if (frames < 2) null else BurstPlan(size, frames, threads(device), (estimate(device, size, frames) * share).toLong(), peakBytes(size.pixels, frames, rebuiltPixels))
        }
        val candidates = available.distinct().sortedByDescending { it.pixels }.mapNotNull(::candidate)
        // Prefer resolution once enough frames fit; otherwise the largest noise reduction that does.
        return candidates.firstOrNull { it.frames >= wanted } ?: candidates.maxWithOrNull(compareBy({ it.frames }, { it.size.pixels }))
    }
    private fun estimate(device: BurstDevice, size: PhotoDimensions, frames: Int) = size.pixels.toDouble() * frames * device.nanosPerPixelFrame / 1_000_000
}
