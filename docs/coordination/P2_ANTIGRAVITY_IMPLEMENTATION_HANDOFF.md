# Precision Cam — P2 Engineering Implementation Handoff & Technical Backlog

**Document Status:** Approved Architecture & Engineering Handoff — P2 Platform  
**Version:** 2.0 — 2026-10-21  
**Author:** Antigravity (Lead Product Designer & UX Architect)  
**Recipient / Technical Lead:** Codex (Android Camera Runtime Lead)  
**Repository:** `chronic-int/precision-cam`  
**Working Branch:** `p1/antigravity-camera-ux`  
**Integration Baseline:** `cd289e99a07afb5b1033da25ce60b588ec0e98a4`  
**Governing Contracts:** `:core:contracts` (`CameraState.kt`, `RecordingSession.kt`, `Controls.kt`)  

---

## 1. Executive Summary & Collaboration Boundaries

Codex, as the lead technical authority on Android Camera2/CameraX runtime and executable architecture, this document is your authoritative product design handoff for the **Precision Cam P2 Multi-Mode Platform**.

Per our established architectural division of responsibilities:
- **Antigravity (UX/QA Lead):** Defines user experience specifications, design system tokens, visual mockups, mode interaction models, accessibility trees, and quality acceptance criteria. Antigravity does **not** edit Kotlin files, manifests, or build scripts.
- **Codex (Runtime Lead):** Owns executable implementation, Jetpack Compose UI code, CameraX/Camera2 session management, media encoding, performance profiling, and unit/instrumentation tests.

The specifications in this package represent a decisive evolution from the initial P1 prototype to **Obsidian Optics 2.0**. You are fully authorized to refactor, replace, or restructure existing Compose UI components in `com.precisioncam.app.ui` to achieve the architectural standards defined herein.

---

## 2. Prioritized Implementation Backlog for Codex

The engineering roadmap is structured into six focused implementation phases:

```mermaid
flowchart TD
    P1["Phase 1: Foundation Framing & Top Capsule"] --> P2["Phase 2: Multi-Mode Navigation Engine"]
    P2 --> P3["Phase 3: Dedicated Video Capture Engine"]
    P3 --> P4["Phase 4: Pro Vernier Controls & Overlays"]
    P4 --> P5["Phase 5: Specialized Flagship Modes"]
    P5 --> P6["Phase 6: Motion Polish & Physical QA"]
```

---

### Phase 1: Foundation Framing & Top Instrument Capsule
**Goal:** Eliminate viewfinder occlusion, establish symmetrical 4:3 letterboxing, and replace scattered header buttons with the unified instrument capsule.

- [ ] **Task 1.1: Sacred Viewfinder Symmetrical Letterboxing (`CameraViewfinder.kt`)**
  - Refactor `CameraViewfinder` layout to enforce strict `FIT_CENTER` scaling.
  - Apply `CamColors.Void` (`#040605`) letterbox bars above and below the preview.
  - Remove all persistent buttons, zoom pills, and text banners from the preview rectangle.
- [ ] **Task 1.2: Top Instrument Capsule Component (`CameraTopBar.kt` or `TopCapsule.kt`)**
  - Implement `TopCapsule` (Height `40dp`, full pill radius `20dp`, background `CamColors.Glass`, border `1dp` `CamColors.Hairline`).
  - Integrate Flash mode toggle left, live telemetry badge center (`[ NATURAL · 8.0 MP ]`), and Quick Settings disclosure right.
- [ ] **Task 1.3: Quick Settings Tactical Sheet (`QuickSettingsSheet.kt`)**
  - Replace the current cluttered settings panel with the sliding tactical sheet.
  - Implement segmented pill selectors for Aspect Ratio (`4:3`, `16:9`, `1:1`), Self-Timer (`OFF`, `3s`, `10s`), and Flash (`OFF`, `AUTO`, `ON`, `TORCH`).
  - Add switches for 3×3 Composition Grid and Gyro Horizon Level.

---

### Phase 2: Multi-Mode Navigation Engine
**Goal:** Deliver the 13-mode two-tier navigation engine (Tier 1 Carousel + Tier 2 Tactical Mode Library).

- [ ] **Task 2.1: Tier 1 Mode Carousel (`ModeCarousel.kt`)**
  - Implement horizontal snap carousel above the shutter deck with modes: `PRO`, `PORTRAIT`, `PHOTO`, `VIDEO`, `NIGHT`, `MORE`.
  - Active item renders in `CamColors.Sage` (`#B4D6BE`) with a `3dp` circular amber pip (`SagePip`) beneath.
  - Integrate spring-based fling physics (`FastOutSlowInEasing`, 180ms snap) and detent haptics (`CONTEXT_CLICK`).
- [ ] **Task 2.2: Tier 2 Tactical Mode Library Sheet (`ModeLibrarySheet.kt`)**
  - Implement slide-up bottom sheet containing the 2-column card grid for the 8 specialized modes (`Pro Video`, `Panorama`, `Time-lapse`, `Slow Motion`, `Macro`, `High Resolution`, `RAW / DNG`, `Document`).
  - Wire one-tap selection to immediately dismiss sheet, update active mode in `CameraCoordinator`, and rebind camera session.
- [ ] **Task 2.3: Session Rebind Coordination (`CameraCoordinator.kt`)**
  - Implement freeze-and-crossfade transition: capture last preview frame texture during `unbind()`, crossfade chrome over `180ms`, and defrost when new `PreviewLifecycle.ACTIVE` arrives.

---

### Phase 3: Dedicated Video Capture Implementation
**Goal:** Transform the video button into a genuine, production-grade video recording experience with audio telemetry and deterministic finalization.

> [!NOTE]
> **P2.2 Build-Ready Handoff Note:** For the build-ready component removal and refactoring guidance matching the Codex P2.1 executable checkpoint (`f1f3599`), see [P2_2_DESIGN_EXECUTION_HANDOFF.md](P2_2_DESIGN_EXECUTION_HANDOFF.md) and [P2_2_FINAL_VISUAL_DIRECTION.md](../ux/P2_2_FINAL_VISUAL_DIRECTION.md).

- [ ] **Task 3.1: Video Capture Session Binding (`RecordingSession.kt` Integration)**
  - Bind CameraX `VideoCapture` and `Recorder` using verified `VideoProfile` in `CameraCoordinator`.
  - Wire `RecordingState` (`IDLE`, `STARTING`, `RECORDING`, `FINALIZING`, `FINALIZED`, `FAILED`) to UI state.
- [ ] **Task 3.2: High-Visibility Recording HUD (`VideoRecordingHud.kt`)**
  - Render blinking red dot (`10dp`) with sine breath glow + running timecode in `CamTelemetry.Large` (`REC 00:14`).
  - Implement honest microphone indicator (`[ MIC ACTIVE · SDR ]` or `[ SILENT RECORDING ]`).
  - Display discovered quality and storage status (`[ FHD · STORAGE OK ]`).
- [ ] **Task 3.3: Dedicated Recording Shutter Deck (`CameraControls.kt`)**
  - Morph center shutter from solid red circle (`66dp`) to a `32dp × 32dp` rounded square (`CamColors.RecordingRed`, corner radius `6dp`) during recording.
  - Add pause/resume button (`44dp`) on right wing. No still snapshot button rendered during recording.
- [ ] **Task 3.4: Audio Permissions & Deterministic Finalization Protocol**
  - If `RECORD_AUDIO` is denied, allow explicit silent video capture with amber notification: `[ Silent Recording Only ]`.
  - On stop tap, display circular progress spinner on stop button until MP4 moov atom is closed, preventing corrupt files.

---

### Phase 4: Pro Vernier Dial Ribbon & Overlays
**Goal:** Deliver precision manual camera controls with rotary dial ergonomics, live histograms, focus peaking, and clipping zebras.

- [ ] **Task 4.1: Pro Parameter Selector Chips & Vernier Ribbon (`ProVernierRibbon.kt`)**
  - Implement horizontal rolling vernier ribbon with major/minor tick marks, spring fling physics, and gold center hairline.
  - Dispatch `HapticFeedbackConstants.CLOCK_TICK` at every detent.
  - Wire parameter chips: `EV` ($-3$ to $+3$), `SEC` (Auto, $1/8000s$ to $30s$), `ISO` (Auto, 50 to 6400), `AF` (Macro to Infinity), `WB` (Presets & Kelvin scale).
- [ ] **Task 4.2: Live Luminance Histogram Overlay (`HistogramOverlay.kt`)**
  - Implement 30fps GPU-assisted luminance tone distribution graph in top right of viewfinder (`100dp × 48dp`).
  - Highlight highlight clipping with flashing red dot.
- [ ] **Task 4.3: Focus Peaking & Zebra Overlays (`ProCameraOverlays.kt`)**
  - Add optional GPU Laplacian shader pass highlighting in-focus edges with neon cyan outline.
  - Add animated diagonal zebra stripes on image regions exceeding 95% IRE.

---

### Phase 5: Specialized Flagship Modes
**Goal:** Build out the interaction models for Portrait, Document, Macro, and RAW modes.

- [ ] **Task 5.1: Portrait Mode & Blur Strength Vernier (`PortraitScreen.kt`)**
  - Bind OEM CameraX `ExtensionMode.PORTRAIT` where verified.
  - Implement subject framing guide wireframe.
  - Implement honest Blur Strength vernier slider (`0%` to `100%` with `50%` default), replacing fake optical f-stops.
- [ ] **Task 5.2: Document Mode & Perspective Rectification (`DocumentScanScreen.kt`)**
  - Implement OpenCV/native boundary quadrangle detection tracking paper corners with animated green polygon.
  - Build post-capture rectification review sheet with 4 corner drag handles and $2.5\times$ magnifying loupes.
  - Compile standard scanned image PDF or JPEG without unverified OCR claims.
- [ ] **Task 5.3: RAW / DNG Direct Sensor Capture (`RawDngSession.kt`)**
  - Bind `StreamRole.STILL` `RAW_SENSOR` and package output with paired `TotalCaptureResult` into compliant Adobe DNG files.

---

### Phase 6: Motion, Polish, Haptics & Acceptance Sign-Off
**Goal:** Achieve 60fps fluidity, landscape orientation ergonomics, TalkBack accessibility, and physical verification on the Infinix X6840.

- [ ] **Task 6.1: Responsive Orientation & Landscape Grip Rail (`CameraScreen.kt`)**
  - In landscape mode (`maxWidth > maxHeight`), re-route the shutter deck to the right vertical rail (width `96dp`).
  - Rotate telemetry icons 90° in place within `300ms` without restarting the camera preview.
  - Map hardware `Volume Down` key to shutter release.
- [ ] **Task 6.2: TalkBack Accessibility & High-Contrast Validation**
  - Ensure all touch targets maintain minimum hit-box of `48dp × 48dp`.
  - Set `LiveRegionMode.Polite` on all transient status changes.
  - Verify layout stability at 200% system font scaling.
- [ ] **Task 6.3: Physical Device Sign-Off on Infinix X6840**
  - Execute test protocol in [P2_VISUAL_ACCEPTANCE_MATRIX.md](../qa/P2_VISUAL_ACCEPTANCE_MATRIX.md) and report empirical results.

---

## 3. Contract & Architectural Alignment

All components adhere strictly to the existing `:core:contracts` architecture:
- `CameraState`: Retain orthogonal separation between `PreviewLifecycle`, `PhotoState`, and `VideoState`.
- `RecordingSession`: Fully utilize `RecordingState` and `RecordingResult.Published / Failed`.
- `Controls`: Map manual vernier bounds to verified `ManualExposure(minIso, maxIso, minExposureNanos, maxExposureNanos)` and `ExposureCompensation(minIndex, maxIndex, step)`.
- `QualityGates`: Do not claim unverified hardware capabilities (such as 4K/60fps or optical zoom) unless verified via `DEVICE_OBSERVATION` on the active `SessionGeneration`.

Codex, this backlog provides a complete, clear, and uncompromising roadmap to bring Precision Cam to market-leading quality.
