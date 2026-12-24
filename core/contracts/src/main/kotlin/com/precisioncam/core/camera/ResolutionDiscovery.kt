package com.precisioncam.core.camera

import com.precisioncam.core.device.SessionGeneration
import java.util.Collections

/** Advertised lists only. No stream combination, capture or physical-lens qualification is implied. */
class JpegResolutionInventory(
    val generation: SessionGeneration, normal: List<PhotoDimensions>, slowHighResolution: List<PhotoDimensions>?,
    maximumSensorMode: List<PhotoDimensions>?, val maximumSensorCapabilityAdvertised: Boolean,
    /** Full pixel array of the sensor, whether or not any stream delivers it. */ val sensorPixels: Long? = null,
) {
    val normal: List<PhotoDimensions> = snapshot(normal)
    /** null = API/key unavailable; empty = queried and no entries. Keep these distinct. */
    val slowHighResolution: List<PhotoDimensions>? = slowHighResolution?.let(::snapshot)
    val maximumSensorMode: List<PhotoDimensions>? = maximumSensorMode?.let(::snapshot)
    fun ordinaryRequest(current: SessionGeneration): PhotoDimensions? =
        if (generation == current) JpegCapturePolicy.preferred(normal) else null
    private fun snapshot(values: List<PhotoDimensions>): List<PhotoDimensions> =
        Collections.unmodifiableList(values.distinct().sortedByDescending { it.pixels })
}
