package com.precisioncam.core

import com.precisioncam.core.device.*
import com.precisioncam.core.neural.Accelerator
import com.precisioncam.core.performance.*
import com.precisioncam.core.processing.*

/** Emulates the trusted observation boundary for policy tests. Nothing here is hardware evidence. */
object ContractFixtures {
    val generation = SessionGeneration("unit-rear", "unit-process", 1)
    val preview = StreamSpec(OutputFormat.PRIVATE_PREVIEW, 1280, 720, StreamRole.PREVIEW)
    fun config(format: OutputFormat) = SessionConfiguration(setOf(preview, StreamSpec(format, 1920, 1080, StreamRole.STILL)))
    fun evidence(
        support: Support = Support.VERIFIED, origin: EvidenceOrigin = EvidenceOrigin.DEVICE_OBSERVATION,
        generation: SessionGeneration = this.generation,
    ) = CapabilityEvidence(support, "unit simulation of trusted probe; NOT a physical measurement", origin, generation)
    fun bound(config: SessionConfiguration, evidence: CapabilityEvidence = evidence()) =
        SessionCombination(config, SessionVerification(config, evidence))
    fun camera(formats: List<OutputFormat> = listOf(OutputFormat.JPEG, OutputFormat.YUV_420_888),
        raw: Support = Support.UNKNOWN, level: HardwareLevel = HardwareLevel.LEGACY) = CameraCapabilities(
        generation.cameraId, Facing.BACK, level, generation,
        features = mapOf(Feature.RAW to evidence(raw)), sessions = formats.map { bound(config(it)) },
    )
    val budget = WorkloadBudget(1_000_000, 6, 1000, ThermalState.NOMINAL, false)
    val implementation = ImplementationKey("unit-engine", 1)
    val runtimeKey = RuntimeKey("unit-software", "unit-runtime", "unit-driver", Accelerator.CPU)
    val runtime = ProcessingRuntime(runtimeKey, setOf(implementation))
    fun spec(profile: PhotoProfile = PhotoProfile.PRECISION_ADAPTIVE) = RecipeSpec(
        "unit-${profile.name}", 1, profile, implementation, profile.name,
        config(OutputFormat.YUV_420_888),
        ProcessingCost(if (profile == PhotoProfile.MAXIMUM_QUALITY) 4 else 2, 100, 100, if (profile == PhotoProfile.MAXIMUM_QUALITY) 800 else 300),
        if (profile == PhotoProfile.MAXIMUM_QUALITY) 10 else 1,
    )
    fun qualify(
        spec: RecipeSpec = spec(), origin: EvidenceOrigin = EvidenceOrigin.DEVICE_OBSERVATION,
        cameraId: String = generation.cameraId, runtimeKey: RuntimeKey = this.runtimeKey,
        correctness: Boolean = true, fallback: Boolean = true,
        thermal: Set<ThermalState> = setOf(ThermalState.NOMINAL),
    ) = RecipeQualification(spec, cameraId, runtimeKey, origin, "unit qualification fixture; NOT measured", correctness, fallback, thermal)
    fun registered(spec: RecipeSpec = spec(), qualification: RecipeQualification? = qualify(spec),
        status: ImplementationStatus = ImplementationStatus.IMPLEMENTED) = RecipeRegistration(spec, status, qualification)
}
