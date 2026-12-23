package com.precisioncam.core.camera

import com.precisioncam.core.device.*

/** Names match CameraX. The core's PORTRAIT session setting maps to CameraX BOKEH. */
enum class OemExtension { BOKEH, NIGHT, HDR }
enum class ExtensionAvailability { UNQUERIED, RUNTIME_UNAVAILABLE, UNSUPPORTED, ADVERTISED_BIND_REQUIRED, QUERY_FAILED }
data class ExtensionObservation(val generation: SessionGeneration, val kind: OemExtension,
    val availability: ExtensionAvailability, val origin: EvidenceOrigin = EvidenceOrigin.SYNTHETIC) {
    fun canPlan(current: SessionGeneration) = current == generation && origin == EvidenceOrigin.DEVICE_OBSERVATION && availability == ExtensionAvailability.ADVERTISED_BIND_REQUIRED
}
data class ExtensionInventory(val generation: SessionGeneration, val observations: Map<OemExtension, ExtensionObservation>) {
    init { require(observations.all { (kind, value) -> kind == value.kind && value.generation == generation }) }
    fun observation(kind: OemExtension, current: SessionGeneration): ExtensionObservation? = observations[kind]?.takeIf { generation == current }
}
data class ExtensionBindingPlan(val generation: SessionGeneration, val extension: OemExtension, val settings: SessionSettings)
object ExtensionRoutePolicy {
    /** A plan invalidates the old session. It is never a SessionVerification or capture permission. */
    fun plan(observation: ExtensionObservation?, current: SessionGeneration, busy: Boolean, permission: Boolean,
        foreground: Boolean): ExtensionBindingPlan? {
        if (observation?.canPlan(current) != true || busy || !permission || !foreground || current.number == Long.MAX_VALUE) return null
        val mode = when (observation.kind) { OemExtension.BOKEH -> ExtensionMode.PORTRAIT; OemExtension.NIGHT -> ExtensionMode.NIGHT; OemExtension.HDR -> ExtensionMode.HDR }
        return ExtensionBindingPlan(current.invalidate(InvalidationReason.CONFIGURATION_CHANGED).current, observation.kind, SessionSettings(extension = mode))
    }
}

enum class WhiteBalancePreset { OFF, AUTO, INCANDESCENT, FLUORESCENT, WARM_FLUORESCENT, DAYLIGHT, CLOUDY_DAYLIGHT, TWILIGHT, SHADE }
enum class FocusCalibration { UNKNOWN, APPROXIMATE, CALIBRATED }
data class ProfessionalCameraInventory(
    val generation: SessionGeneration, val manualExposure: ManualExposure?, val aeOff: Boolean,
    val manualSensorRequestKeys: Boolean, val maximumFrameDurationNanos: Long?,
    val afOff: Boolean, val maximumFocusDiopters: Double?, val focusCalibration: FocusCalibration,
    val whiteBalancePresets: Set<WhiteBalancePreset>, val awbLock: Boolean, val aeLock: Boolean,
    val rawAdvertised: Boolean, val rawSizes: List<PhotoDimensions>,
    val origin: EvidenceOrigin = EvidenceOrigin.SYNTHETIC,
)
data class ManualExposureProposal(val iso: Int, val exposureNanos: Long, val frameDurationNanos: Long)
enum class ProControlBlock { INTERNAL_OPT_IN, STALE_GENERATION, UNTRUSTED, NOT_ADVERTISED, RANGE, FRAME_DURATION, SESSION, PERMISSION, BACKGROUND, BUSY, WRONG_MODE }
object ProControlPolicy {
    /** Validates a potential isolated operation; an accepted proposal is not an applied CaptureRequest. */
    fun blockers(proposal: ManualExposureProposal, inventory: ProfessionalCameraInventory?, state: CameraState,
        capabilities: CameraCapabilities?, internalOptIn: Boolean): Set<ProControlBlock> = buildSet {
        if (!internalOptIn) add(ProControlBlock.INTERNAL_OPT_IN)
        val current = state.generation
        if (current == null || inventory?.generation != current || capabilities?.generation != current) add(ProControlBlock.STALE_GENERATION)
        if (inventory?.origin != EvidenceOrigin.DEVICE_OBSERVATION) add(ProControlBlock.UNTRUSTED)
        val bounds = inventory?.manualExposure
        if (bounds == null || !inventory.aeOff || !inventory.manualSensorRequestKeys) add(ProControlBlock.NOT_ADVERTISED)
        if (bounds == null || proposal.iso !in bounds.minIso..bounds.maxIso || proposal.exposureNanos !in bounds.minExposureNanos..bounds.maxExposureNanos) add(ProControlBlock.RANGE)
        val maximumFrame = inventory?.maximumFrameDurationNanos
        if (maximumFrame == null || proposal.frameDurationNanos <= 0 || proposal.frameDurationNanos > maximumFrame || proposal.exposureNanos > proposal.frameDurationNanos) add(ProControlBlock.FRAME_DURATION)
        if (current == null || capabilities?.baselineStillSession(OutputFormat.JPEG, current) == null || state.preview != PreviewLifecycle.ACTIVE) add(ProControlBlock.SESSION)
        if (!state.permissionGranted) add(ProControlBlock.PERMISSION)
        if (!state.foreground) add(ProControlBlock.BACKGROUND)
        if (state.photo.busy || state.video.busy || state.thermalBlocked) add(ProControlBlock.BUSY)
        if (state.mode != CameraMode.PHOTO) add(ProControlBlock.WRONG_MODE)
    }
}
