package com.precisioncam.core.camera

import com.precisioncam.core.device.FocusType

data class PhotoDimensions(val width: Int, val height: Int) {
    init { require(width > 0 && height > 0) }
    val pixels: Long get() = width.toLong() * height
    val isFourThree: Boolean get() = kotlin.math.abs(maxOf(width, height).toDouble() / minOf(width, height) - 4.0 / 3) < 0.015
}

/** A resource bound, not a claim of optical quality or a verified session combination. */
object JpegCapturePolicy {
    /** Covers 13 and 16 MP sensors, whose full frame is an ordinary photo. */
    const val MAX_PIXELS = 16_900_000L
    const val JPEG_QUALITY = 95
    fun preferred(sizes: List<PhotoDimensions>): PhotoDimensions? = sizes
        .filter { it.pixels <= MAX_PIXELS }
        .sortedWith(compareByDescending<PhotoDimensions> { it.isFourThree }.thenByDescending { it.pixels })
        .firstOrNull()
}

enum class JpegAdmissionFailure { INVALID_LENGTH, PAYLOAD_LIMIT, HEAP_RESERVE }
/** One in-flight managed payload; never reinterpret a pixel ceiling as permission to allocate. */
object JpegAdmission {
    const val MAX_PAYLOAD_BYTES = 32L * 1024 * 1024
    fun assess(length: Long, availableHeapBytes: Long): JpegAdmissionFailure? = when {
        length < 4 -> JpegAdmissionFailure.INVALID_LENGTH
        length > MAX_PAYLOAD_BYTES -> JpegAdmissionFailure.PAYLOAD_LIMIT
        availableHeapBytes < 0 || length > availableHeapBytes / 3 -> JpegAdmissionFailure.HEAP_RESERVE
        else -> null
    }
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
