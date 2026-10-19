package com.precisioncam.core.performance

enum class ThermalState { UNKNOWN, NOMINAL, LIGHT, MODERATE, SEVERE, CRITICAL }
enum class ResourceLimit { MEMORY, TIME, FRAME_COUNT, THERMAL_UNKNOWN, THERMAL_UNQUALIFIED, THERMAL_THROTTLED, RECORDING }
data class ProcessingCost(val frames: Int, val fixedMemoryBytes: Long, val bytesPerFrame: Long, val p95Millis: Long) {
    init { require(frames >= 2 && fixedMemoryBytes >= 0 && bytesPerFrame > 0 && p95Millis > 0) }
}
/** Incremental allowance after capture/encoder/OS reserves; fixed and per-frame allocations both count. */
data class WorkloadBudget(
    val processingMemoryBytes: Long, val maxPhotoFrames: Int, val maxProcessingMillis: Long,
    val thermalState: ThermalState, val recordingActive: Boolean,
) {
    init { require(processingMemoryBytes >= 0 && maxPhotoFrames >= 1 && maxProcessingMillis >= 0) }
    /** Caller supplies thermal coverage only after recipe/runtime/device qualification. */
    fun assess(cost: ProcessingCost, measuredThermalStates: Set<ThermalState>): Set<ResourceLimit> = buildSet {
        if (recordingActive) add(ResourceLimit.RECORDING)
        when (thermalState) {
            ThermalState.UNKNOWN -> add(ResourceLimit.THERMAL_UNKNOWN)
            ThermalState.SEVERE, ThermalState.CRITICAL -> add(ResourceLimit.THERMAL_THROTTLED)
            else -> if (thermalState !in measuredThermalStates) add(ResourceLimit.THERMAL_UNQUALIFIED)
        }
        if (cost.frames > maxPhotoFrames) add(ResourceLimit.FRAME_COUNT)
        if (cost.p95Millis > maxProcessingMillis) add(ResourceLimit.TIME)
        // Subtract fixed overhead before division; neither frames*bytes nor a sum can overflow.
        if (cost.fixedMemoryBytes > processingMemoryBytes ||
            cost.bytesPerFrame > (processingMemoryBytes - cost.fixedMemoryBytes) / cost.frames) add(ResourceLimit.MEMORY)
    }
}
