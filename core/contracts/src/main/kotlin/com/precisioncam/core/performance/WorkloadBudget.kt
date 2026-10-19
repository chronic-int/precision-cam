package com.precisioncam.core.performance

enum class ThermalState { UNKNOWN, NOMINAL, MODERATE, SEVERE, CRITICAL }

/** Incremental processing allowance after camera/encoder/OS reserves; not total device RAM. */
data class WorkloadBudget(
    val processingMemoryBytes: Long,
    val maxPhotoFrames: Int,
    val maxProcessingMillis: Long,
    val thermalState: ThermalState,
    val recordingActive: Boolean,
) {
    init {
        require(processingMemoryBytes >= 0)
        require(maxPhotoFrames >= 1)
        require(maxProcessingMillis >= 0)
    }

    fun permitsBurst(frames: Int, peakBytesPerFrame: Long, estimatedMillis: Long): Boolean =
        frames >= 2 && frames <= maxPhotoFrames && peakBytesPerFrame > 0 &&
            estimatedMillis > 0 && estimatedMillis <= maxProcessingMillis &&
            peakBytesPerFrame <= processingMemoryBytes / frames &&
            thermalState == ThermalState.NOMINAL && !recordingActive
}
