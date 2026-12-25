package com.precisioncam.core.video

import com.precisioncam.core.performance.ThermalState

enum class VideoAdmissionBlock { CAMERA_PERMISSION, AUDIO_PERMISSION, SESSION, STORAGE, MEMORY, THERMAL, BUSY, QUALITY }
data class VideoLimits(val maximumBytes: Long, val maximumDurationMillis: Long)
data class VideoAdmission(val limits: VideoLimits?, val blockers: Set<VideoAdmissionBlock>)
object VideoAdmissionPolicy {
    const val DISK_RESERVE = 32L * 1024 * 1024
    /** Below the 4 GB that many file systems and MP4 players accept. */
    const val MAXIMUM_BYTES = 3_800L * 1024 * 1024
    const val MAXIMUM_MILLIS = 60 * 60_000L
    /** A phone that is already warm, or that cannot say how warm it is, gets shorter recordings, not worse ones. */
    const val CAUTIOUS_MILLIS = 20 * 60_000L
    fun continuationFailure(thermal: ThermalState, elapsedNanos: Long, configuredDurationMillis: Long = MAXIMUM_MILLIS): RecordingError? = when {
        thermal == ThermalState.CRITICAL -> RecordingError.THERMAL_CRITICAL
        thermal == ThermalState.SEVERE -> RecordingError.THERMAL_THROTTLED
        elapsedNanos < 0 -> RecordingError.RESOURCE_LIMIT
        thermal in setOf(ThermalState.UNKNOWN, ThermalState.MODERATE) && configuredDurationMillis > CAUTIOUS_MILLIS && elapsedNanos >= CAUTIOUS_MILLIS * 1_000_000 -> RecordingError.RESOURCE_LIMIT
        else -> null
    }
    /** Baseline encoder experiment, not a claim of measured encoder or thermal qualification. */
    fun assess(sessionVerified: Boolean, cameraPermission: Boolean, audioRequested: Boolean, audioPermission: Boolean,
        busy: Boolean, freeDiskBytes: Long, managedHeadroomBytes: Long, thermal: ThermalState): VideoAdmission {
        val reasons = buildSet {
            if (!sessionVerified) add(VideoAdmissionBlock.SESSION)
            if (!cameraPermission) add(VideoAdmissionBlock.CAMERA_PERMISSION)
            if (audioRequested && !audioPermission) add(VideoAdmissionBlock.AUDIO_PERMISSION)
            if (busy) add(VideoAdmissionBlock.BUSY)
            if (freeDiskBytes < DISK_RESERVE + 3 * 8L * 1024 * 1024) add(VideoAdmissionBlock.STORAGE)
            if (managedHeadroomBytes < 16L * 1024 * 1024) add(VideoAdmissionBlock.MEMORY)
            if (thermal in setOf(ThermalState.SEVERE, ThermalState.CRITICAL)) add(VideoAdmissionBlock.THERMAL)
        }
        if (reasons.isNotEmpty()) return VideoAdmission(null, reasons)
        val conservative = thermal in setOf(ThermalState.UNKNOWN, ThermalState.MODERATE)
        // Room for the recording and its copy in the gallery. Subtract before dividing: untrusted figures must not overflow.
        val bytes = minOf((freeDiskBytes - DISK_RESERVE) / 3, MAXIMUM_BYTES)
        return VideoAdmission(VideoLimits(bytes, if (conservative) CAUTIOUS_MILLIS else MAXIMUM_MILLIS), emptySet())
    }
}
