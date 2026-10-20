package com.precisioncam.core.camera

import com.precisioncam.core.device.FocusType

data class PhotoDimensions(val width: Int, val height: Int) {
    init { require(width > 0 && height > 0) }
    val pixels: Long get() = width.toLong() * height
    val isFourThree: Boolean get() = kotlin.math.abs(maxOf(width, height).toDouble() / minOf(width, height) - 4.0 / 3) < 0.015
}

/** A resource bound, not a claim of optical quality or a verified session combination. */
object JpegCapturePolicy {
    const val MAX_PIXELS = 12_500_000L
    const val JPEG_QUALITY = 95
    fun preferred(sizes: List<PhotoDimensions>): PhotoDimensions? = sizes
        .filter { it.pixels <= MAX_PIXELS }
        .sortedWith(compareByDescending<PhotoDimensions> { it.isFourThree }.thenByDescending { it.pixels })
        .firstOrNull()
}

enum class FocusFeedback { IDLE, WORKING, AF_REPORTED_SUCCESS, AF_NOT_CONFIRMED, METERING_COMPLETE, FAILED }

object FocusFeedbackPolicy {
    /** CameraX can report true for an AF request on hardware without AF. Never call this sharpness or a persistent lock. */
    fun completed(type: FocusType, requestedAf: Boolean, cameraXSuccess: Boolean): FocusFeedback = when {
        type == FocusType.FIXED || !requestedAf -> FocusFeedback.METERING_COMPLETE
        cameraXSuccess -> FocusFeedback.AF_REPORTED_SUCCESS
        else -> FocusFeedback.AF_NOT_CONFIRMED
    }
}

object CaptureTiming {
    /** UNKNOWN timestamp sources cannot be compared to elapsedRealtimeNanos. */
    fun shutterToExposureMillis(shutterNanos: Long, sensorNanos: Long?, realtimeSource: Boolean): Double? {
        if (!realtimeSource || shutterNanos < 0 || sensorNanos == null || sensorNanos < shutterNanos) return null
        return (sensorNanos - shutterNanos) / 1_000_000.0
    }
}
