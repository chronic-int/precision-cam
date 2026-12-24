package com.precisioncam.core.camera

import com.precisioncam.core.device.SessionGeneration
import java.util.Collections

/** Advertised lists only. No stream combination, capture or physical-lens qualification is implied. */
class JpegResolutionInventory(
    val generation: SessionGeneration, normal: List<PhotoDimensions>, slowHighResolution: List<PhotoDimensions>?,
    maximumSensorMode: List<PhotoDimensions>?, val maximumSensorCapabilityAdvertised: Boolean,
    /** Full pixel array of the sensor, whether or not any stream delivers it. */ val sensorPixels: Long? = null,
    /** Sizes of full uncompressed frames. */ frames: List<PhotoDimensions> = emptyList(),
) {
    val normal: List<PhotoDimensions> = snapshot(normal)
    /** null = API/key unavailable; empty = queried and no entries. Keep these distinct. */
    val slowHighResolution: List<PhotoDimensions>? = slowHighResolution?.let(::snapshot)
    val maximumSensorMode: List<PhotoDimensions>? = maximumSensorMode?.let(::snapshot)
    val frames: List<PhotoDimensions> = snapshot(frames)
    /** Sizes for the live session. Slow ones only lower the rate of repeated photos, which must not cost resolution. */
    val live: List<PhotoDimensions> get() = normal + slowHighResolution.orEmpty()
    fun ordinaryRequest(current: SessionGeneration, includeSlow: Boolean = true): PhotoDimensions? =
        if (generation == current) JpegCapturePolicy.preferred(if (includeSlow) live else normal) else null
    private fun snapshot(values: List<PhotoDimensions>): List<PhotoDimensions> =
        Collections.unmodifiableList(values.distinct().sortedByDescending { it.pixels })
}
