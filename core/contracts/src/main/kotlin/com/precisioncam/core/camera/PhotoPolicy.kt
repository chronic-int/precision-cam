package com.precisioncam.core.camera

import com.precisioncam.core.device.CameraCapabilities
import com.precisioncam.core.device.EvidenceOrigin
import com.precisioncam.core.device.Feature
import com.precisioncam.core.device.OutputFormat
import com.precisioncam.core.device.SessionCombination
import com.precisioncam.core.device.SessionGeneration
import com.precisioncam.core.device.StreamRole
import com.precisioncam.core.performance.ResourceLimit
import com.precisioncam.core.performance.ThermalState
import com.precisioncam.core.performance.WorkloadBudget
import com.precisioncam.core.processing.ImplementationStatus
import com.precisioncam.core.processing.PhotoProfile
import com.precisioncam.core.processing.ProcessingRuntime
import com.precisioncam.core.processing.RecipeRegistration
import com.precisioncam.core.processing.RecipeSpec

enum class StillOutput { JPEG, RAW_DNG }
enum class PhotoPipeline { BASELINE_JPEG, BASELINE_RAW, MULTI_FRAME }
enum class UnavailableReason { CAMERA_PERMISSION, CRITICAL_THERMAL, RECORDING_ACTIVE, STALE_GENERATION, OUTPUT_NOT_VERIFIED }
enum class FallbackReason {
    PROFILE_NOT_QUALIFIED, PIPELINE_NOT_IMPLEMENTED, ENGINE_UNAVAILABLE, SYNTHETIC_QUALIFICATION,
    QUALIFICATION_MISMATCH, PROFILE_RECIPE_IDENTICAL, RUNTIME_UNAVAILABLE, YUV_SESSION_NOT_VERIFIED,
    MEMORY_LIMIT, TIME_LIMIT, FRAME_LIMIT, THERMAL_UNKNOWN, THERMAL_UNQUALIFIED, THERMAL_THROTTLED, RAW_BYPASSES_PROCESSING,
}
sealed interface PhotoDecision {
    /** This is a plan, not a claim that processing or a neural model has run. */
    data class Available(
        val pipeline: PhotoPipeline, val session: SessionCombination, val requestedProfile: PhotoProfile,
        val plannedProfile: PhotoProfile = PhotoProfile.NATURAL, val recipe: RecipeSpec? = null,
        val fallbackReasons: Set<FallbackReason> = emptySet(),
    ) : PhotoDecision
    data class Unavailable(val reason: UnavailableReason) : PhotoDecision
}
object PhotoPolicy {
    fun select(
        camera: CameraCapabilities, current: SessionGeneration, permissionGranted: Boolean,
        output: StillOutput, profile: PhotoProfile, budget: WorkloadBudget,
        recipes: List<RecipeRegistration> = emptyList(), runtime: ProcessingRuntime? = null,
    ): PhotoDecision {
        if (!permissionGranted) return PhotoDecision.Unavailable(UnavailableReason.CAMERA_PERMISSION)
        if (budget.thermalState == ThermalState.CRITICAL) return PhotoDecision.Unavailable(UnavailableReason.CRITICAL_THERMAL)
        if (budget.recordingActive) return PhotoDecision.Unavailable(UnavailableReason.RECORDING_ACTIVE)
        if (camera.generation != current) return PhotoDecision.Unavailable(UnavailableReason.STALE_GENERATION)
        val format = if (output == StillOutput.RAW_DNG) OutputFormat.RAW_SENSOR else OutputFormat.JPEG
        val baseline = camera.baselineStillSession(format, current)
            ?: return PhotoDecision.Unavailable(UnavailableReason.OUTPUT_NOT_VERIFIED)
        if (output == StillOutput.RAW_DNG) {
            if (!camera.supports(Feature.RAW, current)) return PhotoDecision.Unavailable(UnavailableReason.OUTPUT_NOT_VERIFIED)
            return PhotoDecision.Available(PhotoPipeline.BASELINE_RAW, baseline, profile,
                fallbackReasons = if (profile == PhotoProfile.NATURAL) emptySet() else setOf(FallbackReason.RAW_BYPASSES_PROCESSING))
        }
        fun fallback(reasons: Set<FallbackReason>) = PhotoDecision.Available(
            PhotoPipeline.BASELINE_JPEG, baseline, profile, fallbackReasons = reasons,
        )
        if (profile == PhotoProfile.NATURAL) return fallback(emptySet())
        val candidates = recipes.filter { it.recipe.profile == profile }.let { matching ->
            if (profile == PhotoProfile.MAXIMUM_QUALITY) matching.sortedByDescending { it.recipe.qualityRank }
            else matching.sortedBy { it.recipe.cost.p95Millis }
        }
        if (candidates.isEmpty()) return fallback(setOf(FallbackReason.PROFILE_NOT_QUALIFIED))
        val failures = mutableSetOf<FallbackReason>()
        for (candidate in candidates) {
            val spec = candidate.recipe
            val qualification = candidate.qualification
            val problems = mutableSetOf<FallbackReason>()
            if (candidate.status != ImplementationStatus.IMPLEMENTED) problems += FallbackReason.PIPELINE_NOT_IMPLEMENTED
            if (runtime == null || spec.implementation !in runtime.installedImplementations) problems += FallbackReason.ENGINE_UNAVAILABLE
            if (qualification == null) problems += FallbackReason.PROFILE_NOT_QUALIFIED
            else {
                if (qualification.origin != EvidenceOrigin.DEVICE_OBSERVATION) problems += FallbackReason.SYNTHETIC_QUALIFICATION
                if (qualification.testedRecipe != spec || qualification.cameraId != camera.cameraId ||
                    !qualification.correctnessPassed || !qualification.baselineFallbackPassed) problems += FallbackReason.QUALIFICATION_MISMATCH
                if (qualification.runtime != runtime?.key ||
                    (spec.modelSha256 != null && spec.modelSha256 !in runtime.availableModelHashes)) problems += FallbackReason.RUNTIME_UNAVAILABLE
            }
            if (profile == PhotoProfile.MAXIMUM_QUALITY && recipes.any {
                    it.recipe.profile == PhotoProfile.PRECISION_ADAPTIVE && spec.sameExecutionAs(it.recipe)
                }) problems += FallbackReason.PROFILE_RECIPE_IDENTICAL
            val session = camera.sessionFor(spec.inputSession, current)
            if (session == null || spec.inputSession.streams.none { it.role == StreamRole.PREVIEW && it.format == OutputFormat.PRIVATE_PREVIEW } || spec.inputSession.streams.none {
                    it.role == StreamRole.STILL && it.format == OutputFormat.YUV_420_888
                }) problems += FallbackReason.YUV_SESSION_NOT_VERIFIED
            if (problems.isEmpty() && qualification != null) {
                problems += budget.assess(spec.cost, qualification.measuredThermalStates).map { limit ->
                    when (limit) {
                        ResourceLimit.MEMORY -> FallbackReason.MEMORY_LIMIT
                        ResourceLimit.TIME -> FallbackReason.TIME_LIMIT
                        ResourceLimit.FRAME_COUNT -> FallbackReason.FRAME_LIMIT
                        ResourceLimit.THERMAL_UNKNOWN -> FallbackReason.THERMAL_UNKNOWN
                        ResourceLimit.THERMAL_UNQUALIFIED -> FallbackReason.THERMAL_UNQUALIFIED
                        ResourceLimit.THERMAL_THROTTLED -> FallbackReason.THERMAL_THROTTLED
                        ResourceLimit.RECORDING -> error("Recording was rejected before recipe selection")
                    }
                }
            }
            if (problems.isEmpty() && session != null) return PhotoDecision.Available(
                PhotoPipeline.MULTI_FRAME, session, profile, profile, spec,
            )
            failures += problems
        }
        return fallback(failures)
    }
}
