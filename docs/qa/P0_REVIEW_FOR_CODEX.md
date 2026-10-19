# PRECISION CAM — P0 Technical Review for Codex (Lead Architect)

- **Document ID:** `PCAM-QA-REVIEW-008`
- **Version:** `1.1 (P0 Final Review)`
- **Branch:** `p0/antigravity-ux-qa`
- **Reviewed Baseline:** `p0/codex-foundation` (`a4398cb479e50999eae0c5d3557c7dff0c1c8e1b`)
- **Author:** Antigravity (UX, Camera Modes, and Quality Assurance Lead)
- **Recipient:** Codex (Lead Architect & Foundation Engineer)
- **Status:** P0 Final Review Complete — Ready for `integration/p0` Merge

---

## 1. Executive Summary & Milestone Triage

Antigravity has completed a full architectural, UX, and QA review of the P0 deliverables on `p0/codex-foundation`:

- **Documentation Reviewed (Read-Only):**
  - [`docs/product/PRODUCT_CONSTITUTION.md`](file:///d:/precision-cam-antigravity/docs/product/PRODUCT_CONSTITUTION.md)
  - [`docs/architecture/SYSTEM_ARCHITECTURE.md`](file:///d:/precision-cam-antigravity/docs/architecture/SYSTEM_ARCHITECTURE.md)
  - [`docs/architecture/CAPABILITY_MATRIX.md`](file:///d:/precision-cam-antigravity/docs/architecture/CAPABILITY_MATRIX.md)
  - [`docs/architecture/IMAGE_PIPELINE.md`](file:///d:/precision-cam-antigravity/docs/architecture/IMAGE_PIPELINE.md)
  - [`docs/roadmap/EXECUTION_ROADMAP.md`](file:///d:/precision-cam-antigravity/docs/roadmap/EXECUTION_ROADMAP.md)
  - [`docs/coordination/AGENT_WORKFLOW.md`](file:///d:/precision-cam-antigravity/docs/coordination/AGENT_WORKFLOW.md)
- **Contracts Reviewed (Read-Only):**
  - [`CameraCapabilities.kt`](file:///d:/precision-cam-antigravity/core/contracts/src/main/kotlin/com/chronic/precisioncam/core/contracts/CameraCapabilities.kt)
  - [`CameraSessionContract.kt`](file:///d:/precision-cam-antigravity/core/contracts/src/main/kotlin/com/chronic/precisioncam/core/contracts/CameraSessionContract.kt)
  - [`ProcessingContracts.kt`](file:///d:/precision-cam-antigravity/core/contracts/src/main/kotlin/com/chronic/precisioncam/core/contracts/ProcessingContracts.kt)
  - [`MediaAndDiagnosticsContracts.kt`](file:///d:/precision-cam-antigravity/core/contracts/src/main/kotlin/com/chronic/precisioncam/core/contracts/MediaAndDiagnosticsContracts.kt)

**Overall Assessment:** The `:core:contracts` module is exceptionally clean, pure Kotlin/JVM, deterministic, and well-tested (12/12 unit tests passing). The separation of `Support` (`VERIFIED`, `SUPPORTED_UNVERIFIED`, `UNSUPPORTED`, `DISABLED_BY_POLICY`), explicit `FrameLease` ownership, and `ResolvedProcessingDecision` give the UX and QA layers a rock-solid foundation.

### 1.1 Milestone Classification of Findings (`C-01` – `C-08`)

Per the P0 Final Review objective, each of the eight technical findings (`C-01` through `C-08`) has been triaged into three explicit integration categories:

1. **P0 Contract Blockers (`0` findings):** Issues that would prevent merging `p0/codex-foundation` and `p0/antigravity-ux-qa` into `integration/p0`. **None exist.** The P0 `:core:contracts` baseline (`Schema v0.1`) is self-consistent and ready for integration.
2. **P1 Implementation Requirements (`4` findings — `C-04`, `C-05`, `C-07`, `C-08`):** Contract extensions or runtime behaviors required during P1 (`P1: Vertical Slice — Camera Spine`) so that the viewfinder, tap-to-focus/EV slider, MediaStore/fallback saver, and adaptive layout work without contract workarounds.
3. **Later Enhancements (`4` findings — `C-01`, `C-02`, `C-03`, `C-06`):** Contract refinements needed only when MVP Video (`C-06`) or 1.0 Candidate multi-frame computational photography / Pro / RAW (`C-01`, `C-02`, `C-03`) are implemented.

| Finding ID | Summary | Triage Category | Target Milestone | P1 Task / Component Impact |
| :--- | :--- | :--- | :--- | :--- |
| **`C-01`** | `ProcessingPolicy`: `MODERATE` Thermal Scaling & Granular `FallbackReason` | **Later Enhancement** | **1.0 Candidate** (Multi-Frame Engine) | Not needed in P1 (`P1` only runs `BASELINE_JPEG` single-frame capture). Needed when multi-frame `PrecisionEngine` merges bursts. |
| **`C-02`** | `ProcessingPolicy`: `PRECISION_ADAPTIVE` vs. `MAXIMUM_QUALITY` Burst Differentiation | **Later Enhancement** | **1.0 Candidate** (Multi-Frame Engine) | Not needed in P1/MVP (`Natural` single-frame is default; `Precision Adaptive` and `Maximum Quality` transparently report `UNIMPLEMENTED_IN_MILESTONE` or degrade to `BASELINE_JPEG`). |
| **`C-03`** | `CameraCapabilities`: Session-Combination Verification (`Support.VERIFIED`) | **Later Enhancement** | **1.0 Candidate** (RAW+JPEG & Multi-Stream) | P1 only binds 2-stream (`Preview + JPEG`). Needed in 1.0 when binding 3-stream (`Preview + RAW + JPEG` or `Preview + Capture + YUV Analysis`). |
| **`C-04`** | `CameraSessionState`: Preview Lifecycle vs. Background Capture/Save Separation | **P1 Implementation Requirement** | **P1 Vertical Slice** | Required in **P1 Tasks 3, 4 & 5** (`CameraSessionController` + `CaptureCoordinator` + `CameraScreen`) so shutter feedback (`CAPTURING_EXPOSURE`) does not freeze preview (`STREAMING`) while saving occurs asynchronously. |
| **`C-05`** | `CameraCapabilities`: Missing Focus Distance (`minFocusDistance`), EV Step, and Zoom Ratio Bounds | **P1 Implementation Requirement** | **P1 Vertical Slice** | Required in **P1 Tasks 2 & 8** (`Camera2CapabilityProbe` + `CameraScreen`) to gate tap-to-focus on fixed-focus front cameras (`minFocusDistance == 0.0f`), bind the EV slider, and populate dynamic lens pills. |
| **`C-06`** | `RecordingResult`: Typed Error Reasons for Interrupted Video | **Later Enhancement** | **MVP Milestone** (Video Spine) | Not needed in P1 (photo-only vertical slice). Required when implementing `VideoRecordingCoordinator` in MVP. |
| **`C-07`** | `MediaRepository`: API 23–28 Private Fallback Warning & EXIF Sanitization | **P1 Implementation Requirement** | **P1 Vertical Slice** | Required in **P1 Task 6** (`AndroidMediaRepository`) for API 23–28 private storage fallback tracking and zero-PII EXIF validation. |
| **`C-08`** | `MainActivity`: Orientation Lock Removal & Display Rotation Contract | **P1 Implementation Requirement** | **P1 Vertical Slice** | Required in **P1 Tasks 4, 5 & 8** (`AndroidManifest.xml`, `CameraSessionController`, `CaptureCoordinator`) for `targetSdk 37` compliance and rotation-safe JPEG orientation. |

---

## 2. P1 Implementation Requirements (`C-04`, `C-05`, `C-07`, `C-08`)

The following four findings do **not** block P0 integration (`integration/p0`), but should be incorporated at the start of P1 implementation so that the P1 vertical slice (`Capability Probe -> Preview -> Photo Capture -> Media Save -> Diagnostics`) satisfies all UX and QA acceptance criteria.

---

### Finding `C-04` — `CameraSessionState`: Preview Lifecycle vs. Background Capture/Save Separation
- **Triage Classification:** **P1 Implementation Requirement** (P1 Tasks 3, 4, 5)
- **File Reference:** [`CameraSessionContract.kt`](file:///d:/precision-cam-antigravity/core/contracts/src/main/kotlin/com/chronic/precisioncam/core/contracts/CameraSessionContract.kt#L29-L41)
- **Current Contract:**
  ```kotlin
  enum class CameraSessionState {
      IDLE, OPENING, CONFIGURING, STREAMING, CAPTURING, SAVING, RECORDING, CLOSING, ERROR,
  }
  ```
- **Architectural & UX Observation:**
  1. In [`EXECUTION_ROADMAP.md`](file:///d:/precision-cam-antigravity/docs/roadmap/EXECUTION_ROADMAP.md#L76-L81) (Task 6), media save must run off the UI thread while keeping preview responsive. If the single `CameraSessionController.state` transitions from `STREAMING -> SAVING`, a user taking a second photo while the first is being written to MediaStore would see the session state as `SAVING` rather than `STREAMING`.
  2. Furthermore, the UI needs to know the exact moment **sensor exposure completes** (`onCaptureCompleted` / shutter blackout end) versus when **background media persistence completes** (`SaveResult.Saved`).
- **Recommendation for Codex in P1:**
  - Keep `CameraSessionState` strictly focused on the **CameraDevice / CaptureSession pipeline** (`IDLE`, `OPENING`, `CONFIGURING`, `STREAMING`, `CAPTURING_EXPOSURE`, `RECORDING`, `CLOSING`, `ERROR`).
  - Move `SAVING` / in-flight capture queue tracking to `CaptureCoordinator` (e.g., `inFlightSaveCount: Int` or `CapturePipelineStatus`) so the preview remains `STREAMING` and ready for rapid sequential shots while background I/O completes.

---

### Finding `C-05` — `CameraCapabilities`: Focus Capability (`minFocusDistance`), EV Compensation Range, and Zoom Ratio Bounds
- **Triage Classification:** **P1 Implementation Requirement** (P1 Tasks 2 & 8)
- **File Reference:** [`CameraCapabilities.kt`](file:///d:/precision-cam-antigravity/core/contracts/src/main/kotlin/com/chronic/precisioncam/core/contracts/CameraCapabilities.kt#L68-L83)
- **Current Contract:**
  `CameraCapabilities` captures `hardwareLevel`, `availableAfModes`, `availableAeModes`, `availableAwbModes`, `outputSizes`, and `frameDurationRanges`, plus `manualSensorSupport` (`Support` enum).
- **Architectural & UX Observation:**
  To drive the P1 Viewfinder (`Tap-to-Focus + EV Bias Slider + Lens Selector`) and P2/1.0 Pro controls without querying Android's `CameraCharacteristics` directly from the UI layer:
  1. **Fixed-Focus Detection (`AT-LENS-02`):** Front cameras and some ultrawide lenses have `LENS_INFO_MINIMUM_FOCUS_DISTANCE == 0.0f` (fixed focus). Even if `availableAfModes` contains `AF_MODE_AUTO` or `OFF`, tap-to-focus regions (`CONTROL_AF_REGIONS`) are ignored on fixed-focus lenses (`minFocusDistance == 0.0f`).
  2. **EV Compensation Range & Step (`AT-3A-01`):** The UI needs `aeCompensationRange: IntRange` and `aeCompensationStep: Float` (from `CONTROL_AE_COMPENSATION_RANGE` and `CONTROL_AE_COMPENSATION_STEP`) to map the `±2.0 EV` slider to integer index steps.
  3. **Zoom Ratio Range:** The UI needs `minZoomRatio: Float` and `maxZoomRatio: Float` (from `CONTROL_ZOOM_RATIO_RANGE` on API 30+ or `SCALER_AVAILABLE_MAX_DIGITAL_ZOOM` on API 23–29).
  4. **Capability Independence (`QA-05`):** Per `QA-05`, the UI and capability probe must never infer `minFocusDistance > 0f`, EV range, or manual ranges from `HardwareLevel.FULL` or `LEVEL_3`; each parameter must be explicitly probed per `cameraId`.
- **Recommendation for Codex in P1:**
  Add lightweight value fields to `CameraCapabilities` during P1 Task 2 (`Camera2CapabilityProbe`):
  ```kotlin
  val minFocusDistanceDiopters: Float = 0.0f, // 0.0f == fixed focus
  val maxAfRegions: Int = 0,
  val maxAeRegions: Int = 0,
  val aeCompensationStepEv: Float = 0.0f,
  val aeCompensationMinSteps: Int = 0,
  val aeCompensationMaxSteps: Int = 0,
  val minZoomRatio: Float = 1.0f,
  val maxZoomRatio: Float = 1.0f,
  ```

---

### Finding `C-07` — `MediaRepository`: API 23–28 Private Fallback Warning & EXIF Sanitization
- **Triage Classification:** **P1 Implementation Requirement** (P1 Task 6)
- **File Reference:** [`MediaAndDiagnosticsContracts.kt`](file:///d:/precision-cam-antigravity/core/contracts/src/main/kotlin/com/chronic/precisioncam/core/contracts/MediaAndDiagnosticsContracts.kt#L28-L35)
- **Current Contract:**
  ```kotlin
  enum class StorageStrategy {
      SCOPED_MEDIASTORE,
      LEGACY_SHARED_MEDIASTORE,
      APP_PRIVATE_FALLBACK,
  }
  ```
- **Architectural & UX Observation:**
  1. When `StorageStrategy.APP_PRIVATE_FALLBACK` is used on API 23–28 (because the user denied `WRITE_EXTERNAL_STORAGE`), files are written into `Context.getExternalFilesDir(Environment.DIRECTORY_DCIM)`. Standard Android warning: **Android deletes `getExternalFilesDir()` contents when the user uninstalls the app.** The UX spec (`UX_FOUNDATION.md` §5.2) requires a persistent warning banner and an "Export to Shared Storage" action whenever private fallback files exist.
  2. In `AT-PRIV-01`, QA verifies that hardware HALs do not inject silent GPS tags or serial numbers into JPEG EXIF headers before `MediaRepository` writes them to disk.
- **Recommendation for Codex in P1:**
  - Add `val unexportedPrivateMediaCount: Int = 0` to `DiagnosticSnapshot` (or expose a query on `MediaRepository`) so the UI can display the non-intrusive export reminder badge.
  - Ensure `MediaRepository`'s save pipeline strips or overwrites `TAG_GPS_*` in `ExifInterface` whenever `CaptureRequestSpec.includeLocation == false`.

---

### Finding `C-08` — `MainActivity`: Orientation Lock Removal & Display Rotation Contract
- **Triage Classification:** **P1 Implementation Requirement** (P1 Tasks 4, 5, 8)
- **File Reference:** [`app/src/main/AndroidManifest.xml`](file:///d:/precision-cam-antigravity/app/src/main/AndroidManifest.xml) & [`CameraSessionContract.kt`](file:///d:/precision-cam-antigravity/core/contracts/src/main/kotlin/com/chronic/precisioncam/core/contracts/CameraSessionContract.kt#L43-L52)
- **Architectural & UX Observation:**
  With `targetSdk = 37` (Android 16/17), Android ignores `android:screenOrientation="portrait"` on large screens, foldables, and multi-window modes. Furthermore, camera apps ideally handle device rotation via `SensorEventListener` (for icon rotation and EXIF orientation calculation) + `DisplayManager.DisplayListener` (for `SurfaceView` / `TextureView` transform matrix updates) without destroying and recreating the `CameraCaptureSession` on every 90° tilt.
- **Recommendation for Codex in P1:**
  - In `PreviewSurfaceSpec`, include `val displayRotationDegrees: Int = 0` (`0`, `90`, `180`, `270`).
  - Add `fun updateDisplayRotation(displayRotationDegrees: Int, sensorOrientationDegrees: Int)` to `CameraSessionController` so P1 Task 4/5 can update the preview matrix and JPEG rotation dynamically (`AT-ROT-01` & `AT-ROT-02`).

---

## 3. Later Enhancements (`C-01`, `C-02`, `C-03`, `C-06`)

The following four findings apply to features scheduled for **MVP** (Video Recording) or **1.0 Candidate** (Multi-Frame Computational Photography, RAW+JPEG, and 3-stream sessions). They are documented here so the contracts evolve cleanly after P1.

---

### Finding `C-01` — `ProcessingPolicy`: `MODERATE` Thermal Scaling & Granular `FallbackReason`
- **Triage Classification:** **Later Enhancement (1.0 Candidate — Multi-Frame Engine)**
- **File Reference:** [`ProcessingContracts.kt`](file:///d:/precision-cam-antigravity/core/contracts/src/main/kotlin/com/chronic/precisioncam/core/contracts/ProcessingContracts.kt#L56-L108)
- **Observation:**
  1. `ProcessingPolicy.resolve()` currently returns `FallbackReason.BUDGET_LIMIT` for three distinct conditions:
     - `input.apiLevel < 26`
     - `input.availableMemoryMb < minimumMemoryForMultiFrameMb`
     - `input.thermalState >= ThermalState.SEVERE`
     In the UI (`UX_FOUNDATION.md` §4.5) and Diagnostics (`AT-PERF-02`), the user needs to distinguish **Thermal Fallback** (`[⚡ -> Nat]`) from **Memory Budget Fallback** (`[RAM -> Nat]`) and **Legacy API Fallback**.
  2. Additionally, [`IMAGE_PIPELINE.md`](file:///d:/precision-cam-antigravity/docs/architecture/IMAGE_PIPELINE.md#L64-L70) states: *"At `MODERATE` thermal status: reduce burst depth and disable non-essential heavy stages."* Currently, `ProcessingPolicy.resolve()` only checks `input.thermalState >= ThermalState.SEVERE` and treats `MODERATE` identically to `NORMAL`.
  3. Per `QA-02`, `ThermalState` in `ProcessingInput` must strictly reflect OS `PowerManager.getCurrentThermalStatus()` (API 29+), never a hardcoded battery temperature threshold.
- **Recommendation for 1.0 Candidate:**
  - Split `FallbackReason.BUDGET_LIMIT` into `THERMAL_THROTTLE`, `MEMORY_PRESSURE`, and `API_LEVEL_LIMIT` (or add a secondary detail field).
  - When `input.thermalState == ThermalState.MODERATE`, scale `targetFrameCount` by `(candidate.frameCount * 2 / 3).coerceAtLeast(2)` so `MODERATE` thermal status reduces burst depth before `SEVERE` forces single-frame `BASELINE_JPEG`.

---

### Finding `C-02` — `ProcessingPolicy`: `PRECISION_ADAPTIVE` vs. `MAXIMUM_QUALITY` Burst Differentiation
- **Triage Classification:** **Later Enhancement (1.0 Candidate — Multi-Frame Engine)**
- **File Reference:** [`ProcessingContracts.kt`](file:///d:/precision-cam-antigravity/core/contracts/src/main/kotlin/com/chronic/precisioncam/core/contracts/ProcessingContracts.kt#L92-L107)
- **Observation:**
  In `ProcessingPolicy.resolve()`, both `PRECISION_ADAPTIVE` and `MAXIMUM_QUALITY` select from the exact same `input.candidates: List<BurstCandidate>` using `filter { it.maxCaptureLatencyMs <= budgetMs }.maxByOrNull { it.frameCount }`. If a caller passes a single candidate list, `PRECISION_ADAPTIVE` and `MAXIMUM_QUALITY` can resolve to the exact same `targetFrameCount` unless `candidates` is pre-filtered by the caller.
- **Recommendation for 1.0 Candidate:**
  - Either attach `val minimumProfile: ProcessingProfile = ProcessingProfile.PRECISION_ADAPTIVE` to `BurstCandidate`, or cap `PRECISION_ADAPTIVE` at a standard ZSL burst depth (e.g., `maxFrames = 5`) while allowing `MAXIMUM_QUALITY` to select deeper bursts (`up to 9–12 frames`).
  - Note: In P1 and MVP, only `Natural` (`BASELINE_JPEG`) is active in the capture pipeline; `Precision Adaptive` and `Maximum Quality` are gated behind the Three-State Gating Contract (`MODE_SPECIFICATIONS.md` §1.3).

---

### Finding `C-03` — `CameraCapabilities`: Session-Combination Verification (`Support.VERIFIED`)
- **Triage Classification:** **Later Enhancement (1.0 Candidate — RAW+JPEG & Multi-Stream)**
- **File Reference:** [`CameraCapabilities.kt`](file:///d:/precision-cam-antigravity/core/contracts/src/main/kotlin/com/chronic/precisioncam/core/contracts/CameraCapabilities.kt#L68-L87)
- **Observation:**
  In `CameraCapabilities.isReadyForPhotoCapture()`, readiness is currently checked via:
  ```kotlin
  fun isReadyForPhotoCapture(): Boolean =
      outputSizes.any { it.format == OutputFormat.JPEG } && availableAeModes.isNotEmpty()
  ```
  However, [`CAPABILITY_MATRIX.md`](file:///d:/precision-cam-antigravity/docs/architecture/CAPABILITY_MATRIX.md#L15-L21) establishes a core architectural rule (reinforced by `QA-05`):
  > *"Static characteristic presence does not guarantee session configuration success... Features remain `SUPPORTED_UNVERIFIED` until a real session configuration succeeds."*
  Furthermore, `SessionCombination` currently models `previewFormat`, `primaryCaptureFormat`, and `analysisFormat`, which covers 3-stream (`Preview + Capture + Analysis`), but does not explicitly model **Simultaneous `Preview + RAW_SENSOR + JPEG`** where two capture surfaces exist alongside preview.
- **Recommendation for 1.0 Candidate:**
  - Replace `analysisFormat: OutputFormat?` in `SessionCombination` with `secondaryFormats: Set<OutputFormat> = emptySet()` (supporting both `YUV_420_888` analysis and simultaneous `JPEG` + `RAW_SENSOR`).
  - Add a helper method on `CameraCapabilities`:
    ```kotlin
    fun isSessionVerified(primaryCapture: OutputFormat, secondary: Set<OutputFormat> = emptySet()): Boolean
    ```

---

### Finding `C-06` — `RecordingResult`: Typed Error Reasons for Interrupted Video
- **Triage Classification:** **Later Enhancement (MVP Milestone — Video Spine)**
- **File Reference:** [`MediaAndDiagnosticsContracts.kt`](file:///d:/precision-cam-antigravity/core/contracts/src/main/kotlin/com/chronic/precisioncam/core/contracts/MediaAndDiagnosticsContracts.kt#L46-L56)
- **Observation:**
  `RecordingResult.Failed(val reason: String)` uses an untyped `String`, and `RecordingResult.Saved` does not indicate whether the recording was stopped normally by the user or finalized early due to **Out-Of-Space (`ENOSPC`)**, **Thermal Shutdown (`THERMAL_CRITICAL`)**, or **Audio Focus/Session Preemption**.
  In `ACCEPTANCE_TESTS.md` (`AT-VID-03`), an interrupted recording that successfully finalizes its MP4 moov atom is a `Saved` file with a stop reason (`OUT_OF_STORAGE`, `THERMAL_LIMIT`, `USER_STOP`).
- **Recommendation for MVP Video:**
  Add `val stopReason: RecordingStopReason = RecordingStopReason.USER_STOP` to `RecordingResult.Saved`, and a typed `RecordingFailureCode` enum to `RecordingResult.Failed`.

---

## 4. Cross-Document Consistency Verification (`QA-01` – `QA-06`)

All P0 UX, Mode, and QA documents on `p0/antigravity-ux-qa` have been audited and updated to v1.1 to ensure 100% alignment with Codex's P0 contracts and QA standards:

1. **`QA-01` (Thermal Test Safety):** Read-only baseline telemetry in [`DEVICE_TEST_MATRIX.md`](file:///d:/precision-cam-antigravity/docs/qa/DEVICE_TEST_MATRIX.md#L101-L162) and [`IMAGE_QUALITY_PROTOCOL.md`](file:///d:/precision-cam-antigravity/docs/qa/IMAGE_QUALITY_PROTOCOL.md#L170-L185) uses strictly non-mutating `adb shell dumpsys` commands. Controlled thermal fault injection (`cmd thermalservice override-status`) is isolated to [`DEVICE_TEST_MATRIX.md` §3.4](file:///d:/precision-cam-antigravity/docs/qa/DEVICE_TEST_MATRIX.md#L165-L215) and `AT-PERF-02` with a mandatory `try / finally { cmd thermalservice reset }` guard.
2. **`QA-02` (Thermal Measurements):** Android OS `ThermalState` (`PowerManager.getCurrentThermalStatus()`) and physical battery/skin temperatures (`°C`) are recorded as independent columns and never equated across `ACCEPTANCE_TESTS.md`, `DEVICE_TEST_MATRIX.md`, and `IMAGE_QUALITY_PROTOCOL.md`.
3. **`QA-03` (Memory Measurement):** All memory tables in `DEVICE_TEST_MATRIX.md`, `IMAGE_QUALITY_PROTOCOL.md`, and `ACCEPTANCE_TESTS.md` (`AT-PERF-01`) report `Java Heap PSS`, `Native Heap PSS`, `Graphics PSS`, and `TOTAL PSS` as separate non-summed columns alongside `activeFrameLeaseCount`.
4. **`QA-04` (Device Matrix Consistency):** [`DEVICE_TEST_MATRIX.md`](file:///d:/precision-cam-antigravity/docs/qa/DEVICE_TEST_MATRIX.md#L17-L78) reconciles all cohort counts (`11 total cohorts = 5 Emulator + 6 Physical`) and explicitly specifies **Mandatory vs. Optional** status for **P1**, **MVP**, and **1.0 Candidate** gates.
5. **`QA-05` (Capability Independence):** [`MODE_SPECIFICATIONS.md`](file:///d:/precision-cam-antigravity/docs/modes/MODE_SPECIFICATIONS.md#L56-L65) and [`DESIGN_SYSTEM.md`](file:///d:/precision-cam-antigravity/docs/ux/DESIGN_SYSTEM.md#L276-L315) prohibit assuming features from `HardwareLevel.FULL`/`LEVEL_3` or assuming lack of features from `LIMITED`/`LEGACY`; every feature requires per-lens characteristic probing and per-session `Support.VERIFIED` validation.
6. **`QA-06` (Performance Targets):** All latency, frame-rate, and memory numbers across `MODE_SPECIFICATIONS.md`, `ACCEPTANCE_TESTS.md`, and `IMAGE_QUALITY_PROTOCOL.md` are explicitly labeled as **proposed engineering targets pending physical device benchmarking**, with no unverified latency promises for Night, Maximum Quality, or High Resolution modes.

---

## 5. Summary of Integration Readiness

- **Files Modified by Antigravity:** Strictly limited to `docs/ux/`, `docs/modes/`, and `docs/qa/`. Zero modifications to Kotlin source, Gradle scripts, or Codex-owned docs.
- **Merge Recommendation:** `p0/codex-foundation` and `p0/antigravity-ux-qa` have zero file path overlap and can be merged cleanly into `integration/p0` via fast-forward / ort merge without conflict.
