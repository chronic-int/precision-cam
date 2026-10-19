# Precision Cam — Device Compatibility & Evidence Collection Matrix

**Document status:** P0 Supporting Deliverable — Final Review Revision (Prompt B — Antigravity)
**Version:** 1.1 — 2026-10-19
**Owner:** Antigravity (UX & Compatibility Lead)
**Aligned contracts:** `docs/architecture/CAPABILITY_CONTRACT.md`, `docs/architecture/QUALITY_GATES.md`, `docs/coordination/BUILD_AND_TEST_RESULTS.md`

---

## 1. Fundamental Compatibility Principles (`QA-05`)

In accordance with `CAPABILITY_CONTRACT.md` and the Shared Product Brief:
1. **Model Names and Hardware Levels Certify Nothing (`QA-05`):**
   - We never claim that a named retail handset exposes RAW, manual sensor controls, multi-camera optical zoom, CameraX Extensions, high-speed video, or NPU acceleration until an actual runtime capability probe (`CameraCapabilities`) and operational session bind (`Support.VERIFIED`) are collected from that specific device and software build.
   - `HardwareLevel` (`LEGACY`, `LIMITED`, `FULL`, `LEVEL_3`, `EXTERNAL`) is recorded as diagnostic context only. **We never assume advanced capabilities exist because a camera reports `FULL` or `LEVEL_3` (for example, `FULL` does not guarantee `Feature.RAW` or a verified 3-stream session), and we never assume capabilities are absent on `LEGACY` or `LIMITED` without per-feature and per-session probing.**
2. **Per-Camera Independence:** A single device frequently exposes different capabilities across its rear primary, ultra-wide, telephoto, and front cameras. Capabilities and verified sessions are tracked independently per `cameraId` and invalidated on every `bindingGeneration` change.
3. **Current P0 Hardware Status:** As documented in `BUILD_AND_TEST_RESULTS.md`, ADB device inventory returned `0` connected physical devices and `0` running emulators during P0. All emulator and physical cohort slots below are truthfully recorded as **`NOT RUN`**.

---

## 2. Target Test Cohorts & Milestone Requirements (`QA-04`)

Testing is organized across **11 total cohorts** (**5 Emulator Cohorts** + **6 Physical Device Cohorts**) spanning API levels (`minSdk 23` through `targetSdk 37`), memory tiers, thermal API boundaries, and OEM HAL diversity (`>= 3` distinct OEM software/ISP families).

### 2.1 Milestone Gating: Mandatory vs. Optional Cohorts (`QA-04`)

To prevent ambiguity about which cohorts are required for P1 graduation versus later MVP and 1.0 releases, each cohort is assigned an explicit milestone requirement level:

| Milestone | Mandatory Emulator Cohorts | Mandatory Physical Cohorts | Optional / Extended Cohorts | Minimum Gate Objective |
| :--- | :--- | :--- | :--- | :--- |
| **P1 (Baseline Preview & JPEG Capture)** | **4 Mandatory:** `EMU-23`, `EMU-29`, `EMU-37`, `EMU-NOCAM` | **Minimum 2 Mandatory:**<br>1. At least one older/budget device (`PHY-C1` or `PHY-C2`)<br>2. At least one modern multi-camera device (`PHY-C3` or `PHY-C4`) | `EMU-28`, `PHY-C5`, `PHY-C6` | Prove real CameraX `Preview + ImageCapture` JPEG bind, permission recovery, 0/90/180/270 orientation, API 23–28 vs 29+ storage split, and first `"0.1-measured"` capability reports |
| **MVP (Daily Photo + SDR Video)** | **All 5:** `EMU-23`, `EMU-28`, `EMU-29`, `EMU-37`, `EMU-NOCAM` | **4 Mandatory:** `PHY-C1`, `PHY-C2`, `PHY-C3`, `PHY-C4` (`>= 2` OEM families) | `PHY-C5`, `PHY-C6` | Certify everyday Photo controls (AF/AE, EV, lens switch, zoom) + uninterrupted 10-minute `1080p/30` (or verified lower profile) SDR video |
| **1.0 Release (Pro, RAW, Extensions & Adaptive Engine)** | **All 5:** `EMU-23`..`EMU-NOCAM` | **5 Mandatory:** `PHY-C1` through `PHY-C5` (`>= 3` distinct OEM HAL families) | `PHY-C6` (Mandatory **if** official Foldable / External UVC camera support is claimed in release notes) | Certify per-lens `RAW_DNG`, `Pro Photo` manual controls, verified Extensions, multi-frame `PrecisionEngine`, and `QUALITY_GATES.md` 1,000-capture / 10,000-session reliability |

### 2.2 Emulator Verification Matrix (5 Cohorts — Plumbing, Lifecycle & API Splits)

Emulators verify manifest/APK installability, permission state transitions, UI layout scaling, rotation, process-death recovery, and storage API branching. **Emulators cannot certify physical sensor quality, HAL stream combinations, real thermal throttling, or optical lens switching.**

| Cohort ID | Target API / OS | System Image Profile | Milestone Requirement | Primary Verification Scope | P0 Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **EMU-23** | API 23 (Android 6.0) | x86_64, 2 GB RAM, Simulated Camera | **Mandatory (P1+)** | `minSdk 23` install/launch, runtime `CAMERA` permission, legacy `WRITE_EXTERNAL_STORAGE` grant/denial + SAF fallback, `ThermalState.UNKNOWN` baseline admission | `NOT RUN` |
| **EMU-28** | API 28 (Android 9.0) | x86_64, 3 GB RAM, Simulated Multi-Cam | Optional (P1) / **Mandatory (MVP+)** | Upper boundary of legacy storage (`maxSdkVersion 28`), initial multi-camera API (`physicalCameraIds`), absent `PowerManager` thermal status | `NOT RUN` |
| **EMU-29** | API 29 (Android 10) | x86_64, 4 GB RAM, Scoped Storage | **Mandatory (P1+)** | First API with `MediaStore.IS_PENDING` atomic publication and `PowerManager.getCurrentThermalStatus()` | `NOT RUN` |
| **EMU-37** | API 37 (Android 17 Base) | x86_64, 4 GB RAM, Phone + Foldable (`sw >= 600dp`) | **Mandatory (P1+)** | `targetSdk 37` compliance, `dataExtractionRules` cloud/transfer exclusion, unrestricted large-screen orientation/resizing behavior | `NOT RUN` |
| **EMU-NOCAM** | API 34+ | x86_64, 0 Cameras (`cameraIdList = []`) | **Mandatory (P1+)** | Graceful `uses-feature required="false"` installation and empty-camera error state (`CameraState.ERROR` with retry) | `NOT RUN` |

### 2.3 Physical Device Cohort Matrix (6 Cohorts — HAL, Sensor, Thermal & Quality Truth)

No specific retail model is pre-certified in this table. When physical devices are provisioned, each device is assigned a redacted `DeviceAlias` (e.g., `PHY-C3-OEM_A-01`) and linked to its captured capability report.

| Cohort ID | Device Tier & RAM | API / OS Range | Milestone Requirement | HAL Diversity to Probe (Never Assume from HardwareLevel) | Mandatory Acceptance & Benchmark Gates | P0 Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **PHY-C1 (Legacy / Entry)** | Entry / Low-RAM (`2–3 GB` RAM) | API 23–28 (Android 6–9) | **P1 (C1 or C2)** / **Mandatory (MVP+)** | Probe exact JPEG/YUV streams, fixed vs variable focus, flash, and legacy storage; `ThermalState.UNKNOWN` on API <29; tight heap budget | Cold/warm start, `BASELINE_JPEG` reliability, legacy storage + SAF fallback, 100-shot memory stability without OOM, fixed-focus handling | `NOT RUN` |
| **PHY-C2 (Budget / Mid-Range)** | Budget / Mid-Range (`4–6 GB` RAM) | API 29–33 (Android 10–13) | **P1 (C1 or C2)** / **Mandatory (MVP+)** | Probe per-camera stream combinations, budget hardware video encoders, and `PowerManager` thermal callbacks; do not assume auxiliary lenses are exposed | `MediaStore.IS_PENDING` transaction, `1080p/30` (or verified fallback `720p/30`) 10-min SDR video stability, thermal fallback to `Natural` | `NOT RUN` |
| **PHY-C3 (High Capability — OEM Family A)** | Mainstream / Flagship (`8–12 GB` RAM), e.g., Pixel / AOSP-near HAL | API 34–37 (Android 14–17) | **P1 (C3 or C4)** / **Mandatory (MVP+)** | Independently probe each logical/physical camera ID for `Preview + JPEG`, `Preview + YUV`, `Preview + RAW`, zoom ratios, and Extensions | Full per-camera capability probe, still + video verification, shutter/preview latency gates, controlled IQ comparison | `NOT RUN` |
| **PHY-C4 (High Capability — OEM Family B)** | Mainstream / Flagship (`8–16 GB` RAM), e.g., Samsung OneUI HAL | API 33–36 | **P1 (C3 or C4)** / **Mandatory (MVP+)** | Probe custom OEM HAL behavior, physical lens switching vs logical zoom, extension session bind/cancel latency, and front-camera independence | Verify lens-switching rules, extension fallback stability, EXIF orientation across 0/90/180/270, front-camera feature independence | `NOT RUN` |
| **PHY-C5 (Mid/High Capability — OEM Family C)** | Mid/High (`6–12 GB` RAM), e.g., Xiaomi / Motorola / Oppo / Sony HAL | API 31–36 | Optional (P1/MVP) / **Mandatory (1.0)** | Probe MediaTek Dimensity / Qualcomm Snapdragon ISP `YUV_420_888` row/pixel stride padding, manual exposure step ranges, and DNG metadata | Verify arbitrary `YUV_420_888` row/pixel stride handling (`FramePlane`), manual exposure/ISO step ranges, DNG validator compliance | `NOT RUN` |
| **PHY-C6 (Large Screen / Foldable / External)** | Tablet, Foldable, or USB-C UVC Host | API 32–37 | Optional (P1/MVP) / **Gate for Foldable/UVC claims** | Probe front-only or hot-pluggable `Facing.EXTERNAL` camera; dynamic fold/hinge posture transitions and multi-window resizing | Cutout/fold posture transition during preview & recording, external camera hot-unplug recovery (`CAMERA_BUSY`/disconnect) | `NOT RUN` |

---

## 3. Protocol for Collecting Real-Device Evidence

Whenever a physical device is tested in P1+, the engineer or QA tester collects a **Reproducible Device Evidence Bundle** stored locally under `.verification/` (and redacted before committing summary tables).

### 3.1 Read-Only Baseline Inspection & Environment Check (`QA-01`, `QA-02`)

> [!CAUTION]
> **Thermal Test Safety Rule (`QA-01`):** Normal baseline evidence collection, capability probing, latency benchmarking, and image-quality runs must use **strictly read-only** ADB inspection commands. Never execute `cmd thermalservice override-status` or modify system thermal/power state during baseline or image-quality data collection. Controlled thermal fault injection is isolated in Section 3.4.

1. **Pre-Run Privacy & Environment Check:**
   - Enable **Airplane Mode** (verifies offline-first guarantee).
   - Ensure device battery is `>= 50%` and unplugged from fast-charging during thermal and energy tests.
   - Verify initial thermal readiness using **two separate, independent signals (`QA-02`)**:
     1. **Android OS Thermal Status (`PowerManager` / `thermalservice`):** Must report `THERMAL_STATUS_NONE` / `ThermalState.NOMINAL` on API 29+ (`UNKNOWN` on API 23–28).
     2. **Physical Temperature Telemetry (`dumpsys battery` / external IR thermometer):** Recorded separately in degrees Celsius (`°C`). Never equate a battery or skin temperature value (e.g., `32°C`) with Android's `ThermalState`, because OEM thermal throttling thresholds depend on multiple internal thermistors and SoC headroom.

2. **Read-Only System, Thermal, Battery & Camera HAL Inventory (Host PowerShell):**
   Run only the following **non-destructive, read-only** ADB queries (replacing `<SERIAL>` locally; **never commit `<SERIAL>`**):
   ```powershell
   # 1. Read-only OS, API level, SoC class, and system RAM inventory
   adb shell getprop ro.build.version.sdk
   adb shell getprop ro.build.version.release
   adb shell getprop ro.soc.manufacturer
   adb shell getprop ro.soc.model
   adb shell cat /proc/meminfo | Select-String "MemTotal|MemAvailable"

   # 2. Read-only thermal status (API 29+) and separate battery temperature telemetry (QA-01, QA-02)
   adb shell dumpsys thermalservice | Select-String "Current Status|Thermal Status|mStatus"
   adb shell dumpsys battery | Select-String "level|temperature|status"

   # 3. Read-only camera service static summary (redact any device serials before saving summary)
   adb shell dumpsys media.camera > .verification/camera_dumpsys_local.txt
   ```

### 3.2 Runtime `CameraCapabilities` JSON Envelope (In-App Probe)
In P1 Task 2, the Android `CapabilityProbe` adapter outputs a structured JSON report per `cameraId` matching `CAPABILITY_CONTRACT.md`:
- `schema`: `"0.1-measured"` (distinct from P0's `"0.1-synthetic"`)
- `appCommitSha`: Exact git commit SHA under test
- `deviceClassAlias`: e.g., `"PHY-C3-OEM_A-01"`
- `sdkInt`: e.g., `35`
- `bindingGeneration`: Monotonic session counter
- `cameraId`: Opaque session ID (`"0"`, `"1"`, etc.)
- `facing`: `BACK` | `FRONT` | `EXTERNAL` | `UNKNOWN`
- `hardwareLevel`: `LEGACY` | `LIMITED` | `FULL` | `LEVEL_3` | `EXTERNAL` | `UNKNOWN` (diagnostic context only)
- `physicalCameraIds`: Set of exposed physical IDs
- `features`: Map of `Feature` -> `{ "support": "UNKNOWN|UNSUPPORTED|ADVERTISED|VERIFIED", "source": "<CameraCharacteristics key / bind check>" }`
- `sessions`: List of tested `SessionCombination` tuples with exact `StreamSpec` dimensions and `Support` status
- `videoProfiles`: List of verified `VideoProfile` tuples (`width`, `height`, `fps`, `mimeType`, `dynamicRange`, `stabilizationEnabled`)
- `selectedRoute` & `fallback`: Result of `PhotoPolicy.select()`

### 3.3 Non-Overlapping Memory & Lease Accounting Protocol (`QA-03`)

> [!IMPORTANT]
> **No Memory Double-Counting Rule (`QA-03`):** Android's `TOTAL PSS` reported by `dumpsys meminfo` is an aggregate that **already includes** `Java Heap PSS`, `Native Heap PSS`, and `Graphics PSS`. Never sum `TOTAL PSS + Native Heap + Graphics` into a composite number.

Record the following metrics as **separate, distinct columns** at baseline (preview idle) and after shots 1, 25, 50, 75, and 100 via `adb shell dumpsys meminfo com.precisioncam.app`:

| Metric Column | Source in `dumpsys meminfo` / App Telemetry | What It Measures | Gate Criterion |
| :--- | :--- | :--- | :--- |
| **`Java Heap PSS (KB)`** | `App Summary -> Java Heap:` (PSS) | Managed Kotlin/Compose/CameraX object allocations | No unbounded growth across 100 captures |
| **`Native Heap PSS (KB)`** | `App Summary -> Native Heap:` (PSS) | Native C++/JNI/allocator heap buffers | Stays within reserved budget; returns to baseline after capture |
| **`Graphics PSS (KB)`** | `App Summary -> Graphics:` (PSS / GL mtrack) | `Surface`, `ImageReader`, `HardwareBuffer`, and GPU allocations | Bounded by active stream count; no leaked surfaces on rebind |
| **`TOTAL PSS (KB)`** | `App Summary -> TOTAL PSS:` | Overall proportional memory footprint of the process (inclusive of above categories) | No OOM/ANR; no monotonic leak slope across 100 cycles |
| **`Total RSS (KB)`** | `App Summary -> TOTAL RSS:` (when reported by OS) | Total resident physical memory pages | Reported for diagnostic completeness alongside `TOTAL PSS` |
| **`activeFrameLeaseCount`** | In-app `PrecisionEngine` / `CaptureSession` counter | Number of borrowed `FrameLease` / `ImageProxy` buffers currently open | **Must equal `0`** whenever `CameraState == PREVIEWING` or `SUSPENDED` |

### 3.4 Controlled Thermal Simulation Protocol (Isolated Fault Injection Only — `QA-01`)

This procedure is executed **exclusively** during test case `AT-PERF-02` (Thermal Transition & Fallback Verification) to test `PhotoPolicy` and `RecordingSession` responses to OS thermal callbacks without physically overheating the battery. It must **never** be run during baseline latency or image-quality testing, and must always reset the thermal service in a `finally` block:

```powershell
try {
    # Inject simulated thermal statuses on API 29+ test device (AT-PERF-02 only)
    adb shell cmd thermalservice override-status 2 # MODERATE
    # ... observe fallback badge and capture decision ...
    adb shell cmd thermalservice override-status 3 # SEVERE
    # ... observe baseline enforcement ...
    adb shell cmd thermalservice override-status 4 # CRITICAL
    # ... verify recording finalization and camera suspension ...
} finally {
    # MANDATORY: Restore real hardware thermal monitoring immediately after test
    adb shell cmd thermalservice reset
    adb shell dumpsys thermalservice | Select-String "Current Status|Thermal Status|mStatus"
}
```

---

## 4. Redaction & Privacy Checklist for Device Reports

Before any device test report is attached to a commit or shared for review, verify all five rules:
- [ ] **No Serial Numbers or Unique Hardware IDs:** Strip `ro.serialno`, `ANDROID_ID`, IMEI/MEID, MAC addresses, and USB serial strings.
- [ ] **No Unredacted Build Fingerprints:** Record OS API level and security patch month/driver family rather than full carrier/user-identifying fingerprints (`CAPABILITY_CONTRACT.md` Line 122).
- [ ] **No Personal Media or Filenames:** Test corpora use synthetic charts or designated public-safe test scenes stored outside the code repository.
- [ ] **No Geolocation:** Confirm GPS coordinates are absent from all test media and logs.
- [ ] **Truthful Status Tagging:** Every unexecuted row remains `NOT RUN`; every prerequisite blockage is marked `BLOCKED (<reason>)`; never extrapolate one lens's `VERIFIED` status to another lens or model.
