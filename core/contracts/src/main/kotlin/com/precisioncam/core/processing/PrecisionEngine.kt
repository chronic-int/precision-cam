package com.precisioncam.core.processing

import com.precisioncam.core.performance.WorkloadBudget
import java.nio.ByteBuffer

enum class PixelFormat { YUV_420_888, RAW_SENSOR, LINEAR_RGB_F16, SRGB_RGBA_8888 }
enum class ColorEncoding { SENSOR_NATIVE, YUV_BT601_LIMITED, YUV_BT709_LIMITED, LINEAR_SRGB, SRGB, UNKNOWN }

data class CaptureMetadata(
    val cameraId: String,
    val sensorTimestampNanos: Long,
    val exposureNanos: Long?,
    val sensitivityIso: Int?,
    val rotationDegrees: Int,
    val colorEncoding: ColorEncoding,
) {
    init {
        require(cameraId.isNotBlank())
        require(sensorTimestampNanos >= 0)
        require(exposureNanos == null || exposureNanos > 0)
        require(sensitivityIso == null || sensitivityIso > 0)
        require(rotationDegrees in setOf(0, 90, 180, 270))
    }
}

data class FramePlane(val bytes: ByteBuffer, val rowStride: Int, val pixelStride: Int) {
    init { require(rowStride > 0 && pixelStride > 0) }
}

/** Read-only borrowed planes. Closing is mandatory on every exit, and idempotent. */
interface FrameLease : AutoCloseable {
    val width: Int
    val height: Int
    val format: PixelFormat
    val metadata: CaptureMetadata
    val planes: List<FramePlane>
    override fun close()
}

data class ProcessingRecipe(val id: String, val version: Int, val modelSha256: String? = null)
sealed interface ProcessingOutcome {
    /** Caller owns the independent output lease; it must outlive all closed input leases. */
    data class Completed(val output: FrameLease, val recipe: ProcessingRecipe) : ProcessingOutcome
    data class UseOriginal(val original: FrameLease, val reason: String) : ProcessingOutcome
}

interface PrecisionEngine {
    /** Consumes inputs; close all except any lease transferred to the outcome. Close all on throw/cancellation. */
    suspend fun process(
        frames: List<FrameLease>,
        recipe: ProcessingRecipe,
        budget: WorkloadBudget,
    ): ProcessingOutcome
}
