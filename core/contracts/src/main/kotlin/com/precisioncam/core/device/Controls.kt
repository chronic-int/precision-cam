package com.precisioncam.core.device

data class VerifiedControl<T>(val descriptor: T, val evidence: CapabilityEvidence, val observedDescriptor: T = descriptor) {
    fun availableFor(current: SessionGeneration): T? = if (descriptor == observedDescriptor && evidence.isVerifiedFor(current)) descriptor else null
}
/** Logical zoom bounds do not describe optical lenses or independently openable physical IDs. */
data class ZoomCapability(val minRatio: Double, val maxRatio: Double) {
    init { require(minRatio.isFinite() && maxRatio.isFinite() && minRatio > 0 && maxRatio >= minRatio) }
}
enum class FocusType { FIXED, VARIABLE }
data class FocusCapability(
    val type: FocusType, val minimumFocusDistanceDiopters: Double?,
    val supportsTapAf: Boolean, val supportsTapAe: Boolean,
) {
    init {
        require(minimumFocusDistanceDiopters == null ||
            (minimumFocusDistanceDiopters.isFinite() && minimumFocusDistanceDiopters >= 0))
        if (type == FocusType.FIXED) require(!supportsTapAf && minimumFocusDistanceDiopters == 0.0)
        else require(minimumFocusDistanceDiopters == null || minimumFocusDistanceDiopters > 0)
    }
}
data class EvStep(val numerator: Int, val denominator: Int) {
    init { require(numerator > 0 && denominator > 0) }
    fun value(): Double = numerator.toDouble() / denominator
}
data class ExposureCompensation(val minIndex: Int, val maxIndex: Int, val step: EvStep) {
    init { require(minIndex <= 0 && maxIndex >= 0) }
    fun evAt(index: Int): Double {
        require(index in minIndex..maxIndex)
        return index.toDouble() * step.value()
    }
}
data class ManualExposure(val minIso: Int, val maxIso: Int, val minExposureNanos: Long, val maxExposureNanos: Long) {
    init { require(minIso > 0 && maxIso >= minIso && minExposureNanos > 0 && maxExposureNanos >= minExposureNanos) }
}
/** Membership/focal length alone does not grant access; this route needs its own current observation. */
data class PhysicalLensRoute(val physicalCameraId: String, val focalLengthMm: Double) {
    init { require(physicalCameraId.isNotBlank() && focalLengthMm.isFinite() && focalLengthMm > 0) }
}
data class ControlCapabilities(
    val zoom: VerifiedControl<ZoomCapability>? = null,
    val focus: VerifiedControl<FocusCapability>? = null,
    val exposureCompensation: VerifiedControl<ExposureCompensation>? = null,
    val manualExposure: VerifiedControl<ManualExposure>? = null,
    val physicalRoutes: List<VerifiedControl<PhysicalLensRoute>> = emptyList(),
)
