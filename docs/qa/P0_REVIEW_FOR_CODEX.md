# Precision Cam — Antigravity P0 Architectural Review & Handoff for Codex

- **Document ID:** `PCAM-QA-REVIEW-008`
- **Version:** `1.1 (P0 Final Review)`
- **Date:** `2026-10-19`
- **Branch:** `p0/antigravity-ux-qa`
- **Reviewer:** Antigravity (UX, Camera Modes, and Quality Assurance Lead)
- **Recipient:** Codex (Technical Lead)
- **Reviewed Baseline:** `p0/codex-foundation` (Initial contract SHA `92ec8a7ef7adbe8e933ef9a08cafdcaa318b5985`, Validated source SHA `ec0c6c12b14050ba1aa03b0a893cf767bd27aae6`, Baseline Head SHA `a4398cb479e50999eae0c5d3557c7dff0c1c8e1b`, and read-only inspection of latest hardened P0 commits `10c25c547ad12af4d58a5ade53c0cf65e8d6276a` and `9158765ca87483b73d00fbd86a2348d8f35e7bec`)
- **Ownership Policy:** No Codex-owned files (`app/`, `core/`, `docs/architecture/`, `docs/product/`, `docs/roadmap/`, `docs/coordination/`, `README.md`, or Gradle files) were modified by Antigravity.

---

## 1. Executive Summary & Milestone Triage (`C-01` – `C-08`)

Codex's P0 foundation (`a4398cb479e50999eae0c5d3557c7dff0c1c8e1b` through `9158765ca87483b73d00fbd86a2348d8f35e7bec`) is disciplined, truthful, and well-structured:
- **Strengths Verified:**
  - The pure JVM `:core:contracts` module (`com.precisioncam.core.*`) cleanly enforces per-camera capability independence (`front camera cannot borrow rear evidence`), hardware-level skepticism (`hardware level never invents a stream or raw feature`), strict RAW verification (`raw never silently becomes jpeg`), and video recording isolation (`recording refuses still rebind`).
  - [`AndroidManifest.xml`](file:///d:/precision-cam-antigravity/app/src/main/AndroidManifest.xml) and `data_extraction_rules.xml` (`ec0c6c1`) properly exclude all storage domains from cloud backup and device-to-device transfer, and request zero permissions in the P0 foundation shell.
  - `RESEARCH.md` and `ADR 0001–0005` verify actual dependency artifacts (`CameraX 1.6.2` avoiding the November 2026 `<=1.5` Extensions cutoff, `AGP 9.3.1`, `Kotlin 2.4.21`, `Compose BOM 2026.09.00`).

### 1.1 Triage of Findings `C-01` through `C-08` (Plus Read-Only Follow-Ups `C-09` & `C-10`)

Per Objective 5 of the P0 Final Review, all findings in this document are explicitly classified into three categories:
1. **P0 Contract Blockers:** Issues that must be resolved in `:core:contracts` before P0 contract sign-off or `integration/p0` merge.
2. **P1 Implementation Requirements:** Runtime adapter behaviors, UI state bindings, or capability probe fields required during **Phase P1 (`Vertical Slice — Camera Spine`)**.
3. **Later Enhancements:** Contract or runtime capabilities required only for **MVP (Video Recording)** or **1.0 Candidate (Multi-Frame Computational Photography, Pro Controls, RAW+JPEG)**.

> [!NOTE]
> **Read-Only Inspection of Latest `p0/codex-foundation` Commits (`10c25c5` & `9158765`):**
> During this final review, Antigravity inspected Codex's latest commits on `p0/codex-foundation` read-only (`10c25c547ad12af4d58a5ade53c0cf65e8d6276a` — `CameraState.kt`, `Controls.kt`, `RecipeQualification.kt`, `WorkloadBudget.kt`, `PhotoPolicy.kt`, `Capabilities.kt`, `RecordingSession.kt`, `MediaOutcome.kt`). Codex's contract hardening in `10c25c5` directly resolves the pure-contract portions of **`C-01` through `C-07`** right in P0! Section 3 below documents how each is resolved in `10c25c5` and notes two minor follow-up observations (`C-09` and `C-10`) for P1/1.0.

| Finding | Title | Severity | Milestone Classification | Status on `p0/codex-foundation` (`10c25c5`) |
| :--- | :--- | :--- | :--- | :--- |
| **`C-01`** | `WorkloadBudget` & `PhotoPolicy`: Granular `FallbackReason` & `MODERATE` Thermal Qualification | `HIGH` | **P0 Contract Blocker** (Contract Enum) / **Later Enhancement** (1.0 Multi-Frame Runtime) | **Resolved in `10c25c5`** (`WorkloadBudget.kt` + `PhotoPolicy.kt` split `FallbackReason` into `MEMORY_LIMIT`, `TIME_LIMIT`, `FRAME_LIMIT`, `THERMAL_UNKNOWN`, `THERMAL_UNQUALIFIED`, `THERMAL_THROTTLED`). |
| **`C-02`** | `PhotoPolicy.select()`: `PRECISION_ADAPTIVE` vs. `MAXIMUM_QUALITY` Recipe Differentiation | `HIGH` | **P0 Contract Blocker** (Anti-Placebo Contract Guard) / **Later Enhancement** (1.0 Multi-Frame Recipes) | **Resolved in `10c25c5`** (`RecipeSpec.sameExecutionAs()` + `FallbackReason.PROFILE_RECIPE_IDENTICAL`). |
| **`C-03`** | `SessionCombination`: Support Verified Multi-Stream Configurations Beyond 2-Stream Still | `HIGH` | **P0 Contract Blocker** (Session Verification Model) / **Later Enhancement** (1.0 3-Stream Binding) | **Resolved in `10c25c5`** (`SessionConfiguration` + `CameraCapabilities.sessionFor(requested, current)`). |
| **`C-04`** | `CameraState`: Separate `PreviewLifecycle` from In-Flight `PhotoState`/`VideoState` & Add `ExposureCompleted` | `MEDIUM` | **P0 Contract Blocker** (State Machine Contract) / **P1 Implementation Requirement** (P1 Tasks 3–5 Adapter) | **Contract resolved in `10c25c5`** (`CameraState.kt` separates `PreviewLifecycle`, `ExposureState`, `ProcessingState`, `MediaSavingState`, and `CameraEvent.ExposureCompleted`). Adapter emission required in P1 Tasks 3–5. |
| **`C-05`** | `CameraCapabilities`: Add `FocusCapability` (`minFocusDistance`), `ExposureCompensation`, `ZoomCapability`, and `PhysicalLensRoute` | `MEDIUM` | **P0 Contract Blocker** (Control Descriptors) / **P1 Implementation Requirement** (P1 Task 2 Probe & Task 7 UI) | **Contract resolved in `10c25c5`** (`Controls.kt` introduces `VerifiedControl<T>`, `FocusCapability`, `ExposureCompensation`, `ZoomCapability`, `ManualExposure`, `PhysicalLensRoute`). Probe & UI binding required in P1 Tasks 2 & 7. |
| **`C-06`** | `RecordingResult.Failed`: Typed `RecordingError` & Preserved Partial Output | `MEDIUM` | **P0 Contract Blocker** (Video Result Contract) / **Later Enhancement** (MVP Video Coordinator) | **Contract resolved in `10c25c5`** (`RecordingSession.kt` adds `RecordingError` enum and `MediaOutput.Published` / `Recoverable`). Runtime coordinator required in MVP Video. |
| **`C-07`** | Privacy & Storage: API 23–28 `unexportedPrivateMediaCount` & HAL EXIF MakerNote Sanitization | `MEDIUM` | **P1 Implementation Requirement** (P1 Task 6 Media Repository & EXIF Sanitizer) | **Contract resolved in `10c25c5`** (`MediaOutcome.kt` adds `PrivateMediaInventory.unexportedPrivateMediaCount` and `RecoverableMedia.atRiskOnUninstall`). EXIF sanitization remains a **P1 Task 6 implementation requirement**. |
| **`C-08`** | `targetSdk 37` Large-Screen Orientation & Display Rotation Continuity | `LOW` | **P1 Implementation Requirement** (P1 Tasks 4 & 5 Viewfinder & Capture Rotation) | **Open for P1 Tasks 4 & 5** (Runtime `DisplayListener` + `ImageCapture.targetRotation` coordination). |
| **`C-09`** *(New)* | `CameraReducer`: Sequential Shot Admission While Previous Shot is in `MediaSavingState.WRITING` | `LOW` | **Later Enhancement** (P1 Task 9 / MVP Rapid Shot-to-Shot Cadence) | New review observation on `10c25c5` `CameraState.kt` (see §3.1). |
| **`C-10`** *(New)* | `PhotoPolicy.select()`: Explicit Fallback Reason When Non-Natural Profile is Requested with `StillOutput.RAW_DNG` | `LOW` | **Later Enhancement** (1.0 Candidate RAW/DNG Mode) | New review observation on `10c25c5` `PhotoPolicy.kt` (see §3.2). |

---

## 2. Detailed Review of Findings `C-01` through `C-08`

### Finding `C-01` (`HIGH`) — `WorkloadBudget.permitsBurst()` Conflates Thermal Warmth, Legacy APIs, and Memory Limits Into a Single `BUDGET_LIMIT` & Blocks `MODERATE` Thermal
- **Milestone Classification:**
  - **Contract Type Definition:** P0 Contract Blocker (resolved in Codex's latest working tree).
  - **Runtime Thermal Governor & Multi-Frame Scaling:** Later Enhancement (1.0 Candidate Multi-Frame Engine; in P1, only `BASELINE_JPEG` single-frame capture executes).
- **Baseline Evidence (`a4398cb`):**
  - [`core/contracts/src/main/kotlin/com/precisioncam/core/performance/WorkloadBudget.kt`](file:///d:/precision-cam-antigravity/core/contracts/src/main/kotlin/com/precisioncam/core/performance/WorkloadBudget.kt#L19-L24):
    ```kotlin
    fun permitsBurst(frames: Int, peakBytesPerFrame: Long, estimatedMillis: Long): Boolean =
        frames >= 2 && frames <= maxPhotoFrames && peakBytesPerFrame > 0 &&
            estimatedMillis > 0 && estimatedMillis <= maxProcessingMillis &&
            peakBytesPerFrame <= processingMemoryBytes / frames &&
            thermalState == ThermalState.NOMINAL && !recordingActive
    ```
  - [`core/contracts/src/main/kotlin/com/precisioncam/core/camera/PhotoPolicy.kt`](file:///d:/precision-cam-antigravity/core/contracts/src/main/kotlin/com/precisioncam/core/camera/PhotoPolicy.kt#L14): Returns `FallbackReason.BUDGET_LIMIT` for all `permitsBurst() == false` cases.
- **Problem:**
  1. **UX Truthfulness Gap:** `EXPERIENCE_REQUIREMENTS.md` requires the UI to *"Show when a requested advanced profile used the baseline."* However, a single `FallbackReason.BUDGET_LIMIT` conflates (a) API 23–28 where `PowerManager` thermal status does not exist (`ThermalState.UNKNOWN`), (b) transient thermal throttling (`SEVERE`), and (c) memory/latency limits (`processingMemoryBytes` / `maxProcessingMillis`).
  2. **Overly Aggressive `MODERATE` Cutoff:** Hard-coding `thermalState == ThermalState.NOMINAL` blocks multi-frame fusion even when a light burst recipe has been physically qualified at `ThermalState.LIGHT` or `ThermalState.MODERATE`.
  3. **Alignment with `QA-02`:** `ThermalState` must strictly represent Android's reported thermal status (`PowerManager.getCurrentThermalStatus()`), never a battery/skin temperature threshold in `°C`.
- **Resolution / Action Required:**
  - Split `FallbackReason.BUDGET_LIMIT` into specific resource/thermal reasons (`MEMORY_LIMIT`, `TIME_LIMIT`, `FRAME_LIMIT`, `THERMAL_UNKNOWN`, `THERMAL_UNQUALIFIED`, `THERMAL_THROTTLED`) and allow `LIGHT`/`MODERATE` when the recipe is qualified for those states. *(Verified in Codex's latest `WorkloadBudget.kt` & `PhotoPolicy.kt` working tree.)*

---

### Finding `C-02` (`HIGH`) — `PhotoPolicy.select()` Treats `PRECISION_ADAPTIVE` and `MAXIMUM_QUALITY` Identically (Placebo Toggle Risk)
- **Milestone Classification:**
  - **Contract Anti-Placebo Guard:** P0 Contract Blocker (resolved in Codex's latest working tree).
  - **Distinct Multi-Frame Recipes:** Later Enhancement (1.0 Candidate; in P1 and MVP, `Natural` is the active default and advanced profiles transparently report baseline fallback).
- **Baseline Evidence (`a4398cb`):**
  - [`core/contracts/src/main/kotlin/com/precisioncam/core/camera/PhotoPolicy.kt`](file:///d:/precision-cam-antigravity/core/contracts/src/main/kotlin/com/precisioncam/core/camera/PhotoPolicy.kt#L60-L71): After checking `if (profile == PhotoProfile.NATURAL) return ...`, both `PRECISION_ADAPTIVE` and `MAXIMUM_QUALITY` evaluate the same `burst: BurstCandidate?` against the same `budget`.
- **Problem:**
  - The Product Constitution prohibits simulated or placebo toggles. If `MAXIMUM_QUALITY` and `PRECISION_ADAPTIVE` execute the exact same recipe parameters, frame count, and session configuration, exposing both as distinct active profiles is misleading.
- **Resolution / Action Required:**
  - Require per-profile `RecipeRegistration` entries and reject a `MAXIMUM_QUALITY` recipe with `FallbackReason.PROFILE_RECIPE_IDENTICAL` if its execution signature (`implementation`, `parametersVersion`, `inputSession`, `cost.frames`, `modelSha256`) is identical to `PRECISION_ADAPTIVE`. *(Verified in Codex's latest `RecipeQualification.kt` & `PhotoPolicy.kt` working tree.)*
  - On the UX side ([`UX_FOUNDATION.md` §4.5](file:///d:/precision-cam-antigravity/docs/ux/UX_FOUNDATION.md) and [`MODE_SPECIFICATIONS.md` §1.3](file:///d:/precision-cam-antigravity/docs/modes/MODE_SPECIFICATIONS.md)), `Natural` is the default profile in P1/MVP, and selecting an unimplemented/unqualified profile displays the explicit fallback badge (`[Nat Fallback]`).

---

### Finding `C-03` (`HIGH`) — `SessionCombination.isVerifiedStillSession()` Hard-Codes `streams.size == 2`, Rejecting Verified 3-Stream Sessions (`Preview + Capture + Analysis` or `RAW + JPEG`)
- **Milestone Classification:**
  - **Contract Session Configuration Model:** P0 Contract Blocker (resolved in Codex's latest working tree).
  - **3-Stream Session Probing & Binding:** Later Enhancement (1.0 Candidate for `Preview + YUV_420_888 + Analysis` or `Preview + RAW_SENSOR + JPEG`; P1 only binds 2-stream `PRIVATE_PREVIEW + JPEG`).
- **Baseline Evidence (`a4398cb`):**
  - [`core/contracts/src/main/kotlin/com/precisioncam/core/device/Capabilities.kt`](file:///d:/precision-cam-antigravity/core/contracts/src/main/kotlin/com/precisioncam/core/device/Capabilities.kt#L27-L31):
    ```kotlin
    fun isVerifiedStillSession(format: OutputFormat): Boolean =
        evidence.support == Support.VERIFIED &&
            streams.size == 2 &&
            streams.any { it.format == OutputFormat.PRIVATE_PREVIEW } &&
            streams.any { it.format == format }
    ```
- **Problem:**
  - While an unverified third stream must never borrow a 2-stream verification proof (`QA-05`), hard-coding `streams.size == 2` prevented querying a 3-stream `SessionCombination` even when that exact 3-stream configuration had been independently bound and verified (`Support.VERIFIED`).
- **Resolution / Action Required:**
  - Model `SessionConfiguration(streams: Set<StreamSpec>, settings: SessionSettings)` as an immutable snapshot with exact-match verification (`SessionCombination.isVerifiedFor(requested, current)`), keeping `baselineStillSession(format, current)` for 2-stream SDR baseline capture while supporting `sessionFor(requestedConfiguration, current)` for multi-stream recipes. *(Verified in Codex's latest `Capabilities.kt` working tree.)*

---

### Finding `C-04` (`MEDIUM`) — Flat `CameraState` Enum Obscures Live Viewfinder Continuity During `SAVING` and Lacks an Exposure-Complete Signal
- **Milestone Classification:**
  - **State Machine Contract:** P0 Contract Blocker (resolved in Codex's latest working tree).
  - **Adapter Emission of `ExposureCompleted` vs. `MediaPublished`:** **P1 Implementation Requirement** (P1 Tasks 3, 4, 5).
- **Baseline Evidence (`a4398cb`):**
  - [`core/contracts/src/main/kotlin/com/precisioncam/core/camera/CaptureSession.kt`](file:///d:/precision-cam-antigravity/core/contracts/src/main/kotlin/com/precisioncam/core/camera/CaptureSession.kt#L3):
    `enum class CameraState { CLOSED, AWAITING_PERMISSION, DISCOVERING, BINDING, PREVIEWING, CAPTURING, SAVING, RECORDING, FINALIZING, SUSPENDED, ERROR }`
- **Problem:**
  1. When `CameraState` transitions from `PREVIEWING -> CAPTURING -> SAVING`, a single flat enum loses track of whether the viewfinder preview stream is still `ACTIVE`.
  2. The UI requires a distinct signal when **sensor exposure completes** (`ExposureCompleted` — ending the 80 ms shutter border pulse and allowing the user to move the device) versus when **media publication completes** (`MediaPublished` — updating the gallery thumbnail).
- **Resolution / Action Required:**
  - Decompose `CameraState` into `preview: PreviewLifecycle`, `photo: PhotoState(exposure, processing, saving)`, and `video: VideoState`, with an explicit `CameraEvent.ExposureCompleted` emitted by the camera adapter only when sensor acquisition actually finishes. *(Contract verified in Codex's latest `CameraState.kt`; adapter implementation required in P1 Tasks 3–5.)*

---

### Finding `C-05` (`MEDIUM`) — `CameraCapabilities` Needs Zoom Bounds, EV Compensation Step/Range, Minimum Focus Distance, and Physical Focal Lengths for P1/MVP Controls
- **Milestone Classification:**
  - **Control Capability Value Objects:** P0 Contract Blocker (resolved in Codex's latest working tree).
  - **Populating `ControlCapabilities` in `Camera2`/`CameraX` Probe & Binding UI:** **P1 Implementation Requirement** (P1 Tasks 2 & 7).
- **Baseline Evidence (`a4398cb`):**
  - [`core/contracts/src/main/kotlin/com/precisioncam/core/device/Capabilities.kt`](file:///d:/precision-cam-antigravity/core/contracts/src/main/kotlin/com/precisioncam/core/device/Capabilities.kt#L6-L64): `Feature` was a presence map without numeric ranges (`minFocusDistanceDiopters`, `evCompensation`, `zoomRange`, or `physicalRoutes`).
- **Problem:**
  - Fixed-focus front and ultra-wide cameras (`LENS_INFO_MINIMUM_FOCUS_DISTANCE == 0.0f`) do not support tap-to-focus AF (`AT-LENS-02`), only tap-to-meter AE. Per `QA-05`, the UI must never infer AF or EV capability from `HardwareLevel`; it needs explicit per-lens verified control descriptors (`FocusCapability`, `ExposureCompensation`, `ZoomCapability`, `ManualExposure`, `PhysicalLensRoute`).
- **Resolution / Action Required:**
  - Attach `controls: ControlCapabilities` wrapped in `VerifiedControl<T>` to `CameraCapabilities`. *(Contract verified in Codex's latest `Controls.kt`; probing and UI binding required in P1 Tasks 2 & 7.)*

---

### Finding `C-06` (`MEDIUM`) — `RecordingResult.Failed` Uses an Untyped `reason: String` Instead of a Typed Error Enum
- **Milestone Classification:**
  - **Video Result Contract:** P0 Contract Blocker (resolved in Codex's latest working tree).
  - **Video Recording Coordinator Implementation:** **Later Enhancement** (MVP Video Milestone; P1 is still-photo only).
- **Baseline Evidence (`a4398cb`):**
  - [`core/contracts/src/main/kotlin/com/precisioncam/core/video/RecordingSession.kt`](file:///d:/precision-cam-antigravity/core/contracts/src/main/kotlin/com/precisioncam/core/video/RecordingSession.kt#L16):
    `data class Failed(val reason: String, val recoverableContentUri: String? = null) : RecordingResult`
- **Problem:**
  - When video recording is interrupted by storage exhaustion (`STORAGE_FULL`), thermal critical shutdown (`THERMAL_CRITICAL`), or backgrounding (`LIFECYCLE_INTERRUPTED`), the UI needs both a typed `RecordingError` enum and an explicit `MediaOutput` (`None`, `Published`, `Recoverable`) so a finalized partial clip is never lost or misreported (`AT-VID-03`).
- **Resolution / Action Required:**
  - Use `RecordingError` and `MediaOutput` in `RecordingResult.Failed`. *(Contract verified in Codex's latest `RecordingSession.kt`; runtime implementation required in MVP Video milestone.)*

---

### Finding `C-07` (`MEDIUM`) — Privacy & Storage Nuances: API 23–28 Unexported Temp Media Warning & HAL EXIF MakerNote Sanitization
- **Milestone Classification:** **P1 Implementation Requirement** (P1 Task 6 Media Repository & Task 7 UI Banner).
- **Baseline Evidence (`a4398cb`):**
  - [`docs/architecture/SYSTEM_ARCHITECTURE.md`](file:///d:/precision-cam-antigravity/docs/architecture/SYSTEM_ARCHITECTURE.md#L128-L146): Specifies app-private fallback storage when `WRITE_EXTERNAL_STORAGE` is denied on API 23–28, and privacy-preserving metadata handling.
- **Problem:**
  1. **Uninstall Data-Loss Risk on API 23–28:** Files retained in app-private storage (`APP_PRIVATE_DURABLE` or `APP_CACHE`) are deleted by Android if the user uninstalls the app before exporting them via SAF.
  2. **OEM HAL EXIF Injection (`AT-PRIV-01`):** Some OEM hardware JPEG encoders inject device serial numbers or residual location structures into EXIF `MakerNote` or GPS tags unless explicitly sanitized during media write.
- **Resolution / Action Required:**
  - **Contract Layer:** Expose `PrivateMediaInventory` with `unexportedPrivateMediaCount` and `RecoverableMedia.atRiskOnUninstall`. *(Verified in Codex's latest `MediaOutcome.kt` working tree.)*
  - **P1 Task 6 Implementation Requirement:** In the P1 Media Repository, strip `TAG_GPS_*` whenever location tagging is disabled (default OFF) and sanitize device serial metadata before setting `IS_PENDING = 0`.

---

### Finding `C-08` (`LOW`) — `targetSdk 37` (Android 17) Large-Screen Orientation & Display Rotation Continuity
- **Milestone Classification:** **P1 Implementation Requirement** (P1 Tasks 4, 5, and 7).
- **Baseline Evidence (`a4398cb`):**
  - [`docs/architecture/ADRs/0001-android-baseline.md`](file:///d:/precision-cam-antigravity/docs/architecture/ADRs/0001-android-baseline.md#L8): `compileSdk/targetSdk 37`.
  - [`app/src/main/AndroidManifest.xml`](file:///d:/precision-cam-antigravity/app/src/main/AndroidManifest.xml#L13): `MainActivity` is unlocked (no `android:screenOrientation="portrait"`).
- **Problem:**
  - Under `targetSdk 37`, Android enforces multi-window resizability and ignores portrait orientation locks on large screens, foldables, and tablets. On standard phones, full Activity destruction/recreation on every 90° tilt can cause a 300–600 ms camera rebind blackout (`InvalidationReason.CONFIGURATION_CHANGED`) unless rotation updates are coordinated cleanly.
- **Resolution / Action Required in P1 Tasks 4 & 5:**
  - Support adaptive Compose layouts (`Compact` portrait, `Compact` landscape, `Medium` foldable tabletop/book via `FoldingFeature`, and `Expanded` tablet two-rail per [`DESIGN_SYSTEM.md` §3](file:///d:/precision-cam-antigravity/docs/ux/DESIGN_SYSTEM.md)) while updating `ImageCapture.targetRotation` and icon rotation smoothly via `DisplayListener` / `OrientationEventListener` (`AT-ROT-01`, `AT-ROT-02`).

---

## 3. Read-Only Review of Codex's Latest `p0/codex-foundation` Refinements (`C-09` & `C-10`)

Per Objective 5 (*"You may inspect the latest Codex branch read-only, but do not copy its changes into your branch. Record any new disagreement as a review finding for the Technical Lead"*), Antigravity inspected Codex's latest `core/contracts` additions on `p0/codex-foundation` and recorded two constructive, non-blocking observations for future milestones:

### Finding `C-09` (`LOW`) — `CameraReducer`: Sequential Shot Admission While Previous Capture is in `MediaSavingState.WRITING`
- **Milestone Classification:** **Later Enhancement** (P1 Task 9 / MVP Shot-to-Shot Cadence Optimization — **Not a P0 Blocker**).
- **Observed In (Read-Only):** `core/contracts/src/main/kotlin/com/precisioncam/core/camera/CameraState.kt` (`PhotoState.busy` & `CameraReducer.reduce` on `CameraEvent.Shutter`).
- **Observation:**
  - `CameraState.kt` cleanly separates `PreviewLifecycle.ACTIVE` from `PhotoState`, so the viewfinder preview stays live while a photo is being processed and written to disk.
  - Currently, `PhotoState.busy` evaluates to `true` until `saving` reaches `RECOVERABLE`, `PUBLISHED`, or `FAILED`, and `CameraEvent.Shutter` rejects a new capture while `state.photo.busy == true`.
  - For P1 single-frame baseline verification, serializing one shot through `MediaPublished` is simple, deterministic, and prevents unbounded memory growth. However, once background MediaStore writes take 150–400 ms on slower flash storage, blocking the next shutter press until `MediaPublished` will limit rapid sequential shooting (`AT-SAVE-01`).
- **Recommendation for P1 Task 9 / MVP:**
  - Keep single-flight `state.photo.busy` for initial P1 bring-up, or allow a second `Shutter` once `state.photo.exposure == ExposureState.COMPLETE` provided an in-flight save queue depth (`inFlightSaves < maxConcurrentSaves`, e.g., `2`) and `WorkloadBudget` memory headroom are satisfied.

### Finding `C-10` (`LOW`) — `PhotoPolicy.select()`: Explicit Fallback Reason When an Advanced `PhotoProfile` is Requested Alongside `StillOutput.RAW_DNG`
- **Milestone Classification:** **Later Enhancement** (1.0 Candidate RAW/DNG Mode — **Not a P0 Blocker**).
- **Observed In (Read-Only):** `core/contracts/src/main/kotlin/com/precisioncam/core/camera/PhotoPolicy.kt` (lines 49–52).
- **Observation:**
  - When `output == StillOutput.RAW_DNG`, `PhotoPolicy.select()` verifies `Feature.RAW` and `baselineStillSession(OutputFormat.RAW_SENSOR, current)` and returns:
    `PhotoDecision.Available(PhotoPipeline.BASELINE_RAW, baseline, profile)` (where `plannedProfile` defaults to `PhotoProfile.NATURAL` and `fallbackReasons` defaults to `emptySet()`).
  - If the caller passed `profile = PhotoProfile.PRECISION_ADAPTIVE` or `MAXIMUM_QUALITY` while requesting `StillOutput.RAW_DNG`, `requestedProfile != plannedProfile` (`PRECISION_ADAPTIVE != NATURAL`), but `fallbackReasons` is empty.
- **Recommendation for 1.0 Candidate:**
  - Either enforce in the UI/mode controller that `StillOutput.RAW_DNG` always requests `PhotoProfile.NATURAL` (since `BASELINE_RAW` is an unmerged sensor DNG), or include a `FallbackReason` (e.g., `RAW_BYPASSES_MULTI_FRAME`) whenever `output == StillOutput.RAW_DNG && profile != PhotoProfile.NATURAL`.

---

## 4. Summary of P0 QA & UX Alignment (`QA-01` – `QA-06`)

All eight supporting deliverables on `p0/antigravity-ux-qa` (`UX_FOUNDATION.md`, `DESIGN_SYSTEM.md`, `MODE_SPECIFICATIONS.md`, `ACCEPTANCE_TESTS.md`, `DEVICE_TEST_MATRIX.md`, `IMAGE_QUALITY_PROTOCOL.md`, `RISK_REGISTER.md`, and `P0_REVIEW_FOR_CODEX.md`) are now at **v1.1** and fully aligned with Codex's architecture and QA rules:
- **`QA-01` (Thermal Test Safety):** Read-only baseline inspection commands are strictly separated from controlled thermal override simulations (`try / finally { cmd thermalservice reset }`).
- **`QA-02` (Thermal Measurements):** Android's `ThermalState` (`PowerManager.getCurrentThermalStatus()`) and physical battery/skin temperatures (`°C`) are recorded as separate, non-equated signals.
- **`QA-03` (Memory Measurement):** Memory tables report non-overlapping `Java Heap PSS`, `Native Heap PSS`, `Graphics PSS`, and aggregate `TOTAL PSS` without double-counting, alongside `activeFrameLeaseCount`.
- **`QA-04` (Device Matrix Consistency):** All 11 cohorts (`5 Emulator + 6 Physical`) are consistently numbered and categorized into **P1 Mandatory**, **MVP Mandatory**, **1.0 Mandatory**, and **Optional** gates.
- **`QA-05` (Capability Independence):** Every mode and control requires per-lens characteristic inspection and per-session `Support.VERIFIED` validation (`EvidenceOrigin.DEVICE_OBSERVATION`), with zero assumptions from `HardwareLevel`.
- **`QA-06` (Performance Targets):** All latency, FPS, and memory thresholds are explicitly marked as **proposed targets pending physical device benchmarking**, with no unmeasured claims for Night, Maximum Quality, or High Resolution modes.
