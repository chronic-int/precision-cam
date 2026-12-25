package com.precisioncam.core.camera

import com.precisioncam.core.device.SessionGeneration
import java.util.Collections

/** Advertised lists only. No stream combination, capture or physical-lens qualification is implied. */
class JpegResolutionInventory(
    val generation: SessionGeneration, normal: List<PhotoDimensions>, slowHighResolution: List<PhotoDimensions>?,
    maximumSensorMode: List<PhotoDimensions>?, val maximumSensorCapabilityAdvertised: Boolean,
    /** Full pixel array of the sensor, whether or not any stream delivers it. */ val sensorPixels: Long? = null,
    /** Sizes of full uncompressed frames. */ frames: List<PhotoDimensions> = emptyList(),
    /** What the phone mentions outside the standard lists. It may refuse any of it, so nothing here is promised. */
    val unlisted: List<UnlistedSize> = emptyList(),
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

/** A size found in a maker's own list, or on a camera that the phone leaves out of its list. [camera] is null for the camera in use. */
data class UnlistedSize(val size: PhotoDimensions, val route: SensorRoute, val camera: String? = null)
/** Another entry for the same lens. [viewAngle] is in degrees across the long side. */
data class HiddenCamera(val id: String, val sameFacing: Boolean, val viewAngle: Double, val sizes: List<UnlistedSize>)
object UnlistedSizes {
    /** Makers repeat Android's own layout in lists under their own names: format, width, height and direction, four numbers each. */
    fun fromTable(name: String, values: IntArray): List<UnlistedSize> {
        if (name.startsWith("android.") || !name.contains("streamconfigurations", ignoreCase = true) || values.size % 4 != 0 || values.size > 8_192) return emptyList()
        return values.toList().chunked(4).filter { (format, width, height, input) -> format == BLOB && input == 0 && plausible(width, height) }
            .map { UnlistedSize(PhotoDimensions(it[1], it[2]), if (MAXIMUM.any { word -> name.contains(word, ignoreCase = true) }) SensorRoute.MAXIMUM_SENSOR else SensorRoute.STANDARD) }.distinct()
    }
    private fun plausible(width: Int, height: Int) = width in 1_600..32_000 && height in 1_200..32_000 && width.toLong() * height <= ResolutionCatalog.MAX_PIXELS && maxOf(width, height).toDouble() / minOf(width, height) <= 2.4
    /** Only the same view counts: a picture from another lens would not show what the viewfinder shows. */
    fun fromCameras(viewAngle: Double, cameras: List<HiddenCamera>): List<UnlistedSize> = cameras.filter { it.sameFacing && it.viewAngle > 0 && viewAngle > 0 && it.viewAngle / viewAngle in 0.93..1.07 }
        .flatMap { camera -> camera.sizes.map { it.copy(camera = camera.id) } }
    private const val BLOB = 33
    private val MAXIMUM = listOf("maximumResolution", "maxResolution")
}
