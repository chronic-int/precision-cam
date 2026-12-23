package com.precisioncam.core.processing

import com.precisioncam.core.ContractFixtures as F
import com.precisioncam.core.camera.*
import com.precisioncam.core.device.*
import com.precisioncam.core.performance.*
import org.junit.Assert.*
import org.junit.Test

/** Policy fixtures emulate trusted observations; NONE of these flags is device qualification. */
class SingleFrameGovernorTest {
    private val hash = "ab".repeat(32)
    private val session = SessionConfiguration(F.config(OutputFormat.YUV_420_888).streams + F.config(OutputFormat.JPEG).streams)
    private val camera = F.camera().copy(sessions = F.camera().sessions + F.bound(session))
    private val cost = SingleFrameCost(100, 200, 300, 700, 40)
    private fun recipe(profile: PhotoProfile = PhotoProfile.PRECISION_ADAPTIVE, parameters: String = "test", cost: SingleFrameCost = this.cost) =
        SingleFrameRecipe("test-one-input", 1, profile, F.implementation, hash, parameters, session, cost, setOf(TensorOperation.CONV_2D), 1)
    private fun runtime(minApi: Int = 24, compatible: Boolean = true, key: RuntimeKey = F.runtimeKey,
        ops: Set<TensorOperation> = setOf(TensorOperation.CONV_2D),
        models: Set<InstalledModel> = setOf(InstalledModel(hash, true, true, true))) =
        ValidatedSingleFrameRuntime(key, minApi, compatible, setOf(F.implementation), ops, models)
    private fun qualify(spec: SingleFrameRecipe, platform: QualificationPlatform = QualificationPlatform.PHYSICAL_DEVICE,
        origin: EvidenceOrigin = EvidenceOrigin.DEVICE_OBSERVATION, cameraId: String = F.generation.cameraId,
        thermal: Set<ThermalState> = setOf(ThermalState.NOMINAL), scenes: Set<SceneRequirement> = setOf(SceneRequirement.GENERAL),
        correctness: Boolean = true, quality: Boolean = true, metadata: Boolean = true, fallback: Boolean = true) =
        SingleFrameQualification(spec, cameraId, F.runtimeKey, platform, origin, "unit fixture, not physical evidence",
            correctness, quality, metadata, fallback, thermal, scenes)
    private fun registration(spec: SingleFrameRecipe = recipe()) = SingleFrameRegistration(spec, ImplementationStatus.IMPLEMENTED, qualify(spec))
    private fun select(registrations: List<SingleFrameRegistration> = listOf(registration()), runtime: ValidatedSingleFrameRuntime? = runtime(),
        camera: CameraCapabilities = this.camera, current: SessionGeneration = F.generation,
        budget: WorkloadBudget = F.budget.copy(maxPhotoFrames = 1), profile: PhotoProfile = PhotoProfile.PRECISION_ADAPTIVE,
        output: StillOutput = StillOutput.JPEG, api: Int = 29, scene: SceneRequirement = SceneRequirement.GENERAL,
        remaining: Long = 100, cancelled: Boolean = false, permission: Boolean = true) =
        SingleFrameGovernor.select(camera, current, permission, output, profile, budget, api, scene, remaining, cancelled, registrations, runtime)
    private fun reasons(value: SingleFrameSelection) = (value as SingleFrameSelection.Baseline).reasons

    @Test fun singleFrameIsAnExplicitPlanAndOldMultiFrameCostsStillRejectOneFrame() {
        assertTrue(select() is SingleFrameSelection.Plan)
        assertThrows(IllegalArgumentException::class.java) { ProcessingCost(1, 0, 100, 10) }
    }
    @Test fun naturalNeverInvokesAnInstalledEngineAndRawNeverBecomesJpeg() {
        assertEquals(PhotoPipeline.BASELINE_JPEG, (select(profile = PhotoProfile.NATURAL) as SingleFrameSelection.Baseline).capture.pipeline)
        assertTrue(select(output = StillOutput.RAW_DNG) is SingleFrameSelection.Unavailable)
        val raw = camera.copy(features = mapOf(Feature.RAW to F.evidence()), sessions = camera.sessions + F.bound(F.config(OutputFormat.RAW_SENSOR)))
        assertEquals(PhotoPipeline.BASELINE_RAW, (select(output = StillOutput.RAW_DNG, camera = raw) as SingleFrameSelection.Baseline).capture.pipeline)
    }
    @Test fun permissionRecordingCriticalThermalAndStaleGenerationsBlockCapture() {
        assertTrue(select(permission = false) is SingleFrameSelection.Unavailable)
        assertTrue(select(budget = F.budget.copy(recordingActive = true)) is SingleFrameSelection.Unavailable)
        assertTrue(select(budget = F.budget.copy(thermalState = ThermalState.CRITICAL)) is SingleFrameSelection.Unavailable)
        assertTrue(select(current = F.generation.copy(cameraId = "other")) is SingleFrameSelection.Unavailable)
        assertTrue(select(current = F.generation.copy(number = 2)) is SingleFrameSelection.Unavailable)
    }
    @Test fun advertisingADeviceTierOrCreatingAnEngineNeverAdmitsProcessing() {
        for (level in HardwareLevel.entries) assertTrue(GovernorFallback.NO_RECIPE in reasons(select(camera = camera.copy(hardwareLevel = level), registrations = emptyList())))
        assertTrue(GovernorFallback.RUNTIME_INCOMPATIBLE in reasons(select(runtime = null)))
        val value = registration()
        assertTrue(GovernorFallback.UNIMPLEMENTED in reasons(select(registrations = listOf(value.copy(status = ImplementationStatus.UNIMPLEMENTED)))))
        assertTrue(GovernorFallback.UNQUALIFIED in reasons(select(registrations = listOf(value.copy(qualification = null)))))
    }
    @Test fun syntheticOrEmulatedCorrectnessNeverBecomesPhysicalQualification() {
        val r = recipe()
        for (platform in listOf(QualificationPlatform.SYNTHETIC, QualificationPlatform.EMULATOR)) {
            assertTrue(GovernorFallback.NON_PHYSICAL_QUALIFICATION in reasons(select(registrations = listOf(SingleFrameRegistration(r, ImplementationStatus.IMPLEMENTED, qualify(r, platform))))))
        }
        assertTrue(GovernorFallback.NON_PHYSICAL_QUALIFICATION in reasons(select(registrations = listOf(SingleFrameRegistration(r, ImplementationStatus.IMPLEMENTED, qualify(r, origin = EvidenceOrigin.SYNTHETIC))))))
    }
    @Test fun twoPairsDoNotProveTheThreeOutputCombination() {
        assertTrue(GovernorFallback.SESSION_UNVERIFIED in reasons(select(camera = F.camera())))
        val stale = camera.copy(sessions = F.camera().sessions + F.bound(session, F.evidence(generation = F.generation.copy(number = 0))))
        assertTrue(GovernorFallback.SESSION_UNVERIFIED in reasons(select(camera = stale)))
    }
    @Test fun modelPresenceIntegrityLicenseAndOfflineStateAreIndependentGates() {
        assertTrue(GovernorFallback.MODEL_UNAVAILABLE in reasons(select(runtime = runtime(models = emptySet()))))
        for ((model, expected) in listOf(
            InstalledModel(hash, false, true, true) to GovernorFallback.MODEL_INTEGRITY,
            InstalledModel(hash, true, false, true) to GovernorFallback.MODEL_LICENSE,
            InstalledModel(hash, true, true, false) to GovernorFallback.OFFLINE_MODEL_MISSING)) {
            assertTrue(expected in reasons(select(runtime = runtime(models = setOf(model)))))
        }
        assertTrue(GovernorFallback.MODEL_UNAVAILABLE in reasons(select(runtime = runtime(models = setOf(InstalledModel("cd".repeat(32), true, true, true))))))
    }
    @Test fun unsupportedOpsApiRuntimeAndDriverMustFallBack() {
        assertTrue(GovernorFallback.OPERATIONS_UNSUPPORTED in reasons(select(runtime = runtime(ops = emptySet()))))
        assertTrue(GovernorFallback.API_UNSUPPORTED in reasons(select(api = 23)))
        assertTrue(GovernorFallback.RUNTIME_INCOMPATIBLE in reasons(select(runtime = runtime(compatible = false))))
        assertTrue(GovernorFallback.RUNTIME_INCOMPATIBLE in reasons(select(runtime = runtime(key = F.runtimeKey.copy(driverVersion = "changed")))))
    }
    @Test fun measuredPeakAndAllBuffersMustFitWithOverflowSafeArithmetic() {
        assertFalse(SingleFrameCost(Long.MAX_VALUE, Long.MAX_VALUE, 1, 1, 1).fits(Long.MAX_VALUE))
        assertFalse(SingleFrameCost(0, 1, 0, Long.MAX_VALUE, 1).fits(Long.MAX_VALUE - 1))
        assertTrue(SingleFrameCost(0, 1, 0, Long.MAX_VALUE, 1).fits(Long.MAX_VALUE))
        assertTrue(GovernorFallback.MEMORY in reasons(select(budget = F.budget.copy(processingMemoryBytes = 699))))
        assertTrue(select(budget = F.budget.copy(processingMemoryBytes = 700)) is SingleFrameSelection.Plan)
    }
    @Test fun deadlineBudgetAndCancellationAreExplicitFallbacks() {
        assertTrue(GovernorFallback.DEADLINE in reasons(select(remaining = 39)))
        assertTrue(GovernorFallback.DEADLINE in reasons(select(budget = F.budget.copy(maxProcessingMillis = 39))))
        assertTrue(select(remaining = 40) is SingleFrameSelection.Plan)
        assertEquals(setOf(GovernorFallback.CANCELLED), reasons(select(cancelled = true)))
    }
    @Test fun unknownOrSevereThermalNeverBecomesQualifiedByAClaimedTemperature() {
        assertTrue(GovernorFallback.THERMAL_UNKNOWN in reasons(select(budget = F.budget.copy(thermalState = ThermalState.UNKNOWN))))
        assertTrue(GovernorFallback.THERMAL_THROTTLED in reasons(select(budget = F.budget.copy(thermalState = ThermalState.SEVERE))))
        assertTrue(GovernorFallback.THERMAL_UNQUALIFIED in reasons(select(budget = F.budget.copy(thermalState = ThermalState.MODERATE))))
    }
    @Test fun moderateMayAdmitOnlyAnExplicitlyMeasuredSmallerWorkload() {
        val smaller = recipe(parameters = "reduced-tiles", cost = cost.copy(p95Millis = 20))
        val measured = SingleFrameRegistration(smaller, ImplementationStatus.IMPLEMENTED, qualify(smaller, thermal = setOf(ThermalState.MODERATE)))
        assertTrue(select(registrations = listOf(registration(), measured), budget = F.budget.copy(thermalState = ThermalState.MODERATE, maxProcessingMillis = 25)) is SingleFrameSelection.Plan)
    }
    @Test fun initializationAloneDoesNotProvePixelsScenesMetadataOrCancellation() {
        val r = recipe()
        for (q in listOf(qualify(r, correctness = false), qualify(r, quality = false), qualify(r, metadata = false), qualify(r, fallback = false), qualify(r, cameraId = "other"))) {
            assertTrue(GovernorFallback.RECIPE_OR_CAMERA_MISMATCH in reasons(select(registrations = listOf(SingleFrameRegistration(r, ImplementationStatus.IMPLEMENTED, q)))))
        }
        assertTrue(GovernorFallback.SCENE_UNQUALIFIED in reasons(select(scene = SceneRequirement.TEXT)))
    }
    @Test fun changedParametersOrCostsInvalidateQualificationButIdenticalValuesDoNot() {
        val original = recipe()
        val q = qualify(original)
        assertTrue(select(registrations = listOf(SingleFrameRegistration(recipe(), ImplementationStatus.IMPLEMENTED, q))) is SingleFrameSelection.Plan)
        for (changed in listOf(recipe(parameters = "changed"), recipe(cost = cost.copy(p95Millis = 1)))) {
            assertTrue(GovernorFallback.RECIPE_OR_CAMERA_MISMATCH in reasons(select(registrations = listOf(SingleFrameRegistration(changed, ImplementationStatus.IMPLEMENTED, q)))))
        }
    }
    @Test fun maximumCannotBeTheSameExecutionRenamed() {
        val maximum = recipe(profile = PhotoProfile.MAXIMUM_QUALITY)
        assertTrue(GovernorFallback.PROFILE_RECIPE_IDENTICAL in reasons(select(profile = PhotoProfile.MAXIMUM_QUALITY, registrations = listOf(registration(), registration(maximum)))))
    }
    @Test fun callerMutationCannotExpandRuntimeOperationCoverage() {
        val ops = mutableSetOf<TensorOperation>()
        val runtime = runtime(ops = ops)
        ops += TensorOperation.CONV_2D
        assertTrue(GovernorFallback.OPERATIONS_UNSUPPORTED in reasons(select(runtime = runtime)))
    }
    @Test fun baselineRetainsRequestedProfileWithoutClaimingItWasApplied() {
        val result = select(registrations = emptyList()) as SingleFrameSelection.Baseline
        assertEquals(PhotoProfile.PRECISION_ADAPTIVE, result.capture.requestedProfile)
        assertEquals(PhotoProfile.NATURAL, result.capture.plannedProfile)
        assertNull(result.capture.recipe)
    }
    @Test fun modernAndNpuApiFloorsCannotBeSilentlyLowered() {
        assertThrows(IllegalArgumentException::class.java) { runtime(minApi = 23) }
        assertThrows(IllegalArgumentException::class.java) { runtime(minApi = 24, key = F.runtimeKey.copy(accelerator = com.precisioncam.core.neural.Accelerator.NPU)) }
        val legacy = ValidatedSingleFrameRuntime(F.runtimeKey, 23, true, setOf(F.implementation), setOf(TensorOperation.CONV_2D),
            setOf(InstalledModel(hash, true, true, true)), RuntimeApiFamily.LEGACY_INTERPRETER)
        assertTrue(select(api = 23, runtime = legacy) is SingleFrameSelection.Plan)
    }
}
