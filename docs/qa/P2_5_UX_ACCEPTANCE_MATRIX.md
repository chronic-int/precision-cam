# Precision Cam — P2.5 UX & Visual Acceptance Matrix

**Document Version:** 2.5.0  
**Status:** AUTHORITATIVE ACCEPTANCE CRITERIA & VERIFICATION RECORD  
**Lead Design Authority:** Antigravity (Product Design & QA Architecture)  
**Engineering Authority:** Codex (Android Compose & Camera Runtime)  
**Working Branch:** `p1/antigravity-camera-ux`  
**Target Source Baseline:** Tested Camera Source `6ae8b646eb2433575690654b5382a8bd0d09519e` / Codex Doc HEAD `eecca3f8e69072e18dba2a84ec8096c0e142e1f5` / Stability Reference `f2e40a73cfd6b67719420b5716a83e7b921fa142`  
**Physical Validation Device:** INFINIX Infinix X6840 (Android 16 / API 36, 720×1576 display @ density 1.75 / 280 dpi)

---

## 1. Acceptance Classification System & Evidence Grounding

In strict compliance with **Correction 6** of [P2_5_OBSIDIAN_OPTICS_2_2.md](../ux/P2_5_OBSIDIAN_OPTICS_2_2.md), all quality gates are evaluated against six rigorous, mutually exclusive status categories:

| Status Token | Formal Definition |
|:---|:---|
| **`SPECIFIED`** | Design and UX specifications are complete, reviewed, and authoritative. Implementation in code is pending. |
| **`IMPLEMENTED`** | Kotlin / Jetpack Compose code has been written and committed to the repository, but formal automated/physical testing is pending. |
| **`AUTOMATED TEST PASSED`**| Verified by automated CI unit, regression, or instrumentation tests on virtual devices (API 28/29). |
| **`PHYSICAL TEST PASSED`** | Verified on physical device hardware (Infinix X6840) with recorded numerical telemetry and observable evidence. |
| **`NOT RUN`** | Test case was not executed during physical testing sessions due to environmental, hardware, or scope constraints. |
| **`UNQUALIFIED`** | Cannot be qualified at current project maturity (e.g. requires unbuilt neural models or physical lab equipment). |

### Explicit Privacy & Asset Inspection Disclaimer
> [!IMPORTANT]
> **Private Asset Access Transparency:** Physical device screenshots and video recordings are stored in non-committed, ignored directories (`.verification/p23-physical/screenshots-private/`) and are **NOT** accessible through Git. In accordance with strict auditing standards, **no claim is made to have visually inspected these private image files**. All findings and physical evidence evaluations in this matrix are grounded exclusively in sanitized numerical logs (`ui-observations.json`, Codex doc HEAD `eecca3f`), the authoritative engineering reports (`P2_3_PHYSICAL_VALIDATION_REPORT.md`), and direct static inspection of the checked-in source code.

---

## 2. Category A: Executable Foundation & Operational Truthfulness

### Gate 1: Physical Ergonomics & Geometry

| Gate ID | Verification Item | Measurable Acceptance Standard | Verification Baseline / Evidence | Status |
|:---|:---|:---|:---|:---|
| **ERG-01** | Primary Shutter Target | Minimum hit area: **80 × 80 dp** (140 × 140 px on Infinix at density 1.75). Centered horizontally in thumb sweep zone. | Observed 140px in `02-rear-preview.png` metadata; code in `ui/VideoControls.kt:48`. | **PHYSICAL TEST PASSED** |
| **ERG-02** | Secondary Actions Hit Area | Minimum actionable bounding box: **48 × 48 dp** (84 × 84 px on Infinix) for Switch, Gallery, Settings, and Flash. | Observed 84px bounding boxes in `ui-observations.json`. | **PHYSICAL TEST PASSED** |
| **ERG-03** | Mode Carousel Snapping | Touch target height: **48 dp**, horizontal scroll snaps with `CLOCK_TICK` haptic feedback. Minimum item spacing: 16 dp. | `LazyRow` with `rememberSnapFlingBehavior` in `ui/ObsidianChrome.kt`. | **IMPLEMENTED** |
| **ERG-04** | Tactical Sheet Close Actions | Close button pinned at top-right of bottom sheets: minimum 48×48 dp, visible and clickable after partial scroll. | Confirmed in tests `28-library-partially-scrolled.png` and `31-settings-scrolled.png`. | **PHYSICAL TEST PASSED** |
| **ERG-05** | Photo Viewfinder Geometry | Sensor-accurate **3:4 portrait stage** (`412 × 549 dp`). Zero non-uniform stretching. Letterboxed cleanly with `CamColors.Base`. | Confirmed `FIT_CENTER` 4:3 in `ui-observations.json`. | **PHYSICAL TEST PASSED** |
| **ERG-06** | Video Viewfinder Geometry | Standard **9:16 portrait video stage** (`412 × 732 dp`). Letterboxed cleanly with `CamColors.Base`. | Confirmed `FIT_CENTER` 9:16 in `ui-observations.json`. | **PHYSICAL TEST PASSED** |

---

### Gate 2: Typography, Scaling & Accessibility

| Gate ID | Verification Item | Measurable Acceptance Standard | Verification Baseline / Evidence | Status |
|:---|:---|:---|:---|:---|
| **ACC-01** | Standard 100% Font Scale | Top Capsule renders on single row: Left Pill, Center Telemetry, Right Settings. Zero text clipping. | Verified on physical device at density 1.75 (`ui-observations.json`). | **PHYSICAL TEST PASSED** |
| **ACC-02** | 200% Font Scale Adaptation | Capsule width expands to 420dp; badge pill auto-expands with internal padding; telemetry abbreviates (`NATURAL · 8.0 MP`); zero border clipping. | Specification complete in P2.5; Compose implementation pending for Codex. | **SPECIFIED** |
| **ACC-03** | Zoom Semantics Formatting | Visible: `String.format("%.1f×")`. Spoken: `"Zoom %.1f times, [digital crop / optical lens]"`. Zero raw IEEE floats. | Corrected in P2.5 specification; Compose implementation pending for Codex. | **SPECIFIED** |
| **ACC-04** | WCAG Contrast Compliance | Text achieves $\ge 4.5:1$ contrast against background: `CamColors.Ink` (#F4F7F5) on `CamColors.Surface` (#111613) = **15.2:1**. | Nominal WCAG 2.1 algorithm calculation. Calibrated sunlit check is pending. | **SPECIFIED** |
| **ACC-05** | Screen Reader Focus Order | Logical traversal: Top Capsule -> Viewfinder Center -> Vernier Bar -> Carousel -> Shutter Deck. | Requires dedicated in-hand TalkBack session. | **NOT RUN** |
| **ACC-06** | Reduced Motion Sensitivity | Sliding panels and vernier transitions replaced with zero-duration opacity crossfades when reduced motion is enabled. | Specification complete in P2.5; Compose implementation pending for Codex. | **SPECIFIED** |

---

### Gate 3: State Fidelity & Operational Truthfulness (`QA-05`)

| Gate ID | Verification Item | Truthfulness Standard & Defect Remediation | Defect Reference | Status |
|:---|:---|:---|:---|:---|
| **TRU-01** | Mode Card State Language | Cards dynamically display `CURRENTLY ACTIVE` when bound, `READY · TAP TO SWITCH` when idle. Eliminates deceptive `"Session required"`. | Remediates UX-01 in `ui/ObsidianChrome.kt:233`. | **SPECIFIED** |
| **TRU-02** | Separation of Vendor Extensions | Unsupported CameraX BOKEH/NIGHT extensions labeled `"Computational Pipeline Planned · Vendor Extension Absent"`. Sensor acknowledged fully functional. | Corrects P2.4 errata (Correction 1). | **SPECIFIED** |
| **TRU-03** | Zoom Optical Truthfulness | Eliminated `<= 1.05x` optical assumption. Optical badge requires Camera2 multi-camera verification. Single lens labeled `"CROP"`. | Corrects P2.4 errata (Correction 2). | **SPECIFIED** |
| **TRU-04** | Recording State Semantics | The token `REC` is strictly restricted to active recording (`RecordingState.RECORDING`). Idle preview displays `VIDEO · FHD`. | Corrects P2.4 errata (Correction 3). | **SPECIFIED** |
| **TRU-05** | Quality Provenance Truth | Distinct labels for current-session user selection vs. retained configuration vs. balanced device default. Zero fabricated selection history. | Corrects P2.4 errata (Correction 5). | **SPECIFIED** |
| **TRU-06** | Decoupled Media Priority | Independent published media thumbnail and private recovery indicator. Retained recordings remain accessible even after publishing new media. | Corrects P2.4 errata (Correction 7). | **SPECIFIED** |
| **TRU-07** | Technical Panel Provenance | Technical Panel partitions live session capabilities from last-capture historical provenance. Sensor origin explicitly tagged (`CAPTURED WITH: FRONT`). | Remediates UX-06 in `ui/CameraScreen.kt:205`. | **SPECIFIED** |
| **TRU-08** | Busy State Lockouts | Shutter disabled, still capture trigger absent, and camera switch locked during video recording. Mode switching blocked. | Confirmed in physical tests `14-video-recording.png` & `22-recording-lockouts.png`. | **PHYSICAL TEST PASSED** |

---

## 3. Category B: Advanced & Computational Photography Gates

| Gate ID | Feature / Specification | Architectural Requirement & Gating Constraint | Status |
|:---|:---|:---|:---|
| **ADV-01** | Pro Photo Manual ISO | Dynamic range bound to `inventory.manualExposure.minIso..maxIso`. 6 distinct parameter states. `AUTO` toggle. | **SPECIFIED · NON-EXECUTABLE** |
| **ADV-02** | Pro Photo Shutter Speed | Dynamic range bound to `inventory.manualExposure.minExposureNanos..maxExposureNanos`. Validated against `maximumFrameDurationNanos`. | **SPECIFIED · NON-EXECUTABLE** |
| **ADV-03** | Pro Photo Manual Focus | Bound to `inventory.maximumFocusDiopters`. Distinguishes calibrated meters from approximate diopters. | **SPECIFIED · NON-EXECUTABLE** |
| **ADV-04** | RAW / DNG Stream | Dual-stream capture gated by `inventory.rawAdvertised && inventory.rawSizes.isNotEmpty()`. Adobe DNG format. | **SPECIFIED · NON-EXECUTABLE** |
| **ADV-05** | Realtime Histogram | 64-bin luma histogram. Gated by background `ImageAnalysis` analyzer worker. Displays planned label until implemented. | **SPECIFIED · NON-EXECUTABLE** |
| **ADV-06** | Focus Peaking / Zebra | High-pass edge detection and clipping mask. Gated by preview GL shader pipeline. Displays planned label until implemented. | **SPECIFIED · NON-EXECUTABLE** |
| **ADV-07** | Computational Portrait | Neural segmentation confidence gating ($\ge 85\%$). Progressive depth falloff. 0–100% blur strength. Dual-buffer original preservation. | **SPECIFIED · NON-EXECUTABLE** |
| **ADV-08** | Computational Night | Multi-frame burst stacking. Dynamic exposure time. Gyro hand-motion warning. Fallback to best single clean frame on motion abort. | **SPECIFIED · NON-EXECUTABLE** |
| **ADV-09** | Computational HDR | 3-exposure bracketed capture ($-\text{EV}, 0\text{ EV}, +\text{EV}$). Tone mapping. Deghosting fallback to $0\text{ EV}$ frame. | **SPECIFIED · NON-EXECUTABLE** |
| **ADV-10** | Computational Document | Quad corner detection. Draggable corner crop loupes. Perspective rectification homography. PDF / JPEG export. Explicit OCR separation. | **SPECIFIED · NON-EXECUTABLE** |

---

## 4. Physical Device Validation Protocol (Infinix X6840)

To validate the P2.5 refinements during the upcoming physical validation session, execute the following protocol:

### Suite 1: Mode Library & Operational Language
1. Launch Precision Cam in Photo mode. Confirm live preview is active.
2. Tap `MODES` on carousel. Inspect Photo card:
   - **Verification:** Card displays `CURRENTLY ACTIVE` with green dot and subtitle `"Bound to Rear Camera · 8.0 MP"`. Border is `CamColors.Sage`.
3. Inspect Video card:
   - **Verification:** Card displays `READY · TAP TO SWITCH` with subtitle `"Switch to SDR video recording"`.
4. Inspect Portrait and Night cards:
   - **Verification:** Cards display `"Computational Pipeline Planned · Vendor Extension Absent"`. Tapping opens informational sheet explaining the custom computational roadmap.

### Suite 2: Top Capsule Scaling & Idle Video Semantics
1. Set device system font scale to 200%. Launch app in Photo mode:
   - **Verification:** Capsule expands to 420dp width; Lab build pill auto-expands with horizontal padding; zero border clipping.
   - **Verification:** Telemetry displays `"NATURAL · 8.0 MP"`.
2. Switch to Video mode (idle preview):
   - **Verification:** Telemetry displays `"VIDEO · FHD"`.
   - **Verification:** Zero occurrences of `"REC"` while idling.
3. Tap Shutter to start recording:
   - **Verification:** Capsule transforms into Recording HUD: blinking red pip, `"REC 00:01"`, and audio status.

### Suite 3: Zoom Semantics & Optical Truthfulness
1. Focus on Zoom button at 1.0×:
   - **Verification:** Visible text reads `1.0×`. TalkBack announces `"Zoom 1.0 times, standard wide lens"`.
2. Tap to open Zoom slider. Drag to 2.0×:
   - **Verification:** Visible text reads `2.0× CROP`.
   - **Verification:** TalkBack announces `"Zoom 2.0 times, digital sensor crop"`. Zero raw floats emitted.

### Suite 4: Decoupled Media & Private Recovery Deck
1. In Video mode, trigger an intentional interrupted recording (or verify existing retained files from prior tests).
2. Record and successfully finalize a new 5-second video:
   - **Verification:** Published thumbnail slot updates to show the newly recorded video with play icon overlay.
   - **Verification:** An independent amber recovery pill appears: `"[!] 1 RECOVERABLE RECORDING"`.
   - **Verification:** Tapping the recovery pill directly opens the `RetainedVideoPanel`. Tapping the thumbnail launches the system media player.

---

## 5. Summary of Acceptance Sign-off

```
[PHYSICAL TEST PASSED] ERG-01, ERG-02, ERG-04, ERG-05, ERG-06 (Ergonomics & Viewfinder Geometry)
[PHYSICAL TEST PASSED] ACC-01 (100% Font Scale Telemetry Layout)
[PHYSICAL TEST PASSED] TRU-08 (Recording Busy Safety & Lockout)
[SPECIFIED] ACC-02, ACC-03, ACC-04, ACC-06 (200% Scaling, Zoom Semantics, Contrast, Reduced Motion)
[SPECIFIED] TRU-01 through TRU-07 (State Language, Vendor Separation, Zoom Truth, Recording Semantics, Decoupled Recovery)
[SPECIFIED · NON-EXECUTABLE] ADV-01 through ADV-10 (Pro Photo & Computational Photography Specifications)
[NOT RUN] ACC-05 (Physical TalkBack Traversal Session)
[UNQUALIFIED] Unreviewed Private Physical Screenshots
```
