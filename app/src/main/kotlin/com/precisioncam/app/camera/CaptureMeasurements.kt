package com.precisioncam.app.camera

import com.precisioncam.core.camera.PhotoDimensions
import com.precisioncam.core.device.SessionGeneration

data class FrameMeasurement(
    val timestampNanos: Long, val exposureNanos: Long?, val iso: Int?,
    val afState: Int?, val aeState: Int?, val afMode: Int?, val focusDistanceDiopters: Float?,
    /** Where focus is measured when that is less than the whole picture: a touched point or a face. */ val subject: com.precisioncam.core.camera.SubjectBox? = null,
    /** Brightening after the sensor in percent, where the phone says so. */ val boost: Int? = null,
    /** Mains frequency of the lamps that the phone sees flicker, 0 for none, or null when it does not say. */ val lamp: Int? = null,
)

/** Bounded, memory-only observations. Exact timestamp + generation matching; never live capability evidence. */
class FrameMeasurements {
    private var generation: SessionGeneration? = null
    private val frames = LinkedHashMap<Long, FrameMeasurement>()
    @Synchronized fun reset(current: SessionGeneration?) { generation = current; frames.clear() }
    @Synchronized fun add(current: SessionGeneration, frame: FrameMeasurement) {
        if (generation != current || frame.timestampNanos <= 0) return
        frames[frame.timestampNanos] = frame
        while (frames.size > 64) frames.remove(frames.keys.first())
    }
    @Synchronized fun exact(current: SessionGeneration, timestamp: Long): FrameMeasurement? =
        if (generation == current) frames[timestamp] else null
    /** Sensitivity that the phone last chose for this scene, or null when it does not say. */
    @Synchronized fun latestIso(current: SessionGeneration): Int? = latest(current)?.iso
    @Synchronized fun latest(current: SessionGeneration): FrameMeasurement? = if (generation == current) frames.values.lastOrNull { it.iso != null } else null
    @Synchronized fun newest(current: SessionGeneration): FrameMeasurement? = if (generation == current) frames.values.lastOrNull() else null
}

data class CaptureMeasurements(
    val negotiated: PhotoDimensions?, val acquired: PhotoDimensions, val rotationDegrees: Int,
    val jpegQualityRequested: Int, val shutterToCallbackMillis: Double,
    val shutterToExposureMillis: Double?, val exactFrame: FrameMeasurement?,
    val saved: com.precisioncam.app.media.PhotoFileMeasurement? = null,
    val facing: com.precisioncam.core.device.Facing = com.precisioncam.core.device.Facing.UNKNOWN,
    val shutterToStorageResultMillis: Double? = null,
    val requested: PhotoDimensions? = null,
    val advertised: com.precisioncam.core.camera.JpegResolutionInventory? = null,
    val jpegCopyMillis: Double? = null,
    val responsiveness: PreviewResponsiveness? = null,
    val storageTimings: com.precisioncam.app.media.PhotoStorageTimings? = null,
    val managedUsedBytesAfterCopy: Long? = null,
    val nativeAllocatedBytesAfterCopy: Long? = null,
)
