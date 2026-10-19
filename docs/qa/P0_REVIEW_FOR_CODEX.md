# Precision Cam — Antigravity P0 Architectural Review & Handoff for Codex

- **Document ID:** `PCAM-QA-REVIEW-008`
- **Version:** `1.2 (Contract v0.2 & Integration Alignment)`
- **Date:** `2026-10-19`
- **Branch:** `p0/antigravity-ux-qa`
- **Reviewer:** Antigravity (UX, QA & Website Lead)
- **Recipient:** Codex (Technical Lead)
- **Reviewed Baseline:**
  - Historical v0.1 baseline on `p0/codex-foundation`: `a4398cb479e50999eae0c5d3557c7dff0c1c8e1b` (initial contract `92ec8a7ef7adbe8e933ef9a08cafdcaa318b5985`, validated shell `ec0c6c12b14050ba1aa03b0a893cf767bd27aae6`)
  - Hardened Contract v0.2 commits on `p0/codex-foundation` & `integration/p0`: `10c25c547ad12af4d58a5ade53c0cf65e8d6276a`, `9158765ca87483b73d00fbd86a2348d8f35e7bec`, `e58d0d791936b134dee4bf6c3f74af4ad76d6c1c` (`C-10` fix), `fc7afc8104e7feddebe59394a83e3393490fe8e9` (safety routing), `03201ddb2c21925d0980c8c531b43305384a23b2` (v0.2 docs), and staging reference `cf53586f2ecd740c9ed9481c218a6aab0b835416`
- **Ownership Policy:** No Codex-owned files (`app/`, `core/`, `.github/`, `docs/architecture/`, `docs/product/`, `docs/roadmap/`, `docs/coordination/`, `README.md`, or root Gradle files) were modified by Antigravity. All links in this document use clean repository-relative paths (`I-04`).

---

## 1. Executive Summary & Milestone Triage (`C-01` – `C-10`)

Codex's P0 foundation and Contract v0.2 hardening (`a4398cb479e50999eae0c5d3557c7dff0c1c8e1b` through `fc7afc8104e7feddebe59394a83e3393490fe8e9`) provide a deterministic, well-tested pure-JVM contract layer (**98 unit tests across 6 test classes**, up from the historical 16-test v0.1 baseline):
- **Strengths Verified:**
  - The pure JVM `:core:contracts` module (`com.precisioncam.core.*`) enforces per-camera capability independence, `SessionGeneration` process-nonce & invalidation scoping, `EvidenceOrigin.DEVICE_OBSERVATION` proof verification, hardware-level skepticism (`HardwareLevel` never invents a stream, control, or `Feature.RAW`), strict RAW verification (`RAW` never silently becomes `JPEG` and reports `FallbackReason.RAW_BYPASSES_PROCESSING` when paired with non-natural profiles), orthogonal `CameraReducer` state transitions, and video recording finalization isolation.
  - [AndroidManifest.xml](../../app/src/main/AndroidManifest.xml) and `data_extraction_rules.xml` (`ec0c6c1`) properly exclude all storage domains from cloud backup and device-to-device transfer, and request zero permissions in the P0 foundation shell.
  - [RESEARCH.md](../architecture/RESEARCH.md) and `ADR 0001–0007` verify actual dependency artifacts (`CameraX 1.6.2` avoiding the November 2026 `<=1.5` Extensions cutoff, `AGP 9.3.1`, `Kotlin 2.4.21`, `Compose BOM 2026.09.00`, and checksum-pinned CI verification).

### 1.1 Triage & Current Resolution Status of Findings `C-01` through `C-10`

All ten review findings (`C-01` through `C-10`) are classified below across **P0 Contract Resolution** (all pure-contract items resolved in Contract v0.2), **P1 Implementation Requirements** (runtime adapter/probe/media work deferred to P1), and **Later Enhancements** (MVP Video / 1.0 Multi-Frame & rapid shot queueing):

| Finding | Title | Severity | Milestone Classification | Resolution Status in Contract v0.2 (`fc7afc8` / `integration/p0`) |
| :--- | :--- | :--- | :--- | :--- |
| **`C-01`** | `WorkloadBudget` & `PhotoPolicy`: Granular `FallbackReason` & Qualified `LIGHT`/`MODERATE` Thermal Policy | `HIGH` | **P0 Contract** (Resolved) / **Later Enhancement** (1.0 Multi-Frame Runtime) | **Contract Resolved (`10c25c5`):** `WorkloadBudget.assess(cost, measuredThermalStates)` and `PhotoPolicy.select()` report distinct `MEMORY_LIMIT`, `TIME_LIMIT`, `FRAME_LIMIT`, `THERMAL_UNKNOWN`, `THERMAL_UNQUALIFIED`, and `THERMAL_THROTTLED` reasons. Runtime thermal governor deferred to P1/1.0. |
| **`C-02`** | `PhotoPolicy.select()`: `PRECISION_ADAPTIVE` vs. `MAXIMUM_QUALITY` Recipe Differentiation | `HIGH` | **P0 Contract** (Resolved) / **Later Enhancement** (1.0 Multi-Frame Recipes) | **Contract Resolved (`10c25c5`):** `RecipeSpec.sameExecutionAs()` and `FallbackReason.PROFILE_RECIPE_IDENTICAL` prevent renaming the same execution workload across profiles. |
| **`C-03`** | `SessionCombination`: Support Verified Multi-Stream Configurations Beyond 2-Stream Still | `HIGH` | **P0 Contract** (Resolved) / **Later Enhancement** (1.0 3-Stream Binding) | **Contract Resolved (`10c25c5`):** `SessionConfiguration(streams, settings)` and `CameraCapabilities.sessionFor(requested, current)` support exact verified 2-stream and 3-stream configurations while keeping `baselineStillSession(format, current)` strictly 2-stream SDR. |
| **`C-04`** | `CameraState`: Separate `PreviewLifecycle` from In-Flight `PhotoState`/`VideoState` & Add `ExposureCompleted` | `MEDIUM` | **P0 Contract** (Resolved) / **P1 Implementation Requirement** (P1 Tasks 3–5 Adapter) | **Contract Resolved (`10c25c5` & `fc7afc8`):** [CameraState.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/CameraState.kt) separates `PreviewLifecycle`, `ExposureState`, `ProcessingState`, `MediaSavingState`, and `CameraEvent.ExposureCompleted`. Adapter emission required in P1 Tasks 3–5. |
| **`C-05`** | `CameraCapabilities`: Add `FocusCapability`, `ExposureCompensation`, `ZoomCapability`, `ManualExposure`, and `PhysicalLensRoute` | `MEDIUM` | **P0 Contract** (Resolved) / **P1 Implementation Requirement** (P1 Task 2 Probe & Task 7 UI) | **Contract Resolved (`10c25c5`):** [Controls.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Controls.kt) introduces `VerifiedControl<T>`, `FocusCapability` (`FIXED` vs `VARIABLE`), `ExposureCompensation` (`EvStep`), `ZoomCapability`, `ManualExposure`, and `PhysicalLensRoute`. Probe & UI binding required in P1 Tasks 2 & 7. |
| **`C-06`** | `RecordingResult.Failed`: Typed `RecordingError` & Preserved Partial Output | `MEDIUM` | **P0 Contract** (Resolved) / **Later Enhancement** (MVP Video Coordinator) | **Contract Resolved (`10c25c5`):** [RecordingSession.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/video/RecordingSession.kt) uses typed `RecordingError` and `MediaOutput` (`None`, `Published`, `Recoverable`). Runtime coordinator required in MVP Video. |
| **`C-07`** | Privacy & Storage: API 23–28 `unexportedPrivateMediaCount`, Ordinary EXIF Preservation & Diagnostic Redaction | `MEDIUM` | **P0 Contract** (Resolved) / **P1 Implementation Requirement** (P1 Task 6 Media Repository) | **Contract Resolved (`10c25c5` & `03201dd`):** [MediaOutcome.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/media/MediaOutcome.kt) adds `PrivateMediaInventory.unexportedPrivateMediaCount` and `RecoverableMedia.atRiskOnUninstall`; [MEDIA_AND_PRIVACY_CONTRACT.md](../architecture/MEDIA_AND_PRIVACY_CONTRACT.md) defines ordinary EXIF preservation vs. allowlisted v0.2 diagnostic redaction. Runtime implementation required in P1 Task 6. |
| **`C-08`** | `targetSdk 37` Large-Screen Orientation & Display Rotation Continuity | `LOW` | **P1 Implementation Requirement** (P1 Tasks 4, 5 & 7) | **Design Guidance Recorded (`03201dd`):** `SessionGeneration.invalidate(CONFIGURATION_CHANGED)` and `DisplayListener` + `ImageCapture.targetRotation` coordination specified for P1 Tasks 4–5. |
| **`C-09`** | `CameraReducer`: Sequential Shot Admission While Previous Capture is in `MediaSavingState.WRITING` | `LOW` | **Later Enhancement** (Deferred Post-P1 Optimization, `I-06`) | **Deliberately Deferred (`I-06`):** Single in-flight operation (`PhotoState.busy`) is retained intentionally for initial P1 memory/lifecycle safety; a resource-reserved bounded queue is deferred to later work. |
| **`C-10`** | `PhotoPolicy.select()`: Explicit Fallback Reason When Non-Natural Profile is Requested with `StillOutput.RAW_DNG` | `LOW` | **P0 Contract** (Resolved in `e58d0d7`, `I-05`) | **Resolved in Merged Source (`e58d0d791936b134dee4bf6c3f74af4ad76d6c1c`):** `PhotoPolicy.select()` now returns `FallbackReason.RAW_BYPASSES_PROCESSING` (`plannedProfile = PhotoProfile.NATURAL`) with regression test coverage in `PhotoPolicyTest`. |

---

## 2. Historical Context & Contract v0.2 Resolution Details (`C-01` – `C-10`)

### Finding `C-01` (`HIGH`) — Resource & Thermal Fallback Granularity and Qualified `LIGHT`/`MODERATE` Admission
- **Historical v0.1 Context (`a4398cb`):** Historical `WorkloadBudget.permitsBurst()` returned a single `FallbackReason.BUDGET_LIMIT` for all memory, time, frame-count, and non-nominal thermal conditions.
- **Contract v0.2 Resolution ([WorkloadBudget.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/performance/WorkloadBudget.kt) & [PhotoPolicy.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/PhotoPolicy.kt)):**
  - `WorkloadBudget.assess(cost: ProcessingCost, measuredThermalStates: Set<ThermalState>): Set<ResourceLimit>` evaluates resource and thermal constraints independently without integer overflow (`fixedMemoryBytes` is subtracted before dividing by `frames`).
  - `PhotoPolicy.select()` maps these to distinct `FallbackReason` values: `MEMORY_LIMIT`, `TIME_LIMIT`, `FRAME_LIMIT`, `THERMAL_UNKNOWN` (e.g., API 23–28 where OS thermal status is unavailable — never labeled `"Device warm"`), `THERMAL_UNQUALIFIED` (`LIGHT`/`MODERATE` when absent from `RecipeQualification.measuredThermalStates`), and `THERMAL_THROTTLED` (`SEVERE`).
  - Per `I-03` ([CAPABILITY_CONTRACT.md](../architecture/CAPABILITY_CONTRACT.md)), `LIGHT` and `MODERATE` admit multi-frame recipes **only** when the exact recipe/camera/runtime qualification (`EvidenceOrigin.DEVICE_OBSERVATION`) includes that thermal state in `measuredThermalStates` and fits the current `WorkloadBudget` — never by dividing frame counts by an unmeasured constant.

### Finding `C-02` (`HIGH`) — `PRECISION_ADAPTIVE` vs. `MAXIMUM_QUALITY` Anti-Placebo Guard
- **Historical v0.1 Context (`a4398cb`):** Both profiles evaluated the same candidate in v0.1.
- **Contract v0.2 Resolution ([RecipeQualification.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/processing/RecipeQualification.kt) & [PhotoPolicy.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/PhotoPolicy.kt)):**
  - `RecipeSpec.sameExecutionAs(other)` compares `implementation`, `parametersVersion`, `inputSession`, `cost.frames`, and `modelSha256`.
  - If a `MAXIMUM_QUALITY` candidate shares the same execution signature as any registered `PRECISION_ADAPTIVE` recipe, `PhotoPolicy.select()` rejects it with `FallbackReason.PROFILE_RECIPE_IDENTICAL`.

### Finding `C-03` (`HIGH`) — Exact Multi-Stream `SessionConfiguration` Verification
- **Historical v0.1 Context (`a4398cb`):** Historical `isVerifiedStillSession` only modeled 2-stream combinations.
- **Contract v0.2 Resolution ([Capabilities.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Capabilities.kt)):**
  - `SessionConfiguration(streams: Set<StreamSpec>, settings: SessionSettings)` stores an unmodifiable snapshot of exact stream specs (`format`, `width`, `height`, `role: StreamRole`, `physicalCameraId`) and `SessionSettings`.
  - `CameraCapabilities.sessionFor(requested, current)` supports verified 3-stream (`Preview + Still + Analysis` or `Preview + RAW_SENSOR + JPEG`) configurations when exact-matched and verified for the current `SessionGeneration`, while `baselineStillSession(format, current)` remains a strict 2-stream SDR fallback route.

### Finding `C-04` (`MEDIUM`) — Orthogonal `CameraState` & `CameraReducer` Lifecycle Separation
- **Historical v0.1 Context (`a4398cb`):** Historical `CameraState` was a single flat enum where `SAVING` replaced `PREVIEWING`.
- **Contract v0.2 Resolution ([CameraState.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/CameraState.kt)):**
  - `CameraState` decomposes state into `preview: PreviewLifecycle` (`CLOSED`, `AWAITING_PERMISSION`, `DISCOVERING`, `BINDING`, `ACTIVE`, `SUSPENDED`, `ERROR`), `photo: PhotoState` (`ExposureState`, `ProcessingState`, `MediaSavingState`, `AppliedProcessing`, `CaptureOutcome`), `video: VideoState` (`RecordingState`, `RecordingError`, `RecordingResult`), and `recovery: RecoveryState`.
  - `CameraEvent.ExposureCompleted(id, processingRequired)` signals the exact completion of sensor acquisition while `preview` remains `PreviewLifecycle.ACTIVE` during background processing and saving.
  - **P1 Implementation Requirement:** In P1 Tasks 3–5, the Android camera adapter must observe actual sensor acquisition completion before emitting `ExposureCompleted`, and route adapter permission/thermal errors through `CameraReducer`.

### Finding `C-05` (`MEDIUM`) — Per-Camera Verified Control Descriptors (`ControlCapabilities`)
- **Historical v0.1 Context (`a4398cb`):** Numeric ranges for focus distance, EV step, and zoom were not yet modeled in `Capabilities.kt`.
- **Contract v0.2 Resolution ([Controls.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Controls.kt)):**
  - `ControlCapabilities` provides `VerifiedControl<ZoomCapability>`, `VerifiedControl<FocusCapability>` (`FocusType.FIXED` with `minimumFocusDistanceDiopters == 0.0` and `!supportsTapAf`, vs `FocusType.VARIABLE`), `VerifiedControl<ExposureCompensation>` (rational `EvStep`), `VerifiedControl<ManualExposure>`, and `List<VerifiedControl<PhysicalLensRoute>>`.
  - **P1 Implementation Requirement:** Populate `ControlCapabilities` in P1 Task 2 (`CapabilityProbe`) and bind UI controls via `availableFor(currentGeneration)` in P1 Task 7.

### Finding `C-06` (`MEDIUM`) — Typed `RecordingError` and Preserved Partial `MediaOutput`
- **Historical v0.1 Context (`a4398cb`):** `RecordingResult.Failed` used an untyped `reason: String`.
- **Contract v0.2 Resolution ([RecordingSession.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/video/RecordingSession.kt)):**
  - `RecordingResult.Failed(val error: RecordingError, val output: MediaOutput = MediaOutput.None)` pairs a typed `RecordingError` enum with an independent `MediaOutput` (`None`, `Published`, `Recoverable`) so interrupted clips that finalize cleanly remain accessible.

### Finding `C-07` (`MEDIUM`) — API 23–28 Private Retention Warning, Ordinary EXIF Preservation & Diagnostic Redaction
- **Contract v0.2 Resolution ([MediaOutcome.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/media/MediaOutcome.kt) & [MEDIA_AND_PRIVACY_CONTRACT.md](../architecture/MEDIA_AND_PRIVACY_CONTRACT.md)):**
  - `RecoverableMedia` uses an opaque repository token (`!token.contains('/') && !token.contains('\\')`), `RetentionLocation` (`APP_PRIVATE_DURABLE`, `APP_CACHE`, `PENDING_MEDIASTORE`), `atRiskOnUninstall`, and `PrivateMediaInventory.unexportedPrivateMediaCount`.
  - **P1 Task 6 Implementation Requirement:** Preserve useful photographic EXIF/DNG metadata on ordinary captures (removing GPS when location is off and suppressing known serial/owner identifier tags through tested parsing, **never** performing blanket `MakerNote` deletion on ordinary captures), while ensuring v0.2 diagnostic exports remain strictly allowlisted derivatives with zero EXIF blobs, `MakerNote`, `processNonce`, or image bytes.

### Finding `C-08` (`LOW`) — `targetSdk 37` Large-Screen Orientation & Display Rotation Continuity
- **P1 Implementation Requirement (P1 Tasks 4, 5 & 7):** Coordinate `DisplayListener` / `OrientationEventListener` with `ImageCapture.targetRotation` and `SessionGeneration.invalidate(CONFIGURATION_CHANGED)` so portrait/landscape rotation and foldable postures ([DESIGN_SYSTEM.md](../ux/DESIGN_SYSTEM.md) §4.3) work smoothly on Android 16/17 (`targetSdk 37`).

### Finding `C-09` (`LOW`) — Sequential Shot Serialization (`I-06`)
- **Disposition (`DEFERRED`):** `CameraReducer` intentionally keeps `PhotoState.busy == true` through `MediaSavingState.WRITING` so P1 single-flight capture has deterministic memory and lifecycle bounds. Introducing a resource-reserved multi-shot save queue is deferred to post-P1 optimization.

### Finding `C-10` (`LOW`) — `RAW_BYPASSES_PROCESSING` Fallback Transparency (`I-05`)
- **Disposition (`RESOLVED IN MERGED SOURCE` at `e58d0d791936b134dee4bf6c3f74af4ad76d6c1c`):** Requesting `PRECISION_ADAPTIVE` or `MAXIMUM_QUALITY` with `StillOutput.RAW_DNG` now returns `PhotoDecision.Available(PhotoPipeline.BASELINE_RAW, baseline, requestedProfile = profile, plannedProfile = PhotoProfile.NATURAL, fallbackReasons = setOf(FallbackReason.RAW_BYPASSES_PROCESSING))`.

---

## 3. Summary of Cross-Document Reconciliation (`I-01` – `I-07`)

All items noted in [P0_INTEGRATION_REPORT.md](../coordination/P0_INTEGRATION_REPORT.md) (`I-01` through `I-07`) have been reconciled across `docs/ux/`, `docs/modes/`, and `docs/qa/`:
- **`I-01` (Public 1.0 Mode Scope):** All 13 modes are retained in [MODE_SPECIFICATIONS.md](../modes/MODE_SPECIFICATIONS.md), [UX_FOUNDATION.md](../ux/UX_FOUNDATION.md), and [DESIGN_SYSTEM.md](../ux/DESIGN_SYSTEM.md), with the 7 unresolved public 1.0 mode slots (`Pro Video`, `Panorama`, `Time-lapse`, `Slow Motion`, `Macro`, `High Resolution`, `Document`) explicitly marked **`OWNER DECISION REQUIRED (Retained in Master Vision; Public 1.0 Release Slot TBD)`** to match [MASTER_PRODUCT_ROADMAP.md](../roadmap/MASTER_PRODUCT_ROADMAP.md).
- **`I-02` (Contract v0.2 Types & 98-Test Ledger):** [ACCEPTANCE_TESTS.md](ACCEPTANCE_TESTS.md) §2.1 records the 98-test Contract v0.2 suite while preserving the historical 16-test v0.1 ledger in §2.2; all UX, Mode, and QA examples now use `CameraReducer`, `SessionGeneration`, `PhotoDecision.fallbackReasons`, `WorkloadBudget.assess()`, and `CaptureOutcome.Published`/`Retained`.
- **`I-03` (Thermal Qualification Policy):** `AT-PERF-02` ([ACCEPTANCE_TESTS.md](ACCEPTANCE_TESTS.md)) and `R-PERF-03` ([RISK_REGISTER.md](RISK_REGISTER.md)) now test both unqualified `LIGHT`/`MODERATE` (`FallbackReason.THERMAL_UNQUALIFIED`) and device-qualified `LIGHT`/`MODERATE` (`measuredThermalStates` + live `WorkloadBudget`), while keeping `UNKNOWN` (`THERMAL_UNKNOWN`, never labeled warm), `SEVERE` (`THERMAL_THROTTLED`), and `CRITICAL` (`COOLING_DOWN`) conservative.
- **`I-04` (Repository-Relative Links & v0.2 Export Schema):** All machine-local absolute URI links have been replaced with repository-relative paths across `docs/ux/`, `docs/modes/`, and `docs/qa/`, and [DEVICE_TEST_MATRIX.md](DEVICE_TEST_MATRIX.md) §3.2 now specifies the version `"0.2"` diagnostic export envelope.
- **`I-05`, `I-06`, `I-07`:** Reflected accurately in Section 1.1 and Section 2 above.
