package com.precisioncam.core.processing

import com.precisioncam.core.device.EvidenceOrigin
import com.precisioncam.core.device.SessionConfiguration
import com.precisioncam.core.neural.Accelerator
import com.precisioncam.core.performance.ProcessingCost
import com.precisioncam.core.performance.ThermalState
import java.util.Collections

enum class PhotoProfile { NATURAL, PRECISION_ADAPTIVE, MAXIMUM_QUALITY }
enum class ImplementationStatus { UNIMPLEMENTED, IMPLEMENTED }
data class ImplementationKey(val id: String, val version: Int) {
    init { require(id.isNotBlank() && version > 0) }
}
data class RuntimeKey(
    val deviceSoftwareToken: String, val runtimeVersion: String,
    val driverVersion: String, val accelerator: Accelerator,
) {
    init { require(deviceSoftwareToken.isNotBlank() && runtimeVersion.isNotBlank() && driverVersion.isNotBlank()) }
}
data class RecipeSpec(
    val id: String, val version: Int, val profile: PhotoProfile, val implementation: ImplementationKey,
    val parametersVersion: String, val inputSession: SessionConfiguration, val cost: ProcessingCost,
    val qualityRank: Int, val modelSha256: String? = null,
) {
    init {
        require(id.isNotBlank() && version > 0 && parametersVersion.isNotBlank() && qualityRank >= 0)
        require(profile != PhotoProfile.NATURAL)
        require(modelSha256 == null || modelSha256.matches(Regex("[a-f0-9]{64}")))
    }
    /** Names/ranks alone cannot turn the same workload into a distinct processing profile. */
    fun sameExecutionAs(other: RecipeSpec): Boolean = implementation == other.implementation &&
        parametersVersion == other.parametersVersion && inputSession == other.inputSession &&
        cost.frames == other.cost.frames && modelSha256 == other.modelSha256
}
/** Exact recipe snapshot binds measured costs/parameters to the tested implementation. */
class RecipeQualification(
    val testedRecipe: RecipeSpec, val cameraId: String, val runtime: RuntimeKey,
    val origin: EvidenceOrigin, val evidenceReference: String, val correctnessPassed: Boolean,
    val baselineFallbackPassed: Boolean, measuredThermalStates: Set<ThermalState>,
) {
    val measuredThermalStates: Set<ThermalState> = Collections.unmodifiableSet(LinkedHashSet(measuredThermalStates))
    init { require(cameraId.isNotBlank() && evidenceReference.isNotBlank()) }
}
data class RecipeRegistration(
    val recipe: RecipeSpec, val status: ImplementationStatus, val qualification: RecipeQualification? = null,
)
data class ProcessingRuntime(
    val key: RuntimeKey, val installedImplementations: Set<ImplementationKey> = emptySet(),
    val availableModelHashes: Set<String> = emptySet(),
)
