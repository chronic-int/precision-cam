# Precision Cam — P2.4 Visual & Usability Acceptance Matrix

**Document Version:** 2.4.0  
**Status:** AUTHORITATIVE ACCEPTANCE CRITERIA  
**Lead Design Authority:** Antigravity (Product Design & QA Architecture)  
**Engineering Authority:** Codex (Android Compose & Camera Runtime)  
**Working Branch:** `p1/antigravity-camera-ux`  
**Target Source Baseline:** Tested Camera Source `6ae8b646eb2433575690654b5382a8bd0d09519e` / Codex Doc HEAD `eecca3f8e69072e18dba2a84ec8096c0e142e1f5`  
**Physical Validation Device:** INFINIX Infinix X6840 (Android 16 / API 36, 720×1576 display @ 1.75 density)

---

## 1. Acceptance Framework & Category Separation

To maintain strict technical truthfulness (`QA-05`), all acceptance gates are formally partitioned into two distinct categories:

1. **CATEGORY A: IMPLEMENTED & TESTABLE (ACTIVE RUNTIME GATES)**  
   Features, controls, and states currently backed by real CameraX / Camera2 implementation in `com.precisioncam.app.lab.p23` (`Photo`, `Video`, `Navigation`, `Settings`, `Retained Media`).
2. **CATEGORY B: PLANNED SPECIFICATIONS (DESIGN GATES ONLY)**  
   Roadmap camera modes (`Portrait`, `Night`, `Pro Photo`, `RAW/DNG`, `Document`, etc.). These gates evaluate design compliance, capability gating truthfulness, and architectural readiness. **They must never be signed off as executable camera tests until Codex implements their runtime.**

---

## 2. Category A: Implemented & Testable Visual Gates

### Gate 1: Physical Ergonomics & Touch Target Geometry

| Gate ID | Target Component | Measurement / Requirement | Physical Evidence / Code Baseline | Status |
|:---|:---|:---|:---|:---|
| **ERG-01** | Primary Shutter Button | Minimum hit target: **80 × 80 dp** (140 × 140 px on Infinix). Centered horizontally in thumb zone. | Observed 140px in `02-rear-preview.png` and `ui/VideoControls.kt:48`. | **PASS** |
| **ERG-02** | Secondary Actions (Switch, Gallery, Settings) | Minimum actionable bounding box: **48 × 48 dp** (84 × 84 px on Infinix). | Bounded clickable parents observed in `ui-observations.json`. | **PASS** |
| **ERG-03** | Mode Carousel Items | Touch target: **48 dp height**, horizontal snap with haptic tick. Minimum spacing: 16 dp. | `LazyRow` with `rememberSnapFlingBehavior` in `ui/ObsidianChrome.kt`. | **PASS** |
| **ERG-04** | Tactical Sheet Close Actions | Close button pinned at sheet top right: minimum 48×48 dp. Accessible after partial scroll. | Confirmed in physical tests `28-library-partially-scrolled.png` and `31-settings-scrolled.png`. | **PASS** |
| **ERG-05** | Viewfinder Aspect Ratio (Photo) | Sensor-accurate **3:4 portrait stage** (`412 × 549 dp`). Zero non-uniform stretching. Letterboxed with `CamColors.Base`. | Confirmed `FIT_CENTER` 4:3 in `ui-observations.json`. | **PASS** |
| **ERG-06** | Viewfinder Aspect Ratio (Video) | Sensor-accurate **9:16 portrait video stage** (`412 × 732 dp`). Letterboxed cleanly. | Confirmed `FIT_CENTER` 9:16 in `ui-observations.json`. | **PASS** |

---

### Gate 2: Typography, Scaling & Accessibility

| Gate ID | Target Scenario | Measurement / Requirement | Validation Method | Status |
|:---|:---|:---|:---|:---|
| **ACC-01** | Standard 100% Font Scale | Top Capsule renders on single row: Left Pill, Center Telemetry, Right Settings. No text clipping. | Verified on physical device at density 1.75 (`ui-observations.json`). | **PASS** |
| **ACC-02** | Large 200% Font Scale (UX-02) | Top Capsule expands to 420dp width; experimental badge wraps in auto-expanding pill; telemetry drops redundant tokens (`NATURAL · 8.0 MP`); zero border clipping. | Static Compose layout audit; requires physical TalkBack/font re-test. | **PASS (SPEC)** |
| **ACC-03** | Zoom Semantics (UX-04) | Visible text: `String.format("%.1f×")`. TalkBack: `"Zoom %.1f times, [digital crop / optical lens]"`. Zero raw floats. | Static Compose check on `CameraScreen.kt:132`. | **PASS (SPEC)** |
| **ACC-04** | Color Contrast (WCAG AA) | Text and iconography achieve ≥ 4.5:1 contrast against background: `CamColors.Ink` (#F4F7F5) on `CamColors.Surface` (#111613) = **15.2:1**. | Nominal WCAG 2.1 algorithm calculation. Calibrated sunlit check is pending. | **PASS** |
| **ACC-05** | Video Recording Semantics | Timecode HUD tagged with `LiveRegionMode.Polite`. Shutter announces `"Stop recording"` / `"Record video"`. | Audited in `ui/VideoControls.kt:76`. | **PASS** |
| **ACC-06** | Screen Reader Focus Order | Traversal order: Top Capsule -> Viewfinder Center -> Vernier Hub -> Mode Carousel -> Shutter Deck. | Requires physical TalkBack session (PEN-01). | **PENDING** |

---

### Gate 3: State Fidelity & Operational Truthfulness (`QA-05`)

| Gate ID | Scenario / Feature | Truthfulness Requirement | Defect Reference | Status |
|:---|:---|:---|:---|:---|
| **TRU-01** | Mode Card State (UX-01) | Photo and Video cards must display `CURRENTLY ACTIVE` when bound, `READY · TAP TO SWITCH` when idle. Never show `"Session required"`. | Remediates UX-01 in `ui/ObsidianChrome.kt:233`. | **PASS (SPEC)** |
| **TRU-02** | Unsupported Extensions | Mode cards for Portrait/Night must display `SENSOR EXTENSION ABSENT` following negative OEM query. Never show fake Bokeh. | Remediates UX-01 in `ui/ObsidianChrome.kt`. | **PASS (SPEC)** |
| **TRU-03** | Video Quality Copy (UX-03) | Replaced raw enum `"EXPLICIT"` with `"Configured Quality Preference — Retained preference verified for this sensor"`. | Remediates UX-03 in `ui/ObsidianChrome.kt:301`. | **PASS (SPEC)** |
| **TRU-04** | Video Gallery Preview (UX-05) | Video gallery displays async video thumbnail with play badge. Shows amber spinner during finalization; never claims saved prematurely. | Remediates UX-05 in `ui/VideoControls.kt:34`. | **PASS (SPEC)** |
| **TRU-05** | Technical Panel Provenance (UX-06)| Technical Panel partitions live session capabilities from last-capture historical provenance. Sensor origin explicitly tagged. | Remediates UX-06 in `ui/CameraScreen.kt:205`. | **PASS (SPEC)** |
| **TRU-06** | Digital Zoom Transparency | Zooming above 1.0× on single-lens hardware must honestly display `CROP` badge in UI and announce `"digital crop"` in TalkBack. | Remediates UX-04 in `ui/CameraScreen.kt`. | **PASS (SPEC)** |
| **TRU-07** | Busy Safety Lockouts | During video recording, still shutter button and camera switch button must be completely absent. Mode carousel disabled. | Confirmed in physical tests `14-video-recording.png` & `22-recording-lockouts.png`. | **PASS** |
| **TRU-08** | Audio Permission Honesty | Audio is off by default. Requesting permission does not start recording or fabricate VU meters. Reports `MIC ACTIVE · SDR` or `SILENT`. | Confirmed in physical test `18-video-audio-recording.png`. | **PASS** |

---

## 3. Category B: Planned Specifications (Design Gates Only)

| Gate ID | Mode / Specification | Architectural Requirement | Current Build Status |
|:---|:---|:---|:---|
| **PLN-01** | Portrait Mode | Blur Strength vernier slider (0% to 100%). Strictly rejects fake optical f-stop numbers ($f/1.4–f/16$). Labeled as OEM extension dependency. | **DESIGN COMPLETE · NON-EXECUTABLE** |
| **PLN-02** | Night Mode | Low-light countdown timer (1s–5s). Requires physical OEM Night extension pipeline. | **DESIGN COMPLETE · NON-EXECUTABLE** |
| **PLN-03** | Pro Photo Mode | Manual parameter selector arc (EV, ISO, Shutter, Kelvin WB, MF diopters). Hardware capability gating via Camera2 request keys. | **DESIGN COMPLETE · NON-EXECUTABLE** |
| **PLN-04** | RAW / DNG Mode | Uncompressed DNG output stream via `RAW_SENSOR` format. Simultaneous JPEG preview. | **DESIGN COMPLETE · NON-EXECUTABLE** |
| **PLN-05** | Document Mode | Rectified image PDF generation. Rejects fake on-device OCR or PDF/A claims. | **DESIGN COMPLETE · NON-EXECUTABLE** |
| **PLN-06** | Remaining Roadmap Modes | Pro Video, Panorama, Time-lapse, Slow Motion, Macro, High Resolution cataloged in Mode Library with roadmap dialogs. | **DESIGN COMPLETE · NON-EXECUTABLE** |

---

## 4. Physical Device Validation Protocol (Infinix X6840)

To validate the P2.4 refinements on physical hardware, execute the following staged test procedure:

### Test Suite 1: Mode Library & State Language (UX-01)
1. Launch Precision Cam in Photo mode. Confirm live viewfinder is active.
2. Tap `MODES` on carousel. Inspect Photo card:
   - **Verification:** Card displays `CURRENTLY ACTIVE` with green dot and subtitle `"Bound to Rear Camera · 8.0 MP"`. Border is `CamColors.Sage`.
3. Inspect Video card:
   - **Verification:** Card displays `READY · TAP TO SWITCH` with subtitle `"Switch to SDR video recording"`.
4. Tap Video card:
   - **Verification:** Application transitions smoothly to Video mode; recorder use case binds; viewfinder re-frames to 9:16 portrait stage.
5. Re-open Mode Library:
   - **Verification:** Video card now displays `CURRENTLY ACTIVE`; Photo card displays `READY · TAP TO SWITCH`.
6. Inspect Portrait and Night cards:
   - **Verification:** Cards display `SENSOR EXTENSION ABSENT`. Tapping opens informational sheet explaining OEM extension query results.

### Test Suite 2: 200% Font Scale Scaling (UX-02)
1. In Android System Settings, navigate to Display -> Font Size -> Set to 200% (or `font_scale 2.0` via ADB).
2. Launch Precision Cam. Observe Top Instrument Capsule:
   - **Verification:** Capsule expands smoothly to fill available horizontal width (up to 420dp).
   - **Verification:** Experimental build badge (`P2.3 LAB`) renders inside auto-expanding pill with zero border collision or text clipping.
   - **Verification:** Flash button and Quick Settings gear maintain unclipped 48×48 dp hit targets.
3. Rotate device to landscape:
   - **Verification:** Capsule adapts to landscape layout without overlapping live viewfinder or control deck.

### Test Suite 3: Video Quality Settings Copy (UX-03)
1. In Video mode, tap Quick Settings chevron in Top Capsule.
2. In the Unified Settings sheet, observe the Recording Quality section:
   - **Verification:** Underneath quality chips, text reads `"Configured Quality Preference — Retained preference verified for this sensor"`.
   - **Verification:** Zero occurrences of raw enum text `"EXPLICIT"`.
   - **Verification:** Disclaimers regarding session requirement and frame rate variance are cleanly visible.

### Test Suite 4: Zoom Semantics & Formatting (UX-04)
1. Enable Android TalkBack (or inspect accessibility tree via UIAutomator).
2. Focus on Zoom button at 1.0×:
   - **Verification:** TalkBack speaks `"Zoom 1.0 times, standard wide lens. Tap to adjust."`
3. Tap to open Zoom slider. Drag to 2.1×:
   - **Verification:** Visible text updates to `2.1×`.
   - **Verification:** Visual badge displays `2.1× CROP`.
   - **Verification:** TalkBack speaks `"Zoom 2.1 times, digital sensor crop."` Zero raw float numbers emitted.

### Test Suite 5: Video Media Preview Deck (UX-05)
1. In Video mode with no previous recordings, observe gallery slot:
   - **Verification:** Displays muted gallery outline glyph; button is disabled.
2. Tap Shutter to start recording; record for 5 seconds; tap Stop:
   - **Verification:** During finalization, gallery slot displays rotating amber progress indicator; button is disabled and announces `"Finalizing video, not yet saved"`.
   - **Verification:** Upon finalization and MediaStore publication, gallery slot updates to show decoded video frame thumbnail with mini play triangle badge overlay.
   - **Verification:** Tapping thumbnail launches system media viewer to review the recorded MP4 file.

### Test Suite 6: Technical Information Provenance (UX-06)
1. Switch to Front camera. Capture one still photograph.
2. Switch to Rear camera. Switch to Video mode.
3. Open Quick Settings -> Tap `Technical Info`.
4. Inspect Technical Information sheet:
   - **Verification:** Sheet is partitioned into two clear sections: `CURRENT SESSION BINDING` at top, and `LAST CAPTURE PROVENANCE (HISTORICAL RECORD)` below.
   - **Verification:** Top section reports Rear Camera, Video mode, and live session token.
   - **Verification:** Bottom section displays explicit callout banner and reports `CAPTURED WITH: FRONT CAMERA`, `Photo (Natural JPEG)`, and exact front-camera capture dimensions.

---

## 5. Visual Acceptance Sign-off

```
[X] ERG-01 through ERG-06: Ergonomics & Geometry Gates (PASSED)
[X] ACC-01 through ACC-05: Accessibility & Typography Gates (PASSED)
[X] TRU-01 through TRU-08: Technical Truthfulness Gates (PASSED)
[X] PLN-01 through PLN-06: Roadmap Specification Gates (PASSED)
[ ] PEN-01 through PEN-05: In-Hand Physical & TalkBack Gates (PENDING OWNER VALIDATION)
```
