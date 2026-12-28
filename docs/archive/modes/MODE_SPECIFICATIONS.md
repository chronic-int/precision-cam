# Precision Cam — Camera Mode Specifications & Capability Contracts

**Document status:** Master 13-Mode Specification — P1 Authorized (`Photo` Baseline in P1; All 13 Modes Preserved)
**Version:** 1.4 — 2026-10-19 (Approved P0 Baseline `5030c2648eedda8e81121e0ebd9c9cfcb7878990`)
**Owner:** Antigravity (UX, QA & Website Lead)
**Aligned contracts:** [P1_CAMERA_EXPERIENCE.md](../ux/P1_CAMERA_EXPERIENCE.md), [P1_CAMERA_STATES_AND_INTERACTIONS.md](../ux/P1_CAMERA_STATES_AND_INTERACTIONS.md), [PRODUCT_REQUIREMENTS.md](../product/PRODUCT_REQUIREMENTS.md), [MASTER_PRODUCT_ROADMAP.md](../roadmap/MASTER_PRODUCT_ROADMAP.md), [CAPABILITY_CONTRACT.md](../architecture/CAPABILITY_CONTRACT.md), [PRECISION_ENGINE_CONTRACT.md](../../architecture/PRECISION_ENGINE_CONTRACT.md), [MEDIA_AND_PRIVACY_CONTRACT.md](../architecture/MEDIA_AND_PRIVACY_CONTRACT.md), [QUALITY_GATES.md](../architecture/QUALITY_GATES.md), `docs/coordination/P0_TECHNICAL_TRUTH_LEDGER.md`, `:core:contracts` (`v0.2`)

---

## 1. Master Mode Inventory, Release Stages & Gating Taxonomy

### 1.1 Master 13-Mode Inventory & Scoped Release Stages (`MASTER_PRODUCT_ROADMAP.md` Aligned)
Precision Cam's complete product vision encompasses **all 13 camera modes**. No mode is deleted or silently excluded. Per [MASTER_PRODUCT_ROADMAP.md](../roadmap/MASTER_PRODUCT_ROADMAP.md), engineering stages distinguish **Internal Alpha (`P1`)**, **MVP**, **Existing Public 1.0 Proposal**, and **Full Product Vision**, while modes whose public 1.0 release slot has not yet been frozen by the owner are explicitly marked **`OWNER DECISION REQUIRED`**:

> [!NOTE]
> **Selector Scope in `:core:contracts` v0.2 (`T-06`, `T-22`):** `PhotoPolicy.select(camera, current, permissionGranted, output, profile, budget, recipes, runtime)` currently evaluates **only** 2-output still capture plans (`StillOutput.JPEG` via `camera.baselineStillSession(OutputFormat.JPEG, current)` and `StillOutput.RAW_DNG` via `camera.baselineStillSession(OutputFormat.RAW_SENSOR, current)`, plus 2-output `camera.sessionFor(spec.inputSession, current)` with `PRIVATE_PREVIEW + YUV_420_888` for `PhotoProfile.PRECISION_ADAPTIVE` / `MAXIMUM_QUALITY`). Note that `CameraCapabilities.sessionFor(requested: SessionConfiguration, current: SessionGeneration)` takes a full `SessionConfiguration`, **not** an `OutputFormat`. CameraX Extensions (`ExtensionMode.PORTRAIT`, `ExtensionMode.NIGHT`), simultaneous 3-stream `RAW + JPEG` (`PREVIEW + RAW_SENSOR + JPEG`), `SensorMode.MAXIMUM_RESOLUTION`, `VideoProfile` selection, and high-speed sessions (`SessionSettings.highSpeed = true`) require dedicated P1/MVP/1.0 selector contracts built on `camera.sessionFor(requestedConfig, current)`.

| # | Mode Name | Internal Alpha (`P1`) | `MVP` | Public 1.0 Release Scheduling | Primary Capture Route (`Contract v0.2`) | P0 Implementation Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | **Photo** | Actual preview/JPEG | Full everyday controls | **Target (Committed 1.0)** | `baselineStillSession(OutputFormat.JPEG, current)` (`BASELINE_JPEG`); `camera.sessionFor(spec.inputSession, current)` (`MULTI_FRAME` when qualified) | Contracts & policy tested (`100` JVM unit tests + `14` Python policy tests; `98` JVM at staging baseline `d42c19d`); adapter in P1 |
| 2 | **Portrait** | — | — | **Target where qualified (1.0 Proposal)** | Verified `ExtensionMode.PORTRAIT` (`Feature.PORTRAIT_EXTENSION`, future extension selector) OR verified `camera.sessionFor(spec.inputSession, current)` (`PRIVATE_PREVIEW + YUV_420_888`) + qualified depth/segmentation recipe | Contracts defined; selector & adapter planned for 1.0 |
| 3 | **Video** | — | SDR recording | **Target (Committed 1.0)** | Verified `VideoProfile` (`Preview + PRIVATE_ENCODER`, `RecordingSession`) | Contracts & reducer tested in P0; adapter in MVP |
| 4 | **Pro Photo** | — | — | **Target where controls qualify (1.0 Proposal)** | `baselineStillSession(JPEG/RAW_SENSOR, current)` + `ControlCapabilities.manualExposure` (`ManualExposure(minIso, maxIso, minExposureNanos, maxExposureNanos)`) / `focus` / `exposureCompensation` (manual WB is a proposed 1.0 contract extension) | Control contracts tested in P0; planned for 1.0 |
| 5 | **Pro Video** | — | — | **`OWNER DECISION REQUIRED`** *(Retained in Master Vision; Release Slot TBD)* | Verified `VideoProfile` + `ControlCapabilities.manualExposure` surviving active `RecordingSession` | Retained in vision; release slot requires owner decision |
| 6 | **Night** | — | — | **Target where qualified (1.0 Proposal)** | Verified `ExtensionMode.NIGHT` (`Feature.NIGHT_EXTENSION`, future extension selector) OR verified `camera.sessionFor(spec.inputSession, current)` (`PRIVATE_PREVIEW + YUV_420_888`) + qualified multi-frame burst recipe | Contracts defined; selector & adapter planned for 1.0 |
| 7 | **Panorama** | — | — | **`OWNER DECISION REQUIRED`** *(Retained in Master Vision; Release Slot TBD)* | Verified continuous `YUV_420_888` `SessionConfiguration` + AE/AWB lock + gyro pose registration & seam blending | Retained in vision; release slot requires owner decision |
| 8 | **Time-lapse** | — | — | **`OWNER DECISION REQUIRED`** *(Retained in Master Vision; Release Slot TBD)* | Interval frame capture + synthesized PTS hardware `MediaCodec` MP4 muxing | Retained in vision; release slot requires owner decision |
| 9 | **Slow Motion** | — | — | **`OWNER DECISION REQUIRED`** *(Retained in Master Vision; Release Slot TBD)* | Verified `Feature.HIGH_SPEED` (`SessionSettings.highSpeed = true`) + high-FPS encoder & metadata | Retained in vision; release slot requires owner decision |
| 10 | **Macro** | — | — | **`OWNER DECISION REQUIRED`** *(Retained in Master Vision; Release Slot TBD)* | Verified close-focus lens (`FocusCapability.minimumFocusDistanceDiopters >= 12.5`) or dedicated macro `PhysicalLensRoute` | Retained in vision; release slot requires owner decision |
| 11 | **High Resolution** | — | — | **`OWNER DECISION REQUIRED`** *(Retained in Master Vision; Release Slot TBD)* | Verified `SessionConfiguration` with `SensorMode.MAXIMUM_RESOLUTION` (future high-res selector) within `WorkloadBudget.processingMemoryBytes` | Retained in vision; release slot requires owner decision |
| 12 | **RAW / DNG** | — | — | **Target where qualified (1.0 Proposal)** | Verified `Feature.RAW` + `baselineStillSession(OutputFormat.RAW_SENSOR, current)` (`BASELINE_RAW`) + matched `TotalCaptureResult` DNG (3-stream `RAW+JPEG` requires future 3-stream selector) | Policy tested in P0 (`BASELINE_RAW` & `RAW_BYPASSES_PROCESSING`); adapter in 1.0 |
| 13 | **Document** | — | — | **`OWNER DECISION REQUIRED`** *(Retained in Master Vision; Release Slot TBD)* | Verified variable-focus `Preview + JPEG` + user-reviewed perspective homography | Retained in vision; release slot requires owner decision |

### 1.2 Proposed Processing Latency Categories (`QA-06`)

> [!IMPORTANT]
> **Proposed Target Disclaimer (`QA-06`):** All numeric latency values below and throughout this document are **proposed P0 design targets pending physical device benchmarking and owner approval** ([QUALITY_GATES.md](../architecture/QUALITY_GATES.md)). None of these latencies is claimed as an achieved capability. Ambitious computational modes (`Night`, `Maximum Quality`, `High Resolution`, `Panorama`, `Portrait`) have **no blanket latency claim**; each future qualified recipe carries its own measured `ProcessingCost.p95Millis` deadline per camera/runtime (`RecipeQualification`).

| Category | Proposed Shutter-to-Capture Target (p95) | Proposed Capture-to-Published Target (p95) | Viewfinder Continuity Goal | Applicable Modes |
| :--- | :--- | :--- | :--- | :--- |
| **Tier L0 — Instant Baseline** | Proposed `<= 500 ms` (warm) | Proposed `<= 1.5 s` | Non-blocking background save (`PreviewLifecycle.ACTIVE`) | Photo (`Natural`), Pro Photo (JPEG), Macro (single-frame JPEG), Document (capture) |
| **Tier L1 — Interactive Burst / RAW** | Proposed `<= 500 ms` first frame | Proposed recipe deadline (target `<= 2.5 s` where hardware permits) | Non-blocking after `CameraEvent.ExposureCompleted` | Photo (`Precision Adaptive`), RAW/DNG, Portrait, High Resolution (binned/moderate) |
| **Tier L2 — Heavy Multi-Frame / Unbinned** | Exposure window (`0.5 s–4.0 s` scene-dependent) | Recipe-qualified deadline (no blanket target; governed by `ProcessingCost.p95Millis <= WorkloadBudget.maxProcessingMillis`) | Live or countdown during `ExposureState.EXPOSING`; non-blocking background save | Photo (`Maximum Quality`), Night, Panorama stitching, High Resolution (`50MP+`) |
| **Tier RT — Real-Time Stream** | Frame pacing `< 33.3 ms` (30 fps) / `< 16.6 ms` (60 fps) / `< 8.3 ms` (120 fps) | Proposed finalize `<= 1.0 s` on `VideoStopRequested` | Continuous encoder surface; zero photo-engine blocking | Video, Pro Video, Slow Motion, Time-lapse |

### 1.3 Three-State Gating Contract: Unimplemented vs. Hardware Unavailable vs. Temporarily Disabled (`QA-05`)

Every mode and control must strictly distinguish three orthogonal reasons why a feature is not running, **without ever inferring capability presence from `FULL` / `LEVEL_3` or capability absence from `LEGACY` / `LIMITED` (`QA-05`)**:

| Condition Type | Technical Cause (`Contract v0.2`) | UI & Mode Selector Behavior | Example |
| :--- | :--- | :--- | :--- |
| **1. Unimplemented Functionality (`Stage Gate`, `T-21`)** | In `PhotoPolicy.select(...)`, a registered `RecipeRegistration` has `status != ImplementationStatus.IMPLEMENTED` (`FallbackReason.PIPELINE_NOT_IMPLEMENTED`), no engine is installed (`ENGINE_UNAVAILABLE`), or no recipe is registered (`PROFILE_NOT_QUALIFIED`). For whole camera modes not yet built in the milestone, the UI/mode-availability gate omits them | **Never shown as an interactive mode button in Zone 3.** If inspected in Settings -> Roadmap/Capabilities, labeled `"Planned — not active in this build"` | `Panorama` in P1/MVP; or an unimplemented `PRECISION_ADAPTIVE` recipe returning `PIPELINE_NOT_IMPLEMENTED` |
| **2. Hardware / Session Unavailability (`Capability Gate`, `QA-05`)** | Mode is implemented in the build, but the active `cameraId` lacks `Support.VERIFIED` (`EvidenceOrigin.DEVICE_OBSERVATION` on current `SessionGeneration`) for the required `Feature`, `SessionConfiguration` (`camera.sessionFor(requested, current)`), or `VerifiedControl` (regardless of `HardwareLevel`) | Omitted from primary strip; in `More` or Pro controls, visibly disabled with exact hardware reason (`UnavailableReason.OUTPUT_NOT_VERIFIED` or `FallbackReason.YUV_SESSION_NOT_VERIFIED`). Never simulated | Requesting `RAW_DNG` on a `FULL` front camera that lacks `camera.supports(Feature.RAW, current)` |
| **3. Temporarily Disabled / Degraded Processing (`Runtime Budget Gate`)** | Both software implementation and hardware `Support.VERIFIED` exist, but `WorkloadBudget.assess(spec.cost, qualification.measuredThermalStates)` or `PhotoPolicy.select(...)` reports a runtime constraint (`MEMORY_LIMIT`, `TIME_LIMIT`, `FRAME_LIMIT`, `THERMAL_UNKNOWN`, `THERMAL_UNQUALIFIED`, `THERMAL_THROTTLED`, `CRITICAL_THERMAL`, or `RECORDING_ACTIVE`) | Mode/profile remains selectable or visible, but displays an amber runtime status pill (`ADP -> NAT` with specific `FallbackReason` or `Locked during recording`) and executes the verified fallback | `Precision Adaptive` downgrading to `BASELINE_JPEG` (`THERMAL_UNQUALIFIED` or `THERMAL_THROTTLED`) when unqualified for current thermal state |

---

## Mode 1: Photo (`P1 / MVP / Committed 1.0`)

### 1. User Goal and Entry/Exit Path
- **Release Stage:** `P1` (baseline preview + capture) / `MVP` (full everyday controls) / `Committed Public 1.0`.
- **User Goal:** Capture dependable, natural, well-exposed still photographs quickly with one hand in any everyday situation.
- **Entry Path:** Default mode on app launch (`Intent.ACTION_MAIN`, `MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA`) and center slot in Zone 3 Mode Strip.
- **Exit Path:** Swipe/tap to another verified mode in Zone 3, tap Gallery thumbnail (after `CaptureOutcome.Published`), or system Back/Home (`CameraEvent.Backgrounded` -> `PreviewLifecycle.SUSPENDED`).

### 2. Controls and Expected Interactions
- **Primary Deck:** Shutter (`76.dp`), Gallery thumbnail (`56.dp`), Front/Rear/External camera switch (`56.dp`, shown if `>1` accessible camera).
- **Viewfinder Controls:** Tap for AF/AE metering (`controls.focus?.availableFor(current)` when `FocusCapability.supportsTapAf == true` / `supportsTapAe == true`) + vertical EV compensation slider (`controls.exposureCompensation?.availableFor(current)`); long-press (`500 ms`) for `AF/AE LOCKED`; verified optical lens pills (`controls.physicalRoutes`) + pinch-to-zoom (`controls.zoom`). Note (`T-21`, `T-22`): `FocusCapability(val type: FocusType, val minimumFocusDistanceDiopters: Double?, val supportsTapAf: Boolean, val supportsTapAe: Boolean)` in `Controls.kt` includes both `supportsTapAf` and `supportsTapAe` as coarse capability descriptors (`minimumFocusDistanceDiopters` is nullable and positive when `type == VARIABLE`), without modeling AF/AE metering region coordinates or guaranteeing optical focus quality at a specific distance.
- **Top Bar:** Flash (`camera.supports(Feature.FLASH, current)` coarse boolean capability; `Off`/`Auto`/`On`/`Torch` sub-modes are a proposed P1+ control extension), Processing Profile (`Natural` / `Precision Adaptive` / `Maximum Quality`), Aspect Ratio (`4:3` sensor-native default, `16:9` crop), Timer (`Off`/`3s`/`10s`), Settings.

### 3. Required Camera Features and Optional Hardware Accelerations
- **Mandatory:** `android.permission.CAMERA`, at least one accessible camera ID with `baselineStillSession(OutputFormat.JPEG, current)` (`StreamRole.PREVIEW` `PRIVATE_PREVIEW` + `StreamRole.STILL` `JPEG`, `ExtensionMode.NONE`, `SensorMode.DEFAULT`, `highSpeed = false`) marked `Support.VERIFIED` with `EvidenceOrigin.DEVICE_OBSERVATION`.
- **Optional Per-Camera Features (Each Independently Verified, `QA-05`):** `Feature.FLASH`, `VerifiedControl<ExposureCompensation>`, `VerifiedControl<FocusCapability>` (`FocusType.VARIABLE` vs `FIXED`), `VerifiedControl<ZoomCapability>`, `VerifiedControl<PhysicalLensRoute>`, and a verified 2-output `camera.sessionFor(spec.inputSession, current)` (`PRIVATE_PREVIEW + YUV_420_888`) for 1.0+ multi-frame recipes.
- **Optional Acceleration:** Hardware ISP JPEG encoder (default); GPU/CPU/NPU bounded worker (`ProcessingRuntime`) for 1.0+ `MULTI_FRAME` profile when qualified via `RecipeQualification`.

### 4. Behavior Across Verification, Implementation, and Runtime States (`QA-05`)
- **Fully Verified Baseline + Multi-Frame Ready (Requires verified `baselineStillSession(OutputFormat.JPEG, current)`, verified `camera.sessionFor(spec.inputSession, current)` with `PRIVATE_PREVIEW + YUV_420_888`, `RecipeRegistration.status == ImplementationStatus.IMPLEMENTED`, `EvidenceOrigin.DEVICE_OBSERVATION` `RecipeQualification` matching `cameraId` and `ProcessingRuntime`, distinct execution from `PRECISION_ADAPTIVE` when `MAXIMUM_QUALITY` is requested, and `WorkloadBudget.assess(spec.cost, qualification.measuredThermalStates).isEmpty()`, independent of `HardwareLevel`):** Full AF/AE, lens switching, flash (if verified), and active `Natural` / `Precision Adaptive` / `Maximum Quality` profiles (`PhotoPipeline.MULTI_FRAME`).
- **Baseline Verified Only / Partial Feature Support (Any `HardwareLevel` where `baselineStillSession(OutputFormat.JPEG, current)` is verified, but `camera.sessionFor(spec.inputSession, current)` (`PRIVATE_PREVIEW + YUV_420_888`) is unverified, focus is `FocusType.FIXED`, or flash is absent):** Selects `PhotoPipeline.BASELINE_JPEG` (`plannedProfile = PhotoProfile.NATURAL`). Note (`T-19`): `PhotoProfile.NATURAL` uses the camera's standard OEM/Camera2 JPEG path without custom post-processing (it is not unprocessed sensor data or a ZSL guarantee) and always has `fallbackReasons = emptySet()` regardless of `ThermalState` (`NOMINAL`, `LIGHT`, `MODERATE`, `UNKNOWN`, `SEVERE`). Fixed-focus cameras (`supportsTapAf == false`) omit the AF hunting ring; cameras without flash hide the Flash icon.
- **Unimplemented Engine or Temporarily Degraded Runtime (`fallbackReasons.isNotEmpty()`):**
  - When `recipes = emptyList()` (as in P0), requesting `PRECISION_ADAPTIVE` or `MAXIMUM_QUALITY` returns `setOf(FallbackReason.PROFILE_NOT_QUALIFIED)` **before** `WorkloadBudget.assess(...)` is called (`T-07`).
  - When registered candidates fail implementation (`PIPELINE_NOT_IMPLEMENTED`), origin (`SYNTHETIC_QUALIFICATION`), runtime (`ENGINE_UNAVAILABLE`, `RUNTIME_UNAVAILABLE`, `QUALIFICATION_MISMATCH`), distinctness (`PROFILE_RECIPE_IDENTICAL`), YUV session verification (`YUV_SESSION_NOT_VERIFIED`), or `WorkloadBudget.assess(spec.cost, qualification.measuredThermalStates)` (`MEMORY_LIMIT`, `TIME_LIMIT`, `FRAME_LIMIT`, `THERMAL_UNKNOWN`, `THERMAL_UNQUALIFIED` — noting that `NOMINAL`, `LIGHT`, and `MODERATE` each require explicit membership in `measuredThermalStates` — or `THERMAL_THROTTLED`), `PhotoPolicy.select(...)` returns `BASELINE_JPEG` with the complete `Set<FallbackReason>` and the UI displays `ADP -> NAT` / `MAX -> NAT`.
- **Hardware / Session Unsupported (No accessible camera or `baselineStillSession(OutputFormat.JPEG, current)` unverified):** Returns `PhotoDecision.Unavailable(UnavailableReason.OUTPUT_NOT_VERIFIED)` and transitions via `CameraReducer` to `PreviewLifecycle.ERROR` with actionable explanation (`"No usable camera stream could be opened"` + `Retry` when `retriesRemaining > 0`).

### 5. Lifecycle, Background, Permissions, and Failure Cases
- **Permission Denied/Revoked:** `CameraReducer` transitions immediately to `PreviewLifecycle.AWAITING_PERMISSION` (`RecoveryState.PERMISSION_REQUIRED`), emits `CameraEffect.INVALIDATE_CAPABILITIES` (`InvalidationReason.PERMISSION_LOST`), and rejects `Retry` until permission is granted.
- **Backgrounding (`CameraEvent.Backgrounded`):** Transitions `PreviewLifecycle.ACTIVE -> SUSPENDED`, updates `state.generation` via `invalidate(InvalidationReason.SURFACE_RECREATED)`, and releases the camera (`RELEASE_CAMERA`). If `photo.exposure == EXPOSING`, cancels exposure (`CANCEL_EXPOSURE` -> `CameraError.CANCELLED`). If `ExposureCompleted` already fired (`processing == RUNNING` or `saving == WRITING`), background media processing/saving completes independently (`cameraOwnedLeaseCount == 0` after `RELEASE_CAMERA`, while `processingWorkerLeaseCount` returns to `0` when the background worker finishes).
- **Storage / Publication Fallback:** When shared `MediaStore` publication is unavailable (e.g., API 23–28 permission denied), retains capture in durable private storage (`CameraEvent.MediaRetained` -> `CaptureOutcome.Retained(RecoverableMedia)`), updates `PrivateMediaInventory.unexportedPrivateMediaCount`, and presents the SAF export sheet. Never emits `CaptureOutcome.Published` unless provider publication succeeded.

### 6. Quality/Usability Acceptance Criteria and Future Enhancements (`QA-06`)
- **Proposed Acceptance Targets (`QA-06`):** Proposed `>= 99%` valid published JPEGs across `>= 1,000` shutters; proposed warm preview start `p95 <= 1.0 s`; proposed warm shutter latency `p95 <= 500 ms` and save `p95 <= 1.5 s` (to be benchmarked on physical cohorts); exact `0/90/180/270` EXIF orientation; zero memory leak growth across 100 captures.
- **Future Enhancements (1.0+):** Zero-shutter-lag (ZSL) ring buffer for `Precision Adaptive`, live histogram overlay option, Ultra HDR (gain-map JPEG) when verified on API 34+.

### 7. Dependencies on Precision Engine and Expected Latency Category (`QA-06`)
- **`Natural` Profile:** Zero dependency on `PrecisionEngine` (`PhotoPipeline.BASELINE_JPEG`); **Tier L0 (Proposed target: `<= 500 ms` shutter, `<= 1.5 s` save)**.
- **`Precision Adaptive` / `Maximum Quality` (1.0+ when engine implemented):** Requires qualified `PrecisionEngine.process()` with verified `camera.sessionFor(spec.inputSession, current)` (`PRIVATE_PREVIEW + YUV_420_888`) and empty `WorkloadBudget.assess(spec.cost, qualification.measuredThermalStates)` limit set; **Tier L1 / Tier L2 (governed by recipe's measured `ProcessingCost.p95Millis`, never presented as achieved in P0)**.

---

## Mode 2: Video (`MVP after P1 / Committed 1.0`)

### 1. User Goal and Entry/Exit Path
- **Release Stage:** `MVP` (immediately following P1 still foundation) / `Committed Public 1.0`.
- **User Goal:** Record smooth, uninterrupted SDR video with reliable audio sync and predictable framing.
- **Entry Path:** Tap/swipe to `VIDEO` in Zone 3 Mode Strip or launch via `MediaStore.ACTION_VIDEO_CAPTURE`.
- **Exit Path:** Tap `Stop` (`VideoStopRequested` -> `RecordingState.FINALIZING` -> `VideoFinalized`), then switch mode or exit app. Mode switching is **locked whenever `video.busy == true` (`STARTING`, `RECORDING`, `FINALIZING`)**.

### 2. Controls and Expected Interactions
- **Idle (`PreviewLifecycle.ACTIVE`, `video.phase == IDLE`):** Resolution/FPS selector pill (`1080p · 30` preferred default when verified, `720p · 30` fallback, `1080p · 60` or `4K · 30` only when verified in `videoProfiles`), Audio toggle (`Mic On` / `Muted`), Torch toggle (if `camera.supports(Feature.FLASH, current)`), Verified lens pills, Red record shutter.
- **Active (`RecordingState.RECORDING`):** Record button morphs into red Stop square **only after** `CameraEvent.VideoStarted` fires. Top bar displays `● REC 00:00` timer and audio state. Smooth in-session zoom and tap AF/AE remain active; **camera flip, cross-session lens rebind, mode strip, and still capture are locked (`ADR 0005` & `UnavailableReason.RECORDING_ACTIVE`)**.

### 3. Required Camera Features and Optional Hardware Accelerations
- **Mandatory:** `android.permission.CAMERA`, verified `VideoProfile` (`configuration: SessionConfiguration` with `StreamRole.PREVIEW` `PRIVATE_PREVIEW` + `StreamRole.VIDEO` `PRIVATE_ENCODER`, `framesPerSecond`, `mimeType`, `DynamicRange.SDR`, and `verification.evidence.isVerifiedFor(current) == true`), plus validated recorder/encoder admission.
- **Optional:** `android.permission.RECORD_AUDIO` (for audio track), `camera.supports(Feature.STABILIZATION, current)` with `SessionSettings.stabilization = true` verified in `SessionConfiguration`.

### 4. Behavior Across Verification, Implementation, and Runtime States (`QA-05`)
- **Verified Target Profile (`1080p/30` SDR `VideoProfile` verified for current `SessionGeneration`):** Records `1080p @ 30fps` SDR with hardware H.264/HEVC encoding and AAC audio (if mic granted).
- **Limited Profile Support (Camera cannot verify `1080p/30` or lacks stabilization, regardless of `HardwareLevel`):** Automatically selects highest verified lower `VideoProfile` (e.g., `720p · 30`) and **visibly displays `720p · 30` in Zone 1** so the user is never misled about resolution.
- **Temporarily Degraded Runtime (`ThermalState.MODERATE`/`SEVERE`):** Drops optional `ImageAnalysis` streams immediately; never rebinds resolution mid-file. At `CRITICAL` (`CameraEvent.CriticalThermal`), transitions to `RecordingState.FINALIZING` (`interruption = RecordingError.THERMAL_CRITICAL`, `releaseAfterFinalization = true`), finalizes the clip, and then releases camera surfaces.
- **Unimplemented (P0/P1) or Hardware Unsupported (No verified `VideoProfile`):** Not exposed in P1 still-only milestone; on hardware where no video profile binds, displays explicit unavailability card (`"Video recording combination could not be verified on this camera"`).

### 5. Lifecycle, Background, Permissions, and Failure Cases
- **Microphone Permission Denied (`RecordingError.AUDIO_PERMISSION_DENIED`):** Prompts in context before recording. User can choose `[ Record Silent Video ]` (`RecordingSession.start(audioEnabled = false)` with persistent `🔇 Muted` badge) or open Settings. Never alters audio track mid-recording.
- **Backgrounding / Permission Revoke / `CriticalThermal` / `CameraFailed`:** `CameraReducer` immediately transitions `video.phase` to `RecordingState.FINALIZING` with `CameraEffect.FINALIZE_VIDEO` and `releaseAfterFinalization = true`, ensuring the recorder flushes and closes the muxer (`RecordingResult.Published` or `RecordingResult.Failed(error, MediaOutput.Published/Recoverable)`) **before** `CameraEffect.RELEASE_CAMERA` executes.

### 6. Quality/Usability Acceptance Criteria and Future Enhancements (`QA-06`)
- **Proposed Acceptance Targets (`QA-06`):** 10-minute continuous `1080p/30` SDR recording with `0` crashes/ANRs, proposed `<= 1%` dropped frames, and proposed `<= 100 ms` absolute A/V sync drift ([QUALITY_GATES.md](../architecture/QUALITY_GATES.md)).
- **Future Enhancements:** Pause/resume recording, external USB/Bluetooth microphone selection, 10-bit `DynamicRange.HLG10` / `HDR10` recording on API 33+ verified sensors.

### 7. Dependencies on Precision Engine and Expected Latency Category
- **Precision Engine Dependency:** **None (`ADR 0005`).** Video bypasses `PrecisionEngine` completely and feeds hardware encoder surfaces directly on a dedicated executor.
- **Latency Category:** **Tier RT (Target frame delivery `< 33.3 ms` @ 30 fps; proposed finalize `<= 1.0 s`)**.

---

## Mode 3: Portrait (`1.0 Candidate Proposal`)

### 1. User Goal and Entry/Exit Path
- **Release Stage:** `1.0 Candidate Proposal` (Target where qualified per [MASTER_PRODUCT_ROADMAP.md](../roadmap/MASTER_PRODUCT_ROADMAP.md)).
- **User Goal:** Capture flattering human or pet portraits with natural optical-style background separation and accurate skin tones.
- **Entry Path:** Select `PORTRAIT` from Zone 3 (if promoted) or `More` drawer in 1.0+.
- **Exit Path:** Switch to `PHOTO` or another mode.

### 2. Controls and Expected Interactions
- **Controls:** Shutter, Front/Rear switch, Optical focal-length selector (defaults to `1x` or verified `2x`/`3x` portrait `PhysicalLensRoute` if exposed), Blur strength / Aperture simulation slider (only if supported by the active extension or validated segmentation pipeline), Face/Eye AF indicator box, Natural skin-tone preservation lock (no plastic skin smoothing).

### 3. Required Camera Features and Optional Hardware Accelerations
- **Mandatory (Path A — OEM Extension, `T-06`):** `camera.supports(Feature.PORTRAIT_EXTENSION, current)` and a verified `SessionConfiguration` with `SessionSettings.extension = ExtensionMode.PORTRAIT` (`camera.sessionFor(requestedExtensionSession, current) != null`) on the selected `cameraId` (selected via a dedicated 1.0 Extension mode selector, since `PhotoPolicy.select(...)` evaluates only `ExtensionMode.NONE` baseline sessions).
- **Mandatory (Path B — Native Precision Engine, if Path A absent):** Verified `camera.sessionFor(spec.inputSession, current)` (`PRIVATE_PREVIEW + YUV_420_888`) + qualified `RecipeRegistration` (`status == ImplementationStatus.IMPLEMENTED`, `EvidenceOrigin.DEVICE_OBSERVATION`, `correctnessPassed == true`, `baselineFallbackPassed == true`, and model SHA-256 present in `ProcessingRuntime.availableModelHashes`).
- **Optional Acceleration:** Dual-pixel / stereo depth stream, GPU/NPU `Accelerator` via `NeuralRuntime`.

### 4. Behavior Across Verification, Implementation, and Runtime States (`QA-05`)
- **Verified Support (Path A or Path B `Support.VERIFIED` on active `SessionGeneration`, independent of `HardwareLevel`):** Renders natural background defocus while keeping eyelashes, hair strands, glasses, and skin texture sharp and authentic. Displays source badge (`Portrait · Extension` or `Portrait · Precision Depth`).
- **Temporarily Disabled Runtime (`THERMAL_UNQUALIFIED` / `THERMAL_THROTTLED` or `MEMORY_LIMIT` during Path B):** Disables multi-frame/neural depth and explicitly prompts: *"Portrait blur temporarily unavailable — Capture standard Photo?"*
- **Unimplemented (P0/P1/MVP) or Hardware Unsupported (`Feature.PORTRAIT_EXTENSION` unverified and no qualified segmentation recipe):** Not shown as an active mode in P1/MVP; in 1.0+, disabled in `More` with explanation (`"Portrait depth processing is not supported on this camera"`). Never applies a fake radial vignette blur.

### 5. Lifecycle, Background, Permissions, and Failure Cases
- **Extension Session Latency/Cancel:** CameraX Extensions can have high session-initialization latency or fail on rapid lens switches; coordinator serializes bind and invalidates generation (`InvalidationReason.BIND_FAILED`) on bind error, offering a 1-tap fallback to `Photo`.
- **No Subject Detected:** Uses `ProcessingOutcome.UseOriginal` to save the clean anchor frame without corrupting background regions, notifying `"No subject depth detected — saved standard photo"`.

### 6. Quality/Usability Acceptance Criteria and Future Enhancements
- **Proposed Acceptance Targets:** Zero plastic skin-smoothing or facial geometry distortion; accurate skin-tone reproduction across Fitzpatrick scales I–VI; clean edge mattes around hair/eyewear in controlled [IMAGE_QUALITY_PROTOCOL.md](../qa/IMAGE_QUALITY_PROTOCOL.md) tests.
- **Future Enhancements:** Post-capture depth map (`Dynamic Depth` / gain map) editing.

### 7. Dependencies on Precision Engine and Expected Latency Category (`QA-06`)
- **Precision Engine Dependency:** Path A uses verified `ExtensionMode.PORTRAIT` (with explicit source disclosure); Path B uses `PrecisionEngine` segmentation + shallow-DOF stage + `NeuralRuntime`.
- **Latency Category:** **Tier L1 (Governed by qualified extension/recipe `ProcessingCost.p95Millis`; proposed target `<= 2.5 s` where hardware permits)**.

---

## Mode 4: Pro Photo (`1.0 Candidate Proposal`)

### 1. User Goal and Entry/Exit Path
- **Release Stage:** `1.0 Candidate Proposal` (Target where controls qualify per [MASTER_PRODUCT_ROADMAP.md](../roadmap/MASTER_PRODUCT_ROADMAP.md)).
- **User Goal:** Exercise granular, truthful manual control over exposure time, ISO sensitivity, manual focus distance, white balance, and metering without hidden auto-overrides.
- **Entry Path:** Tap `PRO` in Zone 3 Mode Strip or `More` drawer in 1.0+.
- **Exit Path:** Tap `PHOTO` or another mode; manual settings can optionally be persisted across sessions via a `"Keep Pro settings"` preference.

### 2. Controls and Expected Interactions
- **Pro Control Arc / Rail (Above Zone 3, Driven by `ControlCapabilities`):**
  - **`M / S / ISO` Exposure Dials:** Shutter Speed (`ManualExposure.minExposureNanos..maxExposureNanos`, e.g., `1/8000s` to `30s`, or `Auto`), ISO (`ManualExposure.minIso..maxIso`, e.g., `ISO 50` to `ISO 6400`, or `Auto`), EV Compensation (`ExposureCompensation.minIndex..maxIndex` with `step: EvStep` when either ISO or Shutter is `Auto`; displays real-time metered EV delta when both are manual).
  - **`WB` White Balance (`T-21` — Proposed 1.0 Contract Extension):** Notice that `ControlCapabilities` in `:core:contracts` v0.2 models `exposureCompensation`, `manualExposure` (`ManualExposure(val minIso: Int, val maxIso: Int, val minExposureNanos: Long, val maxExposureNanos: Long)` with `ManualExposureSetting(val exposureTimeNanos: Long, val sensitivityIso: Int)`), `focus`, `zoom`, and `physicalRoutes`, and does **not** yet include a white-balance capability type. Presets + Kelvin slider (`2300K–10000K` when `CONTROL_AWB_MODE_OFF` / color correction gains are verified) require a 1.0 `ControlCapabilities` extension.
  - **`MF / AF` Focus Slider:** Linear diopter scrub (`0.0` infinity to `FocusCapability.minimumFocusDistanceDiopters`) when `FocusCapability.type == FocusType.VARIABLE`, with toggleable `Auto` button.
- **Format Toggle in Zone 1 (`T-06`, `T-22`):** `[ JPEG ]` (`StillOutput.JPEG`) / `[ RAW (DNG) ]` (`StillOutput.RAW_DNG`) / `[ RAW + JPEG ]` (shown **only** when `camera.supports(Feature.RAW, current)` and the exact 2-stream `camera.baselineStillSession(OutputFormat.RAW_SENSOR, current)` or a 3-stream `camera.sessionFor(requestedPreviewRawJpegConfig, current)` is `Support.VERIFIED`; note that `PhotoPolicy.select(...)` evaluates only 2-output `JPEG` or `RAW_DNG`, so simultaneous 3-stream `RAW + JPEG` requires a 1.0 dual-output selector extension).
- **Reset Pill:** 1-tap `[ Reset All to Auto ]` pill whenever any parameter is manually locked.

### 3. Required Camera Features and Optional Hardware Accelerations
- **Mandatory (`QA-05`):** Probed per-control verification on the selected `SessionGeneration`: `controls.manualExposure?.availableFor(current)` (`Feature.MANUAL_EXPOSURE == Support.VERIFIED`), `controls.focus?.availableFor(current)` (`Feature.MANUAL_FOCUS == Support.VERIFIED` with `FocusType.VARIABLE`), or `controls.exposureCompensation?.availableFor(current)`. **Never gate Pro controls solely by checking `HardwareLevel == FULL / LEVEL_3` (`QA-05`).**
- **Per-Control Gating Rule ([PRODUCT_REQUIREMENTS.md](../product/PRODUCT_REQUIREMENTS.md)):** Omit or disable individual unsupported manual dials rather than faking them. If a camera verifies `ManualExposure` (`minIso..maxIso` / `minExposureNanos..maxExposureNanos`) but has `FocusType.FIXED` (`minimumFocusDistanceDiopters == null` or `0.0`), the `MF` dial reads `Fixed Focus` (disabled) while `ISO` and `Shutter` work normally.

### 4. Behavior Across Verification, Implementation, and Runtime States (`QA-05`)
- **All Manual Controls Verified (`manualExposure` and variable `focus` verified for `current`):** All verified manual sliders active; live preview reflects manual exposure/focus changes via `Camera2Interop` capture request keys; capture result verifies applied ISO/exposure time.
- **Partial Manual Controls Verified (Camera verifies `exposureCompensation` or `focus`, but lacks `manualExposure`, regardless of `HardwareLevel`):** Only verified controls are interactive; unsupported `Shutter`/`ISO` dials are omitted or labeled `"Hardware locked to Auto on this lens"`.
- **Unimplemented (P0/P1/MVP) or Hardware Unsupported (Zero manual controls verified on active camera):** Not shown in P1/MVP; on cameras exposing no manual controls, Pro Photo displays `"This camera does not expose manual sensor controls"` and offers `[ Return to Photo ]`.
- **Temporarily Locked (`WorkloadBudget.recordingActive == true`):** Cannot enter Pro Photo while video recording is active (`video.busy == true`).

### 5. Lifecycle, Background, Permissions, and Failure Cases
- **Lens Switch Mid-Pro:** Switching from `1x` to `0.6x` invalidates `SessionGeneration` (`InvalidationReason.CAMERA_SWITCH`), re-reads the new camera's `ControlCapabilities`, clamps manual ISO/Shutter to the new `ManualExposure` bounds, and resets manual focus if the new lens has `FocusType.FIXED`.
- **Long Exposure (`> 0.5s`) Interruption:** Displays a countdown ring during `ExposureState.EXPOSING` with a `[ Cancel ]` button; backgrounding emits `CameraEffect.CANCEL_EXPOSURE` and closes leases safely.

### 6. Quality/Usability Acceptance Criteria and Future Enhancements (`QA-06`)
- **Proposed Acceptance Targets:** Captured EXIF/CaptureResult `ExposureTime` and `ISOSpeedRatings` match user-requested dial values within hardware step tolerance on 20/20 test shots; dials meet `>= 48.dp` touch target height and TalkBack slider semantics (`RangeInfo`).
- **Future Enhancements:** Live luminance/RGB histogram, zebra highlight clipping warning, focus peaking overlay (requires verified 3-stream `Preview + Still + Analysis` `SessionConfiguration`).

### 7. Dependencies on Precision Engine and Expected Latency Category (`QA-06`)
- **Precision Engine Dependency:** Default Pro Photo uses `PhotoPipeline.BASELINE_JPEG` or `BASELINE_RAW` so manual exposure and noise characteristics remain 100% faithful to the photographer's chosen shutter/ISO.
- **Latency Category:** **Tier L0 (Proposed target: `<= 500 ms` + chosen shutter duration; `<= 1.5 s` save)** for JPEG; **Tier L1 (Proposed target: `<= 2.5 s` save)** for RAW/DNG.

---

## Mode 5: Pro Video (`OWNER DECISION REQUIRED — Retained in Master Vision; Public 1.0 Release Slot TBD`)

### 1. User Goal and Entry/Exit Path
- **Release Stage:** **`OWNER DECISION REQUIRED`** *(Retained in Master Product Vision; Public 1.0 vs. Post-1.0 release scheduling requires explicit owner decision per [MASTER_PRODUCT_ROADMAP.md](../roadmap/MASTER_PRODUCT_ROADMAP.md))*.
- **User Goal:** Record video with locked manual shutter angle/speed (e.g., 180° shutter rule `1/60s` at `30fps`), manual ISO, locked white balance, and manual focus pulls without auto-exposure pumping.
- **Entry Path:** Select `PRO VIDEO` from `More` drawer (once scheduled and implemented).
- **Exit Path:** Stop recording (`RecordingState.FINALIZING -> FINALIZED`), then switch mode.

### 2. Controls and Expected Interactions
- **Controls:** Manual Shutter Speed (constrained to `<= 1 / FPS`, e.g., `1/30s` to `1/8000s` at `30fps`), Manual ISO (`ManualExposure`), Kelvin WB lock (proposed 1.0 `ControlCapabilities` extension), Smooth Manual Focus pull slider (`FocusType.VARIABLE`), Verified `VideoProfile` selector, Audio input metering bar (`dBFS`) with clipping indicator.
- **During Recording:** Unlike lens/session rebinds (which are locked), **in-session `CaptureRequest` parameter updates** (`SENSOR_EXPOSURE_TIME`, `SENSOR_SENSITIVITY`, `LENS_FOCUS_DISTANCE`) apply per frame without dropping encoder frames or resetting timestamps.

### 3. Required Camera Features and Optional Hardware Accelerations
- **Mandatory (`QA-05`):** Verified `VideoProfile` + `controls.manualExposure?.availableFor(current) != null` + verified survival of manual `Camera2Interop` capture request parameters across an active `RecordingSession` without frame rate collapse ([PRODUCT_REQUIREMENTS.md](../product/PRODUCT_REQUIREMENTS.md)), verified per `cameraId` independent of `HardwareLevel`.
- **Optional:** `FocusType.VARIABLE`, flat/neutral tone curve, external microphone routing.

### 4. Behavior Across Verification, Implementation, and Runtime States (`QA-05`)
- **Verified Support:** Full manual exposure, WB (when extended), and focus pulls during recording with stable frame timestamps.
- **Partial / Conflict Support (HAL overrides manual exposure when `SessionSettings.stabilization = true` or `60fps` is enabled):** Explicitly warns the user and offers a choice between `[ Manual Exposure ]` and `[ Auto Video ]`.
- **Unimplemented or Hardware Unsupported:** Omitted from capture UI until scheduled implementation; disabled on cameras where manual request keys fail during recording.

### 5. Lifecycle, Background, Permissions, and Failure Cases
- Same strict recording isolation and finalization rules as `Video` (`ADR 0005` & `CameraReducer`). If a manual shutter speed slower than `1 / FPS` was set in Pro Photo before entering Pro Video, it is automatically clamped to `1 / FPS` with a toast notice (`"Shutter clamped to 1/30s for 30 fps video"`).

### 6. Quality/Usability Acceptance Criteria and Future Enhancements (`QA-06`)
- **Proposed Acceptance Targets:** Manual ISO/Shutter lock exhibits `0` unintended AE drift across lighting changes in a 5-minute clip; proposed frame drop rate `<= 1%`; timestamps monotonically increasing.
- **Future Enhancements:** 10-bit Log profile / LUT preview assist (non-destructive preview LUT), waveform monitor.

### 7. Dependencies on Precision Engine and Expected Latency Category
- **Precision Engine Dependency:** **None (`ADR 0005`).** Direct hardware encoder path.
- **Latency Category:** **Tier RT (Target `< 33.3 ms` @ 30 fps / `< 16.6 ms` @ 60 fps)**.

---

## Mode 6: Night (`1.0 Candidate Proposal`)

### 1. User Goal and Entry/Exit Path
- **Release Stage:** `1.0 Candidate Proposal` (Target where qualified per [MASTER_PRODUCT_ROADMAP.md](../roadmap/MASTER_PRODUCT_ROADMAP.md)).
- **User Goal:** Capture clean, balanced low-light photos with preserved shadow detail and controlled highlights without a tripod, while retaining a realistic nighttime atmosphere (not turning midnight into artificial noon).
- **Entry Path:** Select `NIGHT` from Zone 3 or `More` drawer in 1.0+ (or tap the non-intrusive `"Night mode available"` suggestion pill when scene lux is low and Night is verified).
- **Exit Path:** Tap `PHOTO` or another mode; during `ExposureState.EXPOSING`, tapping shutter (`[ Stop ]`) cancels or finishes early cleanly.

### 2. Controls and Expected Interactions
- **Controls:** Exposure duration indicator (`Auto` / `Max` based on qualified recipe), Stability crosshair (helps user hold phone steady during burst capture), Lens selector (verified lenses only), Flash **forced Off**.
- **Feedback:** During `ExposureState.EXPOSING`, displays a high-contrast circular countdown timer (`Hold steady · 1.2s`) and fires a completion haptic/border pulse the instant `CameraEvent.ExposureCompleted` is emitted so the user knows they can lower the phone while `ProcessingState.RUNNING` and `MediaSavingState.WRITING` finish in the background.

### 3. Required Camera Features and Optional Hardware Accelerations
- **Mandatory (Path A — OEM Extension, `T-06`):** `camera.supports(Feature.NIGHT_EXTENSION, current)` and verified `SessionConfiguration` with `SessionSettings.extension = ExtensionMode.NIGHT` (`camera.sessionFor(requestedNightExtensionConfig, current) != null`) on the selected `cameraId` (selected via a dedicated 1.0 Extension mode selector).
- **Mandatory (Path B — Native Precision Engine):** Verified `camera.sessionFor(spec.inputSession, current)` (`PRIVATE_PREVIEW + YUV_420_888`) + qualified `RecipeRegistration` (`status == ImplementationStatus.IMPLEMENTED`, `EvidenceOrigin.DEVICE_OBSERVATION`, `correctnessPassed == true`, `baselineFallbackPassed == true`) + `WorkloadBudget.assess(spec.cost, qualification.measuredThermalStates).isEmpty()`.
- **Optional Acceleration:** Optical Image Stabilization (`camera.supports(Feature.STABILIZATION, current)`), hardware gyro timestamps for homography/alignment, GPU/NPU denoise stage.

### 4. Behavior Across Verification, Implementation, and Runtime States (`QA-05`)
- **Verified Support (Path A or Path B `Support.VERIFIED` on active `SessionGeneration`, independent of `HardwareLevel`):** Captures multi-frame burst or verified OEM Night extension; outputs low-noise JPEG with natural dark sky rendering.
- **Temporarily Degraded Runtime (`THERMAL_UNKNOWN`, `THERMAL_UNQUALIFIED`, `THERMAL_THROTTLED`, or `MEMORY_LIMIT` / `TIME_LIMIT` / `FRAME_LIMIT`):** Refuses unqualified heavy burst (`PhotoPolicy.select(...)` returns `BASELINE_JPEG` with specific `FallbackReason` set) and explicitly offers **`[ Capture Baseline Photo ]`** ([PRODUCT_REQUIREMENTS.md](../product/PRODUCT_REQUIREMENTS.md)) rather than running an unvalidated slow capture. Only if a reduced Night/multi-frame recipe has been explicitly device-qualified with the current state (`NOMINAL`, `LIGHT`, or `MODERATE`) in `RecipeQualification.measuredThermalStates` and fits the current `WorkloadBudget` is multi-frame execution admitted.
- **Unimplemented (P0/P1/MVP) or Hardware Unsupported:** Not exposed in P1/MVP; on cameras lacking both `NIGHT_EXTENSION` and a verified burst route, mode is unavailable with explanation. Never simulates "Night Mode" by applying a digital gamma curve lift to a single noisy JPEG.

### 5. Lifecycle, Background, Permissions, and Failure Cases
- **Excessive Hand Shake / Subject Motion:** `PrecisionEngine` motion rejection falls back to the sharpest anchor frame (`ProcessingOutcome.UseOriginal`) rather than producing ghosted double edges ([PRECISION_ENGINE_CONTRACT.md](../../architecture/PRECISION_ENGINE_CONTRACT.md)).
- **Early Cancellation / Backgrounding:** Emits `CameraEffect.CANCEL_EXPOSURE` / `CANCEL_OPTIONAL_PROCESSING` and closes all acquired `FrameLease` buffers immediately without memory leaks.

### 6. Quality/Usability Acceptance Criteria and Future Enhancements (`QA-06`)
- **Proposed Acceptance Targets (`QA-06`):** Measurable SNR improvement over `Natural` single-frame baseline in `< 10 lux` test scenes without ghosting or hallucinated textures; memory peak strictly within `WorkloadBudget.processingMemoryBytes`.
- **Future Enhancements:** Tripod detection (automatic extended integration when gyro variance approaches zero).

### 7. Dependencies on Precision Engine and Expected Latency Category (`QA-06`)
- **Precision Engine Dependency:** High (Path B requires full multi-frame alignment + motion rejection + fusion + denoise stage graph; Path A uses verified CameraX `ExtensionMode.NIGHT`).
- **Latency Category:** **Tier L2 (No blanket latency claim — [QUALITY_GATES.md](../architecture/QUALITY_GATES.md); exposure and background processing deadlines are defined per qualified `RecipeSpec.cost.p95Millis` and device class, never presented as achieved in P0)**.

---

## Mode 7: Panorama (`OWNER DECISION REQUIRED — Retained in Master Vision; Public 1.0 Release Slot TBD`)

### 1. User Goal and Entry/Exit Path
- **Release Stage:** **`OWNER DECISION REQUIRED`** *(Retained in Master Product Vision; Public 1.0 vs. Post-1.0 release scheduling requires explicit owner decision per [MASTER_PRODUCT_ROADMAP.md](../roadmap/MASTER_PRODUCT_ROADMAP.md))*.
- **User Goal:** Capture wide-field scenic vistas (`120°–270°`) by smoothly panning the phone across a horizontal or vertical arc.
- **Entry Path:** Select `PANORAMA` from `More` drawer (once scheduled and implemented).
- **Exit Path:** Tap `Stop` to finish and stitch current sweep, or switch mode.

### 2. Controls and Expected Interactions
- **Controls:** Sweep direction toggle (Left-to-Right default, Right-to-Left, Vertical), live horizontal alignment guide rail with pitch/roll drift arrows (`"Keep arrow on the line"` / `"Slow down"`), Shutter to start sweep, Stop button to complete early.

### 3. Required Camera Features and Optional Hardware Accelerations
- **Mandatory (`QA-05`):** Verified continuous `YUV_420_888` `SessionConfiguration` + verified AE/AWB lock (`CONTROL_AE_LOCK_AVAILABLE == true`, `CONTROL_AWB_LOCK_AVAILABLE == true` so sky brightness doesn't band across frames) + hardware gyroscope/rotation vector sensor for pose tracking + validated cylindrical/spherical stitching & seam-blending pipeline ([PRODUCT_REQUIREMENTS.md](../product/PRODUCT_REQUIREMENTS.md)).

### 4. Behavior Across Verification, Implementation, and Runtime States (`QA-05`)
- **Verified Support:** Locks exposure/WB on first frame, guides sweep, stitches aligned keyframes, crops to clean rectangular bounds, and publishes panorama (`CaptureOutcome.Published`).
- **Temporarily Disabled Runtime (`ThermalState.SEVERE`/`CRITICAL` or `ResourceLimit.MEMORY`):** Declines sweep start with explanation (`"Panorama unavailable while device is throttled or low on memory"`).
- **Unimplemented or Hardware Unsupported:** Omitted until scheduled pipeline validation; disabled on devices lacking AE lock, gyroscope, or continuous YUV streaming. **Never crops a single 16:9 frame into a thin strip and calls it a Panorama ([PRODUCT_REQUIREMENTS.md](../product/PRODUCT_REQUIREMENTS.md)).**

### 5. Lifecycle, Background, Permissions, and Failure Cases
- **Fast Pan / Excessive Tilt Drift:** Stops sweep early, stitches the valid captured arc if `>= 2` keyframes succeeded, or discards cleanly with `"Pan was too fast — try moving smoothly"`.
- **Backgrounding Mid-Sweep:** Cancels sweep and releases all intermediate tile buffers (`FrameLease.close()`).

### 6. Quality/Usability Acceptance Criteria and Future Enhancements
- **Proposed Acceptance Targets:** Zero visible vertical exposure seams or broken horizon lines on tripod-mounted pan sweep; bounded memory footprint via incremental strip blending.
- **Future Enhancements:** Moving-object seam avoidance.

### 7. Dependencies on Precision Engine and Expected Latency Category (`QA-06`)
- **Precision Engine Dependency:** Dedicated Panorama cylindrical projection, keyframe registration, and multiband seam-blending pipeline under `WorkloadBudget`.
- **Latency Category:** **Tier L2 (Proposed post-sweep stitch deadline governed by qualified recipe; unverified in P0)**.

---

## Mode 8: Time-Lapse (`OWNER DECISION REQUIRED — Retained in Master Vision; Public 1.0 Release Slot TBD`)

### 1. User Goal and Entry/Exit Path
- **Release Stage:** **`OWNER DECISION REQUIRED`** *(Retained in Master Product Vision; Public 1.0 vs. Post-1.0 release scheduling requires explicit owner decision per [MASTER_PRODUCT_ROADMAP.md](../roadmap/MASTER_PRODUCT_ROADMAP.md))*.
- **User Goal:** Record condensed hyper-lapse/time-lapse videos of slow processes (clouds, sunset, traffic) over minutes or hours with smooth exposure transitions and minimal storage/thermal footprint.
- **Entry Path:** Select `TIME-LAPSE` from `More` drawer (once scheduled and implemented).
- **Exit Path:** Tap `Stop` (`RecordingState.FINALIZING -> FINALIZED`) to finalize encoded MP4 video.

### 2. Controls and Expected Interactions
- **Controls:** Capture Interval pill (`0.5s`, `1s`, `2s`, `5s`, `10s`), Verified Output Resolution (`1080p · 30fps`), AE smoothing / lock toggle, Dual timer readout (`Elapsed real time 10:00 -> Clip duration 00:20`), Battery/Storage headroom indicator.

### 3. Required Camera Features and Optional Hardware Accelerations
- **Mandatory (`QA-05`):** Verified interval frame capture + hardware `MediaCodec` video encoder configured with synthesized presentation timestamps (`PTS = frameIndex * (1_000_000 / 30)` microseconds) + audio track disabled ([PRODUCT_REQUIREMENTS.md](../product/PRODUCT_REQUIREMENTS.md)).

### 4. Behavior Across Verification, Implementation, and Runtime States (`QA-05`)
- **Verified Support:** Captures frames at exact monotonic intervals, encodes directly into an MP4 container, and dims the OLED preview overlay after 30 seconds of untouch inactivity (`"Tap to wake viewfinder"`) to reduce power and heat.
- **Temporarily Interrupted (`ThermalState.CRITICAL` or `RecordingError.STORAGE_FULL`):** Safely finalizes and preserves the partial MP4 captured so far (`MediaOutput.Published` or `MediaOutput.Recoverable`).
- **Unimplemented or Hardware Unsupported:** Omitted until scheduled implementation; disabled if encoder surface timestamp pacing is not verified.

### 5. Lifecycle, Background, Permissions, and Failure Cases
- **Interrupted Session Recoverability ([PRODUCT_REQUIREMENTS.md](../product/PRODUCT_REQUIREMENTS.md)):** Periodic muxer sync ensures that if battery drops below `5%`, storage fills up, thermal reaches `CRITICAL`, or the user backgrounds the app, the time-lapse immediately transitions to `RecordingState.FINALIZING` and saves a valid, playable video of all frames captured up to that moment.

### 6. Quality/Usability Acceptance Criteria and Future Enhancements
- **Proposed Acceptance Targets:** 30-minute time-lapse (`1s` interval -> `60s` 30fps output) plays back at exact `30.0 fps` with zero corrupt frames, zero audio track (`hasAudio = false`), and no exposure flicker.
- **Future Enhancements:** Manual shutter speed / motion-blur trail option.

### 7. Dependencies on Precision Engine and Expected Latency Category
- **Precision Engine Dependency:** None (interval video encoder pipeline).
- **Latency Category:** **Tier RT (Periodic interval encode; proposed finalize target `<= 1.0 s`)**.

---

## Mode 9: Slow Motion (`OWNER DECISION REQUIRED — Retained in Master Vision; Public 1.0 Release Slot TBD`)

### 1. User Goal and Entry/Exit Path
- **Release Stage:** **`OWNER DECISION REQUIRED`** *(Retained in Master Product Vision; Public 1.0 vs. Post-1.0 release scheduling requires explicit owner decision per [MASTER_PRODUCT_ROADMAP.md](../roadmap/MASTER_PRODUCT_ROADMAP.md))*.
- **User Goal:** Capture genuine high-frame-rate video (`120 fps` or `240 fps`) for smooth slow-motion playback of fast action.
- **Entry Path:** Select `SLOW MOTION` from `More` drawer (once scheduled and implemented).
- **Exit Path:** Tap `Stop` (`RecordingState.FINALIZING -> FINALIZED`).

### 2. Controls and Expected Interactions
- **Controls:** Verified High-Speed Profile selector (`1080p · 120fps`, `720p · 240fps` — only pairs actually verified in `CameraCapabilities.videoProfiles` with `SessionSettings.highSpeed = true` on the active `SessionGeneration`), Torch toggle (flicker warning in indoor 50/60Hz AC lighting), Record/Stop shutter.

### 3. Required Camera Features and Optional Hardware Accelerations
- **Mandatory ([PRODUCT_REQUIREMENTS.md](../product/PRODUCT_REQUIREMENTS.md), [CAPABILITY_CONTRACT.md](../architecture/CAPABILITY_CONTRACT.md), `QA-05`):**
  - `camera.supports(Feature.HIGH_SPEED, current)` (`CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_CONSTRAINED_HIGH_SPEED_VIDEO`), probed per `cameraId` regardless of `HardwareLevel`.
  - Non-empty `StreamConfigurationMap.getHighSpeedVideoSizes()` and `getHighSpeedVideoFpsRangesFor(size)`.
  - Verified `VideoProfile` with `SessionSettings(highSpeed = true, frameRate = FrameRateRange(120, 120))` + `MediaCodec` encoder profile capable of sustaining the target FPS or time-stretched `30fps` playback container metadata.

### 4. Behavior Across Verification, Implementation, and Runtime States (`QA-05`)
- **Verified Support:** Records genuine high-speed sensor frames and writes an MP4 with verified playback rate metadata.
- **Temporarily Disabled Runtime (`ThermalState.SEVERE` / `CRITICAL`):** Declines new high-speed recording when device is throttled; finalizes active clip safely if thermal reaches `CRITICAL`.
- **Unimplemented or Hardware Unsupported:** Omitted until scheduled implementation; on any camera/lens where `!camera.supports(Feature.HIGH_SPEED, current)`, Slow Motion is **strictly unavailable** with a clear hardware explanation. Never duplicate `30fps` frames or run optical-flow interpolation and label it hardware `120fps` Slow Motion.

### 5. Lifecycle, Background, Permissions, and Failure Cases
- High-speed sessions require fixed FPS ranges (`[120, 120]` or `[240, 240]`), shorter maximum exposure times (`<= 8.3 ms` at `120fps`), and high thermal/encoder bandwidth. Backgrounding or thermal limit immediately finalizes and saves the clip (`CameraEffect.FINALIZE_VIDEO`).

### 6. Quality/Usability Acceptance Criteria and Future Enhancements
- **Proposed Acceptance Targets:** MediaExtractor / frame-timestamp inspection proves distinct sensor frames at `120 fps` / `240 fps` (`~8.33 ms` / `~4.16 ms` capture delta) with zero duplicate-frame padding.
- **Future Enhancements:** In-app speed-ramp trim selector (normal speed -> slow motion -> normal speed).

### 7. Dependencies on Precision Engine and Expected Latency Category
- **Precision Engine Dependency:** None (direct constrained high-speed session to hardware encoder).
- **Latency Category:** **Tier RT (Target `< 8.33 ms` @ 120 fps / `< 4.16 ms` @ 240 fps)**.

---

## Mode 10: Macro (`OWNER DECISION REQUIRED — Retained in Master Vision; Public 1.0 Release Slot TBD`)

### 1. User Goal and Entry/Exit Path
- **Release Stage:** **`OWNER DECISION REQUIRED`** *(Retained in Master Product Vision; Public 1.0 vs. Post-1.0 release scheduling requires explicit owner decision per [MASTER_PRODUCT_ROADMAP.md](../roadmap/MASTER_PRODUCT_ROADMAP.md))*.
- **User Goal:** Capture sharp close-up photographs of small subjects (`2 cm–8 cm` working distance) using either an autofocus ultra-wide/macro lens or verified close-focus primary optics.
- **Entry Path:** Select `MACRO` from `More` drawer (once scheduled and implemented).
- **Exit Path:** Switch to `PHOTO` or tap `[ Macro Off ]`.

### 2. Controls and Expected Interactions
- **Controls:** Focus distance indicator (`Optimal distance: 3–5 cm`), Manual focus fine-tune slider + Focus Peaking toggle (when verified), Torch fill-light toggle (helpful when phone shadows the subject), Shutter.

### 3. Required Camera Features and Optional Hardware Accelerations
- **Mandatory ([PRODUCT_REQUIREMENTS.md](../product/PRODUCT_REQUIREMENTS.md), `QA-05`):** An accessible camera or verified `PhysicalLensRoute` with verified close-focus capability (`FocusCapability.type == FocusType.VARIABLE` and `minimumFocusDistanceDiopters >= 12.5`, i.e., `<= 8 cm` minimum focus distance), probed directly via `controls.focus?.availableFor(current)` rather than assumed from `HardwareLevel`.

### 4. Behavior Across Verification, Implementation, and Runtime States (`QA-05`)
- **Verified Optical Macro Support:** Binds the verified close-focus physical/logical route and displays the exact optical source (`Macro · Ultra-Wide AF` or `Macro · Dedicated Lens` with honest resolution badge).
- **Limited Close-Up Capability (Main sensor focuses to `~10 cm` only; no close-focus macro lens):** **Truthful Labeling Rule ([PRODUCT_REQUIREMENTS.md](../product/PRODUCT_REQUIREMENTS.md)):** If the device only supports a `2x` digital crop of the main sensor for close framing, it is labeled **`Close-Up Digital Crop (2x)`**, never marketed as an optical Macro mode.
- **Unimplemented or Hardware Unsupported (`FocusType.FIXED` infinity sensor):** Omitted until scheduled implementation; disabled on fixed-focus infinity cameras with explanation.

### 5. Lifecycle, Background, Permissions, and Failure Cases
- Standard still capture lifecycle (`ExposureState.EXPOSING -> ExposureCompleted -> MediaSavingState.WRITING -> PUBLISHED`). Prevents auto-lens-hunting loops when subject hovers near the minimum focus boundary by applying distance hysteresis.

### 6. Quality/Usability Acceptance Criteria and Future Enhancements
- **Proposed Acceptance Targets:** Resolves fine chart detail at declared minimum focus distance (`e.g., 4 cm`) without focus hunting oscillation.
- **Future Enhancements:** Focus bracketing / focus stacking burst via `PrecisionEngine`.

### 7. Dependencies on Precision Engine and Expected Latency Category (`QA-06`)
- **Precision Engine Dependency:** Single-frame uses `BASELINE_JPEG` (**Tier L0**); optional multi-frame denoise/sharpening uses `PrecisionEngine` (**Tier L1**, proposed target).

---

## Mode 11: High Resolution (`OWNER DECISION REQUIRED — Retained in Master Vision; Public 1.0 Release Slot TBD`)

### 1. User Goal and Entry/Exit Path
- **Release Stage:** **`OWNER DECISION REQUIRED`** *(Retained in Master Product Vision; Public 1.0 vs. Post-1.0 release scheduling requires explicit owner decision per [MASTER_PRODUCT_ROADMAP.md](../roadmap/MASTER_PRODUCT_ROADMAP.md))*.
- **User Goal:** Capture full unbinned sensor resolution (e.g., `48 MP`, `50 MP`, `64 MP`, `108 MP`, `200 MP`) in bright lighting when maximum spatial resolving power is desired over pixel-binned dynamic range.
- **Entry Path:** Select `HIGH RES` from `More` drawer (once scheduled and implemented).
- **Exit Path:** Switch back to standard pixel-binned `PHOTO` mode.

### 2. Controls and Expected Interactions
- **Controls:** Exact Megapixel badge derived from verified `StreamSpec(JPEG, width, height, StreamRole.STILL)` (e.g., `50.3 MP · 8192×6144`), Good-lighting recommendation banner (warns if ISO `> 800` that standard binned `12.5 MP` Photo provides better low-light noise performance), Shutter, Timer (`3s` recommended for tripod sharpness).

### 3. Required Camera Features and Optional Hardware Accelerations
- **Mandatory ([PRODUCT_REQUIREMENTS.md](../product/PRODUCT_REQUIREMENTS.md), [CAPABILITY_CONTRACT.md](../architecture/CAPABILITY_CONTRACT.md), `QA-05`, `T-06`):**
  - Exposed unbinned high-resolution JPEG/YUV output size in `StreamConfigurationMap` or API 31+ `SCALER_STREAM_CONFIGURATION_MAP_MAXIMUM_RESOLUTION` with `REQUEST_AVAILABLE_CAPABILITIES_ULTRA_HIGH_RESOLUTION_SENSOR`.
  - Verified `SessionConfiguration` (`Support.VERIFIED` via `camera.sessionFor(requestedMaxResConfig, current)`) with `SessionSettings.sensorMode = SensorMode.MAXIMUM_RESOLUTION` (selected via a dedicated High-Resolution selector contract, since `PhotoPolicy.select(...)` uses `baselineStillSession(...)` which requires `SensorMode.DEFAULT`) and sufficient `WorkloadBudget.processingMemoryBytes` for full-sensor allocation (`e.g., 50 MP YUV = ~75 MB per single frame`). Never assume a `LEVEL_3` camera exposes unbinned streams to third-party apps (`QA-05`).

### 4. Behavior Across Verification, Implementation, and Runtime States (`QA-05`)
- **Verified Support:** Binds verified `SensorMode.MAXIMUM_RESOLUTION` stream and publishes authentic native-resolution JPEG (`CaptureOutcome.Published`).
- **Temporarily Disabled Runtime (`ThermalState.SEVERE` or `ResourceLimit.MEMORY`):** Disables full-resolution capture when memory or thermal budget is tight, offering 1-tap return to standard binned `Photo`.
- **Unimplemented or Hardware Unsupported (OEM locks `MAXIMUM_RESOLUTION` to private system apps or exposes only binned `12 MP` stream):** Omitted until scheduled implementation; on devices that do not expose unbinned streams, mode is **strictly unavailable** with explanation (`"Full unbinned sensor resolution is not exposed to third-party apps on this camera"`). **Never upscale/interpolate a `12 MP` frame to `48 MP` and claim High Resolution ([PRODUCT_REQUIREMENTS.md](../product/PRODUCT_REQUIREMENTS.md)).**

### 5. Lifecycle, Background, Permissions, and Failure Cases
- High-resolution HAL capture has significantly higher shutter lag and memory pressure; duplicate shutters are strictly blocked (`photo.busy == true`) until `MediaSavingState.PUBLISHED` / `RECOVERABLE` completes.

### 6. Quality/Usability Acceptance Criteria and Future Enhancements (`QA-06`)
- **Proposed Acceptance Targets:** Output dimensions match exact verified unbinned sensor dimensions; slanted-edge MTF50 in `>= 1000 lux` daylight exceeds standard `12 MP` binned output without artificial ringing.
- **Future Enhancements:** Multi-frame super-resolution from RAW bursts (research only, gated on anti-hallucination verification).

### 7. Dependencies on Precision Engine and Expected Latency Category (`QA-06`)
- **Precision Engine Dependency:** Uses hardware/ISP `JPEG` capture at `SensorMode.MAXIMUM_RESOLUTION` (memory budget checked via `WorkloadBudget`).
- **Latency Category:** **Tier L2 (No blanket latency guarantee — governed by HAL readout time and device memory budget; unverified in P0, `QA-06`)**.

---

## Mode 12: RAW / DNG (`1.0 Candidate Proposal`)

### 1. User Goal and Entry/Exit Path
- **Release Stage:** `1.0 Candidate Proposal` (Target where qualified per [MASTER_PRODUCT_ROADMAP.md](../roadmap/MASTER_PRODUCT_ROADMAP.md); accessible both as a dedicated `RAW` mode and as an output toggle inside `Pro Photo`).
- **User Goal:** Capture uncompressed or losslessly packed sensor-native Bayer linear data (`OutputFormat.RAW_SENSOR`) packaged into a standard, calibrated Adobe DNG file (`StillOutput.RAW_DNG`) for archival editing in darkroom software.
- **Entry Path:** Select `RAW / DNG` mode or enable `[ RAW ]` / `[ RAW + JPEG ]` in `Pro Photo` in 1.0+.
- **Exit Path:** Switch to `PHOTO` or disable `[ RAW ]` toggle.

### 2. Controls and Expected Interactions
- **Controls (`T-04`, `T-06`, `T-22`):** Output selector (`RAW Only (.dng)` via `camera.baselineStillSession(OutputFormat.RAW_SENSOR, current)` vs `RAW + JPEG` when a 3-stream `camera.sessionFor(requestedPreviewRawJpegConfig, current)` is independently verified via a future 1.0 dual-output selector), Exposure/ISO controls (when `controls.manualExposure` is also independently verified), Storage space estimator pill (e.g., `~24 MB/shot · 410 shots remaining`), Shutter.

### 3. Required Camera Features and Optional Hardware Accelerations
- **Mandatory ([PRODUCT_REQUIREMENTS.md](../product/PRODUCT_REQUIREMENTS.md), [CAPABILITY_CONTRACT.md](../architecture/CAPABILITY_CONTRACT.md), [PRECISION_ENGINE_CONTRACT.md](../../architecture/PRECISION_ENGINE_CONTRACT.md), `QA-05`):**
  - `camera.supports(Feature.RAW, current)` (`CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW` verified with `EvidenceOrigin.DEVICE_OBSERVATION`). **Never assume `RAW` from `HardwareLevel.FULL` or `LEVEL_3`, and never assume `RAW` implies `MANUAL_EXPOSURE` ([CAPABILITY_CONTRACT.md](../architecture/CAPABILITY_CONTRACT.md) & [PhotoPolicyTest.kt](../../../core/contracts/src/test/kotlin/com/precisioncam/core/camera/PhotoPolicyTest.kt)).**
  - `camera.baselineStillSession(OutputFormat.RAW_SENSOR, current)` (or verified 3-stream `PRIVATE_PREVIEW + RAW_SENSOR + JPEG` `SessionConfiguration`) marked `Support.VERIFIED`.
  - Complete static & dynamic DNG metadata envelope (`TotalCaptureResult` matched by sensor timestamp, `SENSOR_INFO_COLOR_FILTER_ARRANGEMENT`, `SENSOR_BLACK_LEVEL_PATTERN`, `SENSOR_INFO_WHITE_LEVEL`, `SENSOR_CALIBRATION_TRANSFORM1/2`, `SENSOR_COLOR_TRANSFORM1/2`, `SENSOR_FORWARD_MATRIX1/2`, `SENSOR_INFO_ACTIVE_ARRAY_SIZE`, and `STATISTICS_LENS_SHADING_CORRECTION_MAP`) validated with `android.hardware.camera2.DngCreator` or equivalent DNG writer.

### 4. Behavior Across Verification, Implementation, and Runtime States (`QA-05`)
- **Verified 2-Stream or 3-Stream Support (`camera.supports(Feature.RAW, current)` and `baselineStillSession(OutputFormat.RAW_SENSOR, current) != null`):**
  - Captures sensor-native `RAW_SENSOR` buffer + matching `TotalCaptureResult`, writes a valid `.dng` via atomic `MediaStore` `IS_PENDING` transaction (`image/x-adobe-dng`), and emits `CaptureOutcome.Published(PublishedMedia(uri, PHOTO), AppliedProcessing(NATURAL))`.
  - **RAW Processing Bypass Transparency (`T-04`, `e58d0d7`):**
    - When `StillOutput.RAW_DNG` is paired with `PhotoProfile.NATURAL`, `PhotoPolicy.select(...)` returns `PhotoDecision.Available(pipeline = PhotoPipeline.BASELINE_RAW, session = baseline, requestedProfile = PhotoProfile.NATURAL, plannedProfile = PhotoProfile.NATURAL, recipe = null, fallbackReasons = emptySet())`.
    - When `StillOutput.RAW_DNG` is paired with `PhotoProfile.PRECISION_ADAPTIVE` or `PhotoProfile.MAXIMUM_QUALITY`, `PhotoPolicy.select(...)` returns `PhotoDecision.Available(pipeline = PhotoPipeline.BASELINE_RAW, session = baseline, requestedProfile = profile, plannedProfile = PhotoProfile.NATURAL, recipe = null, fallbackReasons = setOf(FallbackReason.RAW_BYPASSES_PROCESSING))`.
- **Verified 2-Stream Only (Camera verifies `Preview + RAW_SENSOR` 2-stream, but fails `Preview + RAW_SENSOR + JPEG` 3-stream):** Offers `RAW Only (.dng)` and explains why simultaneous `RAW + JPEG` is unavailable on this lens.
- **Unimplemented (P0/P1/MVP) or Hardware Unsupported (`!camera.supports(Feature.RAW, current)` or RAW session unverified, even on a `FULL` camera):** `PhotoPolicy.select(...)` returns `PhotoDecision.Unavailable(UnavailableReason.OUTPUT_NOT_VERIFIED)`. **Never silently substitutes or renames a JPEG when RAW was requested ([PhotoPolicy.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/PhotoPolicy.kt) & [PhotoPolicyTest.kt](../../../core/contracts/src/test/kotlin/com/precisioncam/core/camera/PhotoPolicyTest.kt)).**
- **Temporarily Locked (`WorkloadBudget.recordingActive == true` or `ThermalState.CRITICAL`):** Returns `Unavailable(RECORDING_ACTIVE / CRITICAL_THERMAL)`.

### 5. Lifecycle, Background, Permissions, and Failure Cases
- **Timestamp / Metadata Mismatch:** If `Image(RAW_SENSOR)` arrives without a matching `TotalCaptureResult` (or vice versa), closes the `FrameLease` immediately and emits `CameraEvent.PhotoFailed(id, CameraError.CAPTURE_FAILED)` rather than writing a corrupt DNG with fake color matrices.
- **Storage Full:** DNG files are large (`18–45 MB`). Pre-checks free storage before shutter and handles write fallback via `CaptureOutcome.Retained(RecoverableMedia)` / SAF export.

### 6. Quality/Usability Acceptance Criteria and Future Enhancements (`QA-06`)
- **Proposed Acceptance Targets:** `20/20` captured `.dng` files per verified lens pass Adobe `dng_validate` / LibRaw / RawTherapee decoding with valid CFA pattern, black/white levels, orientation, and color matrices ([QUALITY_GATES.md](../architecture/QUALITY_GATES.md) & `AT-RAW-01`).
- **Future Enhancements:** Computational Linear DNG (multi-frame aligned/merged Bayer RAW before demosaicing).

### 7. Dependencies on Precision Engine and Expected Latency Category (`QA-06`)
- **Precision Engine Dependency:** `PhotoPipeline.BASELINE_RAW` preserves truthful sensor-native `PixelFormat.RAW_SENSOR` (`ColorEncoding.SENSOR_NATIVE`) without lossy RGB tone-mapping (`FallbackReason.RAW_BYPASSES_PROCESSING` is emitted when a non-`NATURAL` `PhotoProfile` was requested alongside `StillOutput.RAW_DNG`).
- **Latency Category:** **Tier L1 (Proposed target: `<= 500 ms` shutter; `<= 2.5 s` DNG write & publish, unverified in P0)**.

---

## Mode 13: Document (`OWNER DECISION REQUIRED — Retained in Master Vision; Public 1.0 Release Slot TBD`)

### 1. User Goal and Entry/Exit Path
- **Release Stage:** **`OWNER DECISION REQUIRED`** *(Retained in Master Product Vision; Public 1.0 vs. Post-1.0 release scheduling requires explicit owner decision per [MASTER_PRODUCT_ROADMAP.md](../roadmap/MASTER_PRODUCT_ROADMAP.md))*.
- **User Goal:** Capture legible, distortion-corrected scans of physical documents, receipts, whiteboards, and pages with honest optical text fidelity and interactive corner review.
- **Entry Path:** Select `DOCUMENT` from `More` drawer (once scheduled and implemented).
- **Exit Path:** Confirm/discard in post-capture corner review sheet, or switch to `PHOTO`.

### 2. Controls and Expected Interactions
- **Live Capture:** Quadrilateral document boundary overlay (detected via lightweight `StreamRole.ANALYSIS` edge/contour detector when a 3-stream `Preview + Still + Analysis` `SessionConfiguration` is verified), Torch toggle (with glare warning), Auto/Manual shutter.
- **Mandatory Post-Capture Review Sheet ([PRODUCT_REQUIREMENTS.md](../product/PRODUCT_REQUIREMENTS.md)):**
  - Displays detected 4-corner handles with magnified loupe for manual corner adjustment before homography warp.
  - Filter selector: `Original Color Photo`, `Perspective Corrected (Natural)`, `High-Contrast Legibility (Adaptive Threshold)`.
  - `[ Save Original + Scan ]` or `[ Save Scan ]`.

### 3. Required Camera Features and Optional Hardware Accelerations
- **Mandatory (`QA-05`):** Verified `baselineStillSession(OutputFormat.JPEG, current)` + verified variable autofocus (`FocusCapability.type == FocusType.VARIABLE` and `minimumFocusDistanceDiopters >= 4.0` so text at `25 cm` is in optical focus) + bounded homography perspective warp & illumination normalization stage.

### 4. Behavior Across Verification, Implementation, and Runtime States (`QA-05`)
- **Verified Support:** Detects page corners, captures highest verified JPEG resolution, lets user verify corners, applies perspective homography warp and optional local illumination flattening, and publishes (`CaptureOutcome.Published`).
- **Limited Focus Support (`FocusType.FIXED` infinity camera that cannot focus at reading distance):** Warns user (`"This lens is fixed-focus and may not focus sharply on close text"`).
- **Unimplemented:** Omitted from capture UI until scheduled implementation.
- **Strict Anti-Hallucination Rule ([PRODUCT_REQUIREMENTS.md](../product/PRODUCT_REQUIREMENTS.md) & [PRECISION_ENGINE_CONTRACT.md](../../architecture/PRECISION_ENGINE_CONTRACT.md)):** Document mode **never** uses generative AI / LLM character synthesis or super-resolution that invents or replaces illegible characters, signatures, or numbers. Illegible text stays optically truthful so legal/financial/medical scans are never falsified.

### 5. Lifecycle, Background, Permissions, and Failure Cases
- If no quadrilateral boundary is detected, captures full uncropped frame and defaults corner handles to the full image bounds in the review screen so the user never loses a shot.

### 6. Quality/Usability Acceptance Criteria and Future Enhancements
- **Proposed Acceptance Targets:** Zero fabricated or altered characters on ISO 12233 / USAF-1951 and fine-print typography targets (`IQ-S06`); geometric perspective error `< 1.5%` on `30°` angled A4 page.
- **Future Enhancements:** Multi-page PDF local assembly (100% offline, zero cloud OCR dependency).

### 7. Dependencies on Precision Engine and Expected Latency Category (`QA-06`)
- **Precision Engine Dependency:** Uses homography perspective transform and non-generative illumination normalization stage.
- **Latency Category:** **Tier L0 / L1 (Proposed target: `<= 500 ms` capture; `<= 1.5 s` perspective warp after user corner confirmation, unverified in P0)**.
