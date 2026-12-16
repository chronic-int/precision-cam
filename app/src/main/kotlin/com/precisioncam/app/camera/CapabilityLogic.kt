package com.precisioncam.app.camera

import com.precisioncam.core.camera.CameraEvent
import com.precisioncam.core.camera.CameraState
import com.precisioncam.core.camera.PhotoDecision
import com.precisioncam.core.camera.PreviewLifecycle
import com.precisioncam.core.camera.StillOutput
import com.precisioncam.core.device.CameraCapabilities
import com.precisioncam.core.device.Feature
import com.precisioncam.core.device.SessionGeneration
import com.precisioncam.core.device.StreamRole

data class CapabilityNotice(
    val message: String,
    val actionLabel: String? = null,
    val isWarning: Boolean = true,
)

/**
 * Pure capability & lifecycle resolution logic shared by CameraViewModel and unit tests.
 */
object CapabilityLogic {

    /**
     * Resolves the truthful supported video height for the active camera based on probed profiles.
     * Returns null when the camera exposes no supported encoder profiles (never fabricates a height).
     */
    fun resolveEffectiveVideoHeight(
        capabilities: CameraCapabilities?,
        preferredHeight: Int,
    ): Int? {
        val supportedHeights = capabilities?.videoProfiles
            ?.mapNotNull { profile ->
                profile.configuration.streams.firstOrNull { it.role == StreamRole.VIDEO }?.height
            }
            ?.distinct()
            ?.sortedDescending()
            .orEmpty()
        if (supportedHeights.isEmpty()) return null
        if (preferredHeight in supportedHeights) return preferredHeight
        return supportedHeights.firstOrNull { it <= preferredHeight } ?: supportedHeights.last()
    }

    /**
     * Computes a non-blocking hardware capability banner when the user selects a mode or output
     * whose hardware features are unavailable or unverified on the active camera.
     */
    fun resolveCapabilityNotice(
        captureMode: CaptureMode,
        stillOutput: StillOutput,
        capabilities: CameraCapabilities?,
        generation: SessionGeneration?,
        photoDecision: PhotoDecision?,
    ): CapabilityNotice? {
        if (capabilities == null || generation == null) return null

        if (captureMode == CaptureMode.VIDEO && capabilities.videoProfiles.isEmpty()) {
            return CapabilityNotice(
                message = "Video recording unavailable — no supported encoder profiles on this camera.",
                isWarning = true,
            )
        }

        if (captureMode != CaptureMode.VIDEO &&
            stillOutput == StillOutput.RAW_DNG &&
            photoDecision is PhotoDecision.Unavailable
        ) {
            return CapabilityNotice(
                message = "RAW / DNG is not verified on this camera sensor.",
                actionLabel = "USE JPEG",
                isWarning = true,
            )
        }

        if (captureMode == CaptureMode.PRO) {
            val manualExp = capabilities.supports(Feature.MANUAL_EXPOSURE, generation)
            val manualFocus = capabilities.supports(Feature.MANUAL_FOCUS, generation)
            return when {
                !manualExp && !manualFocus -> CapabilityNotice(
                    message = "Manual ISO, shutter, and focus unavailable on this sensor (WB active).",
                    isWarning = false,
                )
                !manualExp -> CapabilityNotice(
                    message = "Manual ISO & shutter unavailable on this sensor (WB & focus active).",
                    isWarning = false,
                )
                !manualFocus -> CapabilityNotice(
                    message = "Manual focus unavailable on this lens (ISO, shutter & WB active).",
                    isWarning = false,
                )
                else -> null
            }
        }

        return null
    }

    /**
     * Produces the exact CameraEvent sequence to recover from ERROR (including when automatic retries
     * are exhausted) or to re-open cleanly with a fresh SessionGeneration without violating CameraReducer.
     */
    fun buildRecoveryEvents(
        current: CameraState,
        permissionGranted: Boolean,
        nextGeneration: SessionGeneration,
    ): List<CameraEvent> {
        if (current.preview == PreviewLifecycle.ERROR &&
            current.retriesRemaining > 0 &&
            current.foreground &&
            current.permissionGranted &&
            !current.thermalBlocked &&
            !current.video.busy
        ) {
            return listOf(CameraEvent.Retry)
        }
        val canOpenDirectly = current.preview in setOf(
            PreviewLifecycle.CLOSED,
            PreviewLifecycle.SUSPENDED,
            PreviewLifecycle.AWAITING_PERMISSION,
        )
        return if (canOpenDirectly) {
            listOf(CameraEvent.Open(permissionGranted, nextGeneration))
        } else {
            listOf(
                CameraEvent.Backgrounded,
                CameraEvent.Open(permissionGranted, nextGeneration),
            )
        }
    }
}
