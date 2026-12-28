# Precision Cam — P2.2 Implementation Visual Gate & Quality Acceptance Matrix

**Document Status:** Approved Quality Standard — P2.2 Visual Acceptance Gate  
**Version:** 2.2 — 2026-10-21  
**Author:** Antigravity (QA Specialist & Lead Product Designer)  
**Technical Alignment:** Codex (Android Camera Runtime Lead — P2.1 Baseline `f1f3599`)  
**Target Execution:** Prior to Owner Physical Validation at 17:00 Africa/Maputo  
**Governing Repo:** `chronic-int/precision-cam` (`p1/antigravity-camera-ux`)  

---

## 1. Executive Summary & Quality Authority

As Lead Design Authority and QA Specialist, this visual gate establishes the rigorous, objective acceptance criteria required for Precision Cam P2.2.

We do not declare an implementation complete simply because an SVG preview exists or because a layout compiles. In accordance with strict engineering truthfulness (`QA-05`), this document:
1. Formally distinguishes **EXECUTABLE & TESTABLE** modes from **PLANNED SPECIFICATIONS**.
2. Establishes a pixel-level visual defect audit of current Compose screens against existing emulator evidence (`docs/coordination/evidence/p19-emulator/`).
3. Outlines the precise hit-box, performance, and accessibility verification checklist for the owner's 17:00 Africa/Maputo physical device test session on the **Infinix X6840 (Android 16)**.

---

## 2. Implementation Status & Testing Reality

```
┌────────────────────────────────────────────────────────────────────────┐
│               CANONICAL 13-MODE TEST READINESS TAXONOMY                │
├────┬──────────────────┬────────────────────────┬───────────────────────┤
│ ID │ Mode Name        │ P2.2 Execution Status  │ Verification Category │
├────┼──────────────────┼────────────────────────┼───────────────────────┤
│ 01 │ Photo            │ IMPLEMENTED & TESTABLE │ Runtime & Visual Gate │
│ 02 │ Video            │ IMPLEMENTED & TESTABLE │ Runtime & Visual Gate │
│ 03 │ Portrait         │ PLANNED SPECIFICATION  │ Architectural Review  │
│ 04 │ Night            │ PLANNED SPECIFICATION  │ Architectural Review  │
│ 05 │ Pro Photo        │ PLANNED SPECIFICATION  │ Architectural Review  │
│ 06 │ Pro Video        │ PLANNED SPECIFICATION  │ Architectural Review  │
│ 07 │ Panorama         │ PLANNED SPECIFICATION  │ Architectural Review  │
│ 08 │ Time-lapse       │ PLANNED SPECIFICATION  │ Architectural Review  │
│ 09 │ Slow Motion      │ HARDWARE GATED (LOCKED)│ Diagnostic Gate       │
│ 10 │ Macro            │ PLANNED SPECIFICATION  │ Architectural Review  │
│ 11 │ High Resolution  │ QUALIFICATION REQUIRED │ Workload Budget Gate  │
│ 12 │ RAW / DNG        │ PLANNED SPECIFICATION  │ Architectural Review  │
│ 13 │ Document         │ PLANNED SPECIFICATION  │ Architectural Review  │
└────┴──────────────────┴────────────────────────┴───────────────────────┘
```

> [!IMPORTANT]
> **Truthful Status Prohibition:** Only `Photo` and `Video` may be evaluated for live runtime capture in P2.2. The other 11 modes are preserved in the master roadmap and design system, but **must never be labeled `READY FOR TEST` or marked `PASS`** until their executable adapters and session selectors are compiled and bound into the Android APK.

---

## 3. Pixel & Layout Defect Audit of Existing Compose Implementation

An audit of current emulator evidence images (`evidence/p19-emulator/portrait-api29.png`, `metering-api29.png`, `landscape-api29.png`) and Codex P2.1 code (`CameraScreen.kt`, `VideoControls.kt`) reveals concrete visual defects that must be addressed:

| Component | Current Compose State (P2.1) | Visual Defect / Violation | P2.2 Obsidian Optics 2.0 Standard |
| :--- | :--- | :--- | :--- |
| **Top Header** | Scattered loose `CamIconButton`s, text EV buttons, and raw text labels. | Cluttered visual noise; lacks cohesive instrument framing. | **Top Instrument Capsule (`TopCapsule`)**: Floating unified pill (`40dp`) grouping Flash, Telemetry, and Settings disclosure. |
| **Mode Selector** | Rendered in `VideoControls.kt` as plain `TextButton`s: `"Photo"`, `"Video"`, `"Modes"`. | Looks like a prototype debug bar rather than a finished camera carousel. | **Primary Mode Carousel (`ModeCarousel`)**: Horizontally centered snap carousel with active item in `CamColors.Sage` and gold under-pip. |
| **Mode Library** | A standard Android `AlertDialog` with a raw text dump of mode strings. | Fails modern visual design standards; lacks tactical structure. | **Tactical Mode Library Sheet (`ModeLibrarySheet`)**: Sliding 2-column card grid with custom vector icons and truthful status badges. |
| **Video Status** | A simple text box floating over the preview: `"REC 00:14 · Audio requested"`. | Competes with the live scene; lacks cinematic recording HUD polish. | **High-Visibility Recording HUD**: Blinking red pip (`10dp`), large monospaced timecode (`CamTelemetry.Large`), honest audio and storage telemetry. |
| **Video Deck** | Basic square stop button next to text buttons `"Pause"` / `"Resume"`. | Inconsistent button scaling; lacks dedicated mechanical feel. | **Dedicated Video Shutter Deck**: `80dp` outer ring with pulsing red glow, inner `32dp` rounded square, dedicated icon pause/resume trigger. |
| **Zoom Control** | An isolated floating button that opens a full-width Material 3 linear slider. | Blocks the center of the live viewfinder; hard to hit accurately. | **Honest Zoom Hub (`LensSelector`)**: Sits above carousel; clearly distinguishes `1× WIDE` optical base from `2× CROP` digital zoom. |

---

## 4. Objective P2.2 Visual Acceptance Matrix

### 4.1 Executable Mode: Photo (M-01)
- [ ] **GEO-01 (Aspect Ratio):** Preview is scaled using strict `FIT_CENTER` in a **3:4 portrait stage** (`412 × 549 dp` on 412 × 915 viewport). Symmetrical letterbox bars in `CamColors.Void` (`#040605`).
- [ ] **GEO-02 (Non-Occlusion):** Zero permanent buttons, banners, or badges intersect the interior 3:4 preview rectangle.
- [ ] **ERG-01 (Hit-Boxes):** Shutter button hit-box $\ge 80\text{dp} \times 80\text{dp}$. Gallery and flip buttons $\ge 48\text{dp} \times 48\text{dp}$.
- [ ] **PERF-01 (Motion Latency):** Shutter press animation down-scale to `0.88×` executes with zero perceivable frame drop (< 16ms render time).
- [ ] **TRUTH-01 (Telemetry):** Top Capsule displays verified resolution: `[ NATURAL · JPEG · 8.0 MP ]` (or bound sensor dimensions), never an unverified 50MP badge.
- [ ] **TRUTH-02 (Zoom):** Single physical lens camera labels `1× WIDE` and `2× CROP` honestly, without claiming optical multi-lens routes.

### 4.2 Executable Mode: Video (M-02)
- [ ] **GEO-03 (Video Stage):** Portrait video viewfinder expands to **9:16 portrait video geometry** (`412 × 732 dp`).
- [ ] **GEO-04 (Pulsing Border):** During active recording, a thin `1.5dp` border in `CamColors.RecordingRed` outlines the viewfinder with a smooth 1.2s sine wave breath.
- [ ] **HUD-01 (Timecode):** Blinking red dot (`10dp`) + real elapsed timecode formatted as `%02d:%02d` (`REC 00:14`) reading native `elapsedNanos`.
- [ ] **HUD-02 (Audio Truth):** Displays `[ MIC ACTIVE · SDR ]` when audio is enabled; displays `[ SILENT RECORDING ]` when mic is denied or turned off. Zero fake stereo VU meters.
- [ ] **HUD-03 (Storage & Quality):** Displays discovered SDR quality (`FHD`, `HD`, `SD`) and storage status (`STORAGE OK`). Zero fake minute-remaining estimates.
- [ ] **DECK-01 (Stop Shutter):** Inner core morphs into a `32dp × 32dp` rounded square (`CamColors.RecordingRed`, corner radius `6dp`).
- [ ] **DECK-02 (Snapshot Removed):** No still snapshot button is rendered during video recording, strictly matching `CameraReducer` still-lockout rules.
- [ ] **DECK-03 (Pause/Resume):** Dedicated button cleanly toggles between Pause (`||`) and Resume (`▶`) states.
- [ ] **LOCK-01 (Control Lockouts):** Mode switching, camera flip, and gallery review are visibly locked and disabled (`alpha = 0.35`) during recording.

### 4.3 Mode Navigation & Library (NAV-01)
- [ ] **NAV-01 (Carousel Visuals):** Carousel displays `PHOTO`, `VIDEO`, and `MODES` with active mode highlighted in `CamColors.Sage` (`#B4D6BE`) with a `3dp` amber indicator pip.
- [ ] **NAV-02 (Catalog Sheet):** Tapping `MODES` slides up the Tactical Mode Catalog sheet. The 11 unreleased modes are visibly labeled `PLANNED IN THIS BUILD` or `HARDWARE LOCKED`.
- [ ] **NAV-03 (Roadmap Transparency):** Tapping a planned mode opens an honest roadmap dialog explaining that the mode is scheduled for subsequent P2 milestones.

---

## 5. Ergonomic & Accessibility Verification Checklist

```
┌─────────────────────────────────────────────────────────────┐
│  ACCESSIBILITY & HIT-BOX VERIFICATION CHECKLIST             │
├─────────────────────────────────────────────────────────────┤
│  [ ] All interactive touch targets >= 48dp × 48dp           │
│  [ ] WCAG 2.2 AAA Contrast: Text >= 7:1 against Void (#040605)│
│  [ ] TalkBack semantic descriptions on all controls         │
│  [ ] LiveRegionMode.Polite announcements on status changes  │
│  [ ] Clean layout scaling up to 200% system font size       │
│  [ ] Haptic feedback (CLOCK_TICK on detents, CONFIRM on snap│
└─────────────────────────────────────────────────────────────┘
```

---

## 6. Physical Validation Protocol for 17:00 Africa/Maputo Test

When testing on the physical **Infinix X6840 (Android 16)**:
1. **Photo Verification:** Capture 5 consecutive stills. Verify that preview does not freeze or tear, that thumbnail populates the review portal, and that Top Capsule displays `8.0 MP`.
2. **Video Verification:** Start a 1080p recording. Verify that:
   - HUD activates with `REC 00:01` and increments smoothly.
   - Microphone indicator displays `MIC ACTIVE` (or `SILENT` if permission denied).
   - Mode carousel is locked against accidental swipes.
   - Pressing Pause suspends timecode increment without closing the file.
   - Pressing Stop displays `"Finalizing video..."` spinner and successfully commits MP4 to `Movies/Precision Cam Lab`.
3. **Thermal Stress Test:** If device heats up, verify that `VideoAdmissionPolicy` gracefully finalizes the recording with `THERMAL_THROTTLED` rather than crashing the camera service.
