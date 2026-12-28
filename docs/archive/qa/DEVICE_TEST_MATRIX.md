# Precision Cam — Device Compatibility & Evidence Collection Matrix

**Document status:** Master Device Compatibility Matrix — Active for P1 Validation (Agent B — Antigravity)
**Version:** 1.4 — 2026-10-19 (Approved P0 Baseline `5030c2648eedda8e81121e0ebd9c9cfcb7878990`)
**Owner:** Antigravity (UX, QA & Website Lead)
**Aligned contracts:** [P1_ACCEPTANCE_MATRIX.md](P1_ACCEPTANCE_MATRIX.md), [P1_DEVICE_VALIDATION_PROTOCOL.md](P1_DEVICE_VALIDATION_PROTOCOL.md), [CAPABILITY_CONTRACT.md](../architecture/CAPABILITY_CONTRACT.md), [MEDIA_AND_PRIVACY_CONTRACT.md](../architecture/MEDIA_AND_PRIVACY_CONTRACT.md), [QUALITY_GATES.md](../architecture/QUALITY_GATES.md), [BUILD_AND_TEST_RESULTS.md](../coordination/BUILD_AND_TEST_RESULTS.md), `docs/coordination/P0_TECHNICAL_TRUTH_LEDGER.md`, `:core:contracts` (`v0.2`)

---

## 1. Fundamental Compatibility Principles (`QA-05`)

In accordance with [CAPABILITY_CONTRACT.md](../architecture/CAPABILITY_CONTRACT.md) and the Shared Product Brief:
1. **Model Names and Hardware Levels Certify Nothing (`QA-05`):**
   - We never claim that a named retail handset exposes RAW, manual sensor controls, multi-camera optical zoom, CameraX Extensions, high-speed video, or NPU acceleration until an actual runtime capability probe (`CameraCapabilities`) and operational session bind (`Support.VERIFIED` with `EvidenceOrigin.DEVICE_OBSERVATION` for the current `SessionGeneration`) are collected from that specific device and software build.
   - `HardwareLevel` (`LEGACY`, `LIMITED`, `FULL`, `LEVEL_3`, `EXTERNAL`, `UNKNOWN`) is recorded as diagnostic context only. **We never assume advanced capabilities exist because a camera reports `FULL` or `LEVEL_3` (for example, `FULL` does not guarantee `Feature.RAW` or a verified 3-stream `SessionConfiguration`), and we never assume capabilities are absent on `LEGACY` or `LIMITED` without per-feature, per-control, and per-session probing.**
2. **Per-Camera Independence & Generation Scoping:** A single device frequently exposes different capabilities across its rear primary, ultra-wide, telephoto, and front cameras. Capabilities, `ControlCapabilities`, and verified `SessionCombination` records are tracked independently per `cameraId` and scoped to a `SessionGeneration(cameraId, processNonce, number)` that invalidates on permission loss, camera disconnect, surface recreation, camera switch, configuration change, software change, or bind failure (`InvalidationReason`).
3. **Current P0 Hardware Status:** As documented in [BUILD_AND_TEST_RESULTS.md](../coordination/BUILD_AND_TEST_RESULTS.md), ADB device inventory returned `0` connected physical devices and `0` running emulators during P0. All emulator and physical cohort slots below are truthfully recorded as **`NOT RUN`**.

---

## 2. Target Test Cohorts & Milestone Requirements (`QA-04`)

Testing is organized across **11 total cohorts** (**5 Emulator Cohorts** + **6 Physical Device Cohorts**) spanning API levels (`minSdk 23` through `targetSdk 37`), memory tiers, thermal API boundaries, and OEM HAL diversity (`>= 3` distinct OEM software/ISP families).

### 2.1 Milestone Gating: Mandatory vs. Optional Cohorts (`QA-04`)

To prevent ambiguity about which cohorts are required for P1 graduation versus later MVP and 1.0 releases, each cohort is assigned an explicit milestone requirement level:

| Milestone | Mandatory Emulator Cohorts | Mandatory Physical Cohorts | Optional / Extended Cohorts | Minimum Gate Objective |
| :--- | :--- | :--- | :--- | :--- |
| **P1 (Baseline Preview & JPEG Capture)** | **4 Mandatory:** `EMU-23`, `EMU-29`, `EMU-37`, `EMU-NOCAM` | **Minimum 2 Mandatory:**<br>1. At least one older/budget device (`PHY-C1` or `PHY-C2`)<br>2. At least one modern multi-camera device (`PHY-C3` or `PHY-C4`) | `EMU-28`, `PHY-C5`, `PHY-C6` | Prove real CameraX `Preview + ImageCapture` JPEG bind (`baselineStillSession(OutputFormat.JPEG, current)`), permission recovery (`CameraReducer`), 0/90/180/270 orientation, API 23–28 (`CaptureOutcome.Retained`) vs 29+ (`CaptureOutcome.Published`) storage split, and first measured capability reports |
| **MVP (Daily Photo + SDR Video)** | **All 5:** `EMU-23`, `EMU-28`, `EMU-29`, `EMU-37`, `EMU-NOCAM` | **4 Mandatory:** `PHY-C1`, `PHY-C2`, `PHY-C3`, `PHY-C4` (`>= 2` OEM families) | `PHY-C5`, `PHY-C6` | Certify everyday Photo controls (`FocusCapability`, `ExposureCompensation`, `PhysicalLensRoute`, `ZoomCapability`) + uninterrupted 10-minute `1080p/30` (or verified fallback `720p/30`) SDR video |
| **1.0 Release (Pro, RAW, Extensions & Adaptive Engine)** | **All 5:** `EMU-23`..`EMU-NOCAM` | **5 Mandatory:** `PHY-C1` through `PHY-C5` (`>= 3` distinct OEM HAL families) | `PHY-C6` (Mandatory **if** official Foldable / External UVC camera support is claimed in release notes) | Certify per-lens `RAW_DNG` (`BASELINE_RAW` & `RAW_BYPASSES_PROCESSING`), `Pro Photo` (`ManualExposure`), verified Extensions, qualified multi-frame `PrecisionEngine` recipes (`RecipeQualification`), and [QUALITY_GATES.md](../architecture/QUALITY_GATES.md) 1,000-capture / 10,000-session reliability |

### 2.2 Emulator Verification Matrix (5 Cohorts — Plumbing, Lifecycle & API Splits)

Emulators verify manifest/APK installability, permission state transitions, UI layout scaling, rotation, process-death recovery, and storage API branching. **Emulators cannot certify physical sensor quality, HAL stream combinations, real thermal throttling, or optical lens switching.**

| Cohort ID | Target API / OS | System Image Profile | Milestone Requirement | Primary Verification Scope | P0 Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **EMU-23** | API 23 (Android 6.0) | x86_64, 2 GB RAM, Simulated Camera | **Mandatory (P1+)** | `minSdk 23` install/launch, runtime `CAMERA` permission, legacy `WRITE_EXTERNAL_STORAGE` grant/denial + `CaptureOutcome.Retained` (`APP_PRIVATE_DURABLE`) + SAF export, `ThermalState.UNKNOWN` (`FallbackReason.THERMAL_UNKNOWN` when evaluating qualified recipes; `NATURAL` runs without fallback) | `NOT RUN` |
| **EMU-28** | API 28 (Android 9.0) | x86_64, 3 GB RAM, Simulated Multi-Cam | Optional (P1) / **Mandatory (MVP+)** | Upper boundary of legacy storage (`maxSdkVersion 28`), initial multi-camera API (`physicalCameraIds`), absent `PowerManager` thermal status | `NOT RUN` |
| **EMU-29** | API 29 (Android 10) | x86_64, 4 GB RAM, Scoped Storage | **Mandatory (P1+)** | First API with owned `PENDING_MEDIASTORE` (`MediaStore.IS_PENDING`) atomic publication (`CaptureOutcome.Published`) and `PowerManager.getCurrentThermalStatus()` | `NOT RUN` |
| **EMU-37** | API 37 (Android 17 Base) | x86_64, 4 GB RAM, Phone + Foldable (`sw >= 600dp`) | **Mandatory (P1+)** | `targetSdk 37` build config compliance, `dataExtractionRules` cloud/transfer exclusion, unrestricted large-screen orientation/resizing behavior (`MainActivity` is unlocked in `AndroidManifest.xml`; runtime rotation/window-size adaptation is tested in P1+) | `NOT RUN` |
| **EMU-NOCAM** | API 34+ | x86_64, 0 Cameras (`cameraIdList = []`) | **Mandatory (P1+)** | Graceful `uses-feature required="false"` installation and empty-camera error state (`PreviewLifecycle.ERROR` with retry) | `NOT RUN` |

### 2.3 Physical Device Cohort Matrix (6 Cohorts — HAL, Sensor, Thermal & Quality Truth)

No specific retail model is pre-certified in this table. When physical devices are provisioned, each device is assigned a redacted `deviceClassAlias` (e.g., `PHY-C3-OEM_A-01`) and linked to its captured capability report.

| Cohort ID | Device Tier & RAM | API / OS Range | Milestone Requirement | HAL Diversity to Probe (Never Assume from HardwareLevel) | Mandatory Acceptance & Benchmark Gates | P0 Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **PHY-C1 (Legacy / Entry)** | Entry / Low-RAM (`2–3 GB` RAM) | API 23–28 (Android 6–9) | **P1 (C1 or C2)** / **Mandatory (MVP+)** | Probe exact JPEG/YUV streams, `FocusType.FIXED` vs `VARIABLE`, flash, and legacy storage; `ThermalState.UNKNOWN` on API <29; tight heap budget | Cold/warm start, `BASELINE_JPEG` reliability, legacy storage + `CaptureOutcome.Retained` SAF export, 100-shot memory stability without OOM, fixed-focus handling | `NOT RUN` |
| **PHY-C2 (Budget / Mid-Range)** | Budget / Mid-Range (`4–6 GB` RAM) | API 29–33 (Android 10–13) | **P1 (C1 or C2)** / **Mandatory (MVP+)** | Probe per-camera `SessionConfiguration` tuples, budget hardware video encoders, and `PowerManager` thermal callbacks; do not assume auxiliary lenses are exposed | `MediaStore.IS_PENDING` transaction, `1080p/30` (or verified fallback `720p/30`) 10-min SDR video stability, thermal fallback (`THERMAL_UNQUALIFIED` / `THERMAL_THROTTLED`) to `Natural` | `NOT RUN` |
| **PHY-C3 (High Capability — OEM Family A)** | Mainstream / Flagship (`8–12 GB` RAM), e.g., Pixel / AOSP-near HAL | API 34–37 (Android 14–17) | **P1 (C3 or C4)** / **Mandatory (MVP+)** | Independently probe each logical/physical camera ID for `Preview + JPEG`, `Preview + YUV`, `Preview + RAW`, `ControlCapabilities`, and Extensions | Full per-camera capability probe, still + video verification, shutter/preview latency gates, controlled IQ comparison | `NOT RUN` |
| **PHY-C4 (High Capability — OEM Family B)** | Mainstream / Flagship (`8–16 GB` RAM), e.g., Samsung OneUI HAL | API 33–36 | **P1 (C3 or C4)** / **Mandatory (MVP+)** | Probe custom OEM HAL behavior, verified `PhysicalLensRoute` vs logical `ZoomCapability`, extension session bind/cancel latency, and front-camera independence | Verify lens-switching rules, extension fallback stability, EXIF orientation across 0/90/180/270, front-camera feature independence | `NOT RUN` |
| **PHY-C5 (Mid/High Capability — OEM Family C)** | Mid/High (`6–12 GB` RAM), e.g., Xiaomi / Motorola / Oppo / Sony HAL | API 31–36 | Optional (P1/MVP) / **Mandatory (1.0)** | Probe MediaTek Dimensity / Qualcomm Snapdragon ISP `YUV_420_888` row/pixel stride padding, `ManualExposure` / `ExposureCompensation` step ranges, and DNG metadata | Verify arbitrary `YUV_420_888` row/pixel stride handling (`FramePlane`), manual exposure/ISO step ranges, DNG validator compliance | `NOT RUN` |
| **PHY-C6 (Large Screen / Foldable / External)** | Tablet, Foldable, or USB-C UVC Host | API 32–37 | Optional (P1/MVP) / **Gate for Foldable/UVC claims** | Probe front-only or hot-pluggable `Facing.EXTERNAL` camera; dynamic fold/hinge posture transitions and multi-window resizing | Cutout/fold posture transition during preview & recording, external camera hot-unplug recovery (`CAMERA_BUSY`/`CAMERA_DISCONNECTED`) | `NOT RUN` |

---

## 3. Protocol for Collecting Real-Device Evidence

Whenever a physical device is tested in P1+, the engineer or QA tester collects a **Reproducible Device Evidence Bundle** stored locally under `.verification/` (and redacted before committing summary tables).

### 3.1 Read-Only Baseline Inspection & Environment Check (`QA-01`, `QA-02`, `T-15`)

> [!CAUTION]
> **Thermal & Fingerprint Safety Rule (`QA-01`, `T-15`):**
> 1. Normal baseline evidence collection, capability probing, latency benchmarking, and image-quality runs must use **strictly read-only** ADB inspection commands. Never execute `cmd thermalservice override-status` or modify system thermal/power state during baseline or image-quality data collection. Controlled thermal fault injection is isolated in Section 3.4.
> 2. **Never collect or request raw build fingerprints or hardware serials** (never run `getprop ro.build.fingerprint` or `getprop ro.serialno`). Collect only coarse SDK level, Android release version, and SoC family.

1. **Pre-Run Privacy & Environment Check:**
   - Enable **Airplane Mode** (verifies offline-first guarantee).
   - Ensure device battery is `>= 50%` and unplugged from fast-charging during thermal and energy tests.
   - Verify initial thermal readiness using **two separate, independent signals (`QA-02`)**:
     1. **Android OS Thermal Status (`PowerManager` / `thermalservice`):** Must report `THERMAL_STATUS_NONE` / `ThermalState.NOMINAL` on API 29+ (`UNKNOWN` on API 23–28).
     2. **Physical Temperature Telemetry (`dumpsys battery` / external IR thermometer):** Recorded separately in degrees Celsius (`°C`). Never equate a battery or skin temperature value (e.g., `32°C`) with Android's `ThermalState`, because OEM thermal throttling thresholds depend on multiple internal thermistors and SoC headroom.

2. **Read-Only System, Thermal, Battery & Camera HAL Inventory (Host PowerShell):**
   Run only the following **non-destructive, read-only, privacy-safe** ADB queries (never commit device serial numbers):
   ```powershell
   # 1. Read-only coarse OS, API level, SoC class, and system RAM inventory (NO raw build fingerprint or serial)
   adb shell getprop ro.build.version.sdk
   adb shell getprop ro.build.version.release
   adb shell getprop ro.soc.manufacturer
   adb shell getprop ro.soc.model
   adb shell cat /proc/meminfo | Select-String "MemTotal|MemAvailable"

   # 2. Read-only thermal status (API 29+) and separate battery temperature telemetry (QA-01, QA-02)
   adb shell dumpsys thermalservice | Select-String "Current Status|Thermal Status|mStatus"
   adb shell dumpsys battery | Select-String "level|temperature|status"

   # 3. Read-only camera service static summary (redact any device serials/raw IDs before saving summary)
   adb shell dumpsys media.camera > .verification/camera_dumpsys_local.txt
   ```

### 3.2 Proposed Contract v0.2 Diagnostic & Capability Export Envelope (`I-04`, `T-13`, `T-14`)

Per [CAPABILITY_CONTRACT.md](../architecture/CAPABILITY_CONTRACT.md) and [MEDIA_AND_PRIVACY_CONTRACT.md](../architecture/MEDIA_AND_PRIVACY_CONTRACT.md), diagnostic capability exports are designed around a **proposed versioned `0.2` JSON envelope** (`T-13` — this JSON exporter schema is a **proposed P1+ design specification and is not yet implemented in `:core:contracts` or `:app` in P0**) that strictly separates diagnostic reporting from live runtime capability proofs:

> [!IMPORTANT]
> **Diagnostic Export vs. Live Proof Rule (`CAPABILITY_CONTRACT.md`, `T-03`, `T-13`, `T-14`):**
> 1. In `:core:contracts`, `EvidenceOrigin` has **only two** enum values: `SYNTHETIC` and `DEVICE_OBSERVATION`.
> 2. An exported JSON report is **allowlisted diagnostic data only** — it can **never** be imported by `CapabilityProbe` or `PhotoPolicy.select(...)` as a reusable `EvidenceOrigin.DEVICE_OBSERVATION` proof.
> 3. Exports **must exclude** `SessionGeneration.processNonce`, hardware serial numbers, raw build fingerprints, raw unredacted camera IDs, EXIF blobs, `MakerNote`, `ImageDescription`, GPS coordinates, personal filesystem paths, raw exceptions, and image bytes.
> 4. **Synthetic Example Notice (`T-14`):** The JSON payload below is an **illustrative, synthetic documentation schema example** (`"origin": "SYNTHETIC"`, `"exampleStatus": "SYNTHETIC_DOCUMENTATION_EXAMPLE_NOT_MEASURED_EVIDENCE"`). It is **not** a physical device measurement (`0` physical devices were connected in P0).

Illustrative Synthetic Example of Proposed Contract v0.2 Diagnostic Export Envelope (`schemaVersion = "0.2"`):
```json
{
  "schemaVersion": "0.2",
  "exampleStatus": "SYNTHETIC_DOCUMENTATION_EXAMPLE_NOT_MEASURED_EVIDENCE",
  "origin": "SYNTHETIC",
  "appCommitSha": "ba4e9a6fc9090f4c04f0f4051cb6efc20de8abab",
  "deviceClassAlias": "SYNTHETIC-DOC-EXAMPLE-01",
  "sdkInt": 35,
  "runtime": {
    "deviceSoftwareToken": "SYNTHETIC-API35-FIXTURE",
    "runtimeVersion": "CameraX-1.6.0-fixture",
    "driverVersion": "ISP-fixture",
    "accelerator": "CPU"
  },
  "cameraAlias": "rear-primary",
  "facing": "BACK",
  "hardwareLevel": "FULL",
  "generationNumber": 1,
  "features": {
    "RAW": { "support": "VERIFIED", "origin": "SYNTHETIC", "source": "SyntheticFixture" },
    "MANUAL_EXPOSURE": { "support": "VERIFIED", "origin": "SYNTHETIC", "source": "SyntheticFixture" },
    "FLASH": { "support": "VERIFIED", "origin": "SYNTHETIC", "source": "SyntheticFixture" }
  },
  "controls": {
    "zoom": { "minRatio": 1.0, "maxRatio": 8.0, "support": "VERIFIED" },
    "focus": { "type": "VARIABLE", "minimumFocusDistanceDiopters": 10.0, "supportsTapAf": true, "supportsTapAe": true, "support": "VERIFIED" },
    "exposureCompensation": { "minIndex": -12, "maxIndex": 12, "stepNumerator": 1, "stepDenominator": 6, "support": "VERIFIED" },
    "manualExposure": { "minIso": 50, "maxIso": 6400, "minExposureNanos": 125000, "maxExposureNanos": 1000000000, "support": "VERIFIED" },
    "physicalRoutesCount": 2
  },
  "verifiedSessions": [
    {
      "streams": [
        { "role": "PREVIEW", "format": "PRIVATE_PREVIEW", "width": 1920, "height": 1440 },
        { "role": "STILL", "format": "JPEG", "width": 4032, "height": 3024 }
      ],
      "settings": { "dynamicRange": "SDR", "stabilization": false, "extension": "NONE", "highSpeed": false, "sensorMode": "DEFAULT" },
      "support": "VERIFIED"
    }
  ],
  "photoDecision": {
    "output": "JPEG",
    "pipeline": "BASELINE_JPEG",
    "requestedProfile": "PRECISION_ADAPTIVE",
    "plannedProfile": "NATURAL",
    "recipeId": null,
    "fallbackReasons": ["PROFILE_NOT_QUALIFIED"]
  },
  "thermalState": "NOMINAL",
  "sourceTestReference": "SYNTHETIC_SCHEMA_EXAMPLE"
}
```

### 3.3 Non-Overlapping Memory & Split Lease Accounting Protocol (`QA-03`, `T-10`, `T-11`)

> [!IMPORTANT]
> **No Memory Double-Counting & Split Lease Accounting Rules (`QA-03`, `T-10`, `T-11`):**
> 1. Android's `TOTAL PSS` reported by `dumpsys meminfo` is an aggregate that **already includes** `Java Heap PSS`, `Native Heap PSS`, and `Graphics PSS`. Never sum `TOTAL PSS + Native Heap + Graphics` into a composite number.
> 2. `CameraReducer` is a pure state machine that emits `CameraEffect`s and closes no `FrameLease` directly (`T-10`). Deterministic `FrameLease.close()` is a P1+ camera-adapter and processing-worker obligation.
> 3. Because `CameraReducer` allows post-exposure background processing (`state.photo.processing == ProcessingState.RUNNING`) and saving (`MediaSavingState.WRITING`) to finish after `CameraEvent.Backgrounded` suspends the preview (`state.preview == PreviewLifecycle.SUSPENDED` + `CameraEffect.RELEASE_CAMERA`), lease accounting must separate **camera-owned leases** from **processing-worker leases** (`T-11`).

Record the following metrics as **separate, distinct columns** at baseline (`PreviewLifecycle.ACTIVE`, `!photo.busy`) and after shots 1, 25, 50, 75, and 100 via `adb shell dumpsys meminfo com.precisioncam.app`:

| Metric Column | Source in `dumpsys meminfo` / App Telemetry | What It Measures | Gate Criterion |
| :--- | :--- | :--- | :--- |
| **`Java Heap PSS (KB)`** | `App Summary -> Java Heap:` (PSS) | Managed Kotlin/Compose/CameraX object allocations | No unbounded growth across 100 captures |
| **`Native Heap PSS (KB)`** | `App Summary -> Native Heap:` (PSS) | Native C++/JNI/allocator heap buffers | Stays within reserved `WorkloadBudget.processingMemoryBytes`; returns to baseline after capture |
| **`Graphics PSS (KB)`** | `App Summary -> Graphics:` (PSS / GL mtrack) | `Surface`, `ImageReader`, `HardwareBuffer`, and GPU allocations | Bounded by active stream count; no leaked surfaces on rebind |
| **`TOTAL PSS (KB)`** | `App Summary -> TOTAL PSS:` | Overall proportional memory footprint of the process (inclusive of above categories) | No OOM/ANR; no monotonic leak slope across 100 cycles |
| **`Total RSS (KB)`** | `App Summary -> TOTAL RSS:` (when reported by OS) | Total resident physical memory pages | Reported for diagnostic completeness alongside `TOTAL PSS` |
| **`cameraOwnedLeaseCount`** | In-app `CaptureSession` / CameraX adapter counter | Open camera-session `FrameLease` / `ImageProxy` buffers owned by live preview or active exposure (`ExposureState.EXPOSING`) | **Must equal `0`** immediately after `CameraEffect.RELEASE_CAMERA` (`state.preview in {CLOSED, AWAITING_PERMISSION, SUSPENDED, ERROR}`) and whenever `state.photo.exposure != ExposureState.EXPOSING` |
| **`processingWorkerLeaseCount`** | In-app `PrecisionEngine` worker counter | Open burst/intermediate `FrameLease` buffers held by an in-flight post-exposure `PrecisionEngine` job | **Must equal `0`** whenever `!state.photo.busy`, and if `state.preview == PreviewLifecycle.SUSPENDED` during post-exposure background processing, must return to `0` immediately when `ProcessingCompleted`, `PhotoFailed`, or `CANCEL_OPTIONAL_PROCESSING` finishes |

### 3.4 Controlled Thermal Simulation Protocol (Isolated Fault Injection Only — `QA-01`, `I-03`, `T-07`, `T-08`)

This procedure is executed **exclusively** during test case `AT-PERF-02` (Thermal Governance & Fallback Verification) to test `PhotoPolicy.select(...)`, `WorkloadBudget.assess(...)`, and `CameraReducer.reduce(...)` responses to OS thermal callbacks without physically overheating the battery.
- **Note (`I-03`, `T-07`, `T-08`):**
  - Synthetic ADB thermal overrides verify **contract state transitions and fallback logic only**; they do **not** prove physical thermal safety of a recipe.
  - `PhotoProfile.NATURAL` (and `StillOutput.RAW_DNG`) bypass multi-frame recipe and thermal assessment (`fallbackReasons = emptySet()` under `NOMINAL`, `LIGHT`, `MODERATE`, `UNKNOWN`, and `SEVERE`).
  - When `recipes = emptyList()` (as in the P0 shell), requesting `PRECISION_ADAPTIVE` or `MAXIMUM_QUALITY` returns `FallbackReason.PROFILE_NOT_QUALIFIED` **before** `WorkloadBudget.assess(...)` is called.
  - When an implemented, `DEVICE_OBSERVATION`-qualified recipe with a verified `camera.sessionFor(spec.inputSession, current)` (`PRIVATE_PREVIEW + YUV_420_888`) is under evaluation, `NOMINAL` (0), `LIGHT` (1), and `MODERATE` (2) **each** require explicit presence in `RecipeQualification.measuredThermalStates` (even `NOMINAL` is not automatic; any missing state returns `FallbackReason.THERMAL_UNQUALIFIED`). `SEVERE` (3) always returns `FallbackReason.THERMAL_THROTTLED` (`BASELINE_JPEG`), and `CRITICAL` (4) triggers `UnavailableReason.CRITICAL_THERMAL` / `CameraEvent.CriticalThermal` (preserving `RecoveryState.COOLING_DOWN` across any subsequent `CameraFailed` until `ThermalRecovered` per `d1d6bb2`).
- This script must **never** be run during baseline latency or image-quality testing, and must always reset the thermal service in a `finally` block:

```powershell
try {
    # Inject simulated thermal statuses on API 29+ test device (AT-PERF-02 only)
    adb shell cmd thermalservice override-status 1 # LIGHT
    adb shell cmd thermalservice override-status 2 # MODERATE
    # ... with a qualified recipe fixture, verify THERMAL_UNQUALIFIED when LIGHT/MODERATE is absent from measuredThermalStates, or MULTI_FRAME admission when present and within WorkloadBudget ...
    adb shell cmd thermalservice override-status 3 # SEVERE
    # ... verify THERMAL_THROTTLED baseline enforcement for qualified multi-frame candidates (while NATURAL has empty fallbackReasons) ...
    adb shell cmd thermalservice override-status 4 # CRITICAL
    # ... verify UnavailableReason.CRITICAL_THERMAL, RecordingState.FINALIZING, RELEASE_CAMERA, and RecoveryState.COOLING_DOWN ...
} finally {
    # MANDATORY: Restore real hardware thermal monitoring immediately after test
    adb shell cmd thermalservice reset
    adb shell dumpsys thermalservice | Select-String "Current Status|Thermal Status|mStatus"
}
```

---

## 4. Redaction & Privacy Checklist for Device Reports

Before any device test report is attached to a commit or shared for review, verify all six rules ([MEDIA_AND_PRIVACY_CONTRACT.md](../architecture/MEDIA_AND_PRIVACY_CONTRACT.md)):
- [ ] **No Serial Numbers, Process Nonces, or Unique Hardware IDs:** Strip `ro.serialno`, `ANDROID_ID`, IMEI/MEID, MAC addresses, USB serial strings, and `SessionGeneration.processNonce`.
- [ ] **No Unredacted Build Fingerprints or Raw Camera IDs (`T-15`):** Never collect `ro.build.fingerprint`; record only coarse OS API level, patch/driver token (`RuntimeKey`), and camera aliases (`rear-primary`).
- [ ] **No EXIF Blobs or MakerNotes in Diagnostic Reports:** Keep diagnostic exports strictly to allowlisted v0.2 JSON fields; never embed raw EXIF/MakerNote blobs or image bytes.
- [ ] **No Personal Media or Filenames:** Test corpora use synthetic charts or designated public-safe test scenes stored outside the code repository.
- [ ] **No Geolocation:** Confirm GPS coordinates are absent from all test media and logs.
- [ ] **Truthful Status Tagging:** Every unexecuted row remains `NOT RUN`; every prerequisite blockage is marked `BLOCKED (<reason>)`; every documentation JSON example is labeled `SYNTHETIC`; never extrapolate one lens's `VERIFIED` status to another lens or model.
