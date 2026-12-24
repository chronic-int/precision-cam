# Precision Cam — P1 Physical Device & Emulator Validation Protocol

**Document status:** P1 Lab & Field Validation Protocol — Implementation Ready (Agent B — Antigravity)
**Version:** 1.0 — 2026-10-19
**Branch:** `p1/antigravity-camera-ux` (Started from approved P0 SHA `5030c2648eedda8e81121e0ebd9c9cfcb7878990`)
**Owner:** Antigravity (UX Design & Quality Assurance Lead)
**Technical Lead:** Codex (`P1 — Real Camera Foundation`)
**Aligned contracts:** [QUALITY_GATES.md](../architecture/QUALITY_GATES.md), [CAPABILITY_CONTRACT.md](../architecture/CAPABILITY_CONTRACT.md), [MEDIA_AND_PRIVACY_CONTRACT.md](../architecture/MEDIA_AND_PRIVACY_CONTRACT.md), [DEVICE_TEST_MATRIX.md](DEVICE_TEST_MATRIX.md), [P1_ACCEPTANCE_MATRIX.md](P1_ACCEPTANCE_MATRIX.md), [IMAGE_QUALITY_PROTOCOL.md](IMAGE_QUALITY_PROTOCOL.md)

---

## 1. Purpose & Evidence Integrity Rules

This protocol defines the exact, reproducible step-by-step procedures, ADB commands, instrumentation hooks, and pass/fail gates required to validate Codex's P1 real camera implementation across the 11 target cohorts defined in [DEVICE_TEST_MATRIX.md](DEVICE_TEST_MATRIX.md).

### 1.1 Non-Negotiable Evidence Rules
1. **No Fabricated or Extrapolated Hardware Results:** Until a protocol step is physically executed on the target device or emulator and its raw trace is captured under `.verification/p1/<cohort-id>/`, its status in all reports must remain **`NOT RUN`** (or **`BLOCKED`** if attempted and halted by a named prerequisite).
2. **Emulator vs. Physical Camera Separation:**
   - **Emulator runs (`EMU-23`, `EMU-28`, `EMU-29`, `EMU-37`, `EMU-NOCAM`)** validate APK installability, permission flows, UI layout scaling, storage API branching (`API 23–28` vs `API 29+`), zero-camera recovery, and controlled thermal reducer transitions.
   - **Physical device runs (`PHY-C1/C2` Entry/Mid and `PHY-C3/C4` Flagship — minimum 2 physical cohorts mandatory for P1)** are the **only** valid source for `EvidenceOrigin.DEVICE_OBSERVATION` capability proofs, cold/warm preview latency, shutter-to-exposure latency, real optical focus/flash/lens verification, sensor rotation (`0°/90°/180°/270°`), and sustained memory/thermal stability.
3. **Strict Redaction & Identifier Hygiene (`T-14`, `MEDIA_AND_PRIVACY_CONTRACT.md`):**
   - Never run `adb shell getprop ro.build.fingerprint` or `adb shell getprop ro.serialno` when generating shared validation reports.
   - Record devices using anonymized cohort aliases (`PHY-C2-OEM_A-01`, `PHY-C4-OEM_B-01`), coarse `sdkInt`, Android release version, SoC family, and RAM tier.
   - Never import an exported diagnostic JSON file as a live `EvidenceOrigin.DEVICE_OBSERVATION` proof (`CAPABILITY_CONTRACT.md`).

---

## 2. Phase A: Read-Only Pre-Run Environment & Baseline Inventory (`QA-01`, `QA-02`)

> [!CAUTION]
> **Read-Only Baseline Rule (`QA-01`):** Phase A through Phase F must execute under natural, unmodified device conditions. **Never** run `cmd thermalservice override-status` or battery/power overrides before or during baseline capability, latency, orientation, or memory runs. Controlled thermal fault injection is strictly isolated in **Phase G** at the end of the validation session.

### 2.1 Physical Environment Setup
1. **Offline Privacy Enforcement:** Enable **Airplane Mode** (`Wi-Fi` OFF, `Cellular` OFF, `Bluetooth` OFF) before launching Precision Cam.
2. **Power & Thermal Precondition (`QA-02`):**
   - Battery level `>= 50%`; unplug all USB-PD / fast chargers during latency and memory runs (use wireless ADB or brief low-current data connection if needed, or record charging status explicitly).
   - Record **two independent thermal signals** (`QA-02` — never equate battery/skin temperature in `°C` with Android's `ThermalState`):
     1. **Android OS Thermal Category (`PowerManager` / `thermalservice`):** Must be `THERMAL_STATUS_NONE` (`0` -> `ThermalState.NOMINAL`) on API 29+, or `ThermalState.UNKNOWN` on API 23–28.
     2. **Battery / Ambient Temperature Telemetry:** Record `dumpsys battery` temperature (`tenths of °C`) and room ambient temperature (`20°C–24°C` target) as separate environmental metadata.
3. **Optical Target Setup:** Mount device or target chart at `1.0 m` distance under `500 lux` (`±50 lux`) flicker-free `5000K` illumination with an asymmetric orientation target (`TOP`, `BOTTOM`, `LEFT`, `RIGHT` fiducials and readable text block).

### 2.2 Read-Only Baseline Inventory Script (Host PowerShell)
```powershell
$CohortId = "PHY-C3-OEM_A-01"
$OutDir = ".verification/p1/$CohortId/phase_a_baseline"
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

# 1. Coarse, privacy-safe OS & hardware class (NO ro.build.fingerprint or ro.serialno)
@{
    cohortId         = $CohortId
    timestampUtc     = (Get-Date).ToUniversalTime().ToString("o")
    sdkInt           = (adb shell getprop ro.build.version.sdk).Trim()
    release          = (adb shell getprop ro.build.version.release).Trim()
    socManufacturer  = (adb shell getprop ro.soc.manufacturer).Trim()
    socModel         = (adb shell getprop ro.soc.model).Trim()
    abis             = (adb shell getprop ro.product.cpu.abilist).Trim()
} | ConvertTo-Json | Set-Content "$OutDir/device_class.json"

# 2. System memory & free storage baseline
adb shell cat /proc/meminfo | Select-String "MemTotal|MemAvailable" | Set-Content "$OutDir/meminfo_system.txt"
adb shell df -h /data | Set-Content "$OutDir/storage_df.txt"

# 3. Separate OS thermal status (API 29+) and battery temperature telemetry (QA-01, QA-02)
adb shell dumpsys thermalservice | Select-String "Current Status|Thermal Status|mStatus" | Set-Content "$OutDir/thermal_os_status.txt"
adb shell dumpsys battery | Select-String "level|temperature|status" | Set-Content "$OutDir/battery_telemetry.txt"

# 4. Merged APK permission & backup rule verification (P1-AT-PRIV-01, P1-AT-PRIV-03)
adb shell dumpsys package com.precisioncam.app | Select-String "versionName|versionCode|permission|ALLOW_BACKUP" | Set-Content "$OutDir/package_manifest_check.txt"
```

---

## 3. Phase B: Capability Probe & Per-Camera Independence Protocol (`P1-AT-CAP`, `P1-AT-UNSUP`, `P1-AT-NOCAM`)

### 3.1 Procedure
1. Launch `com.precisioncam.app/.MainActivity` with `CAMERA` permission granted.
2. For each accessible `cameraId` (`Facing.BACK`, `Facing.FRONT`, `Facing.EXTERNAL`):
   - Collect the live `CameraCapabilities` and `ControlCapabilities` snapshot logged/exported for the active `SessionGeneration`.
   - Verify that `camera.baselineStillSession(OutputFormat.JPEG, current)` is non-null and its `SessionVerification.evidence` has `support == Support.VERIFIED`, `origin == EvidenceOrigin.DEVICE_OBSERVATION`, and `generation == current`.
   - Check each optional capability independently (`QA-05` — never infer from `HardwareLevel`):
     - `camera.supports(Feature.FLASH, current)` -> verify Flash icon in Zone 1 is present **if and only if** `true`.
     - `camera.controls.focus?.availableFor(current)` -> verify `FocusType.VARIABLE` (`supportsTapAf == true`) vs `FocusType.FIXED` (`supportsTapAf == false`, `minimumFocusDistanceDiopters == 0.0`).
     - `camera.controls.exposureCompensation?.availableFor(current)` -> verify `minIndex`, `maxIndex`, and rational `EvStep(numerator, denominator)` (`evAt(index)`).
     - `camera.controls.zoom?.availableFor(current)` and `camera.controls.physicalRoutes` -> verify discrete optical pills match **only** verified `PhysicalLensRoute` items, never logical `ZoomCapability` bounds alone.
3. On `EMU-NOCAM` (`cameraIdList = []`), verify the app transitions to `PreviewLifecycle.ERROR` (`UnavailableReason.OUTPUT_NOT_VERIFIED`) and renders the `"No Compatible Camera Detected"` panel with `[ Retry Detection ]`.

---

## 4. Phase C: Readiness, Frame Pacing & Shutter Latency Protocol (`P1-AT-READY`, `P1-AT-SHUT`)

### 4.1 Required Structured Log Events from Codex's P1 Coordinator
To make latency and state-ordering measurements deterministic without relying on screen-recording frame guesses, Codex's P1 coordinator/adapter logs structured monotonic timestamps (`SystemClock.elapsedRealtimeNanos()`) under tag `PrecisionCamTelemetry`:
- `EVENT_OPEN_DISPATCHED gen={number} cam={alias} tNanos={...}`
- `EVENT_PROBE_COMPLETED gen={number} tNanos={...}`
- `EVENT_PREVIEW_STARTED gen={number} tNanos={...}` (emitted strictly on `PreviewView.PreviewStreamState.STREAMING`)
- `EVENT_SHUTTER_ACCEPTED id={captureId} gen={number} tNanos={...}`
- `EVENT_EXPOSURE_COMPLETED id={captureId} tNanos={...}` (emitted strictly on camera sensor capture completion callback)
- `EVENT_SAVE_STARTED id={captureId} tNanos={...}`
- `EVENT_MEDIA_PUBLISHED id={captureId} uri={contentUri} tNanos={...}` (or `EVENT_MEDIA_RETAINED` / `EVENT_PHOTO_FAILED`)

### 4.2 Cold Start (`10` Runs) & Warm Resume (`30` Runs) Procedure
```powershell
# Cold Launch Loop (10 iterations)
for ($i = 1; $i -le 10; $i++) {
    adb shell am force-stop com.precisioncam.app
    Start-Sleep -Seconds 2
    adb logcat -c
    adb shell am start -W -n com.precisioncam.app/.MainActivity | Add-Content "$OutDir/cold_launch_am.txt"
    Start-Sleep -Seconds 3
    adb logcat -d -s PrecisionCamTelemetry:I | Add-Content "$OutDir/cold_launch_telemetry.log"
}

# Warm Resume Loop (30 iterations)
for ($i = 1; $i -le 30; $i++) {
    adb shell input keyevent KEYCODE_HOME
    Start-Sleep -Seconds 1
    adb logcat -c
    adb shell am start -W -n com.precisioncam.app/.MainActivity | Add-Content "$OutDir/warm_resume_am.txt"
    Start-Sleep -Seconds 2
    adb logcat -d -s PrecisionCamTelemetry:I | Add-Content "$OutDir/warm_resume_telemetry.log"
}
```
- **Computation & Proposed Gates ([QUALITY_GATES.md](../architecture/QUALITY_GATES.md)):**
  - `coldStartMillis = (tNanos(EVENT_PREVIEW_STARTED) - tNanos(Activity.onCreate)) / 1_000_000.0` -> Proposed target: `p95 <= 2,000 ms`.
  - `warmResumeMillis = (tNanos(EVENT_PREVIEW_STARTED) - tNanos(Activity.onStart)) / 1_000_000.0` -> Proposed target: `p95 <= 1,000 ms`.
  - **Viewfinder Pacing (`60 s` window):** Collect `adb shell dumpsys gfxinfo com.precisioncam.app framestats` alongside camera preview frame timestamps over a `60 s` active session. Verify sustained negotiated `30 fps` with `<= 1%` inter-frame gaps `> 100 ms`.

### 4.3 Shutter-to-Exposure & Exposure-to-Published Benchmark (`100` Captures)
1. With device on tripod aimed at the `500 lux` target chart (`PreviewLifecycle.ACTIVE`, `PhotoProfile.NATURAL`), trigger `100` captures spaced `3.0 s` apart.
2. For each capture `id`, compute two separate durations:
   - **Shutter Acquisition Latency:** `shutterToExposureMs = (t_EXPOSURE_COMPLETED - t_SHUTTER_ACCEPTED) / 1e6` (Proposed target: `p95 <= 500 ms`).
   - **Media Save/Publication Latency:** `exposureToPublishMs = (t_MEDIA_PUBLISHED - t_EXPOSURE_COMPLETED) / 1e6` (Proposed target: `p95 <= 1,500 ms`).
3. Verify that `PreviewLifecycle` remains `ACTIVE` across all 100 captures and that `>= 99%` (`>= 99/100` in P1 cohort run; `>= 990/1,000` in 1.0 release gate) produce a valid `CaptureOutcome.Published`.

---

## 5. Phase D: JPEG Validity, Orientation (`0°/90°/180°/270°`) & EXIF Privacy Protocol (`P1-AT-JPEG`, `P1-AT-ROT`, `P1-AT-PRIV`)

### 5.1 Four-Angle Orientation Capture Procedure
1. Capture `5` Rear (`Facing.BACK`) and `5` Front (`Facing.FRONT`) photos at each of the four physical device orientations against the asymmetric orientation chart:
   - `0°` (Natural Portrait)
   - `90°` (Landscape Left — top of phone pointing left)
   - `180°` (Upside-Down Portrait)
   - `270°` (Landscape Right — top of phone pointing right)
2. Pull all `40` published JPEGs to `$OutDir/captured_jpegs/` and run the following deterministic Python validation check:
```python
import pathlib, struct
from PIL import Image, ExifTags

FORBIDDEN_EXIF_KEYS = {
    "GPSInfo", "GPSLatitude", "GPSLongitude", "BodySerialNumber",
    "SerialNumber", "CameraOwnerName", "LensSerialNumber"
}
REQUIRED_EXIF_KEYS = {"DateTimeOriginal", "ExifImageWidth", "ExifImageHeight", "Orientation"}

for jpg in sorted(pathlib.Path("captured_jpegs").glob("*.jpg")):
    data = jpg.read_bytes()
    assert len(data) > 32768, f"{jpg.name}: file too small ({len(data)} bytes)"
    assert data[:2] == b"\xff\xd8" and data[-2:] == b"\xff\xd9", f"{jpg.name}: missing SOI/EOI markers"
    with Image.open(jpg) as im:
        im.verify()
    with Image.open(jpg) as im:
        w, h = im.size
        assert w > 0 and h > 0, f"{jpg.name}: invalid dimensions {w}x{h}"
        exif_raw = im.getexif()
        tags = {ExifTags.TAGS.get(k, str(k)): v for k, v in exif_raw.items()}
        missing = REQUIRED_EXIF_KEYS - tags.keys()
        assert not missing, f"{jpg.name}: missing required EXIF tags {missing}"
        leaked = FORBIDDEN_EXIF_KEYS & tags.keys()
        assert not leaked, f"{jpg.name}: leaked forbidden privacy/GPS tags {leaked}"
print("PASS: All captured JPEGs verified for structure, dimensions, orientation tag, and EXIF privacy.")
```

---

## 6. Phase E: Storage Split, Exhaustion & Process-Death Protocol (`P1-AT-STORE`, `P1-AT-FAULT`)

### 6.1 API 29+ `PENDING_MEDIASTORE` Verification (`EMU-29`, `EMU-37`, `PHY-C2..C4`)
1. Confirm zero storage permissions are granted (`adb shell dumpsys package com.precisioncam.app | Select-String "EXTERNAL_STORAGE"` returns nothing on API 29+).
2. Capture a photo and query MediaStore:
   ```powershell
   adb shell content query --uri content://media/external/images/media --projection _id:_display_name:is_pending:size
   ```
3. Verify the published row has `is_pending=0` and `size > 32768`.

### 6.2 API 23–28 Legacy Denial, Private Retention & SAF Export (`EMU-23`, `EMU-28`, `PHY-C1`)
1. Revoke legacy storage permission:
   ```powershell
   adb shell pm revoke com.precisioncam.app android.permission.WRITE_EXTERNAL_STORAGE
   ```
2. Capture 3 photos. Verify:
   - `CameraState.photo.outcome` is `CaptureOutcome.Retained(RecoverableMedia(token, PHOTO, APP_PRIVATE_DURABLE, decodable = true))`.
   - `PrivateMediaInventory.unexportedPrivateMediaCount == 3`.
   - Zone 1 displays `[ ⚠️ 3 Retained Privately · Tap to Save ]` and **never** announces `"Photo saved to gallery"`.
3. Tap the banner, export all 3 photos via Storage Access Framework (`ACTION_CREATE_DOCUMENT`), and verify `unexportedPrivateMediaCount` returns to `0`.

### 6.3 Storage Exhaustion (`< 5 MB`) & Process-Death Mid-Write
1. **Storage Exhaustion:** Create a temporary filler file (`adb shell dd if=/dev/zero of=/sdcard/Download/fill.tmp bs=1M ...`) leaving `< 5 MB` free; trigger shutter; verify `CameraError.STORAGE_FULL` banner and zero 0-byte orphan rows in MediaStore; delete `/sdcard/Download/fill.tmp` immediately in `finally`.
2. **Process Death Mid-Write:** Trigger shutter and execute `adb shell am kill com.precisioncam.app` during `MediaSavingState.WRITING`. Relaunch app and verify that the private journal reconciles cleanly without exposing corrupt partial files.

---

## 7. Phase F: Memory Accounting (`QA-03`) & FrameLease Verification (`T-20`)

### 7.1 Non-Overlapping Memory Measurement Rules (`QA-03`)
Android's `dumpsys meminfo` reports both component PSS buckets (`Java Heap`, `Native Heap`, `Graphics`, `Code`, `Stack`, `Private Other`, `System`) and `TOTAL PSS`. **Never add `TOTAL PSS` to component sub-buckets or sum `Allocated` + `PSS` together.** Record the following four distinct columns at shots `5` (warm baseline), `25`, `50`, `75`, `100`, and `100 + 10s idle`:

| Sample Point | `Java Heap PSS (KB)` | `Native Heap PSS (KB)` | `Graphics PSS (KB)` | `TOTAL PSS (KB)` | `cameraOwnedLeaseCount` | `processingWorkerLeaseCount` |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| Shot 5 (Baseline) | `NOT RUN` | `NOT RUN` | `NOT RUN` | `NOT RUN` | `0` (post-capture) | `0` |
| Shot 25 | `NOT RUN` | `NOT RUN` | `NOT RUN` | `NOT RUN` | `0` | `0` |
| Shot 50 | `NOT RUN` | `NOT RUN` | `NOT RUN` | `NOT RUN` | `0` | `0` |
| Shot 75 | `NOT RUN` | `NOT RUN` | `NOT RUN` | `NOT RUN` | `0` | `0` |
| Shot 100 + 10s GC | `NOT RUN` | `NOT RUN` | `NOT RUN` | `NOT RUN` | `0` | `0` |

### 7.2 Extraction Command
```powershell
adb shell dumpsys meminfo com.precisioncam.app | Select-String "Java Heap:|Native Heap:|Graphics:|TOTAL PSS:"
```

---

## 8. Phase G: Controlled Thermal Simulation Protocol (`QA-01`, `QA-02`)

> [!WARNING]
> **Thermal Simulation Safety Guard (`QA-01`):** Execute Phase G **only** after all baseline, latency, image-quality, and memory tests are complete. Always wrap `cmd thermalservice override-status` inside a PowerShell `try / finally` block that guarantees `adb shell cmd thermalservice reset` executes even if the script is interrupted.

```powershell
try {
    # 1. Simulate SEVERE (4) -> Verify baseline Natural JPEG remains available with Warm indicator
    adb shell cmd thermalservice override-status 4
    Start-Sleep -Seconds 2
    # Record UI & Reducer state under SEVERE

    # 2. Simulate CRITICAL (5) -> Verify immediate transition to SUSPENDED + RecoveryState.COOLING_DOWN + RELEASE_CAMERA
    adb shell cmd thermalservice override-status 5
    Start-Sleep -Seconds 2
    # Verify Open and Retry are rejected while thermalBlocked == true

    # 3. Restore NOMINAL (0) -> Verify ThermalRecovered + automatic Open resumes PreviewLifecycle.ACTIVE
    adb shell cmd thermalservice override-status 0
    Start-Sleep -Seconds 3
} finally {
    adb shell cmd thermalservice reset
    adb shell dumpsys thermalservice | Select-String "Current Status|Thermal Status|mStatus"
}
```

---

## 9. Standardized Evidence Bundle Layout (`.verification/p1/`)

Each completed cohort validation run must store its raw local artifacts under `.verification/p1/<cohort-id>/` (git-ignored for raw media/dumps, with redacted summary metrics committed to `docs/qa/`):

```text
.verification/p1/<cohort-id>/
├── phase_a_baseline/
│   ├── device_class.json           # Redacted SDK/OS/SoC/RAM summary (no serial/fingerprint)
│   ├── thermal_os_status.txt       # Read-only OS thermal state
│   ├── battery_telemetry.txt       # Read-only battery temp (separate signal from ThermalState)
│   └── package_manifest_check.txt  # Merged permission & backup verification
├── phase_b_capabilities/
│   ├── rear_capabilities.json      # Redacted per-camera capability & control summary
│   └── front_capabilities.json
├── phase_c_latency/
│   ├── cold_launch_telemetry.log   # 10 cold launches (onCreate -> PreviewStarted)
│   ├── warm_resume_telemetry.log   # 30 warm resumes (onStart -> PreviewStarted)
│   └── shutter_100_telemetry.log   # 100 captures (Shutter -> ExposureCompleted -> MediaPublished)
├── phase_d_jpeg_orientation/
│   └── exif_and_decode_report.json # 40-photo 0/90/180/270 decode & EXIF privacy audit
├── phase_e_storage_recovery/
│   └── storage_split_and_saf.log   # PENDING_MEDIASTORE / APP_PRIVATE_DURABLE / STORAGE_FULL logs
├── phase_f_memory_leases/
│   └── meminfo_100_shots.csv       # Java Heap PSS, Native Heap PSS, Graphics PSS, TOTAL PSS, leases
└── phase_g_thermal_sim/
    └── thermal_override_trace.log  # Isolated SEVERE -> CRITICAL -> NOMINAL + reset verification
```
