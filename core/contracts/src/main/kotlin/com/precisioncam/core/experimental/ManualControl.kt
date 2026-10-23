package com.precisioncam.core.experimental

import com.precisioncam.core.camera.*
import com.precisioncam.core.device.*

/** Isolated Camera2 lab only. Never an applied-control descriptor in CameraCapabilities. */
data class LabSessionEvidence(val generation: SessionGeneration, val configured: Boolean,
    val origin: EvidenceOrigin = EvidenceOrigin.SYNTHETIC)
data class ManualControlRequest(val generation: SessionGeneration, val exposure: ManualExposureProposal? = null,
    val focusDiopters: Double? = null, val whiteBalance: WhiteBalancePreset = WhiteBalancePreset.AUTO,
    val aeLock: Boolean = false, val awbLock: Boolean = false, val evCompensation: Int? = null)
enum class ManualBlock { CLOSED, SESSION, GENERATION, UNTRUSTED, SENSOR, EXPOSURE, FOCUS, WHITE_BALANCE, LOCK, EV_WITH_MANUAL, EV_RANGE }
data class ControlTicket(val sequence: Long, val request: ManualControlRequest)
data class ObservedControls(val generation: SessionGeneration, val requestSequence: Long, val aeOff: Boolean?,
    val iso: Int?, val exposureNanos: Long?, val focusDiopters: Double?, val whiteBalance: WhiteBalancePreset?,
    val aeLocked: Boolean?, val awbLocked: Boolean?)
enum class ControlConfirmation { STALE, MISSING_RESULT, MATCHED, ADJUSTED }
class ManualControlSession(private val inventory: ProfessionalCameraInventory, private val evidence: LabSessionEvidence,
    private val evRange: IntRange? = null) {
    private var active = true; private var sequence = 0L
    private var latest: ControlTicket? = null
    fun invalidate() { active = false; latest = null }
    fun blockers(request: ManualControlRequest): Set<ManualBlock> = buildSet {
        if (!active || sequence == Long.MAX_VALUE) add(ManualBlock.CLOSED)
        if (!evidence.configured) add(ManualBlock.SESSION)
        if (request.generation != evidence.generation || inventory.generation != evidence.generation) add(ManualBlock.GENERATION)
        if (evidence.origin != EvidenceOrigin.DEVICE_OBSERVATION || inventory.origin != EvidenceOrigin.DEVICE_OBSERVATION) add(ManualBlock.UNTRUSTED)
        val manual = request.exposure
        if (manual != null) {
            if (!inventory.aeOff || !inventory.manualSensorRequestKeys || inventory.manualExposure == null) add(ManualBlock.SENSOR)
            val range = inventory.manualExposure
            if (range == null || manual.iso !in range.minIso..range.maxIso || manual.exposureNanos !in range.minExposureNanos..range.maxExposureNanos ||
                manual.frameDurationNanos <= 0 || manual.frameDurationNanos > (inventory.maximumFrameDurationNanos ?: 0) || manual.exposureNanos > manual.frameDurationNanos) add(ManualBlock.EXPOSURE)
            if (request.evCompensation != null) add(ManualBlock.EV_WITH_MANUAL)
            if (request.aeLock) add(ManualBlock.LOCK)
        } else request.evCompensation?.let { if (evRange == null || it !in evRange) add(ManualBlock.EV_RANGE) }
        request.focusDiopters?.let { if (!it.isFinite() || it < 0 || !inventory.afOff || inventory.maximumFocusDiopters == null || it > inventory.maximumFocusDiopters) add(ManualBlock.FOCUS) }
        // OFF requires a future coherent gains/transform contract; a Kelvin number is not a preset.
        if (request.whiteBalance == WhiteBalancePreset.OFF || request.whiteBalance !in inventory.whiteBalancePresets) add(ManualBlock.WHITE_BALANCE)
        if ((request.aeLock && !inventory.aeLock) || (request.awbLock && !inventory.awbLock)) add(ManualBlock.LOCK)
    }
    fun prepare(request: ManualControlRequest): ControlTicket? {
        if (blockers(request).isNotEmpty()) return null
        return ControlTicket(++sequence, request).also { latest = it }
    }
    fun confirm(ticket: ControlTicket, observed: ObservedControls): ControlConfirmation {
        if (!active || latest != ticket || observed.generation != evidence.generation || observed.requestSequence != ticket.sequence) return ControlConfirmation.STALE
        if (observed.aeOff == null) return ControlConfirmation.MISSING_RESULT
        val request = ticket.request; val manual = request.exposure
        if (manual != null && (observed.iso == null || observed.exposureNanos == null)) return ControlConfirmation.MISSING_RESULT
        val matches = observed.aeOff == (manual != null) && (manual == null || (observed.iso == manual.iso && observed.exposureNanos == manual.exposureNanos)) &&
            (request.focusDiopters == null || observed.focusDiopters == request.focusDiopters) && observed.whiteBalance == request.whiteBalance &&
            (!request.aeLock || observed.aeLocked == true) && (!request.awbLock || observed.awbLocked == true)
        return if (matches) ControlConfirmation.MATCHED else ControlConfirmation.ADJUSTED
    }
}
