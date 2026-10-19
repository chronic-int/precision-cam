# Precision Cam — Acceptance Test Specification & Execution Ledger

**Document status:** P0 Supporting Deliverable (Prompt B — Antigravity)
**Version:** 1.0 — 2026-10-19
**Owner:** Antigravity (UX & Compatibility Lead)
**Aligned contracts:** `docs/architecture/QUALITY_GATES.md`, `docs/architecture/SYSTEM_ARCHITECTURE.md`, `docs/ux/UX_FOUNDATION.md`, `docs/modes/MODE_SPECIFICATIONS.md`

---

## 1. Status Definitions & Truthfulness Rules

Every test case in this specification uses one of four strict statuses:
- **`PASS`:** Executed on the specified layer (JVM Unit, Emulator, or Physical Device Cohort) with verifiable logs/artifacts matching all expected criteria.
- **`FAIL`:** Executed and violated one or more acceptance criteria.
- **`BLOCKED`:** Attempted, but a named prerequisite (e.g., missing adapter implementation, broken toolchain, hardware defect) prevented completion.
- **`NOT RUN`:** Specified for P1/MVP/1.0 verification, not yet executed in P0.

> [!IMPORTANT]
> **P0 Execution Truth:** In P0, the `core:contracts` pure JVM policy unit suite (`PhotoPolicyTest`, 16 test methods) and the `:app:assembleDebug` + `:app:lintDebug` static checks are **`PASS`**. Because P0 intentionally ships a foundation shell without runtime camera adapters and no physical device or emulator was attached, all runtime emulator and physical acceptance test cases below are recorded as **`NOT RUN`**.

---

## 2. Executed P0 Baseline Verification (`PASS`)

| Test ID | Layer | Scope / Method | Verification Command & Evidence | P0 Status |
| :--- | :--- | :--- | :--- | :--- |
| **AT-P0-01** | JVM Unit | Permission denial blocks all profiles (`NATURAL`, `PRECISION_ADAPTIVE`, `MAXIMUM_QUALITY`) and outputs (`JPEG`, `RAW_DNG`) | `.\gradlew.bat -PcoreOnly=true :core:contracts:test` (`PhotoPolicyTest.permission denial blocks every profile and format`) | **`PASS`** |
| **AT-P0-02** | JVM Unit | `HardwareLevel` (`LEGACY` through `LEVEL_3`) never invents stream or `Feature.RAW` support without `Support.VERIFIED` | `PhotoPolicyTest.hardware level never invents a stream or raw feature` & `advertised and unknown sessions cannot enable capture` | **`PASS`** |
| **AT-P0-03** | JVM Unit | `NATURAL` profile selects `BASELINE_JPEG`; `PRECISION_ADAPTIVE` / `MAXIMUM_QUALITY` fall back with `ENGINE_NOT_VALIDATED`, `YUV_SESSION_NOT_VERIFIED`, or `BUDGET_LIMIT` | `PhotoPolicyTest` (`natural profile keeps baseline`, `advanced profiles fall back when engine is absent`, `individual jpeg support does not imply yuv`) | **`PASS`** |
| **AT-P0-04** | JVM Unit | `RAW_DNG` requires both `Feature.RAW == VERIFIED` and verified `RAW_SENSOR` session; never substitutes JPEG; front camera never inherits rear RAW | `PhotoPolicyTest.raw never silently becomes jpeg and requires both evidence kinds` & `front camera cannot borrow rear evidence` | **`PASS`** |
| **AT-P0-05** | JVM Unit | Non-nominal thermal (`UNKNOWN`, `MODERATE`, `SEVERE`) forces baseline fallback; `CRITICAL` blocks capture; `recordingActive` refuses still rebind | `PhotoPolicyTest.non nominal thermal states keep baseline and critical blocks camera` & `recording refuses still rebind for all profiles` | **`PASS`** |
| **AT-P0-06** | JVM Unit | `WorkloadBudget.permitsBurst()` enforces memory, frame count, and deadline independently and guards against integer/long multiplication overflow | `PhotoPolicyTest.memory frame count and time limits independently fall back` & `budget rejects multiplication overflow and accepts exact boundary` | **`PASS`** |
| **AT-P0-07** | Android Build / Lint | Merged manifest (`minSdk 23`, `targetSdk 37`), zero network/camera/storage permissions in P0 shell, explicit backup/transfer exclusions, 0 lint issues | `.\gradlew.bat :app:assembleDebug :app:lintDebug --console=plain --max-workers=2` (`lint-results-debug.sarif`: 0 issues) | **`PASS`** |

---

## 3. Runtime Acceptance Test Catalog (P1 / MVP / 1.0 Targets — `NOT RUN` in P0)

### 3.1 Camera Launch & Readiness (`AT-LAUNCH`)

| Test ID | Target Layer | Preconditions | Steps | Expected Result & Gate | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **AT-LAUNCH-01** (Cold Launch to Preview) | Physical (`PHY-C1`..`C5`) & Emulator | App force-stopped; `CAMERA` permission granted; `ThermalState.NOMINAL`; Airplane Mode ON | 1. Launch `MainActivity` (`ACTION_MAIN`) 10 times from cold process state.<br>2. Record monotonic timestamps: `CAMERA_ENTRY`, `BIND_START`, `FIRST_FRAME_RENDERED`. | Transitions `CLOSED -> DISCOVERING -> BINDING -> PREVIEWING`. Shutter remains disabled until first frame renders. Cold start `p95 <= 2.0 s` on release cohorts (`QUALITY_GATES.md`). Works 100% offline. | `NOT RUN` |
| **AT-LAUNCH-02** (Warm Resume to Preview) | Physical (`PHY-C1`..`C5`) | App in background (`SUSPENDED`); `CAMERA` permission granted | 1. Bring app to foreground 30 times.<br>2. Measure resume-to-first-frame latency. | Re-verifies permission and accessible cameras; binds verified baseline route; warm start `p95 <= 1.0 s`. | `NOT RUN` |
| **AT-LAUNCH-03** (Camera-less Device Handling) | Emulator (`EMU-NOCAM`) / Physical (`PHY-C6`) | Device/AVD configured with `0` cameras (`cameraIdList` empty) | 1. Install APK (verify `uses-feature required="false"` allows install).<br>2. Launch app and grant permission. | No crash or ANR. Transitions to `CameraState.ERROR` displaying `"No accessible camera detected on this device"` and `[ Retry Detection ]`. | `NOT RUN` |

### 3.2 Permission Denial & Recovery (`AT-PERM`)

| Test ID | Target Layer | Preconditions | Steps | Expected Result & Gate | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **AT-PERM-01** (Initial Denial & Rationale Recovery) | Emulator (`EMU-23`, `EMU-37`) & Physical | Fresh install; `CAMERA` not granted | 1. Launch app; deny `CAMERA` prompt once.<br>2. Observe UI state.<br>3. Tap `[ Grant Camera Access ]` CTA and approve prompt. | On denial, enters `AWAITING_PERMISSION` with calm local-privacy rationale; shutter disabled; **no automatic prompt loop**. On grant, immediately enters `DISCOVERING -> BINDING -> PREVIEWING`. | `NOT RUN` |
| **AT-PERM-02** (Permanent Denial & Settings Return) | Emulator & Physical | User denied `CAMERA` twice / selected `"Don't ask again"` | 1. Observe `AWAITING_PERMISSION` card.<br>2. Tap `[ Open App Settings ]`.<br>3. Grant Camera in OS Settings and press Back to return to app. | Card displays `[ Open App Settings ]` CTA. Returning to app triggers fresh probe in `onResume` and starts preview without requiring app restart. | `NOT RUN` |
| **AT-PERM-03** (Runtime Revocation While Backgrounded) | Emulator (`EMU-29`, `EMU-37`) & Physical | App actively `PREVIEWING`, then backgrounded (`SUSPENDED`) | 1. Open OS Settings and revoke `CAMERA` permission.<br>2. Return to Precision Cam. | Cached `CameraCapabilities` and session evidence are invalidated; app lands cleanly on `AWAITING_PERMISSION` without `SecurityException` crash. | `NOT RUN` |
| **AT-PERM-04** (Microphone Denial Isolation) | Emulator & Physical | `CAMERA` granted; `RECORD_AUDIO` denied | 1. Launch in `Photo` mode and capture 5 photos.<br>2. Switch to `Video` mode and tap Record.<br>3. Select `[ Record Silent Video ]`. | `Photo` mode **never** requests `RECORD_AUDIO`. In `Video` mode, prompts for audio or explicit silent acknowledgement; records valid video with `hasAudio = false` and visible `[ 🔇 Muted ]` badge. | `NOT RUN` |

### 3.3 Lens Switching, Front/Rear Capture & Mode Visibility (`AT-LENS` / `AT-MODE`)

| Test ID | Target Layer | Preconditions | Steps | Expected Result & Gate | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **AT-LENS-01** (Front/Rear Independence & Switch Stress) | Physical (`PHY-C1`..`C5`) | Device with both `BACK` and `FRONT` cameras | 1. Inspect Zone 1 controls (Flash, RAW) on Rear camera.<br>2. Tap `[ ↻ ]` to switch to Front camera.<br>3. Repeat switch 50 times rapidly, capturing 1 photo every 10th switch. | Front camera displays only features `VERIFIED` for the front `cameraId` (e.g., no rear RAW or hardware flash inheritance). `bindingGeneration` increments; serialized coordinator prevents bind/close races; `0` crashes or leaked leases. | `NOT RUN` |
| **AT-LENS-02** (Physical/Logical Optical Lens Pills vs Digital Zoom) | Physical (`PHY-C1` single-lens vs `PHY-C3`/`C4` multi-lens) | Compare single-lens device and multi-lens device | 1. Inspect lens selector bar on single-lens device.<br>2. Inspect lens selector bar on multi-lens device (`0.6x`, `1x`, `3x`). | Single-lens device shows only `1.0x` (plus labeled `Digital Crop` when zoomed). Multi-lens device displays only `VERIFIED` optical crossover ratios/physical lenses. | `NOT RUN` |
| **AT-MODE-01** (Truthful Mode Gating & Unavailability) | Emulator & Physical (`PHY-C1`..`C5`) | Build under test (P1 vs MVP vs 1.0) | 1. Inspect Zone 3 Mode Strip and `More` drawer.<br>2. On a `LIMITED` camera without `Feature.RAW` or `MANUAL_SENSOR`, attempt to select `RAW/DNG` or `Pro Photo`. | Unimplemented future modes never appear as working buttons. Hardware-unsupported modes are disabled/hidden with exact `UnavailableReason` explanation. | `NOT RUN` |

### 3.4 Focus, Exposure & Zoom (`AT-3A`)

| Test ID | Target Layer | Preconditions | Steps | Expected Result & Gate | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **AT-3A-01** (Tap AF/AE, EV Compensation & Lock) | Physical (`PHY-C2`..`C5`) | Variable-focus camera in `PREVIEWING` | 1. Tap dark foreground subject on viewfinder.<br>2. Drag EV slider to `+1.0 EV`, then `-1.0 EV`.<br>3. Long-press (`500 ms`) to engage `AF/AE LOCKED`, pan camera, and capture photo. | Reticle positions at tap point; preview brightness responds monotonically to EV steps; lock holds focus/exposure during pan; `[+1.0 EV]` top pill resets to `0.0 EV` on tap. | `NOT RUN` |
| **AT-3A-02** (Fixed-Focus Sensor Behavior) | Physical (Fixed-focus front or ultra-wide camera) | `LENS_INFO_MINIMUM_FOCUS_DISTANCE == 0.0f` | 1. Tap viewfinder on fixed-focus camera. | Triggers `AE/AWB` metering point and EV slider only; does not display misleading AF hunting animation or failure state. | `NOT RUN` |
| **AT-3A-03** (Pinch & Accessible Discrete Zoom) | Physical & Emulator | `PREVIEWING` | 1. Pinch-to-zoom smoothly from `1.0x` to max zoom.<br>2. Enable TalkBack / Switch Access and adjust zoom using discrete `+` / `-` / step buttons. | Smooth preview scaling; accessible buttons adjust zoom without requiring two-finger gestures. | `NOT RUN` |

### 3.5 Photo Saving, Storage Split & Failure Recovery (`AT-SAVE`)

| Test ID | Target Layer | Preconditions | Steps | Expected Result & Gate | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **AT-SAVE-01** (Exposure vs Save State Separation & 1,000-Shot Gate) | Physical (`PHY-C1`..`C5`) | `PREVIEWING` | 1. Trigger shutter and observe UI states (`CAPTURING` -> `SAVING` -> `Saved`).<br>2. Run automated/scripted 1,000-capture endurance test per release cohort. | Shutter tap -> `CAPTURING` -> `SAVING` (thumbnail spinner, live preview continues) -> `CaptureOutcome.Saved(contentUri)` (thumbnail updates **only** after publication). `>= 99%` valid decodable JPEGs; warm shutter latency `p95 <= 500 ms`, save `p95 <= 1.5 s`. | `NOT RUN` |
| **AT-SAVE-02** (API 29+ `IS_PENDING` Atomic Transaction) | Emulator (`EMU-29`, `EMU-37`) & Physical (`PHY-C2`..`C5`) | API >= 29; zero storage permissions granted | 1. Capture photo and inspect `MediaStore.Images.Media` row during and after write.<br>2. Simulate write failure mid-stream. | Saves to `MediaStore` without storage permission using `IS_PENDING = 1` -> write/verify -> `IS_PENDING = 0`. On unrecoverable write failure, deletes only the failed owned pending row. | `NOT RUN` |
| **AT-SAVE-03** (API 23–28 Legacy Storage & SAF Fallback) | Emulator (`EMU-23`, `EMU-28`) & Physical (`PHY-C1`) | API 23–28; test both with `WRITE_EXTERNAL_STORAGE` granted and denied | 1. Deny `WRITE_EXTERNAL_STORAGE` and capture photo.<br>2. Verify photo is held in app-private temp storage and NOT reported as gallery-published.<br>3. Tap `[ Save to Another Location… ]` and export via SAF. | No data loss on permission denial; SAF exports valid JPEG; persistent banner warns if unexported temp files remain. | `NOT RUN` |
| **AT-SAVE-04** (Storage Full Handling) | Emulator & Physical | Device shared storage filled to `< 5 MB` free | 1. Attempt photo capture. | Emits `CaptureOutcome.Failed(CameraError.STORAGE_FULL, recoverable = true)`; preserves temp data if internal quota allows; shows SAF export / free-space retry sheet; never celebrates a false save. | `NOT RUN` |

### 3.6 Video Recording & Isolation (`AT-VID`)

| Test ID | Target Layer | Preconditions | Steps | Expected Result & Gate | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **AT-VID-01** (10-Minute 1080p/30 SDR Stability & A/V Sync) | Physical (`PHY-C2`..`C5`) | Verified `1080p/30` SDR `VideoProfile`; audio enabled; A/V clapper sync target | 1. Tap Record; verify UI transitions to `RECORDING` only after Recorder `Start` event.<br>2. Record continuously for `10 minutes`.<br>3. Tap Stop and inspect output MP4. | `0` crashes/ANRs; `<= 1%` dropped frames; absolute audio/video sync drift `<= 100 ms` across 10-minute clip (`QUALITY_GATES.md`). | `NOT RUN` |
| **AT-VID-02** (Record-Time Lock & Photo Isolation) | Physical & Unit (`AT-P0-05`) | Active `RECORDING` session | 1. Attempt to switch modes, switch front/rear camera, or trigger a still rebind during recording. | Mode and cross-camera lens switches are locked in UI and rejected by `PhotoPolicy` (`UnavailableReason.RECORDING_ACTIVE`); video stream never stalls on photo work. | `NOT RUN` |

### 3.7 Rotation, Cutouts & Mirroring (`AT-ROT`)

| Test ID | Target Layer | Preconditions | Steps | Expected Result & Gate | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **AT-ROT-01** (0° / 90° / 180° / 270° Orientation & EXIF Integrity) | Physical (`PHY-C1`..`C5`) & Emulator | Asymmetric orientation target chart | 1. Capture rear and front photos holding device at `0°` (Portrait), `90°` (Landscape Left), `180°` (Upside-down), and `270°` (Landscape Right).<br>2. Inspect decoded image and EXIF `TAG_ORIENTATION`. | Every photo displays right-side-up in standard viewers; orientation is applied once (never double-rotated). Controls never overlap display cutouts in any rotation. | `NOT RUN` |
| **AT-ROT-02** (Front Preview Mirror vs Saved Mirror Preference) | Physical (`PHY-C1`..`C5`) | Front camera; subject holding asymmetric text card (`"PRECISION"`) | 1. Verify live preview behaves as a natural mirror.<br>2. Capture with `Save mirrored selfies = OFF` (default).<br>3. Capture with `Save mirrored selfies = ON`. | With setting `OFF`, saved JPEG text `"PRECISION"` reads left-to-right correctly. With setting `ON`, saved JPEG matches mirrored preview. | `NOT RUN` |

### 3.8 Lifecycle Interruptions, Memory & Thermal Fallbacks (`AT-LIFE` / `AT-PERF`)

| Test ID | Target Layer | Preconditions | Steps | Expected Result & Gate | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **AT-LIFE-01** (100x Lifecycle & Interruption Torture) | Physical & Emulator | Active preview / capture / recording | 1. Execute 100 sequences across: Home/Recents during `PREVIEWING`, Home during `CAPTURING`/`SAVING`, screen lock during `RECORDING`, split-screen resize, and simulated `kill -9` process death. | `100/100` sequences recover cleanly to `PREVIEWING` (or actionable state) on return. Interrupted recordings finalize valid media before surface release. Next launch reconciles any stale `IS_PENDING` rows. | `NOT RUN` |
| **AT-PERF-01** (100-Capture Memory & Lease Leak Audit) | Physical (`PHY-C1`..`C5`) | `PREVIEWING` | 1. Capture 100 back-to-back photos.<br>2. Record `dumpsys meminfo` PSS, Native Heap, Graphics memory, and active `FrameLease` count at shots 1, 25, 50, 75, 100. | `0` OOMs/ANRs; `activeFrameLeaseCount` returns to `0` after every save/cancel; PSS and Native Heap stay bounded within `WorkloadBudget` without monotonic leak growth. | `NOT RUN` |
| **AT-PERF-02** (Thermal Transition & Fallback Hysteresis) | Physical (`PHY-C2`..`C5`) & ADB `thermalservice` override | `Precision Adaptive` or `Maximum Quality` selected | 1. Inject/reach `MODERATE` and `SEVERE` thermal status; verify capture decision.<br>2. Inject `CRITICAL` during `RECORDING` and `PREVIEWING`.<br>3. Restore `NOMINAL` and verify hysteresis. | At `MODERATE`/`SEVERE`, drops optional analysis/burst and displays `ADP -> NAT` fallback badge. At `CRITICAL`, finalizes recording, releases camera, and shows thermal protection screen until sustained cool-down. | `NOT RUN` |
