package com.precisioncam.core.camera

import com.precisioncam.core.device.CameraCapabilities
import com.precisioncam.core.device.Feature
import com.precisioncam.core.device.OutputFormat
import com.precisioncam.core.device.SessionCombination
import com.precisioncam.core.performance.ThermalState
import com.precisioncam.core.performance.WorkloadBudget

enum class PhotoProfile { NATURAL, PRECISION_ADAPTIVE, MAXIMUM_QUALITY }
enum class StillOutput { JPEG, RAW_DNG }
enum class PhotoPipeline { BASELINE_JPEG, BASELINE_RAW, MULTI_FRAME }
enum class UnavailableReason { CAMERA_PERMISSION, CRITICAL_THERMAL, RECORDING_ACTIVE, OUTPUT_NOT_VERIFIED }
enum class FallbackReason { ENGINE_NOT_VALIDATED, YUV_SESSION_NOT_VERIFIED, BUDGET_LIMIT }

/** Measurements are supplied by a validated engine for this input size/device/runtime tuple. */
data class BurstCandidate(val frames: Int, val peakBytesPerFrame: Long, val estimatedMillis: Long) {
    init {
        require(frames >= 2)
        require(peakBytesPerFrame > 0)
        require(estimatedMillis > 0)
    }
}

sealed interface PhotoDecision {
    data class Available(
        val pipeline: PhotoPipeline,
        val session: SessionCombination,
        val frames: Int = 1,
        val fallback: FallbackReason? = null,
    ) : PhotoDecision
    data class Unavailable(val reason: UnavailableReason) : PhotoDecision
}

/** Pure planning only. The adapter must recheck volatile permission, budget and bind state. */
object PhotoPolicy {
    fun select(
        camera: CameraCapabilities,
        permissionGranted: Boolean,
        output: StillOutput,
        profile: PhotoProfile,
        budget: WorkloadBudget,
        burst: BurstCandidate? = null,
    ): PhotoDecision {
        if (!permissionGranted) return PhotoDecision.Unavailable(UnavailableReason.CAMERA_PERMISSION)
        if (budget.thermalState == ThermalState.CRITICAL) {
            return PhotoDecision.Unavailable(UnavailableReason.CRITICAL_THERMAL)
        }
        // P0 has no validated concurrent still+recording route; never rebind under a recording.
        if (budget.recordingActive) return PhotoDecision.Unavailable(UnavailableReason.RECORDING_ACTIVE)
        val format = if (output == StillOutput.RAW_DNG) OutputFormat.RAW_SENSOR else OutputFormat.JPEG
        val baseline = camera.stillSession(format)
            ?: return PhotoDecision.Unavailable(UnavailableReason.OUTPUT_NOT_VERIFIED)
        if (output == StillOutput.RAW_DNG) {
            if (!camera.supports(Feature.RAW)) {
                return PhotoDecision.Unavailable(UnavailableReason.OUTPUT_NOT_VERIFIED)
            }
            return PhotoDecision.Available(PhotoPipeline.BASELINE_RAW, baseline)
        }
        if (profile == PhotoProfile.NATURAL) return PhotoDecision.Available(PhotoPipeline.BASELINE_JPEG, baseline)
        fun fallback(reason: FallbackReason) = PhotoDecision.Available(
            PhotoPipeline.BASELINE_JPEG, baseline, fallback = reason,
        )
        if (burst == null) return fallback(FallbackReason.ENGINE_NOT_VALIDATED)
        val yuvSession = camera.stillSession(OutputFormat.YUV_420_888)
            ?: return fallback(FallbackReason.YUV_SESSION_NOT_VERIFIED)
        if (!budget.permitsBurst(burst.frames, burst.peakBytesPerFrame, burst.estimatedMillis)) {
            return fallback(FallbackReason.BUDGET_LIMIT)
        }
        return PhotoDecision.Available(PhotoPipeline.MULTI_FRAME, yuvSession, burst.frames)
    }
}
