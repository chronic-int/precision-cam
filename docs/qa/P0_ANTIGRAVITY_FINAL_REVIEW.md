# Precision Cam — P0 Antigravity Final Alignment Review & Sign-Off Report

- **Document ID:** `PCAM-QA-FINAL-REVIEW-009`
- **Version:** `1.1 (Final P0 Closeout & Factual Truth Hotfix)`
- **Date:** `2026-10-19`
- **Author:** Antigravity (Supporting UX Architect, QA Specialist & Website Lead)
- **Recipient:** Project Owner & Codex (Technical Lead)
- **Working Branch:** `p0/final-antigravity-alignment`
- **Worktree:** `D:/precision-cam-final-antigravity`
- **Technical Authority Reference:** `p0/final-codex-sync` at `df5d96697a415c0367fb55450663486f52cd7523`
- **Owned Paths:** `docs/ux/`, `docs/modes/`, `docs/qa/`, `distribution/site/`

---

## 1. Reviewed Integration Commit and Codex Truth-Ledger Reference

Antigravity audited the repository references, actual Kotlin source files in `:core:contracts` and `:app`, and Codex's technical truth ledger before updating this report and supporting deliverables:

| Reference / Branch | Commit SHA | Role in Final Alignment |
| :--- | :--- | :--- |
| **`p0/final-codex-sync` (Codex Technical Authority & Handoff Head)** | `df5d96697a415c0367fb55450663486f52cd7523` | Authoritative reference for `docs/coordination/P0_TECHNICAL_TRUTH_LEDGER.md` (`T-01`–`T-23`, `F-01`–`F-05`), `docs/coordination/P0_CODEX_FINAL_HANDOFF.md`, `docs/architecture/APK_DISTRIBUTION.md`, and `docs/coordination/APK_DISTRIBUTION_REPORT.md`; verified by hosted GitHub Actions Run `39283062539`. |
| **Locally Rebuilt & Tested Source Commit (`p0/final-codex-sync`)** | `ba4e9a6fc9090f4c04f0f4051cb6efc20de8abab` | Clean source commit on which Codex executed `.\gradlew.bat verifyFoundationConfiguration :core:contracts:test :app:assembleDebug :app:lintDebug --rerun-tasks --no-daemon --console=plain --max-workers=2` (`100` JVM unit tests) and `python -m unittest discover -s tools -p "test_*.py"` (`14` Python APK policy tests in `tools/test_apk_bundle.py`). |
| **`CameraReducer` Thermal-Failure Preservation Fix** | `d1d6bb2426b4ae65ccb1b330836755c6514dcc33` | Ensures `CameraEvent.CameraFailed` arriving while `thermalBlocked == true` preserves `RecoveryState.COOLING_DOWN` (`+2` tests in `CameraStateTest`, bringing `:core:contracts:test` from `98` to `100` JVM unit tests). |
| **`integration/p0` (Second Staging Merge Baseline)** | `d42c19d80ebc751bf5dabdc9f828fa64e653eaf6` | Base commit from which `p0/final-antigravity-alignment` was branched (`98` JVM unit tests + `14` Python APK policy tests; combined-source candidate `8f8458580b0a8eb1e60676dd72da84b092110ce6`). |
| **APK Distribution Foundation (`p0/codex-foundation`)** | `02428d5eafe1945822d329ba0e935d1caf9c5ea3` | Approved head of the APK distribution foundation pass (tested source commit `8287d0ae92998da28654796772020fa79541582a`, report commit `063b4ba`, CI Run `39231821490`). |
| **First Staging Merge (`integration/p0`)** | `7bbad750918299c8d773c143bb41bdc9cb8cb22b` | First integrated Contract v0.2 merge (`98` JVM unit tests; report head `cf53586f2ecd740c9ed9481c218a6aab0b835416`). |
| **Historical Contract v0.1 Baseline (`p0/codex-foundation`)** | `a4398cb479e50999eae0c5d3557c7dff0c1c8e1b` | Preserved solely as historical v0.1 context (`16` JVM unit tests; shell commit `ec0c6c12b14050ba1aa03b0a893cf767bd27aae6`). |

---

## 2. Summary of All Website / API Fixes (`F-01`–`F-05`, `T-01`–`T-08`)

All files under `distribution/site/` ([index.html](../../distribution/site/index.html), [app.js](../../distribution/site/app.js), [release-config.json](../../distribution/site/release-config.json), [README.md](../../distribution/site/README.md), and [validate-site.ps1](../../distribution/site/validate-site.ps1)) were audited against the actual Kotlin source in `:core:contracts` and `docs/coordination/P0_TECHNICAL_TRUTH_LEDGER.md`:

1. **Module & Method Signatures (`F-01`, `T-01`, `T-02`):**
   - Uses only the real Gradle modules `:app` and `:core:contracts` (`com.precisioncam.core.*`).
   - Uses the exact `PhotoPolicy.select` signature from [PhotoPolicy.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/PhotoPolicy.kt):
     `PhotoPolicy.select(camera: CameraCapabilities, current: SessionGeneration, permissionGranted: Boolean, output: StillOutput, profile: PhotoProfile, budget: WorkloadBudget, recipes: List<RecipeRegistration> = emptyList(), runtime: ProcessingRuntime? = null): PhotoDecision`.
   - Uses the exact `WorkloadBudget.assess` signature from [WorkloadBudget.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/performance/WorkloadBudget.kt):
     `WorkloadBudget.assess(cost: ProcessingCost, measuredThermalStates: Set<ThermalState>): Set<ResourceLimit>`.
2. **Authoritative Enum & Data Class Names (`F-02`, `F-03`, `T-03`, `T-04`, `T-05`):**
   - **`EvidenceOrigin`** ([Capabilities.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Capabilities.kt)): `enum class EvidenceOrigin { SYNTHETIC, DEVICE_OBSERVATION }` (only these two values exist).
   - **`Support`** ([Capabilities.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Capabilities.kt)): `enum class Support { UNKNOWN, UNSUPPORTED, ADVERTISED, VERIFIED }`.
   - **`UnavailableReason`** ([PhotoPolicy.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/PhotoPolicy.kt)): `CAMERA_PERMISSION`, `CRITICAL_THERMAL`, `RECORDING_ACTIVE`, `STALE_GENERATION`, `OUTPUT_NOT_VERIFIED` (5 values).
   - **`FallbackReason`** ([PhotoPolicy.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/PhotoPolicy.kt)): `PROFILE_NOT_QUALIFIED`, `PIPELINE_NOT_IMPLEMENTED`, `ENGINE_UNAVAILABLE`, `SYNTHETIC_QUALIFICATION`, `QUALIFICATION_MISMATCH`, `PROFILE_RECIPE_IDENTICAL`, `RUNTIME_UNAVAILABLE`, `YUV_SESSION_NOT_VERIFIED`, `MEMORY_LIMIT`, `TIME_LIMIT`, `FRAME_LIMIT`, `THERMAL_UNKNOWN`, `THERMAL_UNQUALIFIED`, `THERMAL_THROTTLED`, `RAW_BYPASSES_PROCESSING` (15 values).
   - **`ResourceLimit`** ([WorkloadBudget.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/performance/WorkloadBudget.kt)): `MEMORY`, `TIME`, `FRAME_COUNT`, `THERMAL_UNKNOWN`, `THERMAL_UNQUALIFIED`, `THERMAL_THROTTLED`, `RECORDING` (7 values).
   - **`CameraState`, `RecoveryState`, & `CameraEffect`** ([CameraState.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/CameraState.kt)): `PreviewLifecycle`, `ExposureState`, `ProcessingState`, `MediaSavingState`, `RecordingState`, `RecoveryState { NONE, PERMISSION_REQUIRED, RETRY_AVAILABLE, USER_ACTION_REQUIRED, COOLING_DOWN }`, `CameraEffect { INVALIDATE_CAPABILITIES, CANCEL_EXPOSURE, CANCEL_OPTIONAL_PROCESSING, FINALIZE_VIDEO, RELEASE_CAMERA }`, and `CaptureOutcome` (`Published`, `Retained`, `Failed`).
3. **Exact `PhotoPolicy.select(...)` & `WorkloadBudget.assess(...)` Order of Operations in `app.js` (`F-04`, `T-05`–`T-08`):**
   - Separates `StillOutput` (`JPEG`, `RAW_DNG`), `PhotoProfile` (`NATURAL`, `PRECISION_ADAPTIVE`, `MAXIMUM_QUALITY`), and `Recipe Fixture` (`P0_SHELL_EMPTY`, `FIXTURE_NOMINAL_ONLY`, `FIXTURE_NOMINAL_AND_MODERATE`).
   - `StillOutput.RAW_DNG` returns `PhotoPipeline.BASELINE_RAW` with `fallbackReasons = emptySet()` for `NATURAL`, or `setOf(FallbackReason.RAW_BYPASSES_PROCESSING)` (`plannedProfile = PhotoProfile.NATURAL`) for `PRECISION_ADAPTIVE` / `MAXIMUM_QUALITY`.
   - `StillOutput.JPEG` with `PhotoProfile.NATURAL` returns `PhotoPipeline.BASELINE_JPEG` with `fallbackReasons = emptySet()` whenever `ThermalState != CRITICAL` (bypassing multi-frame recipe and thermal assessment).
   - Empty candidate list (`recipes = emptyList()`, the P0 shell default) returns `setOf(FallbackReason.PROFILE_NOT_QUALIFIED)` **before** `WorkloadBudget.assess(cost, measuredThermalStates)` is invoked.
   - `WorkloadBudget.assess(cost, measuredThermalStates)` requires explicit membership of `NOMINAL`, `LIGHT`, and `MODERATE` in `RecipeQualification.measuredThermalStates` (`thermalState !in measuredThermalStates -> ResourceLimit.THERMAL_UNQUALIFIED -> FallbackReason.THERMAL_UNQUALIFIED`), maps `UNKNOWN -> THERMAL_UNKNOWN` (never labeled warm), `SEVERE -> THERMAL_THROTTLED`, and `CRITICAL -> UnavailableReason.CRITICAL_THERMAL`.
4. **Illustrative Browser Simulation Labeling (`F-05`):**
   - Both [index.html](../../distribution/site/index.html) and [app.js](../../distribution/site/app.js) prominently label the interactive widget as an **`ILLUSTRATIVE JS SIMULATION`**, explicitly stating that it is an illustrative browser JavaScript model of `:core:contracts` and does not access a camera, read hardware capabilities, execute compiled Kotlin code directly, run a neural engine, or produce real photos.

---

## 3. Summary of All APK / Version / Distribution Fixes (`T-17`)

All owned documentation and website artifacts strictly align with [app/build.gradle.kts](../../app/build.gradle.kts), `tools/apk_bundle.py`, `tools/test_apk_bundle.py`, `docs/architecture/APK_DISTRIBUTION.md`, and `docs/coordination/APK_DISTRIBUTION_REPORT.md`:

1. **Separated Application & Version Identities ([app/build.gradle.kts](../../app/build.gradle.kts)):**
   - **Android Application ID:** `namespace = "com.precisioncam.app"`, `applicationId = "com.precisioncam.app"` (there is no `.debug` `applicationIdSuffix`).
   - **Android APK Version Identity:** Default `versionCode = 1`, `versionName = "0.0.1-p0"` with `debug` `versionNameSuffix = "-dev"` (`"0.0.1-p0-dev"`) and `internalTesting` `versionNameSuffix = "-internal"` (`"0.0.1-p0-internal"`).
   - **Website & Contract Revision:** `sitePreviewRevision = "0.2-preview"`, `contractRevision = "0.2"`.
2. **Truthful Build & Test Ledger:**
   - Records `100` pure-JVM unit tests (`:core:contracts:test`) + `14` Python APK distribution policy tests (`tools/test_apk_bundle.py` testing `tools/apk_bundle.py`) at `ba4e9a6fc9090f4c04f0f4051cb6efc20de8abab` / `df5d96697a415c0367fb55450663486f52cd7523`, `98` JVM unit tests + `14` Python tests at `d42c19d80ebc751bf5dabdc9f828fa64e653eaf6`, `16` historical v0.1 JVM unit tests at `a4398cb479e50999eae0c5d3557c7dff0c1c8e1b`, and `0` physical Android devices / `0` emulators executed in P0.
3. **Commit-Pinned Historical Internal Debug APK Provenance & Safe `DEVELOPMENT_PREVIEW` State:**
   - Records the exact commit-pinned internal debug APK artifacts verified by Codex (each `11,660,645` bytes, signed with `CN=Android Debug,O=Android,C=US` — never for public distribution):
     - **Final Codex Sync (`ba4e9a6fc9090f4c04f0f4051cb6efc20de8abab`, local bundle `app/build/distributions/final-alignment-ba4e9a6/`):** `precision-cam-0.0.1-p0-dev-vc1-ba4e9a6fc9090f4c04f0f4051cb6efc20de8abab-debug.apk`, APK SHA-256 `e18e0a47c346903952521a369f1018487c6afce3588f23a83922d97a9fe20ba1`, local dev debug cert SHA-256 `80cbe446281e9e20c9b84c7881125994eefd49346888a08e8094940e65132d04`.
     - **Final Codex Sync (`df5d96697a415c0367fb55450663486f52cd7523`, hosted CI Run `39283062539`):** `precision-cam-0.0.1-p0-dev-vc1-df5d96697a415c0367fb55450663486f52cd7523-debug.apk`, APK SHA-256 `56e97dba6d9f1b446cdd28790b2f72749decf7b6d916b08755b1d76a584e2faf`, ephemeral CI debug cert SHA-256 `e207213b71e1672e7fb5584086d1a5cec8c9e4f776dd52dfb2429d80f83eb0da`.
     - **Second Staging Merge (`8f8458580b0a8eb1e60676dd72da84b092110ce6`, hosted CI Run `39240686311`; report head `d42c19d80ebc751bf5dabdc9f828fa64e653eaf6`):** `precision-cam-0.0.1-p0-dev-vc1-8f8458580b0a8eb1e60676dd72da84b092110ce6-debug.apk`, APK SHA-256 `4ade8c8735f1268ba240c6c00a7daad178358602c4a1dcb56e09d536a14f03bb`, ephemeral CI debug cert SHA-256 `0e8b77600410c56cf459c364abea4f8a33ac112b0e51fdb81008e76a26e27f42`.
     - **APK Distribution Foundation (`8287d0ae92998da28654796772020fa79541582a` / head `02428d5eafe1945822d329ba0e935d1caf9c5ea3`):** Hosted CI Run `39231821490` `precision-cam-0.0.1-p0-dev-vc1-8287d0ae92998da28654796772020fa79541582a-debug.apk` (APK SHA-256 `d8b8e0b1536ec58d433ff424066a2f9c40e54686560e89f08215349cbc49ca61`, ephemeral CI cert SHA-256 `88276c6ee7647daee50044c6aa3e0aa5f17873c2ddf1b123b77dce324ffdf5f6`); local debug APK SHA-256 `1646c8243660b7caf328d7abf6781540762f938ec3e9f98e422c17f6b19736f0` (local dev debug cert SHA-256 `80cbe446281e9e20c9b84c7881125994eefd49346888a08e8094940e65132d04`).
     - **First Staging Merge (`7bbad750918299c8d773c143bb41bdc9cb8cb22b` / report head `cf53586f2ecd740c9ed9481c218a6aab0b835416`):** Local `app-debug.apk`, APK SHA-256 `467346045b365530ad493e3a8bc51ea3101679b3428634eb6313ad956d354f35`.
   - Keeps `releaseStatus: "DEVELOPMENT_PREVIEW"` in [release-config.json](../../distribution/site/release-config.json) with `apkDownloadUrl`, `apkFileName`, `apkSizeBytes`, `apkSha256`, `signingCertSha256`, `versionName`, and `versionCode` set to `null`, and renders `#apk-download-btn` with `aria-disabled="true"` and text `"Download not yet available"`.

---

## 4. Summary of All Thermal, Capability and Mode-Specification Fixes (`T-04`–`T-08`, `T-19`–`T-22`)

Across [UX_FOUNDATION.md](../ux/UX_FOUNDATION.md), [DESIGN_SYSTEM.md](../ux/DESIGN_SYSTEM.md), and [MODE_SPECIFICATIONS.md](../modes/MODE_SPECIFICATIONS.md):

1. **Thermal Qualification & Fallback Rules (`T-04`–`T-08`):**
   - Explicitly states that `ThermalState.NOMINAL`, `ThermalState.LIGHT`, and `ThermalState.MODERATE` **each** require explicit membership in `RecipeQualification.measuredThermalStates` (`EvidenceOrigin.DEVICE_OBSERVATION`); absence of any of those states returns `ResourceLimit.THERMAL_UNQUALIFIED` -> `FallbackReason.THERMAL_UNQUALIFIED`.
   - Clarifies that `PhotoProfile.NATURAL` and `StillOutput.RAW_DNG` bypass burst/thermal assessment unless `ThermalState == CRITICAL`, and that `recipes = emptyList()` returns `FallbackReason.PROFILE_NOT_QUALIFIED` prior to `WorkloadBudget.assess(cost, measuredThermalStates)`.
   - Documents that `CameraReducer` preserves `RecoveryState.COOLING_DOWN` (`thermalBlocked == true`) even if a subsequent `CameraEvent.CameraFailed` arrives during thermal lockdown (`d1d6bb2426b4ae65ccb1b330836755c6514dcc33`).
2. **Per-Camera Control & Session Capability Verification (`QA-05`, `T-19`–`T-22`):**
   - Matches `FocusCapability(val type: FocusType, val minimumFocusDistanceDiopters: Double?, val supportsTapAf: Boolean, val supportsTapAe: Boolean)` in [Controls.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Controls.kt) (`minimumFocusDistanceDiopters` is nullable and positive when `type == VARIABLE`, and both `supportsTapAf` and `supportsTapAe` exist as coarse boolean descriptors without modeling metering-box coordinates or guaranteeing optical focus quality at a distance per `T-22`).
   - Matches `ManualExposure(val minIso: Int, val maxIso: Int, val minExposureNanos: Long, val maxExposureNanos: Long)` and `ManualExposureSetting(val exposureTimeNanos: Long, val sensitivityIso: Int)` in [Controls.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Controls.kt), while noting that manual White Balance (`RGGB` gains / Kelvin) is a proposed 1.0 contract extension (`T-21`).
   - Matches `PrecisionEngine` in [PrecisionEngine.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/processing/PrecisionEngine.kt) (`suspend fun process(frames: List<FrameLease>, recipe: ProcessingRecipe, budget: WorkloadBudget): ProcessingOutcome` returning `ProcessingOutcome.Completed` or `ProcessingOutcome.UseOriginal`) and `CameraCapabilities.sessionFor(requested: SessionConfiguration, current: SessionGeneration)` in [Capabilities.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Capabilities.kt).
   - Separates logical `ZoomCapability(minRatio, maxRatio)` from independently verified `PhysicalLensRoute` (`ControlCapabilities.physicalRoutes`).
3. **13 Camera Modes Preserved with Honest Milestone Governance (`I-01`, `T-22`):**
   - Retains all 13 camera modes in [MODE_SPECIFICATIONS.md](../modes/MODE_SPECIFICATIONS.md), [UX_FOUNDATION.md](../ux/UX_FOUNDATION.md), and [DESIGN_SYSTEM.md](../ux/DESIGN_SYSTEM.md): the **6 milestone-assigned modes** are `Photo` (`P1`/`MVP`/`1.0`), `Video` (`MVP`/`1.0`), `Portrait` (`1.0 Proposal`), `Pro Photo` (`1.0 Proposal`), `Night` (`1.0 Proposal`), and **`RAW/DNG`** (`1.0 Proposal`, Mode 12), while the **7 unresolved public 1.0 mode slots** (`Pro Video`, `Panorama`, `Time-lapse`, `Slow Motion`, `Macro`, `High Resolution`, `Document`) are explicitly marked **`OWNER DECISION REQUIRED (Retained in Master Vision; Public 1.0 Release Slot TBD)`** to match [MASTER_PRODUCT_ROADMAP.md](../roadmap/MASTER_PRODUCT_ROADMAP.md).

---

## 5. Summary of All QA, Privacy and Diagnostic Fixes (`QA-01`–`QA-06`, `T-09`–`T-16`, `T-18`)

Across [DEVICE_TEST_MATRIX.md](DEVICE_TEST_MATRIX.md), [IMAGE_QUALITY_PROTOCOL.md](IMAGE_QUALITY_PROTOCOL.md), [ACCEPTANCE_TESTS.md](ACCEPTANCE_TESTS.md), [RISK_REGISTER.md](RISK_REGISTER.md), and [P0_REVIEW_FOR_CODEX.md](P0_REVIEW_FOR_CODEX.md):

1. **`SessionGeneration` Lifecycle & Pure `CameraReducer` Lease Semantics (`T-09`, `T-10`, `T-11`):**
   - Clarifies in [UX_FOUNDATION.md](../ux/UX_FOUNDATION.md), [ACCEPTANCE_TESTS.md](ACCEPTANCE_TESTS.md) (`AT-P0-V2-01`, `AT-LEASE-01`), and [DEVICE_TEST_MATRIX.md](DEVICE_TEST_MATRIX.md) that `SessionGeneration(val cameraId: String, val processNonce: String, val number: Long)` is invalidated via `invalidate(reason: InvalidationReason)` when an interruption emits `CameraEffect.INVALIDATE_CAPABILITIES` (and `Open` validates `previous.processNonce`, `event.generation.number`, and `previous.cameraId`, returning `CameraTransition.Rejected` on mismatch), and that `CameraReducer` is a pure state machine that emits `CameraEffect` values (`INVALIDATE_CAPABILITIES`, `CANCEL_EXPOSURE`, `CANCEL_OPTIONAL_PROCESSING`, `FINALIZE_VIDEO`, `RELEASE_CAMERA`) without closing `FrameLease` instances directly.
   - Splits runtime lease verification into two distinct counters:
     - `cameraOwnedLeaseCount == 0` immediately after the P1 runtime adapter executes `CameraEffect.RELEASE_CAMERA`.
     - `processingWorkerLeaseCount == 0` when `!photo.busy` (or when detached background processing completes).
2. **Proposed Diagnostic Export v0.2 Schema & Synthetic Labeling (`T-13`, `T-14`, `T-15`):**
   - Labels the JSON block in [DEVICE_TEST_MATRIX.md](DEVICE_TEST_MATRIX.md) §3.2 prominently as an illustrative synthetic schema example (`"origin": "SYNTHETIC"`, `"exampleStatus": "SYNTHETIC_DOCUMENTATION_EXAMPLE_NOT_MEASURED_EVIDENCE"`) for a **proposed P1+ exporter** (not yet implemented in P0 code), using only valid `EvidenceOrigin` values (`SYNTHETIC` / `DEVICE_OBSERVATION`) and retaining `"supportsTapAe": true` in the `FocusCapability` block.
   - Explicitly prohibits collecting or exporting raw `ro.build.fingerprint` strings (`T-15`).
3. **Ordinary EXIF Preservation vs. Diagnostic Redaction (`T-12`):**
   - Aligns `AT-PRIV-01` ([ACCEPTANCE_TESTS.md](ACCEPTANCE_TESTS.md)) and `R-PRIV-02` ([RISK_REGISTER.md](RISK_REGISTER.md)) with [MEDIA_AND_PRIVACY_CONTRACT.md](../architecture/MEDIA_AND_PRIVACY_CONTRACT.md): ordinary user captures preserve useful photographic EXIF/DNG tags (omitting GPS when location is off and suppressing known serial/owner tags via tested parsing without blanket `MakerNote` deletion), while v0.2 diagnostic exports contain zero EXIF blobs, `MakerNote`, `processNonce`, or image bytes.
4. **Unlocked P0 `MainActivity` Manifest vs. P1 Adaptive Rotation (`T-16`, `ADR 0003`):**
   - Accurately records in [DESIGN_SYSTEM.md](../ux/DESIGN_SYSTEM.md), [DEVICE_TEST_MATRIX.md](DEVICE_TEST_MATRIX.md), [RISK_REGISTER.md](RISK_REGISTER.md) (`R-DEL-02`), and [P0_REVIEW_FOR_CODEX.md](P0_REVIEW_FOR_CODEX.md) (`C-08`) that `MainActivity` has **no** portrait orientation lock in [AndroidManifest.xml](../../app/src/main/AndroidManifest.xml) (`ADR 0003`), while runtime camera `DisplayListener` / `ImageCapture.targetRotation` and adaptive `WindowSizeClass` / `FoldingFeature` layouts are planned P1+ tasks.
5. **Thermal Safety, Non-Overlapping Memory PSS & Proposed Latency Targets (`QA-01`–`QA-06`):**
   - Preserves the strict separation between read-only baseline thermal inspection (`dumpsys thermalservice` + `dumpsys battery`) and fault-injected thermal simulation (`try/finally { cmd thermalservice reset }` in `AT-PERF-02`), separate non-summed PSS memory columns (`Java Heap PSS`, `Native Heap PSS`, `Graphics PSS`, `TOTAL PSS`), and proposed P0 latency targets (`NOT RUN` in P0).

---

## 6. File-by-File Change List

All modifications on `p0/final-antigravity-alignment` are confined strictly to the 14 owned files below:

| File Path | Version / Status | Summary of Changes |
| :--- | :--- | :--- |
| [distribution/site/release-config.json](../../distribution/site/release-config.json) | Updated (`0.2-preview`) | Keeps `releaseStatus = "DEVELOPMENT_PREVIEW"` (`null` public APK fields), separates `devApkVersionName = "0.0.1-p0-dev"` (`devApkVersionCode = 1`, `internalCandidateVersionName = "0.0.1-p0-internal"`) from `sitePreviewRevision = "0.2-preview"` and `contractRevision = "0.2"`, and records exact commit-pinned internal debug APK hashes (`ba4e9a6`, `df5d966`, `8f84585`, `8287d0a`/`02428d5`, `7bbad75`). |
| [distribution/site/app.js](../../distribution/site/app.js) | Updated | Illustrative JavaScript simulation aligned with `PhotoPolicy.select(...)`, `WorkloadBudget.assess(cost, measuredThermalStates)`, and `CameraReducer.reduce(...)` (`EvidenceOrigin { SYNTHETIC, DEVICE_OBSERVATION }`, 15 `FallbackReason` values, 5 `UnavailableReason` values, `RecoveryState.COOLING_DOWN`, `CameraEffect.FINALIZE_VIDEO`). |
| [distribution/site/index.html](../../distribution/site/index.html) | Updated | Uses `com.precisioncam.app`, `0.0.1-p0-dev`, `tools/test_apk_bundle.py`, exact commit-pinned APK SHA-256 digests (`e18e0a47...`, `56e97dba...`), `ILLUSTRATIVE JS SIMULATION` disclaimer, and disabled `#apk-download-btn` (`Download not yet available`). |
| [distribution/site/README.md](../../distribution/site/README.md) | Updated | Records exact historical source commits (`ba4e9a6`, `df5d966`, `8f84585`, `8287d0a`/`02428d5`, `7bbad75`), `com.precisioncam.app`, `tools/test_apk_bundle.py`, and an explicit scope disclaimer that `validate-site.ps1` is a static text/JSON check only. |
| [distribution/site/validate-site.ps1](../../distribution/site/validate-site.ps1) | Updated | Static text and JSON-shape validator inspecting `index.html`, `app.js`, `release-config.json`, and `README.md` for deprecated or nonexistent API tokens (`CONTRACT_SIMULATION`, `NOT_COLLECTED`, `com.precisioncam.debug`, `RecoveryAction`, `FINALIZE_ACTIVE_RECORDING`, `scripts/`, `exposureTimeNs`, `isoRange`, `STREAM_COMBINATION_UNVERIFIED`, `PROCESSING_TIME`, `THERMAL_SEVERE`, unverified hashes) while permitting valid `FocusCapability.supportsTapAe`. |
| [docs/ux/UX_FOUNDATION.md](../ux/UX_FOUNDATION.md) | Updated (`v1.3`) | Aligned `CameraReducer` `Open` generation validation (`processNonce`, `number`, `cameraId` -> `CameraTransition.Rejected`), `FocusCapability(type, minimumFocusDistanceDiopters, supportsTapAf, supportsTapAe)` (`T-21`, `T-22`), `RecipeRegistration.status == ImplementationStatus.IMPLEMENTED`, `camera.sessionFor(spec.inputSession, current)`, and `budget.assess(spec.cost, qualification.measuredThermalStates)`. |
| [docs/ux/DESIGN_SYSTEM.md](../ux/DESIGN_SYSTEM.md) | Updated (`v1.3`) | Corrected P0 manifest note to state that `MainActivity` is unlocked in `AndroidManifest.xml` (`ADR 0003`), while runtime rotation and `WindowSizeClass` / `FoldingFeature` layouts are planned P1+ tasks (`T-16`). |
| [docs/modes/MODE_SPECIFICATIONS.md](../modes/MODE_SPECIFICATIONS.md) | Updated (`v1.3`) | Aligned `FocusCapability` (`supportsTapAf` & `supportsTapAe`), `ManualExposure(minIso, maxIso, minExposureNanos, maxExposureNanos)`, `RecipeRegistration.status == ImplementationStatus.IMPLEMENTED`, `camera.sessionFor(spec.inputSession, current)`, and `WorkloadBudget.assess(spec.cost, qualification.measuredThermalStates)`; preserved all 13 modes with 6 milestone-assigned (`Photo`, `Video`, `Portrait`, `Pro Photo`, `Night`, `RAW/DNG`) and 7 marked `OWNER DECISION REQUIRED`. |
| [docs/qa/DEVICE_TEST_MATRIX.md](DEVICE_TEST_MATRIX.md) | Updated (`v1.3`) | Restored `"supportsTapAe": true` in §3.2 synthetic `FocusCapability` JSON example, corrected `EMU-37` note for unlocked `MainActivity` in `AndroidManifest.xml`, and replaced `yuvMultiFrameSession` with `camera.sessionFor(spec.inputSession, current)`. |
| [docs/qa/IMAGE_QUALITY_PROTOCOL.md](IMAGE_QUALITY_PROTOCOL.md) | Updated (`v1.3`) | Replaced `ProcessingCost.peakMemoryBytes` with `ProcessingCost(frames, fixedMemoryBytes, bytesPerFrame, p95Millis)` and `WorkloadBudget.assess(spec, qualification)` with `WorkloadBudget.assess(spec.cost, qualification.measuredThermalStates)`. |
| [docs/qa/ACCEPTANCE_TESTS.md](ACCEPTANCE_TESTS.md) | Updated (`v1.3`) | Updated Python APK policy test path to `tools/test_apk_bundle.py` (`python -m unittest discover -s tools -p "test_*.py" -v`), aligned `AT-P0-V2-01` `Open` generation check with `CameraState.kt`, and updated `AT-3A-01`/`AT-3A-02` for `FocusCapability.supportsTapAe`. |
| [docs/qa/RISK_REGISTER.md](RISK_REGISTER.md) | Updated (`v1.3`) | Aligned `R-PERF-03` with `WorkloadBudget.assess(spec.cost, qualification.measuredThermalStates)` and `R-DEL-02` with unlocked `MainActivity` in `AndroidManifest.xml` (`ADR 0003`). |
| [docs/qa/P0_REVIEW_FOR_CODEX.md](P0_REVIEW_FOR_CODEX.md) | Updated (`v1.3`) | Restored exact `gradle/libs.versions.toml` versions (`Kotlin 2.4.21`, `Compose BOM 2026.09.00`), `WorkloadBudget.assess(cost, measuredThermalStates)`, `RecoveryState.COOLING_DOWN`, `FocusCapability.supportsTapAe`, `ManualExposure` fields, `tools/test_apk_bundle.py`, and unlocked `MainActivity`. |
| [docs/qa/P0_ANTIGRAVITY_FINAL_REVIEW.md](P0_ANTIGRAVITY_FINAL_REVIEW.md) | Updated (`v1.1`) | Audited and corrected all Kotlin API names, app identity, manifest orientation, script paths, historical SHAs/APK hashes, and static-vs-runtime test distinctions; added Section 11 Factual Hotfix Correction Ledger. |

---

## 7. Validation Commands Run and Exact Results (Static Checks vs. Runtime Tests)

> [!IMPORTANT]
> **Distinction Between Static Documentation Checks and Runtime Tests:**
> Static text/JSON/link validators (`validate-site.ps1`, markdown relative-link checks, `git diff --check`) verify **only** file presence, link resolution, JSON structure, and absence of forbidden text strings. **A passing static text validator never proves runtime Kotlin API equivalence or physical Android device compatibility.** Runtime contract verification is provided by the `:core:contracts:test` JVM suite (`100` unit tests) and `tools/test_apk_bundle.py` (`14` Python policy tests), while physical Android and emulator camera execution remains `NOT RUN` in P0.

| Verification Layer | Command / Source | Scope Classification | Status |
| :--- | :--- | :--- | :--- |
| **1. Static Website Text & JSON Validator** | `powershell -NoProfile -ExecutionPolicy Bypass -File .\distribution\site\validate-site.ps1` | **Static Text / HTML / JSON Check Only** (verifies 8 files, `release-config.json` schema, 10 sections, internal anchors/assets, disabled `#apk-download-btn`, simulator disclaimers, and absence of deprecated/nonexistent API tokens across `index.html`, `app.js`, `release-config.json`, and `README.md`) | **`PASS`** *(Static check only)* |
| **2. Static Markdown Link & Forbidden-Token Audit** | PowerShell relative-link and regex audit across all 14 owned files in `docs/ux/`, `docs/modes/`, `docs/qa/`, and `distribution/site/` | **Static Documentation Check Only** (`0` broken relative links, `0` machine-local `file:///` URIs, `0` uncontextualized deprecated/nonexistent API tokens) | **`PASS`** *(Static check only)* |
| **3. Git Whitespace & Ownership Boundary Check** | `git diff --check` and `git status --short` | **Static Repository Hygiene Check** (`0` whitespace errors; modified files strictly inside `docs/ux/`, `docs/modes/`, `docs/qa/`, `distribution/site/`) | **`PASS`** *(Static check only)* |
| **4. Pure JVM Contract Suite (`:core:contracts:test`)** | Executed by Codex at `ba4e9a6fc9090f4c04f0f4051cb6efc20de8abab` & CI Run `39283062539` at `df5d96697a415c0367fb55450663486f52cd7523` (`.\gradlew.bat verifyFoundationConfiguration :core:contracts:test :app:assembleDebug :app:lintDebug --rerun-tasks --no-daemon --console=plain --max-workers=2`) | **Automated JVM Unit Test Suite** (`100` unit tests across `CameraStateTest` [29], `PhotoPolicyTest` [28], `CapabilitiesTest` [19], `MediaOutcomeTest` [11], `WorkloadBudgetTest` [9], `RecipeQualificationTest` [4]; not re-run by Antigravity during this docs-only hotfix) | **`PASS`** *(Recorded by Codex / CI)* |
| **5. Python APK Bundle Policy Suite (`tools/test_apk_bundle.py`)** | Executed by Codex at `ba4e9a6` / CI Run `39283062539` (`python -m unittest discover -s tools -p "test_*.py"`) | **Automated Python Policy Test Suite** (`14` unit tests verifying `tools/apk_bundle.py`) | **`PASS`** *(Recorded by Codex / CI)* |
| **6. Android Emulator & Physical Device Camera Cohorts** | [DEVICE_TEST_MATRIX.md](DEVICE_TEST_MATRIX.md) (`EMU-23`..`EMU-NOCAM`, `PHY-C1`..`PHY-C6`) & [ACCEPTANCE_TESTS.md](ACCEPTANCE_TESTS.md) §3 | **Runtime Android / Hardware Execution** (`0` physical devices and `0` emulators connected in P0; P0 ships a static foundation shell without camera adapters) | **`NOT RUN`** |

---

## 8. Remaining Risks or Owner Decisions

All P0 technical, UX, QA, and website alignment items are closed. Three product/release governance items remain explicitly tracked for the Project Owner prior to P1 completion and the later public `1.0` release:

1. **Public `1.0` Camera Mode Slot Decisions (`I-01`, `T-22` — `OWNER DECISION REQUIRED`):**
   - All **13 camera modes** are preserved in [MODE_SPECIFICATIONS.md](../modes/MODE_SPECIFICATIONS.md). While the **6 milestone-assigned modes** (`Photo`, `Video`, `Portrait`, `Pro Photo`, `Night`, and `RAW/DNG`) have confirmed targets across `P1`, `MVP`, and `Public 1.0 Proposal`, the remaining **7 modes** (`Pro Video`, `Panorama`, `Time-lapse`, `Slow Motion`, `Macro`, `High Resolution`, and `Document`) are marked **`OWNER DECISION REQUIRED (Retained in Master Vision; Public 1.0 Release Slot TBD)`** to match [MASTER_PRODUCT_ROADMAP.md](../roadmap/MASTER_PRODUCT_ROADMAP.md).
2. **Dedicated Release Keystore Provisioning Before Any Public APK (`ADR 0007`, `T-17`):**
   - P0 internal debug APKs (`com.precisioncam.app`, `0.0.1-p0-dev`) are signed with the Android debug keystore (`CN=Android Debug,O=Android,C=US`), which must never be used for public distribution. Before switching `releaseStatus` from `"DEVELOPMENT_PREVIEW"` to `"APPROVED_PUBLIC_RELEASE"` in `distribution/site/release-config.json`, the Owner must provision a dedicated production release signing key backed up outside the repository; testers moving from an `adb`-installed debug build to a release-signed build will require a clean uninstall/reinstall.
3. **Physical Device Execution Gate in P1 (`R-HAL-01`, `QA-04`):**
   - Because `0` physical Android devices or emulators were attached in P0, P1 cannot be marked complete until the mandatory P1 cohorts (`EMU-23`, `EMU-29`, `EMU-37`, `EMU-NOCAM` + `>= 2` physical devices spanning `PHY-C1/C2` and `PHY-C3/C4`) execute and pass ([DEVICE_TEST_MATRIX.md](DEVICE_TEST_MATRIX.md) §2.1).

---

## 9. Confirmation That No Out-of-Scope Files Were Modified

Antigravity confirms that:
- **Modified Paths:** Exclusively within `docs/ux/`, `docs/modes/`, `docs/qa/`, and `distribution/site/`.
- **Untouched Paths:** Zero edits were made to `app/`, `core/`, `tools/`, `.github/`, `docs/architecture/`, `docs/product/`, `docs/roadmap/`, `docs/coordination/`, `README.md`, or root Gradle/configuration files.
- **No Android Rebuild:** `:app:assembleDebug` and Gradle compilation tasks were not re-run during this documentation and website alignment hotfix.

---

## 10. Final Sign-Off Recommendation for P0 Closeout and P1 Start

- **UX & Design System Alignment (`docs/ux/`):** **COMPLETE & VERIFIED (`v1.3`)**
- **13-Mode Specifications & Capability Governance (`docs/modes/`):** **COMPLETE & VERIFIED (`v1.3`)**
- **QA Protocols, Acceptance Tests & Risk Register (`docs/qa/`):** **COMPLETE & VERIFIED (`v1.3` / `v1.1`)**
- **Static Development-Preview Website (`distribution/site/`):** **COMPLETE & VERIFIED (`DEVELOPMENT_PREVIEW` active; `validate-site.ps1` static check `PASS`)**

**Final Recommendation:** **APPROVED FOR P0 CLOSEOUT AND P1 IMPLEMENTATION START** once `p0/final-codex-sync` and `p0/final-antigravity-alignment` are merged into `integration/p0`.

---

## 11. Factual Hotfix Correction Ledger (`v1.1` Audit Against Kotlin Source & `df5d96697a415c0367fb55450663486f52cd7523`)

The table below records every factual discrepancy corrected in this hotfix, its authoritative source in `:core:contracts`, `:app`, `tools/`, or `docs/coordination/P0_TECHNICAL_TRUTH_LEDGER.md`, and the owned files updated:

| # | Corrected Discrepancy | Authoritative Kotlin / Build / Ledger Truth | Owned Files Updated |
| :--- | :--- | :--- | :--- |
| **1** | `EvidenceOrigin` was previously listed in `P0_ANTIGRAVITY_FINAL_REVIEW.md` as having `CONTRACT_SIMULATION` and `NOT_COLLECTED`. | [Capabilities.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Capabilities.kt) (`L6`): `enum class EvidenceOrigin { SYNTHETIC, DEVICE_OBSERVATION }` — only those two values exist (`T-03`). | `docs/qa/P0_ANTIGRAVITY_FINAL_REVIEW.md`, `distribution/site/validate-site.ps1` |
| **2** | Application ID was previously stated in `P0_ANTIGRAVITY_FINAL_REVIEW.md` §3 as `com.precisioncam.debug`. | [app/build.gradle.kts](../../app/build.gradle.kts) (`L16, L20`): `namespace = "com.precisioncam.app"`, `applicationId = "com.precisioncam.app"` (no `.debug` `applicationIdSuffix`). | `docs/qa/P0_ANTIGRAVITY_FINAL_REVIEW.md`, `distribution/site/README.md`, `docs/qa/P0_REVIEW_FOR_CODEX.md`, `distribution/site/validate-site.ps1` |
| **3** | `MainActivity` was previously described as locked to `android:screenOrientation="portrait"` in P0. | [AndroidManifest.xml](../../app/src/main/AndroidManifest.xml) (`L13`) & `ADR 0003`: `<activity android:name=".MainActivity" android:exported="true">` has **no** portrait orientation lock in the manifest (`T-16`); runtime `DisplayListener` / `targetRotation` and `WindowSizeClass` layouts are deferred to P1+. | `docs/ux/DESIGN_SYSTEM.md`, `docs/qa/DEVICE_TEST_MATRIX.md`, `docs/qa/RISK_REGISTER.md`, `docs/qa/P0_REVIEW_FOR_CODEX.md`, `docs/qa/P0_ANTIGRAVITY_FINAL_REVIEW.md` |
| **4** | `FocusCapability.supportsTapAe` was previously claimed not to exist and removed from `DEVICE_TEST_MATRIX.md` and allowed in `$forbiddenPatterns`. | [Controls.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Controls.kt) (`L11–L14`): `data class FocusCapability(val type: FocusType, val minimumFocusDistanceDiopters: Double?, val supportsTapAf: Boolean, val supportsTapAe: Boolean)` — **`supportsTapAe: Boolean` exists** (`T-22` notes that `FocusCapability` is a coarse boolean/diopter descriptor and does not model metering-box coordinates or guarantee optical focus quality). | `docs/ux/UX_FOUNDATION.md`, `docs/modes/MODE_SPECIFICATIONS.md`, `docs/qa/DEVICE_TEST_MATRIX.md`, `docs/qa/ACCEPTANCE_TESTS.md`, `docs/qa/P0_REVIEW_FOR_CODEX.md`, `docs/qa/P0_ANTIGRAVITY_FINAL_REVIEW.md`, `distribution/site/validate-site.ps1` |
| **5** | Recovery enum was referred to in `P0_ANTIGRAVITY_FINAL_REVIEW.md` and `P0_REVIEW_FOR_CODEX.md` (`L71`) as `RecoveryAction.COOLING_DOWN`. | [CameraState.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/CameraState.kt) (`L16`): `enum class RecoveryState { NONE, PERMISSION_REQUIRED, RETRY_AVAILABLE, USER_ACTION_REQUIRED, COOLING_DOWN }`. | `docs/qa/P0_REVIEW_FOR_CODEX.md`, `docs/qa/P0_ANTIGRAVITY_FINAL_REVIEW.md`, `distribution/site/validate-site.ps1` |
| **6** | Video finalization effect was referred to in `P0_ANTIGRAVITY_FINAL_REVIEW.md` §5 as `FINALIZE_ACTIVE_RECORDING`, and `Open` generation check in `UX_FOUNDATION.md`/`ACCEPTANCE_TESTS.md` referenced `event.generation.matches(...)` / `REJECT_STALE_EVENT`. | [CameraState.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/CameraState.kt) (`L63, L96–L104`): `enum class CameraEffect { INVALIDATE_CAPABILITIES, CANCEL_EXPOSURE, CANCEL_OPTIONAL_PROCESSING, FINALIZE_VIDEO, RELEASE_CAMERA }`; `Open` validates `previous.processNonce`, `event.generation.number`, and `previous.cameraId`, returning `CameraTransition.Rejected` on mismatch. | `docs/ux/UX_FOUNDATION.md`, `docs/qa/ACCEPTANCE_TESTS.md`, `docs/qa/P0_ANTIGRAVITY_FINAL_REVIEW.md`, `distribution/site/validate-site.ps1` |
| **7** | APK distribution policy scripts were referred to in `ACCEPTANCE_TESTS.md` and `P0_ANTIGRAVITY_FINAL_REVIEW.md` under `scripts/` (`scripts/test_prepare_release_assets.py` / `scripts/prepare_apk_distribution.py`). | Actual repository paths: `tools/apk_bundle.py` and `tools/test_apk_bundle.py` (`python -m unittest discover -s tools -p "test_*.py"` — 14 tests). | `docs/qa/ACCEPTANCE_TESTS.md`, `docs/qa/P0_REVIEW_FOR_CODEX.md`, `docs/qa/P0_ANTIGRAVITY_FINAL_REVIEW.md`, `distribution/site/validate-site.ps1` |
| **8** | `ManualExposure` was described in `P0_ANTIGRAVITY_FINAL_REVIEW.md` §4 as `exposureTimeNs: LongRange` and `isoRange: IntRange`; `ProcessingCost` in `IMAGE_QUALITY_PROTOCOL.md` referenced `peakMemoryBytes`; `PrecisionEngine` in `P0_ANTIGRAVITY_FINAL_REVIEW.md` referenced nonexistent enums. | [Controls.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Controls.kt) (`L33, L50`): `ManualExposure(val minIso: Int, val maxIso: Int, val minExposureNanos: Long, val maxExposureNanos: Long)` & `ManualExposureSetting(val exposureTimeNanos: Long, val sensitivityIso: Int)`. [WorkloadBudget.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/performance/WorkloadBudget.kt) (`L5`): `ProcessingCost(val frames: Int, val fixedMemoryBytes: Long, val bytesPerFrame: Long, val p95Millis: Long)`. [PrecisionEngine.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/processing/PrecisionEngine.kt): `process(frames, recipe, budget): ProcessingOutcome`. | `docs/modes/MODE_SPECIFICATIONS.md`, `docs/qa/IMAGE_QUALITY_PROTOCOL.md`, `docs/qa/P0_REVIEW_FOR_CODEX.md`, `docs/qa/P0_ANTIGRAVITY_FINAL_REVIEW.md`, `distribution/site/validate-site.ps1` |
| **9** | `P0_ANTIGRAVITY_FINAL_REVIEW.md` §8.1 listed `QR / Barcode Scanner` instead of `RAW/DNG` among the 6 milestone-assigned camera modes. | [MASTER_PRODUCT_ROADMAP.md](../roadmap/MASTER_PRODUCT_ROADMAP.md) & [MODE_SPECIFICATIONS.md](../modes/MODE_SPECIFICATIONS.md): The 6 milestone-assigned modes are `Photo`, `Video`, `Portrait`, `Pro Photo`, `Night`, and **`RAW/DNG`** (Mode 12); the 7 `OWNER DECISION REQUIRED` modes are `Pro Video`, `Panorama`, `Time-lapse`, `Slow Motion`, `Macro`, `High Resolution`, and `Document`. | `docs/qa/P0_ANTIGRAVITY_FINAL_REVIEW.md`, `docs/qa/P0_REVIEW_FOR_CODEX.md` |
| **10** | `PhotoPolicy.select(...)`, `WorkloadBudget.assess(...)`, and YUV session lookup signatures were abbreviated or misordered in prose (`PhotoPolicy.select(capabilities, currentGeneration, profile, output, budget, recipes)`, `WorkloadBudget.assess(spec, qualification)`, `yuvMultiFrameSession`). | [PhotoPolicy.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/PhotoPolicy.kt) (`L37`): `PhotoPolicy.select(camera, current, permissionGranted, output, profile, budget, recipes = emptyList(), runtime = null)`. [WorkloadBudget.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/performance/WorkloadBudget.kt) (`L15`): `WorkloadBudget.assess(cost, measuredThermalStates)`. [Capabilities.kt](../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Capabilities.kt) (`L99`): `camera.sessionFor(spec.inputSession, current)`. | `docs/ux/UX_FOUNDATION.md`, `docs/modes/MODE_SPECIFICATIONS.md`, `docs/qa/DEVICE_TEST_MATRIX.md`, `docs/qa/IMAGE_QUALITY_PROTOCOL.md`, `docs/qa/RISK_REGISTER.md`, `docs/qa/P0_REVIEW_FOR_CODEX.md`, `docs/qa/P0_ANTIGRAVITY_FINAL_REVIEW.md` |
| **11** | `P0_ANTIGRAVITY_FINAL_REVIEW.md` §3 and `distribution/site/README.md` (`L29`) contained mistyped commit SHAs (`02428d59a4a9...`, `02428d573068...`), wrong APK size (`21,098,425`), wrong APK SHA-256 hashes (`49399090...`, `35bf625e...`), and wrong Kotlin/Compose versions in `P0_REVIEW_FOR_CODEX.md` (`2.3.20` / `2026.03.01`). | `P0_TECHNICAL_TRUTH_LEDGER.md` & `gradle/libs.versions.toml`: `Kotlin 2.4.21`, `Compose BOM 2026.09.00`; APK size `11,660,645` bytes; `ba4e9a6` local APK SHA-256 `e18e0a47c346903952521a369f1018487c6afce3588f23a83922d97a9fe20ba1`; `df5d966` CI Run `39283062539` APK SHA-256 `56e97dba6d9f1b446cdd28790b2f72749decf7b6d916b08755b1d76a584e2faf`; `8f84585` CI Run `39240686311` APK SHA-256 `4ade8c8735f1268ba240c6c00a7daad178358602c4a1dcb56e09d536a14f03bb`; `8287d0a`/`02428d5eafe1945822d329ba0e935d1caf9c5ea3` CI APK SHA-256 `d8b8e0b1536ec58d433ff424066a2f9c40e54686560e89f08215349cbc49ca61` & local APK SHA-256 `1646c8243660b7caf328d7abf6781540762f938ec3e9f98e422c17f6b19736f0`; `7bbad75` local APK SHA-256 `467346045b365530ad493e3a8bc51ea3101679b3428634eb6313ad956d354f35`. | `distribution/site/README.md`, `distribution/site/validate-site.ps1`, `docs/qa/P0_REVIEW_FOR_CODEX.md`, `docs/qa/P0_ANTIGRAVITY_FINAL_REVIEW.md` |
| **12** | Static documentation checks vs. runtime tests were not explicitly separated in `distribution/site/README.md` and `P0_ANTIGRAVITY_FINAL_REVIEW.md` §7. | `validate-site.ps1` is a static text/HTML/JSON validator only and does not prove runtime Kotlin API equivalence or physical device compatibility. | `distribution/site/README.md`, `distribution/site/validate-site.ps1`, `docs/qa/P0_ANTIGRAVITY_FINAL_REVIEW.md` |
