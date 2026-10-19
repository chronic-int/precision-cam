# Precision Cam — Product, Engineering & QA Risk Register

**Document status:** P0 Supporting Deliverable (Prompt B — Antigravity)
**Version:** 1.0 — 2026-10-19
**Owner:** Antigravity (UX & Compatibility Lead)
**Aligned contracts:** `docs/coordination/P0_STATUS_AND_HANDOFF.md`, `docs/architecture/SYSTEM_ARCHITECTURE.md`, `docs/architecture/QUALITY_GATES.md`

---

## 1. Severity Rating Definitions

- **`CRITICAL`:** Blocks core capture, causes user media loss, violates local-first privacy, or produces crashes/ANRs on target cohorts. Must be resolved before milestone release.
- **`HIGH`:** Major UX deception (e.g., placebo controls, false save confirmation), hardware compatibility failure across common OEMs, or missed latency/stability gate. Must be mitigated in P1/MVP.
- **`MEDIUM`:** Degraded experience on specific API levels or secondary lenses with a working fallback route.
- **`LOW`:** Polish, cosmetic, or post-1.0 research risk with zero impact on P1/MVP core capture.

---

## 2. Categorized Risk Matrix

### 2.1 UX & Ergonomics Risks

| ID | Risk & Trigger Condition | Likelihood | Impact | Severity | Mitigation Strategy | Verification Ref | Owner |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **R-UX-01** | **Premature "Saved" Feedback Losses:** Celebrating a photo save on shutter click before `MediaStore` write completes causes silent photo loss if the user force-closes the app or runs out of storage. | Medium | Critical | **`CRITICAL`** | Separate `CAPTURING`, `SAVING`, and `CaptureOutcome.Saved(contentUri)`. Never update gallery thumbnail or announce `"Photo saved"` until `IS_PENDING = 0` or file verification succeeds (`UX_FOUNDATION.md` §5.2). | `AT-SAVE-01`, `AT-SAVE-02` | Codex (Media) / Antigravity (UX) |
| **R-UX-02** | **Placebo Processing Profile Toggle:** Exposing `Precision Adaptive` and `Maximum Quality` as distinct active options before a multi-frame engine or distinct recipes exist misleads users. | High | High | **`HIGH`** | Default to `Natural` in P1/MVP; surface explicit `ADP -> NAT (Engine not active)` badge whenever `PhotoDecision.Available.fallback != null` (`P0_REVIEW_FOR_CODEX.md` Finding C-02). | `AT-P0-03`, `AT-MODE-01` | Codex / Antigravity |
| **R-UX-03** | **Cutout / Curved-Edge Control Occlusion:** Punch-hole cameras or waterfall edges on modern `20:9` phones obscure top-bar flash/settings buttons or landscape rails. | Medium | Medium | **`MEDIUM`** | Enforce `WindowInsets.safeDrawing` + `WindowInsets.displayCutout` padding across Zone 1 and Zone 4 in both portrait and landscape (`DESIGN_SYSTEM.md` §4.3). | `AT-ROT-01` | Antigravity / UI Assignee |
| **R-UX-04** | **200% Font Scale Overflow:** Accessibility `fontScale = 2.0f` truncates recovery buttons (`Open Settings`, `Export Temp Photo`) or covers the viewfinder. | Medium | Medium | **`MEDIUM`** | Wrap recovery/settings buttons in vertical `FlowRow`/`Column` at `fontScale > 1.3f`; cap compact floating viewfinder pills at `1.35x` with long-press large readout (`DESIGN_SYSTEM.md` §3). | `QUALITY_GATES.md` (Accessibility) | Antigravity / UI Assignee |

### 2.2 Android & HAL Fragmentation Risks

| ID | Risk & Trigger Condition | Likelihood | Impact | Severity | Mitigation Strategy | Verification Ref | Owner |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **R-HAL-01** | **Zero Physical Devices Attached in P0:** All sensor, HAL, stream-combination, RAW, and thermal behaviors are currently `NOT RUN` on real hardware. | Certain (P0) | High | **`HIGH`** | Treat all P0 policy tests as synthetic; block P1 graduation until `PHY-C1`..`C5` physical cohorts are executed and capability JSON reports collected (`DEVICE_TEST_MATRIX.md`). | `AT-LAUNCH-01`..`AT-PERF-02` | Owner / QA / Codex |
| **R-HAL-02** | **Advertised Stream Combination Failure:** `StreamConfigurationMap` advertises `YUV_420_888` or `RAW_SENSOR` sizes that fail at `createCaptureSession` bind time on specific OEM HALs. | High | High | **`HIGH`** | Distinguish `Support.ADVERTISED` from `Support.VERIFIED`; only offer capture after the exact session binds; automatically attempt one simpler baseline (`Preview + JPEG`) on bind failure (`CAPABILITY_CONTRACT.md`). | `AT-P0-02`, `AT-MODE-01` | Codex |
| **R-HAL-03** | **Auxiliary / Physical Lens Restrictions:** OEMs often hide telephoto/ultra-wide physical IDs from third-party apps or crash if opened directly rather than via logical `CONTROL_ZOOM_RATIO`. | High | Medium | **`MEDIUM`** | Prefer CameraX logical camera + verified `CONTROL_ZOOM_RATIO_RANGE` on API 30+; never assume physical IDs are independently openable; label unverified zoom as `Digital Crop`. | `AT-LENS-02` | Codex |
| **R-HAL-04** | **Arbitrary `YUV_420_888` Row & Pixel Strides:** MediaTek, Exynos, and older Snapdragon HALs pad `U`/`V` planes with non-contiguous row strides or semi-planar `pixelStride == 2`, corrupting naive `NV21`/`I420` readers. | High | High | **`HIGH`** | Enforce `FramePlane(bytes, rowStride, pixelStride)` contract across all processing stages (`PRECISION_ENGINE_CONTRACT.md` §3); test on `PHY-C5` across diverse SoCs. | `QUALITY_GATES.md` (Formats) | Codex |
| **R-HAL-05** | **CameraX Extensions Instability / Latency:** Vendor extensions (`BOKEH`, `NIGHT`, `HDR`) can stall session bind, drop preview FPS, or lack cancellation support. | Medium | Medium | **`MEDIUM`** | Pin CameraX `1.6.2+` (avoiding the Nov 2026 `<=1.5` cutoff); measure bind latency per camera; immediately disable a failing extension and offer 1-tap plain `Photo` fallback. | `MODE_SPECIFICATIONS.md` (Modes 3 & 6) | Codex |
| **R-HAL-06** | **API 23–28 Legacy Runtime & Storage Split:** Older devices lack `MediaStore.IS_PENDING` and `PowerManager` thermal status (`ThermalState.UNKNOWN`). | High (on C1) | Medium | **`MEDIUM`** | Implement dedicated API 23–28 `WRITE_EXTERNAL_STORAGE` + app-private temp + SAF export flow; default `ThermalState.UNKNOWN` to safe `BASELINE_JPEG`. | `AT-SAVE-03`, `EMU-23` | Codex |

### 2.3 Image Quality & Truthfulness Risks

| ID | Risk & Trigger Condition | Likelihood | Impact | Severity | Mitigation Strategy | Verification Ref | Owner |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **R-IQ-01** | **Multi-Frame Ghosting on Moving Subjects:** Merging bursts on walking subjects, kids, or foliage in low light creates double edges or motion smears. | High (1.0+) | High | **`HIGH`** | Require robust patch-wise motion rejection against the reference anchor frame; fall back to `ProcessingOutcome.UseOriginal` when alignment confidence drops (`PRECISION_ENGINE_CONTRACT.md` Line 100). | `IQ-S05` | Codex |
| **R-IQ-02** | **Neural / Sharpening Hallucination:** Aggressive super-resolution or denoise invents fake text characters, plastic skin, or artificial ringing halos. | Medium (Later) | Critical | **`CRITICAL`** | Hard gate in `IMAGE_QUALITY_PROTOCOL.md` (`D7` & `IQ-S06`): any invented text or facial feature immediately disqualifies the model/recipe; enforce `<= 10%` edge overshoot limit. | `IQ-S02`, `IQ-S03`, `IQ-S06` | Codex / QA |
| **R-IQ-03** | **Corrupt or Uncalibrated DNG Output:** Writing a `.dng` without matched `TotalCaptureResult` color matrices, black levels, or active array crop renders unusable pink/black files in Lightroom/RawTherapee. | Medium | High | **`HIGH`** | Require matched timestamp `CaptureResult` + `DngCreator` validation; fail explicitly (`CameraError.CAPTURE_FAILED`) rather than writing incomplete DNGs or substituting JPEG. | `AT-P0-04`, `IQ-S07` | Codex |

### 2.4 Privacy & Security Risks

| ID | Risk & Trigger Condition | Likelihood | Impact | Severity | Mitigation Strategy | Verification Ref | Owner |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **R-PRIV-01** | **Accidental Cloud Backup or Device Transfer of Private Captures:** App-private temporary photos (from storage-full or API 23–28 permission denial) get uploaded by OS Auto Backup. | Low (Fixed in P0) | High | **`HIGH`** | Mitigated in P0 (`ec0c6c1`): `allowBackup="false"`, `fullBackupContent="false"`, and `data_extraction_rules.xml` excluding all domains. Maintain in all future modules. | `AT-P0-07` | Codex |
| **R-PRIV-02** | **HAL-Injected Serial / MakerNote Leakage in Diagnostic Reports:** Device capability reports or test corpora include unique hardware serials or full build fingerprints. | Medium | Medium | **`MEDIUM`** | Redact build fingerprints to OS/API/driver class; strip serials and MakerNotes from any shared diagnostic bundle (`DEVICE_TEST_MATRIX.md` §4 & Finding C-07). | `QUALITY_GATES.md` (Privacy) | Codex / QA |
| **R-PRIV-03** | **Unexported App-Private Temp Captures Lost on Uninstall (API 23–28):** User denies storage permission on Android 6–9, takes photos into app-private cache, and later uninstalls app thinking photos are in shared Gallery. | Medium | High | **`HIGH`** | Never report app-private temp files as `CaptureOutcome.Saved`; display persistent warning banner with 1-tap SAF export (`UX_FOUNDATION.md` §6.4 & Finding C-07). | `AT-SAVE-03` | Codex / Antigravity |

### 2.5 Performance, Memory & Thermal Risks

| ID | Risk & Trigger Condition | Likelihood | Impact | Severity | Mitigation Strategy | Verification Ref | Owner |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **R-PERF-01** | **Native / YUV Buffer Leak Starving Camera HAL:** Failing to close `ImageProxy` / `FrameLease` on cancellation or exception stalls the CameraX buffer queue within 3–8 frames and freezes the viewfinder. | Medium | Critical | **`CRITICAL`** | Strict ownership & idempotent `FrameLease.close()` in `try/finally` across every path; verify `activeFrameLeaseCount == 0` across 100-capture and cancellation stress tests. | `AT-PERF-01`, `AT-LIFE-01` | Codex |
| **R-PERF-02** | **Photo Processing Starving Active Video Recording:** Background burst fusion or GC pressure causes dropped video frames or A/V drift. | Low (Isolated by design) | Critical | **`CRITICAL`** | Enforce `ADR 0005`: refuse still rebinds during recording (`UnavailableReason.RECORDING_ACTIVE`), isolate video on dedicated executor, and disconnect `PrecisionEngine` from video path. | `AT-VID-01`, `AT-VID-02` | Codex |
| **R-PERF-03** | **Overly Aggressive `MODERATE` Thermal Fallback:** Dropping to single-frame baseline at the slightest device warmth (`ThermalState.MODERATE`) degrades photo quality constantly in warm climates. | High | Medium | **`MEDIUM`** | Proposed in `P0_REVIEW_FOR_CODEX.md` (Finding C-01): distinguish `MODERATE` (allow reduced 2–3 frame burst if memory/time permit) from `SEVERE` (baseline only) and `CRITICAL` (shutdown). | `AT-PERF-02` | Codex |

### 2.6 Delivery, Build & Multi-Agent Coordination Risks

| ID | Risk & Trigger Condition | Likelihood | Impact | Severity | Mitigation Strategy | Verification Ref | Owner |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **R-DEL-01** | **Host JDK 8 on PATH vs Required JDK 25 (`JAVA_HOME`) & AGP 9.3.1 Pin:** Running Gradle without `JAVA_HOME` fails on Java 8; AGP 9.3.1 has a known JDK 17 lint bug (fixed in 9.3.2) and Windows R8 fixes in 9.3.3. | Medium | Medium | **`MEDIUM`** | Always invoke Gradle with `JAVA_HOME` set to Temurin 25.0.1; evaluate upgrading AGP to `9.3.3` / `9.4.1` in P1 Task 0/1 before enabling release R8 shrinking (`ADR 0001`). | `BUILD_AND_TEST_RESULTS.md` | Codex |
| **R-DEL-02** | **TargetSdk 37 Large-Screen Orientation Enforcement:** Android 16/17 (`API 36–37`) ignores fixed portrait orientation locks on foldables/tablets, breaking camera UIs that assume a fixed portrait activity. | Medium | Medium | **`MEDIUM`** | Keep `MainActivity` orientation unlocked; implement responsive `WindowSizeClass` rails and dynamic `PreviewView` rotation handling (`P0_REVIEW_FOR_CODEX.md` Finding C-08). | `EMU-37`, `PHY-C6` | Codex / Antigravity |
| **R-DEL-03** | **Concurrent File Overlap Between Agents:** Two agents editing shared files or working trees causes merge conflicts or lost constraints. | Low | High | **`HIGH`** | Strictly isolated worktrees (`D:\PRECISION CAM` on `p0/codex-foundation` vs `D:\precision-cam-antigravity` on `p0/antigravity-ux-qa`) and exclusive directory ownership (`P0_CONTRACT.md`). | `git diff --name-only` | Owner / Codex / Antigravity |
