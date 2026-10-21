package com.precisioncam.core.camera

import com.precisioncam.core.device.*
import com.precisioncam.core.performance.ThermalState

enum class CameraPermission { GRANTED, DENIED, SETTINGS_REQUIRED }

object PermissionPolicy {
    fun evaluate(granted: Boolean, requestedBefore: Boolean, rationale: Boolean): CameraPermission = when {
        granted -> CameraPermission.GRANTED
        requestedBefore && !rationale -> CameraPermission.SETTINGS_REQUIRED
        else -> CameraPermission.DENIED
    }
}

/** Receives only live adapter callbacks, never diagnostic imports. Not a physical-device certificate. */
class BindingObservation(val generation: SessionGeneration) {
    private var configured = false
    private var streaming = false
    private var invalidated = false
    fun configured(current: SessionGeneration) { if (current == generation && !invalidated) configured = true }
    fun streaming(current: SessionGeneration) { if (current == generation && !invalidated) streaming = true }
    fun invalidate() { invalidated = true }
    fun verified(configuration: SessionConfiguration, current: SessionGeneration): SessionCombination? =
        if (current == generation && configured && streaming && !invalidated && configuration.isBaselineStill(OutputFormat.JPEG)) {
            SessionCombination(configuration, SessionVerification(configuration, CapabilityEvidence(
                Support.VERIFIED, "Live CameraX Preview + JPEG bind, negotiated outputs and streaming preview",
                EvidenceOrigin.DEVICE_OBSERVATION, generation,
            )))
        } else null
    fun verifiedVideo(configuration: SessionConfiguration, current: SessionGeneration): SessionCombination? =
        if (current == generation && configured && streaming && !invalidated && configuration.isBaselineVideo())
            SessionCombination(configuration, SessionVerification(configuration, CapabilityEvidence(Support.VERIFIED,
                "Live CameraX Preview + Recorder binding, negotiated outputs and streaming preview; clip not yet qualified",
                EvidenceOrigin.DEVICE_OBSERVATION, generation))) else null
}

/** Conservative recovery for baseline camera access only, never enhanced-workload qualification. */
class ThermalRecoveryGate(initiallyBlocked: Boolean = false, private val quietMillis: Long = 30_000) {
    var blocked: Boolean = initiallyBlocked
        private set
    private var nominalSince: Long? = null
    private var previousSample: Long? = null
    init { require(quietMillis > 0) }
    fun observe(state: ThermalState, nowMillis: Long, foreground: Boolean): Boolean {
        require(nowMillis >= 0)
        val previous = previousSample
        if (previous != null && (nowMillis < previous || nowMillis - previous > 5_000)) nominalSince = null
        previousSample = nowMillis
        if (state == ThermalState.CRITICAL) blocked = true
        if (!foreground || state != ThermalState.NOMINAL) nominalSince = null
        else if (blocked && nominalSince == null) nominalSince = nowMillis
        if (blocked && nominalSince?.let { nowMillis - it >= quietMillis } == true) {
            blocked = false
            nominalSince = null
            return true
        }
        return false
    }
}
