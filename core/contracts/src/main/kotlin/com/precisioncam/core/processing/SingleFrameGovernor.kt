package com.precisioncam.core.processing

import com.precisioncam.core.camera.*
import com.precisioncam.core.device.*
import com.precisioncam.core.performance.*
import java.util.Collections

enum class SceneRequirement { GENERAL, LOW_LIGHT, TEXT, MOTION, COLOR_CRITICAL }
enum class TensorOperation { CONV_2D, DEPTHWISE_CONV_2D, ADD, MUL, RELU, RESIZE_BILINEAR }
enum class QualificationPlatform { PHYSICAL_DEVICE, EMULATOR, SYNTHETIC }
enum class RuntimeApiFamily { LEGACY_INTERPRETER, MODERN_OPTIONAL }
enum class GovernorFallback {
    NO_RECIPE, UNIMPLEMENTED, UNQUALIFIED, NON_PHYSICAL_QUALIFICATION, RECIPE_OR_CAMERA_MISMATCH,
    RUNTIME_INCOMPATIBLE, MODEL_UNAVAILABLE, MODEL_INTEGRITY, MODEL_LICENSE, OFFLINE_MODEL_MISSING,
    OPERATIONS_UNSUPPORTED, API_UNSUPPORTED, SESSION_UNVERIFIED, SCENE_UNQUALIFIED, PROFILE_RECIPE_IDENTICAL,
    MEMORY, DEADLINE, THERMAL_UNKNOWN, THERMAL_UNQUALIFIED, THERMAL_THROTTLED, CANCELLED,
}
/** Distinct from ProcessingCost: exactly ONE captured input; never padded to fake a burst. */
data class SingleFrameCost(val fixedBytes: Long, val tensorBytes: Long, val bufferBytes: Long, val measuredPeakBytes: Long, val p95Millis: Long) {
    init { require(fixedBytes >= 0 && tensorBytes > 0 && bufferBytes >= 0 && measuredPeakBytes > 0 && p95Millis > 0) }
    fun fits(memory: Long): Boolean {
        if (measuredPeakBytes > memory) return false
        var remaining = memory
        for (allocation in listOf(fixedBytes, tensorBytes, bufferBytes)) {
            if (allocation > remaining) return false
            remaining -= allocation
        }
        return true
    }
}
class SingleFrameRecipe(
    val id: String, val version: Int, val profile: PhotoProfile, val implementation: ImplementationKey,
    val modelSha256: String, val parametersVersion: String, val inputSession: SessionConfiguration,
    val cost: SingleFrameCost, operations: Set<TensorOperation>, val qualityRank: Int,
) {
    val operations: Set<TensorOperation> = immutable(operations)
    init {
        require(id.isNotBlank() && version > 0 && profile != PhotoProfile.NATURAL && parametersVersion.isNotBlank())
        require(modelSha256.matches(Regex("[a-f0-9]{64}")) && operations.isNotEmpty() && qualityRank >= 0)
    }
    fun sameExecutionAs(other: SingleFrameRecipe) = implementation == other.implementation &&
        modelSha256 == other.modelSha256 && parametersVersion == other.parametersVersion && inputSession == other.inputSession
    fun sameQualificationAs(other: SingleFrameRecipe) = sameExecutionAs(other) && id == other.id && version == other.version &&
        profile == other.profile && cost == other.cost && operations == other.operations && qualityRank == other.qualityRank
}
class SingleFrameQualification(
    val testedRecipe: SingleFrameRecipe, val cameraId: String, val runtime: RuntimeKey,
    val platform: QualificationPlatform, val origin: EvidenceOrigin, val evidenceReference: String,
    val pixelAndColorCorrect: Boolean, val sceneQualityPassed: Boolean, val metadataPassed: Boolean,
    val fallbackAndCancellationPassed: Boolean, thermalStates: Set<ThermalState>, scenes: Set<SceneRequirement>,
) {
    val thermalStates: Set<ThermalState> = immutable(thermalStates)
    val scenes: Set<SceneRequirement> = immutable(scenes)
    init { require(cameraId.isNotBlank() && evidenceReference.isNotBlank()) }
}
data class InstalledModel(val sha256: String, val integrityVerified: Boolean, val licenseReviewed: Boolean, val offlineAvailable: Boolean) {
    init { require(sha256.matches(Regex("[a-f0-9]{64}"))) }
}
class ValidatedSingleFrameRuntime(
    val key: RuntimeKey, val minApi: Int, val compatible: Boolean, implementations: Set<ImplementationKey>,
    operations: Set<TensorOperation>, models: Set<InstalledModel>,
    val apiFamily: RuntimeApiFamily = RuntimeApiFamily.MODERN_OPTIONAL,
) {
    val implementations: Set<ImplementationKey> = immutable(implementations)
    val operations: Set<TensorOperation> = immutable(operations)
    val models: Set<InstalledModel> = immutable(models)
    init {
        require(minApi >= if (apiFamily == RuntimeApiFamily.LEGACY_INTERPRETER) 23 else 24)
        if (key.accelerator == com.precisioncam.core.neural.Accelerator.NPU) require(minApi >= 31)
    }
}
data class SingleFrameRegistration(val recipe: SingleFrameRecipe, val status: ImplementationStatus, val qualification: SingleFrameQualification?)
sealed interface SingleFrameSelection {
    data class Unavailable(val capture: PhotoDecision.Unavailable) : SingleFrameSelection
    /** Includes RAW bypass unchanged. An unavailable RAW output never becomes JPEG. */
    data class Baseline(val capture: PhotoDecision.Available, val reasons: Set<GovernorFallback>) : SingleFrameSelection
    /** A plan only. No runtime, publication, model or processing stage has executed. */
    data class Plan(val recipe: SingleFrameRecipe, val session: SessionCombination, val runtime: RuntimeKey) : SingleFrameSelection
}

/** Additive contract only: the Android camera never calls this experimental selector. No imports or registry adapter. */
object SingleFrameGovernor {
    fun select(camera: CameraCapabilities, current: SessionGeneration, permission: Boolean, output: StillOutput,
        profile: PhotoProfile, budget: WorkloadBudget, api: Int, scene: SceneRequirement, remainingMillis: Long,
        cancelled: Boolean, registrations: List<SingleFrameRegistration>, runtime: ValidatedSingleFrameRuntime?): SingleFrameSelection {
        require(api > 0 && remainingMillis >= 0)
        val baseline = PhotoPolicy.select(camera, current, permission, output, PhotoProfile.NATURAL, budget)
        if (baseline is PhotoDecision.Unavailable) return SingleFrameSelection.Unavailable(baseline)
        baseline as PhotoDecision.Available
        fun fallback(reasons: Set<GovernorFallback>) = SingleFrameSelection.Baseline(baseline.copy(requestedProfile = profile,
            fallbackReasons = if (output == StillOutput.RAW_DNG && profile != PhotoProfile.NATURAL) setOf(FallbackReason.RAW_BYPASSES_PROCESSING) else emptySet()), reasons)
        if (profile == PhotoProfile.NATURAL || output == StillOutput.RAW_DNG) return fallback(emptySet())
        if (cancelled) return fallback(setOf(GovernorFallback.CANCELLED))
        val matching = registrations.filter { it.recipe.profile == profile }
        val ordered = if (profile == PhotoProfile.MAXIMUM_QUALITY) matching.sortedByDescending { it.recipe.qualityRank } else matching.sortedBy { it.recipe.cost.p95Millis }
        if (ordered.isEmpty()) return fallback(setOf(GovernorFallback.NO_RECIPE))
        val failures = mutableSetOf<GovernorFallback>()
        for (registration in ordered) {
            val recipe = registration.recipe
            val qualification = registration.qualification
            val limits = mutableSetOf<GovernorFallback>()
            if (registration.status != ImplementationStatus.IMPLEMENTED) limits += GovernorFallback.UNIMPLEMENTED
            if (qualification == null) limits += GovernorFallback.UNQUALIFIED
            else {
                if (qualification.origin != EvidenceOrigin.DEVICE_OBSERVATION || qualification.platform != QualificationPlatform.PHYSICAL_DEVICE) limits += GovernorFallback.NON_PHYSICAL_QUALIFICATION
                // Recipes are immutable snapshots. Qualification cannot be borrowed by a changed registration.
                if (!qualification.testedRecipe.sameQualificationAs(recipe) || qualification.cameraId != current.cameraId ||
                    !qualification.pixelAndColorCorrect || !qualification.sceneQualityPassed || !qualification.metadataPassed || !qualification.fallbackAndCancellationPassed) limits += GovernorFallback.RECIPE_OR_CAMERA_MISMATCH
                if (qualification.runtime != runtime?.key) limits += GovernorFallback.RUNTIME_INCOMPATIBLE
                if (scene !in qualification.scenes) limits += GovernorFallback.SCENE_UNQUALIFIED
            }
            if (runtime == null || !runtime.compatible || recipe.implementation !in runtime.implementations) limits += GovernorFallback.RUNTIME_INCOMPATIBLE
            else {
                if (api < runtime.minApi) limits += GovernorFallback.API_UNSUPPORTED
                if (!runtime.operations.containsAll(recipe.operations)) limits += GovernorFallback.OPERATIONS_UNSUPPORTED
                val model = runtime.models.singleOrNull { it.sha256 == recipe.modelSha256 }
                if (model == null) limits += GovernorFallback.MODEL_UNAVAILABLE
                else {
                    if (!model.integrityVerified) limits += GovernorFallback.MODEL_INTEGRITY
                    if (!model.licenseReviewed) limits += GovernorFallback.MODEL_LICENSE
                    if (!model.offlineAvailable) limits += GovernorFallback.OFFLINE_MODEL_MISSING
                }
            }
            if (profile == PhotoProfile.MAXIMUM_QUALITY && registrations.any { it.recipe.profile == PhotoProfile.PRECISION_ADAPTIVE && recipe.sameExecutionAs(it.recipe) }) limits += GovernorFallback.PROFILE_RECIPE_IDENTICAL
            val session = camera.sessionFor(recipe.inputSession, current)
            val input = recipe.inputSession
            val formats = input.streams.map { it.role to it.format }.toSet()
            // Same exposure can retain an independent JPEG while processing its YUV input.
            // Two separate verified pairs do not establish this three-output combination.
            if (session == null || input.settings != SessionSettings() || input.streams.size != 3 || input.streams.any { it.physicalCameraId != null } ||
                formats != setOf(StreamRole.PREVIEW to OutputFormat.PRIVATE_PREVIEW, StreamRole.STILL to OutputFormat.YUV_420_888, StreamRole.STILL to OutputFormat.JPEG)) limits += GovernorFallback.SESSION_UNVERIFIED
            if (!recipe.cost.fits(budget.processingMemoryBytes)) limits += GovernorFallback.MEMORY
            if (recipe.cost.p95Millis > remainingMillis || recipe.cost.p95Millis > budget.maxProcessingMillis) limits += GovernorFallback.DEADLINE
            when (budget.thermalState) {
                ThermalState.UNKNOWN -> limits += GovernorFallback.THERMAL_UNKNOWN
                ThermalState.SEVERE, ThermalState.CRITICAL -> limits += GovernorFallback.THERMAL_THROTTLED
                else -> if (budget.thermalState !in qualification?.thermalStates.orEmpty()) limits += GovernorFallback.THERMAL_UNQUALIFIED
            }
            if (limits.isEmpty() && runtime != null && session != null) return SingleFrameSelection.Plan(recipe, session, runtime.key)
            failures += limits
        }
        return fallback(immutable(failures))
    }
}
private fun <T> immutable(values: Set<T>): Set<T> = Collections.unmodifiableSet(LinkedHashSet(values))
