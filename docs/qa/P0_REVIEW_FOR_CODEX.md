# Precision Cam — Antigravity P0 Architectural Review & Handoff for Codex

**Document status:** P0 Supporting Deliverable (Prompt B — Antigravity)
**Date:** 2026-10-19
**Reviewer:** Antigravity (UX, Mode Specifications & QA Lead)
**Reviewed Baseline:** `p0/codex-foundation` (Initial contract SHA `92ec8a7ef7adbe8e933ef9a08cafdcaa318b5985`, Validated source SHA `ec0c6c12b14050ba1aa03b0a893cf767bd27aae6`, Head SHA `a4398cb479e50999eae0c5d3557c7dff0c1c8e1b`)
**Policy:** No lead-owned files (`app/`, `core/`, `docs/architecture/`, `docs/product/`, `docs/roadmap/`, `docs/coordination/`, Gradle files) were modified by Antigravity. All findings and proposed contract refinements are reported below for Codex and Owner review.

---

## 1. Executive Summary of Lead Foundation Review

Codex's P0 foundation is disciplined, truthful, and well-structured:
- **Strengths Verified:**
  - The pure JVM `:core:contracts` module (`PhotoPolicyTest`, 16 unit tests) cleanly enforces per-camera capability independence (`front camera cannot borrow rear evidence`), hardware-level skepticism (`hardware level never invents a stream or raw feature`), strict RAW verification (`raw never silently becomes jpeg`), and video recording isolation (`recording refuses still rebind`).
  - `AndroidManifest.xml` and `data_extraction_rules.xml` (`ec0c6c1`) properly exclude all storage domains from cloud backup and device-to-device transfer, and request zero permissions in the P0 foundation shell.
  - `RESEARCH.md` and `ADR 0001–0005` verify actual dependency artifacts (`CameraX 1.6.2` avoiding the November 2026 `<=1.5` Extensions cutoff, `AGP 9.3.1`, `Kotlin 2.4.21`, `Compose BOM 2026.09.00`).

- **Key Contract Refinements Needed Before P1 UI & Adapter Integration:**
  We identified **8 concrete findings** (`3 HIGH`, `4 MEDIUM`, `1 LOW`) across `core/contracts` and `docs/architecture/` where current type definitions would either create UX/hardware friction in P1 or obscure truthful user feedback.

---

## 2. Prioritized Architectural Findings for Codex

### Finding C-01 (`HIGH`) — `WorkloadBudget.permitsBurst()` Conflates Thermal Warmth, Legacy APIs, and Memory Limits Into a Single `BUDGET_LIMIT` & Blocks `MODERATE` Thermal
- **Category:** Performance Governance / UX Truthfulness / Legacy API Compatibility
- **Evidence:**
  - `core/contracts/src/main/kotlin/com/precisioncam/core/performance/WorkloadBudget.kt#L19-L24`:
    ```kotlin
    fun permitsBurst(frames: Int, peakBytesPerFrame: Long, estimatedMillis: Long): Boolean =
        frames >= 2 && frames <= maxPhotoFrames && peakBytesPerFrame > 0 &&
            estimatedMillis > 0 && estimatedMillis <= maxProcessingMillis &&
            peakBytesPerFrame <= processingMemoryBytes / frames &&
            thermalState == ThermalState.NOMINAL && !recordingActive
    ```
  - `core/contracts/src/main/kotlin/com/precisioncam/core/camera/PhotoPolicy.kt#L14` & `#L67-L69`: Returns `FallbackReason.BUDGET_LIMIT` for all `permitsBurst() == false` cases.
- **Problem:**
  1. **UX Truthfulness Gap:** `EXPERIENCE_REQUIREMENTS.md` (Line 15) requires the UI to *"Show when a requested advanced profile used the baseline."* However, `FallbackReason.BUDGET_LIMIT` conflates three unrelated causes: (a) API 23–28 where `PowerManager` thermal status does not exist (`ThermalState.UNKNOWN`), (b) transient thermal warmth (`MODERATE` / `SEVERE`), and (c) insufficient memory/latency allowance (`processingMemoryBytes` / `maxProcessingMillis`). The UI cannot give accurate feedback (`"Device warm"` vs `"Low memory"`) from a single `BUDGET_LIMIT` enum value.
  2. **Overly Aggressive `MODERATE` Cutoff:** On Android (`PowerManager.THERMAL_STATUS_MODERATE`), ambient outdoor photography in summer routinely enters `MODERATE` within 2–3 minutes. Hard-coding `thermalState == ThermalState.NOMINAL` disables all multi-frame fusion at `MODERATE`, rather than scaling `maxPhotoFrames` down (e.g., from 6 frames to 3 frames) and reserving hard baseline-only fallback for `SEVERE`.
- **Suggested Change:**
  1. Expand `FallbackReason` into `{ ENGINE_NOT_VALIDATED, YUV_SESSION_NOT_VERIFIED, MEMORY_OR_TIME_BUDGET, THERMAL_THROTTLED, THERMAL_UNKNOWN_LEGACY_API }`.
  2. Allow `ThermalState.MODERATE` inside `permitsBurst()` when the governor scales down `maxPhotoFrames` and `maxProcessingMillis` for `MODERATE`, blocking bursts at `SEVERE`, `CRITICAL`, and `UNKNOWN`.
- **Owner:** Codex (`core/contracts/.../performance/WorkloadBudget.kt` & `camera/PhotoPolicy.kt`).

---

### Finding C-02 (`HIGH`) — `PhotoPolicy.select()` Treats `PRECISION_ADAPTIVE` and `MAXIMUM_QUALITY` Identically (Placebo Toggle Risk)
- **Category:** Mode & Profile Truthfulness
- **Evidence:**
  - `core/contracts/src/main/kotlin/com/precisioncam/core/camera/PhotoPolicy.kt#L60-L71`: After checking `if (profile == PhotoProfile.NATURAL) return ...`, the `profile` parameter is never inspected again. Both `PRECISION_ADAPTIVE` and `MAXIMUM_QUALITY` evaluate the single `burst: BurstCandidate?` against the same `budget`.
  - `docs/architecture/CAPABILITY_CONTRACT.md#L81-L83`: Notes that *"Adaptive and Maximum Quality share the same admission constraints in P0."*
- **Problem:**
  - The Shared Product Brief prohibits *"simulated working functions in a release feature."* If the UI renders both `Precision Adaptive` and `Maximum Quality` as selectable active profiles while `PhotoPolicy` executes identical logic for both, the toggle is a placebo.
- **Suggested Change:**
  1. In `PhotoPolicy.select()`, accept per-profile candidates or a recipe map (e.g., `adaptiveCandidate: BurstCandidate?`, `maxQualityCandidate: BurstCandidate?`), or return `FallbackReason.PROFILE_RECIPE_IDENTICAL` when a distinct `MAXIMUM_QUALITY` recipe is not registered.
  2. Until distinct recipes exist in 1.0, gate the UI profile selector (`UX_FOUNDATION.md` §5.3) so `Natural` is the active P1/MVP profile and `Precision Adaptive` / `Maximum Quality` explicitly display their baseline fallback state.
- **Owner:** Codex (`PhotoPolicy.kt`) & Antigravity (`UX_FOUNDATION.md`).

---

### Finding C-03 (`HIGH`) — `SessionCombination.isVerifiedStillSession()` Hard-Codes `streams.size == 2`, Rejecting Verified 3-Stream Sessions (`Preview + Capture + Analysis` or `RAW + JPEG`)
- **Category:** Camera Hardware & Stream Combination Contract
- **Evidence:**
  - `core/contracts/src/main/kotlin/com/precisioncam/core/device/Capabilities.kt#L27-L31`:
    ```kotlin
    fun isVerifiedStillSession(format: OutputFormat): Boolean =
        evidence.support == Support.VERIFIED &&
            streams.size == 2 &&
            streams.any { it.format == OutputFormat.PRIVATE_PREVIEW } &&
            streams.any { it.format == format }
    ```
- **Problem:**
  - `PhotoPolicyTest.a third output invalidates the assumed two stream route` rightly ensures that adding an unverified third stream to a 2-stream session does not implicitly pass. However, because `isVerifiedStillSession` hard-codes `streams.size == 2`, even when a 3-stream combination (such as `PRIVATE_PREVIEW + JPEG + YUV_420_888` for live histogram/level analysis, or `PRIVATE_PREVIEW + JPEG + RAW_SENSOR` for `RAW + JPEG` capture in Pro mode) has been **explicitly bound and verified (`Support.VERIFIED`)**, `stillSession(format)` will reject it!
- **Suggested Change:**
  - Change `SessionCombination` to match an explicit set of required formats:
    ```kotlin
    fun isVerifiedSessionFor(requiredFormats: Set<OutputFormat>): Boolean =
        evidence.support == Support.VERIFIED &&
            streams.size == requiredFormats.size &&
            streams.map { it.format }.toSet() == requiredFormats
    ```
    Default `isVerifiedStillSession(format)` to `isVerifiedSessionFor(setOf(OutputFormat.PRIVATE_PREVIEW, format))` while adding `isVerifiedMultiOutputSession(formats: Set<OutputFormat>)` so verified 3-stream sessions can be queried explicitly without weakening 2-stream isolation.
- **Owner:** Codex (`core/contracts/.../device/Capabilities.kt`).

---

### Finding C-04 (`MEDIUM`) — Flat `CameraState` Enum Obscures Live Viewfinder Continuity During `SAVING` and Lacks an Exposure-Complete Signal
- **Category:** Capture Latency & Viewfinder UX Contract
- **Evidence:**
  - `core/contracts/src/main/kotlin/com/precisioncam/core/camera/CaptureSession.kt#L3`:
    `enum class CameraState { CLOSED, AWAITING_PERMISSION, DISCOVERING, BINDING, PREVIEWING, CAPTURING, SAVING, RECORDING, FINALIZING, SUSPENDED, ERROR }`
  - `docs/architecture/SYSTEM_ARCHITECTURE.md#L49`: *"SAVING is a user operation state; preview may continue if the bound route permits."*
- **Problem:**
  1. When `state` transitions from `PREVIEWING` -> `CAPTURING` -> `SAVING`, the single enum value is no longer `PREVIEWING`. A UI layer checking `state == CameraState.PREVIEWING` to keep the viewfinder surface active or allow framing/zoom for the next shot cannot tell whether the preview stream is still running during `SAVING`.
  2. `CaptureSession.capture()` is a single `suspend fun` returning `CaptureOutcome` only after media publication finishes (`SAVING -> PREVIEWING`). The UI needs an intermediate callback/state transition at the exact instant **sensor exposure finishes** (`CAPTURING -> SAVING`) so it can pulse the viewfinder border and release the user from holding the phone steady (critical for low-light/slower shutter speeds).
- **Suggested Change:**
  - In P1 Task 3/4, expose a structured state holder combining `previewState: PreviewLifecycleState` (`CLOSED`, `AWAITING_PERMISSION`, `DISCOVERING`, `BINDING`, `ACTIVE`, `SUSPENDED`, `ERROR`) with `captureState: InFlightCaptureState` (`Idle`, `Exposing(countdownMillis?)`, `SavingInBackground`, `Recording`, `FinalizingVideo`).
- **Owner:** Codex (`CaptureSession.kt` in P1 Task 3).

---

### Finding C-05 (`MEDIUM`) — `CameraCapabilities` Needs Zoom Bounds, EV Compensation Step/Range, Minimum Focus Distance, and Physical Focal Lengths for MVP Controls
- **Category:** Mode & Control Capability Gating
- **Evidence:**
  - `core/contracts/src/main/kotlin/com/precisioncam/core/device/Capabilities.kt#L6` & `#L50-L64`: `Feature` is a boolean-like presence map (`RAW`, `MANUAL_EXPOSURE`, `MANUAL_FOCUS`, `FLASH`, etc.) without numeric ranges or focus-type distinction.
  - `docs/product/PRODUCT_REQUIREMENTS.md#L23`: MVP requires *"front/rear selection, exposed lens selection, tap focus, AE compensation, zoom"*.
- **Problem:**
  - Fixed-focus front and ultra-wide cameras (`LENS_INFO_MINIMUM_FOCUS_DISTANCE == 0.0f`) do not support tap-to-focus (only tap-to-meter AE). Without a focus capability descriptor in `CameraCapabilities`, the UI cannot know whether to render an AF reticle or an AE-only metering point.
  - Similarly, the EV slider requires `minIndex`, `maxIndex`, and `stepEv` (`CONTROL_AE_COMPENSATION_RANGE` / `STEP`), and lens pills require verified optical zoom crossover ratios (`minZoomRatio`, `maxZoomRatio`, `opticalSwitchRatios`).
- **Suggested Change:**
  - Extend `CameraCapabilities` in P1 Task 2 with optional value objects:
    - `focusCapability: FocusCapability` (`isFixedFocus: Boolean`, `minFocusDistanceDiopters: Float?`, `supportsTapAf: Boolean`, `supportsTapAe: Boolean`)
    - `evCompensation: EvCompensationRange?` (`minIndex: Int`, `maxIndex: Int`, `stepEv: Float`)
    - `zoomRange: ZoomCapability?` (`minRatio: Float`, `maxRatio: Float`, `verifiedOpticalRatios: List<Float>`)
- **Owner:** Codex (`Capabilities.kt` in P1 Task 2).

---

### Finding C-06 (`MEDIUM`) — `RecordingResult.Failed` Uses an Untyped `reason: String` Instead of a Typed Error Enum
- **Category:** Error & Recovery Flows
- **Evidence:**
  - `core/contracts/src/main/kotlin/com/precisioncam/core/video/RecordingSession.kt#L16`:
    `data class Failed(val reason: String, val recoverableContentUri: String? = null) : RecordingResult`
- **Problem:**
  - While still capture uses a typed `CameraError` enum (`CaptureSession.kt#L4`), video recording failures use a raw `String`. When a recording stops due to storage exhaustion, thermal shutdown, or backgrounding (`recoverableContentUri != null`), the UI must present localized, specific recovery guidance rather than parsing raw English strings.
- **Suggested Change:**
  - Introduce `enum class RecordingError { AUDIO_PERMISSION_DENIED, STORAGE_FULL_PARTIAL_SAVED, STORAGE_FULL_NO_OUTPUT, THERMAL_CRITICAL_SAVED, LIFECYCLE_INTERRUPTED_SAVED, CAMERA_DISCONNECTED, ENCODER_FAILED, UNKNOWN }` and use `val error: RecordingError` in `RecordingResult.Failed`.
- **Owner:** Codex (`RecordingSession.kt` before MVP Video).

---

### Finding C-07 (`MEDIUM`) — Privacy & Storage Nuances: API 23–28 Unexported Temp Media Warning & HAL EXIF MakerNote Sanitization
- **Category:** Privacy, Security & Storage Recovery
- **Evidence:**
  - `docs/architecture/SYSTEM_ARCHITECTURE.md#L128-L132` & `#L139-L146`: Specifies app-private temporary capture + SAF export when `WRITE_EXTERNAL_STORAGE` is denied on API 23–28, and redacted diagnostic exports.
- **Problem:**
  1. **Silent Data Loss on Uninstall (API 23–28):** If an API 23–28 user denies `WRITE_EXTERNAL_STORAGE`, captures photos into app-private storage, and dismisses the immediate SAF export prompt, those photos reside in `context.filesDir` and will be **permanently deleted by Android if the user uninstalls the app**.
  2. **OEM HAL EXIF Injection:** Hardware JPEG encoders on some OEM HALs automatically write device serial numbers or proprietary binary blobs into EXIF `MakerNote` (`TAG_MAKER_NOTE`) or `ImageDescription`.
- **Suggested Change:**
  1. Expose `unexportedPrivateMediaCount: Int` from the P1 Media Repository state so the UI can render a persistent top banner (`"N photos stored in temporary app cache — Export to keep"`) until exported via SAF.
  2. In the P1 Media Repository, normalize EXIF tags on write (`Orientation`, `DateTimeOriginal`, exposure metadata) and provide a `"Strip device/HAL serial metadata"` preference (enabled by default for diagnostic test exports).
- **Owner:** Codex (P1 Task 6 Media Repository) & Antigravity (`UX_FOUNDATION.md` §6.4).

---

### Finding C-08 (`LOW`) — `targetSdk 37` (Android 17) Large-Screen Orientation & Resizability Enforcement
- **Category:** Android 16/17 Compatibility & Layout Architecture
- **Evidence:**
  - `docs/architecture/ADRs/0001-android-baseline.md#L8`: `compileSdk/targetSdk 37`.
  - `app/src/main/AndroidManifest.xml#L13`: `<activity android:name=".MainActivity" android:exported="true">` (no `screenOrientation` lock).
- **Problem:**
  - Under `targetSdk 36` and `37`, Android ignores fixed portrait orientation locks and enforces multi-window resizability on large screens (`sw >= 600dp`, foldables, tablets). Leaving `MainActivity` unlocked in `AndroidManifest.xml` is the right choice, but in P1 Task 4/5 (`Real baseline viewfinder` & `Capture and orientation`), full activity recreation on every 90° phone rotation can cause a 300–600 ms camera rebind blackout unless display rotation changes are coordinated cleanly with `PreviewView` and `ImageCapture.targetRotation`.
- **Suggested Change:**
  - In P1 Task 4/5, test both configuration-driven layout changes (for foldables/multi-window) and smooth `DisplayListener` target-rotation updates so rotating a phone between portrait and landscape updates `ImageCapture.targetRotation` and UI icon orientation without dropping the active camera session when surface dimensions remain constant.
- **Owner:** Codex (P1 Task 4/5).

---

## 3. Recommended P1 UX & QA Priorities for Codex Integration

When the human owner authorizes transition to **Phase P1**, Antigravity recommends folding the following UX and QA tasks into `docs/roadmap/P1_IMPLEMENTATION_PLAN.md`:

| Priority | Target P1 Task in `P1_IMPLEMENTATION_PLAN.md` | Recommended Action |
| :--- | :--- | :--- |
| **P1-UX-1 (Blocker for Task 3/4)** | Task 2 (`Android device adapter`) & Task 3 (`Permission/lifecycle coordinator`) | Incorporate Findings **C-01**, **C-03**, **C-04**, and **C-05** into `:core:contracts` with unit tests before writing the `feature:camera-ui` state consumer. |
| **P1-UX-2 (High for Task 6)** | Task 6 (`Media repository`) | Expose `unexportedPrivateMediaCount` for API 23–28 fallback and ensure `CaptureOutcome.Saved(contentUri)` fires strictly after `IS_PENDING = 0` or file verification (Finding **C-07**). |
| **P1-UX-3 (High for Task 7)** | Task 7 (`Minimal camera UI integration`) | Assign `feature/camera-ui` exclusively once P1 Tasks 1–6 pass; implement the 4-zone layout, color/typography tokens (`DESIGN_SYSTEM.md`), and all 11 `CameraState` screens (`UX_FOUNDATION.md`) with TalkBack labels and `>= 48.dp` targets. |
| **P1-QA-1 (High for Task 1/3)** | Task 1 & Task 3 | Provision emulator cohorts `EMU-23`, `EMU-29`, `EMU-37`, and `EMU-NOCAM` (`DEVICE_TEST_MATRIX.md`) to execute `AT-LAUNCH-03` and `AT-PERM-01..03` automated instrumentation checks. |
| **P1-QA-2 (High for Task 9)** | Task 9 (`Performance and physical acceptance`) | Connect at least one physical device from `PHY-C1`/`C2` and one from `PHY-C3`/`C4`, dump the first real `"0.1-measured"` `CameraCapabilities` JSON reports, and execute `AT-LAUNCH-01..02`, `AT-LENS-01`, `AT-SAVE-01`, `AT-ROT-01..02`, and `AT-PERF-01`. |
