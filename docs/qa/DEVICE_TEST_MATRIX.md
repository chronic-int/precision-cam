# Precision Cam — Device Compatibility & Evidence Collection Matrix

**Document status:** P0 Supporting Deliverable (Prompt B — Antigravity)
**Version:** 1.0 — 2026-10-19
**Owner:** Antigravity (UX & Compatibility Lead)
**Aligned contracts:** `docs/architecture/CAPABILITY_CONTRACT.md`, `docs/architecture/QUALITY_GATES.md`, `docs/coordination/BUILD_AND_TEST_RESULTS.md`

---

## 1. Fundamental Compatibility Principle

In accordance with `CAPABILITY_CONTRACT.md` and the Shared Product Brief:
1. **Model Names Certify Nothing:** We never claim that a named retail handset exposes RAW, manual sensor controls, multi-camera optical zoom, CameraX Extensions, high-speed video, or NPU acceleration until an actual runtime capability probe (`CameraCapabilities`) and operational bind (`Support.VERIFIED`) are collected from that specific device and software build.
2. **Per-Camera Independence:** A single phone commonly combines a `LEVEL_3` primary rear camera (supporting RAW and manual exposure), a `LIMITED` ultra-wide camera (fixed focus, no RAW), and a `LIMITED` front camera (no flash, no RAW). Capabilities are tracked per `cameraId` and per `bindingGeneration`.
3. **Current P0 Hardware Status:** As documented in `BUILD_AND_TEST_RESULTS.md`, ADB device inventory returned `0` connected physical devices and `0` running emulators during P0. All emulator and physical cohort slots below are truthfully recorded as **`NOT RUN`**.

---

## 2. Target Test Cohorts (Emulator & Physical Fleet)

To graduate P1 (baseline preview + JPEG capture) and subsequent MVP/1.0 milestones under `QUALITY_GATES.md`, testing is structured across **seven mandatory cohorts** covering API splits (`minSdk 23` through `targetSdk 37`), memory tiers, thermal API availability, and OEM HAL diversity (`>= 3` distinct OEM families).

### 2.1 Emulator Verification Matrix (Plumbing, Lifecycle & API Splits)

Emulators verify manifest/APK installability, permission flows, UI layout scaling, rotation, process-death recovery, and storage API branching. **Emulators cannot certify physical sensor quality, HAL stream combinations, thermal throttling, or real lens switching.**

| Cohort ID | Target API / OS | System Image Profile | Primary Verification Scope | P0 Status |
| :--- | :--- | :--- | :--- | :--- |
| **EMU-23** | API 23 (Android 6.0) | x86_64, 2 GB RAM, Simulated Camera | `minSdk 23` install/launch, runtime `CAMERA` permission, legacy `WRITE_EXTERNAL_STORAGE` grant/denial + SAF fallback, `ThermalState.UNKNOWN` baseline admission | `NOT RUN` |
| **EMU-28** | API 28 (Android 9.0) | x86_64, 3 GB RAM, Simulated Logical Multi-Cam | Upper boundary of legacy storage (`maxSdkVersion 28`), initial multi-camera API (`physicalCameraIds`), absent `PowerManager` thermal status | `NOT RUN` |
| **EMU-29** | API 29 (Android 10) | x86_64, 4 GB RAM, Scoped Storage | First API with `MediaStore.IS_PENDING` atomic publication and `PowerManager.getCurrentThermalStatus()` | `NOT RUN` |
| **EMU-37** | API 37 (Android 17 Base) | x86_64, 4 GB RAM, Phone + Foldable (`sw >= 600dp`) | `targetSdk 37` compliance, `dataExtractionRules` cloud/transfer exclusion, unrestricted large-screen orientation/resizing behavior | `NOT RUN` |
| **EMU-NOCAM** | API 34+ | x86_64, 0 Cameras (`cameraIdList = []`) | Graceful `uses-feature required="false"` installation and empty-camera error state (`CameraState.ERROR` with retry) | `NOT RUN` |

### 2.2 Physical Device Cohort Matrix (HAL, Sensor, Thermal & Quality Truth)

No specific retail device is pre-certified in this table. When physical devices are provisioned in P1, each device is assigned a redacted `DeviceAlias` (e.g., `PHY-TIER1-OEM_A-01`) and linked to its captured capability report.

| Cohort ID | Device Tier & RAM | API / OS Range | Expected HAL Diversity (To Probe, Not Assume) | Mandatory Acceptance & Benchmark Gates | P0 Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **PHY-C1 (Legacy / Entry)** | Entry / Low-RAM (`2–3 GB` RAM) | API 23–28 (Android 6–9) | Typically `LEGACY` or `LIMITED`; single rear + single front camera; `ThermalState.UNKNOWN`; tight heap (`processingMemoryBytes` reserve critical) | Cold/warm start, `BASELINE_JPEG` reliability, legacy storage + SAF fallback, 100-shot memory stability without OOM, fixed-focus handling | `NOT RUN` |
| **PHY-C2 (Budget / Mid-Range)** | Budget / Mid-Range (`4–6 GB` RAM) | API 29–33 (Android 10–13) | Commonly `LIMITED` or partial `FULL`; auxiliary lenses may be hidden from third-party apps or lack RAW; budget hardware video encoders | `MediaStore.IS_PENDING` transaction, `1080p/30` (or fallback `720p/30`) 10-min SDR video stability, thermal `MODERATE`/`SEVERE` fallback to `Natural` | `NOT RUN` |
| **PHY-C3 (Mainstream Flagship — OEM Family A)** | High Capability (`8–12 GB` RAM), e.g., Pixel / AOSP-near HAL | API 34–37 (Android 14–17) | Often exposes `LEVEL_3`, logical zoom ratios (`CONTROL_ZOOM_RATIO_RANGE`), `RAW_SENSOR`, and CameraX Extensions; **must be verified per lens** | Full per-camera capability probe, `Preview + JPEG`, `Preview + YUV`, `Preview + RAW`, `1080p/30` video, shutter/preview latency gates, IQ comparison | `NOT RUN` |
| **PHY-C4 (Mainstream Flagship — OEM Family B)** | High Capability (`8–16 GB` RAM), e.g., Samsung OneUI HAL | API 33–36 | Custom OEM HAL; often restricts high-res or auxiliary physical camera RAW access; custom CameraX Extension behavior | Verify lens-switching rules, extension bind/cancel stability, EXIF orientation across 0/90/180/270, front-camera feature independence | `NOT RUN` |
| **PHY-C5 (Mainstream / Enthusiast — OEM Family C)** | Mid/High Capability (`6–12 GB` RAM), e.g., Xiaomi / Motorola / Oppo / Sony HAL | API 31–36 | Varied MediaTek Dimensity / Qualcomm Snapdragon ISP behavior; vendor-specific YUV row/pixel stride padding | Verify arbitrary `YUV_420_888` row/pixel stride handling (`FramePlane`), manual exposure/ISO step ranges, DNG validator compliance | `NOT RUN` |
| **PHY-C6 (Large Screen / External Camera)** | Tablet, Foldable, or USB-C UVC Host | API 32–37 | Front-only or hot-pluggable `Facing.EXTERNAL` camera; multi-window / dynamic aspect ratio resizing | Cutout/fold posture transition during preview & recording, external camera hot-unplug recovery (`CAMERA_BUSY`/disconnect) | `NOT RUN` |

---

## 3. Protocol for Collecting Real-Device Evidence

Whenever a physical device is tested in P1+, the engineer or QA tester must collect a **Reproducible Device Evidence Bundle** stored locally (and redacted before committing summary tables to `docs/qa/` or `docs/coordination/`).

### 3.1 Step-by-Step Evidence Collection Procedure

1. **Pre-Run Privacy & Environment Check:**
   - Enable **Airplane Mode** (verifies offline-first guarantee).
   - Ensure device battery is `>= 50%`, unplugged from fast-charging during thermal tests, and initial thermal state is `NOMINAL` (`<= 32°C` battery/skin temperature).
   - Confirm no personal photos, accounts, or SIM identifiers are included in diagnostic output.

2. **Collect Redacted System & Camera HAL Inventory (Host PowerShell):**
   Run the following non-destructive read-only ADB queries (replacing `<SERIAL>` locally; **never commit `<SERIAL>`**):
   ```powershell
   # 1. OS, API level, SoC class, and RAM tier (redact ro.serialno / build host)
   adb shell getprop ro.build.version.sdk
   adb shell getprop ro.build.version.release
   adb shell getprop ro.soc.manufacturer
   adb shell getprop ro.soc.model
   adb shell cat /proc/meminfo | Select-String "MemTotal|MemAvailable"

   # 2. Thermal status baseline (API 29+)
   adb shell cmd thermalservice override-status 0 # only after test reset; use dumpsys thermalservice for read

   # 3. Camera service static summary (inspect locally; redact any device serials before saving summary)
   adb shell dumpsys media.camera > .verification/camera_dumpsys_local.txt
   ```

3. **Collect Runtime `CameraCapabilities` JSON Envelope (In-App Probe):**
   In P1 Task 2, the Android `CapabilityProbe` adapter outputs a structured JSON report per `cameraId` matching the schema in `CAPABILITY_CONTRACT.md`:
   - `schema`: `"0.1-measured"` (distinct from P0's `"0.1-synthetic"`)
   - `appCommitSha`: Exact git commit SHA under test
   - `deviceClassAlias`: e.g., `"PHY-C3-OEM_A"`
   - `sdkInt`: e.g., `35`
   - `bindingGeneration`: Monotonic session counter
   - `cameraId`: Opaque session ID (`"0"`, `"1"`, etc.)
   - `facing`: `BACK` | `FRONT` | `EXTERNAL` | `UNKNOWN`
   - `hardwareLevel`: `LEGACY` | `LIMITED` | `FULL` | `LEVEL_3` | `EXTERNAL` | `UNKNOWN`
   - `physicalCameraIds`: Set of exposed physical IDs
   - `features`: Map of `Feature` -> `{ "support": "UNKNOWN|UNSUPPORTED|ADVERTISED|VERIFIED", "source": "<CameraCharacteristics key / bind check>" }`
   - `sessions`: List of tested `SessionCombination` tuples with exact `StreamSpec` dimensions and `Support` status
   - `videoProfiles`: List of verified `VideoProfile` tuples (`width`, `height`, `fps`, `mimeType`, `dynamicRange`, `stabilizationEnabled`)
   - `selectedRoute` & `fallback`: Result of `PhotoPolicy.select()`

4. **Collect Runtime Performance, Memory & Thermal Traces:**
   - **Launch & Shutter Timings:** Extracted from monotonic `SystemClock.elapsedRealtimeNanos()` log markers (`CAMERA_ENTRY`, `BIND_START`, `FIRST_FRAME_RENDERED`, `SHUTTER_TAP_ACCEPTED`, `EXPOSURE_STARTED`, `EXPOSURE_COMPLETED`, `MEDIA_PUBLISHED`).
   - **Memory & Lease Audit:** Extracted after 1, 10, 50, and 100 captures via `adb shell dumpsys meminfo com.precisioncam.app` (recording `TOTAL PSS`, `Native Heap`, `Graphics/GL mtrack`, and in-app `activeFrameLeaseCount == 0`).
   - **DNG & Media Validation:** Verify output files using `ExifInterface`, `MediaMetadataRetriever`, and `dng_validate` (for RAW capable devices).

---

## 4. Redaction & Privacy Checklist for Device Reports

Before any device test report is attached to a commit or shared for review, verify all five rules:
- [ ] **No Serial Numbers or Unique Hardware IDs:** Strip `ro.serialno`, `ANDROID_ID`, IMEI/MEID, MAC addresses, and USB serial strings.
- [ ] **No Unredacted Build Fingerprints:** Record OS API level and security patch month/driver family rather than full carrier/user-identifying fingerprints (`CAPABILITY_CONTRACT.md` Line 122).
- [ ] **No Personal Media or Filenames:** Test corpora use synthetic charts or designated public-safe test scenes stored outside the code repository.
- [ ] **No Geolocation:** Confirm GPS coordinates are absent from all test media and logs.
- [ ] **Truthful Status Tagging:** Every unexecuted row remains `NOT RUN`; every prerequisite blockage is marked `BLOCKED (<reason>)`; never extrapolate one lens's `VERIFIED` status to another lens or model.
