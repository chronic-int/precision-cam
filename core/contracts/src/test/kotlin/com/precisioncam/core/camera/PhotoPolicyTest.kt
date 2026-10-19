package com.precisioncam.core.camera

import com.precisioncam.core.ContractFixtures as F
import com.precisioncam.core.device.*
import com.precisioncam.core.performance.*
import com.precisioncam.core.processing.*
import org.junit.Assert.*
import org.junit.Test

class PhotoPolicyTest {
    private fun decide(
        camera: CameraCapabilities = F.camera(), profile: PhotoProfile = PhotoProfile.PRECISION_ADAPTIVE,
        output: StillOutput = StillOutput.JPEG, permission: Boolean = true,
        budget: WorkloadBudget = F.budget, recipes: List<RecipeRegistration> = emptyList(),
        runtime: ProcessingRuntime? = F.runtime, generation: SessionGeneration = F.generation,
    ) = PhotoPolicy.select(camera, generation, permission, output, profile, budget, recipes, runtime)
    private fun available(vararg recipes: RecipeRegistration, budget: WorkloadBudget = F.budget) =
        decide(recipes = recipes.toList(), budget = budget) as PhotoDecision.Available

    @Test fun `permission denial blocks every profile and output`() {
        for (profile in PhotoProfile.entries) for (output in StillOutput.entries)
            assertEquals(PhotoDecision.Unavailable(UnavailableReason.CAMERA_PERMISSION), decide(profile = profile, output = output, permission = false))
    }
    @Test fun `hardware levels never invent sessions or RAW`() {
        for (level in HardwareLevel.entries) {
            assertEquals(PhotoDecision.Unavailable(UnavailableReason.OUTPUT_NOT_VERIFIED), decide(F.camera(emptyList(), level = level)))
            assertEquals(PhotoDecision.Unavailable(UnavailableReason.OUTPUT_NOT_VERIFIED),
                decide(F.camera(listOf(OutputFormat.RAW_SENSOR), level = level), output = StillOutput.RAW_DNG))
        }
    }
    @Test fun `unknown unsupported and advertised sessions stay disabled`() {
        for (support in Support.entries.filter { it != Support.VERIFIED }) {
            val camera = F.camera().copy(sessions = listOf(F.bound(F.config(OutputFormat.JPEG), F.evidence(support))))
            assertEquals(PhotoDecision.Unavailable(UnavailableReason.OUTPUT_NOT_VERIFIED), decide(camera))
        }
    }
    @Test fun `synthetic VERIFIED report cannot enable a real plan`() {
        val camera = F.camera().copy(sessions = listOf(F.bound(F.config(OutputFormat.JPEG), F.evidence(origin = EvidenceOrigin.SYNTHETIC))))
        assertEquals(PhotoDecision.Unavailable(UnavailableReason.OUTPUT_NOT_VERIFIED), decide(camera))
    }
    @Test fun `old generation cannot enable capture`() {
        assertEquals(PhotoDecision.Unavailable(UnavailableReason.STALE_GENERATION),
            decide(generation = F.generation.invalidate(InvalidationReason.PERMISSION_LOST).current))
    }
    @Test fun `Natural never selects processing even when qualified recipes exist`() {
        val result = decide(profile = PhotoProfile.NATURAL, recipes = listOf(F.registered())) as PhotoDecision.Available
        assertEquals(PhotoPipeline.BASELINE_JPEG, result.pipeline)
        assertNull(result.recipe)
        assertTrue(result.fallbackReasons.isEmpty())
    }
    @Test fun `unregistered profiles truthfully plan Natural fallback`() {
        for (profile in listOf(PhotoProfile.PRECISION_ADAPTIVE, PhotoProfile.MAXIMUM_QUALITY)) {
            val result = decide(profile = profile) as PhotoDecision.Available
            assertEquals(profile, result.requestedProfile)
            assertEquals(PhotoProfile.NATURAL, result.plannedProfile)
            assertEquals(setOf(FallbackReason.PROFILE_NOT_QUALIFIED), result.fallbackReasons)
        }
    }
    @Test fun `unimplemented pipeline and unavailable engine are different reasons`() {
        assertTrue(available(F.registered(status = ImplementationStatus.UNIMPLEMENTED)).fallbackReasons.contains(FallbackReason.PIPELINE_NOT_IMPLEMENTED))
        val result = decide(recipes = listOf(F.registered()), runtime = null) as PhotoDecision.Available
        assertTrue(result.fallbackReasons.contains(FallbackReason.ENGINE_UNAVAILABLE))
    }
    @Test fun `implementation declaration alone does not qualify a recipe`() {
        assertEquals(setOf(FallbackReason.PROFILE_NOT_QUALIFIED), available(F.registered(qualification = null)).fallbackReasons)
    }
    @Test fun `synthetic processing measurements never admit enhancement`() {
        val result = available(F.registered(qualification = F.qualify(origin = EvidenceOrigin.SYNTHETIC)))
        assertEquals(PhotoPipeline.BASELINE_JPEG, result.pipeline)
        assertTrue(result.fallbackReasons.contains(FallbackReason.SYNTHETIC_QUALIFICATION))
    }
    @Test fun `correctness and baseline encoding fallback are both mandatory`() {
        for (q in listOf(F.qualify(correctness = false), F.qualify(fallback = false)))
            assertTrue(available(F.registered(qualification = q)).fallbackReasons.contains(FallbackReason.QUALIFICATION_MISMATCH))
    }
    @Test fun `recipe parameter change invalidates existing qualification`() {
        val original = F.spec()
        assertTrue(available(F.registered(original.copy(parametersVersion = "changed"), F.qualify(original)))
            .fallbackReasons.contains(FallbackReason.QUALIFICATION_MISMATCH))
    }
    @Test fun `camera and runtime qualifications cannot be borrowed`() {
        assertTrue(available(F.registered(qualification = F.qualify(cameraId = "unit-front")))
            .fallbackReasons.contains(FallbackReason.QUALIFICATION_MISMATCH))
        assertTrue(available(F.registered(qualification = F.qualify(runtimeKey = F.runtimeKey.copy(driverVersion = "other"))))
            .fallbackReasons.contains(FallbackReason.RUNTIME_UNAVAILABLE))
    }
    @Test fun `neural recipe requires its model to be locally available`() {
        val spec = F.spec().copy(modelSha256 = "a".repeat(64))
        assertTrue(available(F.registered(spec)).fallbackReasons.contains(FallbackReason.RUNTIME_UNAVAILABLE))
        val result = decide(recipes = listOf(F.registered(spec)),
            runtime = F.runtime.copy(availableModelHashes = setOf(spec.modelSha256!!))) as PhotoDecision.Available
        assertEquals(PhotoPipeline.MULTI_FRAME, result.pipeline)
    }
    @Test fun `verified JPEG does not imply an eligible YUV session`() {
        val result = decide(F.camera(listOf(OutputFormat.JPEG)), recipes = listOf(F.registered())) as PhotoDecision.Available
        assertEquals(setOf(FallbackReason.YUV_SESSION_NOT_VERIFIED), result.fallbackReasons)
    }
    @Test fun `qualified implementation with current exact session can plan enhancement`() {
        val result = available(F.registered())
        assertEquals(PhotoPipeline.MULTI_FRAME, result.pipeline)
        assertEquals(PhotoProfile.PRECISION_ADAPTIVE, result.plannedProfile)
        assertNotNull(result.recipe)
    }
    @Test fun `distinct Maximum recipe is selected by its actual profile`() {
        val adaptive = F.registered()
        val maximum = F.registered(F.spec(PhotoProfile.MAXIMUM_QUALITY))
        val result = decide(profile = PhotoProfile.MAXIMUM_QUALITY, recipes = listOf(adaptive, maximum)) as PhotoDecision.Available
        assertEquals(maximum.recipe, result.recipe)
        assertEquals(PhotoProfile.MAXIMUM_QUALITY, result.plannedProfile)
    }
    @Test fun `renaming an Adaptive recipe cannot create Maximum quality`() {
        val adaptive = F.spec()
        val placebo = adaptive.copy(id = "maximum-name", profile = PhotoProfile.MAXIMUM_QUALITY, qualityRank = 100)
        val result = decide(profile = PhotoProfile.MAXIMUM_QUALITY, recipes = listOf(F.registered(adaptive), F.registered(placebo))) as PhotoDecision.Available
        assertEquals(setOf(FallbackReason.PROFILE_RECIPE_IDENTICAL), result.fallbackReasons)
    }
    @Test fun `memory time and frame constraints retain distinct fallback reasons`() {
        val cases = listOf(F.budget.copy(processingMemoryBytes = 0) to FallbackReason.MEMORY_LIMIT,
            F.budget.copy(maxProcessingMillis = 1) to FallbackReason.TIME_LIMIT,
            F.budget.copy(maxPhotoFrames = 1) to FallbackReason.FRAME_LIMIT)
        for ((budget, reason) in cases) assertEquals(setOf(reason), available(F.registered(), budget = budget).fallbackReasons)
    }
    @Test fun `simultaneous limits are all reported`() {
        assertEquals(setOf(FallbackReason.MEMORY_LIMIT, FallbackReason.TIME_LIMIT, FallbackReason.FRAME_LIMIT),
            available(F.registered(), budget = F.budget.copy(processingMemoryBytes = 0, maxProcessingMillis = 1, maxPhotoFrames = 1)).fallbackReasons)
    }
    @Test fun `unknown thermal is distinct from measured warmth and severe throttling`() {
        for ((state, reason) in listOf(ThermalState.UNKNOWN to FallbackReason.THERMAL_UNKNOWN,
            ThermalState.MODERATE to FallbackReason.THERMAL_UNQUALIFIED, ThermalState.SEVERE to FallbackReason.THERMAL_THROTTLED))
            assertEquals(setOf(reason), available(F.registered(), budget = F.budget.copy(thermalState = state)).fallbackReasons)
        assertEquals(PhotoDecision.Unavailable(UnavailableReason.CRITICAL_THERMAL), decide(budget = F.budget.copy(thermalState = ThermalState.CRITICAL)))
    }
    @Test fun `MODERATE can select only a separately measured reduced recipe that fits`() {
        val big = F.spec().copy(id = "unit-big", cost = ProcessingCost(6, 100, 100, 900))
        val reduced = F.spec().copy(id = "unit-reduced", parametersVersion = "reduced-parameters")
        val measured = setOf(ThermalState.NOMINAL, ThermalState.MODERATE)
        val result = available(F.registered(big), F.registered(reduced, F.qualify(reduced, thermal = measured)),
            budget = F.budget.copy(thermalState = ThermalState.MODERATE, maxPhotoFrames = 2, maxProcessingMillis = 400))
        assertEquals(reduced, result.recipe)
    }
    @Test fun `thermal qualification never overrides UNKNOWN or SEVERE`() {
        val declared = F.registered(qualification = F.qualify(thermal = ThermalState.entries.toSet()))
        for (state in listOf(ThermalState.UNKNOWN, ThermalState.SEVERE))
            assertEquals(PhotoPipeline.BASELINE_JPEG, available(declared, budget = F.budget.copy(thermalState = state)).pipeline)
    }
    @Test fun `recording blocks every still profile and output`() {
        for (profile in PhotoProfile.entries) for (output in StillOutput.entries)
            assertEquals(PhotoDecision.Unavailable(UnavailableReason.RECORDING_ACTIVE),
                decide(profile = profile, output = output, budget = F.budget.copy(recordingActive = true)))
    }
    @Test fun `RAW never silently becomes JPEG and requires both feature and session`() {
        assertEquals(PhotoDecision.Unavailable(UnavailableReason.OUTPUT_NOT_VERIFIED), decide(output = StillOutput.RAW_DNG))
        for (support in Support.entries.filter { it != Support.VERIFIED })
            assertEquals(PhotoDecision.Unavailable(UnavailableReason.OUTPUT_NOT_VERIFIED),
                decide(F.camera(listOf(OutputFormat.RAW_SENSOR), support), output = StillOutput.RAW_DNG))
        assertEquals(PhotoPipeline.BASELINE_RAW, (decide(F.camera(listOf(OutputFormat.RAW_SENSOR), Support.VERIFIED), output = StillOutput.RAW_DNG) as PhotoDecision.Available).pipeline)
    }
    @Test fun `front camera cannot borrow rear verification even with matching formats`() {
        val frontGeneration = F.generation.copy(cameraId = "unit-front")
        val front = F.camera(listOf(OutputFormat.RAW_SENSOR), Support.VERIFIED).copy(cameraId = frontGeneration.cameraId, facing = Facing.FRONT, generation = frontGeneration)
        assertEquals(PhotoDecision.Unavailable(UnavailableReason.OUTPUT_NOT_VERIFIED), decide(front, output = StillOutput.RAW_DNG, generation = frontGeneration))
    }
    @Test fun `a missing baseline never admits enhancement even with verified YUV`() {
        assertEquals(PhotoDecision.Unavailable(UnavailableReason.OUTPUT_NOT_VERIFIED),
            decide(F.camera(listOf(OutputFormat.YUV_420_888)), recipes = listOf(F.registered())))
    }
    @Test fun `advanced profile with RAW explains its processing bypass without changing output`() {
        for (profile in listOf(PhotoProfile.PRECISION_ADAPTIVE, PhotoProfile.MAXIMUM_QUALITY)) {
            val result = decide(F.camera(listOf(OutputFormat.RAW_SENSOR), Support.VERIFIED), profile = profile, output = StillOutput.RAW_DNG) as PhotoDecision.Available
            assertEquals(PhotoPipeline.BASELINE_RAW, result.pipeline)
            assertEquals(profile, result.requestedProfile)
            assertEquals(PhotoProfile.NATURAL, result.plannedProfile)
            assertEquals(setOf(FallbackReason.RAW_BYPASSES_PROCESSING), result.fallbackReasons)
            assertNull(result.recipe)
        }
    }
}
