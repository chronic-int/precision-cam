# Precision Cam — P2.2 Design Execution Handoff & Implementation Guidance

**Document Status:** Approved Engineering Handoff — P2.2 Build-Ready Delivery  
**Version:** 2.2 — 2026-10-21  
**Author:** Antigravity (Lead Product Designer & UX Architect)  
**Recipient / Technical Authority:** Codex (Android Camera Runtime Lead)  
**Target Milestone:** P2.2 Physical Device Test Readiness (17:00 Africa/Maputo)  
**Integration Baseline:** P2.1 Checkpoint `f1f359984f9d0eb07f1e6c035a1407d16505c815`  
**Governing Branch:** `p1/antigravity-camera-ux`  

---

## 1. Executive Summary & Collaboration Alignment

Codex, your implementation in P2.1 (`f1f3599`) successfully established the executable Android foundations for CameraX 1.6.2 `Recorder`, SDR quality discovery, native elapsed time tracking, audio permission isolation, and safe MP4 finalization.

Now, we must bring the user experience to the same high level of polish and visual maturity as the underlying engine. This handoff provides **exact, build-ready implementation specifications** for the Photo, Video, and Mode Navigation interfaces.

Per our architectural mandate:
- **Prioritize removing obsolete UI structures** rather than layering new composables on top of old debug rows.
- **Enforce strict technical truthfulness** across all telemetry, aspect ratios, and control lockouts.
- **Maintain zero fake functionality** (no fake stereo meters, no fake f-stop aperture blades, no still snapshots during video until qualified).

---

## 2. Component Refactoring & Removal Plan

To clean up the codebase and eliminate visual debt, the following existing Compose structures in `app/src/main/kotlin/com/precisioncam/app/ui/` should be refactored or replaced:

```
┌────────────────────────────────────────────────────────────────────────┐
│                   COMPOSE REFACTORING & REMOVAL PLAN                   │
├──────────────────────────────┬─────────────────────────────────────────┤
│ Obsolete / Prototype UI (P2.1)│ Obsidian Optics 2.0 Replacement (P2.2)  │
├──────────────────────────────┼─────────────────────────────────────────┤
│ Loose header row with text   │ TopCapsule Component (40dp pill)        │
│ buttons in CameraScreen.kt   │ [Flash] · [NATURAL · 8.0 MP] · [Settings│
├──────────────────────────────┼─────────────────────────────────────────┤
│ Raw TextButton ModeNavigation│ ModeCarousel Component                  │
│ in VideoControls.kt          │ Horizontally centered snap carousel     │
├──────────────────────────────┼─────────────────────────────────────────┤
│ Raw AlertDialog ModeLibrary  │ ModeLibrarySheet Component              │
│ text dump in VideoControls.kt│ Tactical 2-column card grid with badges │
├──────────────────────────────┼─────────────────────────────────────────┤
│ Floating text box VideoStatus│ VideoRecordingHud Component             │
│ in VideoControls.kt          │ Blinking red dot, elapsed time, mic pill│
├──────────────────────────────┼─────────────────────────────────────────┤
│ Basic VideoCaptureDeck with  │ Refined VideoShutterDeck Component      │
│ text "Pause" in VideoControls│ 80dp pulsing ring, 32dp square, pause   │
├──────────────────────────────┼─────────────────────────────────────────┤
│ Isolated zoom button opening │ LensSelector Component                  │
│ full linear slider           │ Identifies 1× WIDE optical vs 2× CROP   │
└──────────────────────────────┴─────────────────────────────────────────┘
```

---

## 3. Exact Component Specifications & State Mappings

### 3.1 Component 1: The Top Instrument Capsule (`TopCapsule`)
- **Container:** `Box` / `Row` centered at top letterbox bar.
  - Height: `40.dp`, Width: `220.dp`, Shape: `RoundedCornerShape(20.dp)` (full pill).
  - Background: `CamColors.Glass` (`#0A0D0BE6`), Border: `1.dp` `CamColors.Hairline`.
- **Left Slot (Flash Toggle):**
  - Size: `32.dp × 32.dp` (Hit-box `48.dp × 48.dp`).
  - Active: Bolt icon in `CamColors.Gold`; Inactive: Bolt icon in `CamColors.Ink`.
  - Action: `controller.toggleFlash()` (disabled when `mode == CameraMode.VIDEO`).
- **Center Slot (Telemetry Badge):**
  - Text style: `CamTelemetry.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold)`.
  - Photo mode: `"NATURAL · JPEG · ${model.photoDimensions?.let { String.format(Locale.ROOT, "%.1f MP", (it.width * it.height) / 1_000_000.0) } ?: "8.0 MP"}"`.
  - Video mode: `"${model.recording.selectedQuality ?: "FHD"} · SDR · ${if (model.recording.audioRequested) "AUDIO" else "SILENT"}"`.
- **Right Slot (Disclosure Chevron):**
  - Vector: `CamIcon(CameraGlyph.CHEVRON)` rotating 180° when Quick Settings is open.

### 3.2 Component 2: High-Visibility Recording HUD (`VideoRecordingHud`)
- **Visibility:** Visible only when `model.camera.mode == CameraMode.VIDEO && model.camera.video.busy`.
- **Left Section (Timecode):**
  - Blinking red circular indicator (`10.dp`, `CamColors.RecordingRed`). Pulses via an infinite transition sine curve (1.2s period).
  - Elapsed Time: Formatted as `String.format(Locale.ROOT, "REC %02d:%02d", seconds / 60, seconds % 60)` from `model.recording.elapsedNanos / 1_000_000_000`. Text style: `CamTelemetry.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = CamColors.Ink)`.
- **Center Section (Truthful Audio Status):**
  - Pill container: Height `26.dp`, radius `13.dp`, background `CamColors.Glass`, border `CamColors.Sage`.
  - Content: If `model.recording.audioRequested` is true, displays `"MIC ACTIVE · SDR"` in `CamColors.Sage`. If false or mic denied, displays `"SILENT RECORDING"` in `CamColors.Amber`.
- **Right Section (Storage Status):**
  - Pill container: Height `26.dp`, radius `13.dp`.
  - Text: `"${model.recording.selectedQuality ?: "FHD"} · STORAGE OK"` in `CamColors.Secondary`.

### 3.3 Component 3: Dedicated Video Capture Deck (`VideoShutterDeck`)
- **Outer Ring:** Diameter `80.dp`, stroke width `3.5.dp`.
  - Idle: White `CamColors.Ink`.
  - Recording: Animated red pulsing ring (`CamColors.RecordingRed`).
- **Inner Shutter Core:**
  - Idle: Circle `58.dp` in `CamColors.Alert`.
  - Recording: Animates to a `32.dp × 32.dp` rounded square (`RoundedCornerShape(6.dp)`) in `CamColors.RecordingRed`.
  - Finalizing / Storage Busy: Displays `CircularProgressIndicator(44.dp, color = CamColors.Ink)`.
- **Right Wing (Pause / Resume):**
  - Active only when `phase in setOf(RecordingState.RECORDING, RecordingState.PAUSED)`.
  - Shape: Circle `44.dp`, background `CamColors.Glass`, border `CamColors.Hairline`.
  - Icon: Pause bars (`||`) when recording; Play triangle (`▶`) when paused.
  - Action: `if (phase == RecordingState.PAUSED) controller.resumeVideo() else controller.pauseVideo()`.
- **Left Wing (Media Review):**
  - Disabled and dimmed (`alpha = 0.35`) during active recording.
- **No Still Snapshot Button:** Still capture is disabled during active video recording, strictly matching `CameraReducer` still-lockout rules.

### 3.4 Component 4: Refined Primary Mode Carousel (`ModeCarousel`)
- **Placement:** Positioned `18.dp` above the shutter deck. Height: `44.dp`.
- **Modes:** Horizontal row: `PHOTO`, `VIDEO`, `MODES`.
- **Active State:**
  - Active item renders in `CamColors.Sage` (`#B4D6BE`), bold weight, `13.sp`.
  - Positioned directly above a `3.dp` circular amber pip (`CamColors.Gold`).
- **Inactive State:**
  - Inactive items render in `CamColors.Secondary` (`#9EAAA3`), medium weight, `12.sp`, opacity 65%.
- **Lockout:** Mode selection is disabled (`clickable(enabled = !model.camera.video.busy && !model.camera.photo.busy)`) during in-flight operations.

### 3.5 Component 5: Tactical Mode Library Sheet (`ModeLibrarySheet`)
- **Presentation:** Replaces the raw `AlertDialog` with a sliding modal bottom sheet.
- **Header:** `"CAMERA MODE CATALOG"` with subtitle: `"Photo & Video Active · 11 Canonical Modes Planned in P2 Roadmap"`.
- **Grid Layout:** 2-column card grid. Each card has height `82.dp`, rounded corners `14.dp`, background `CamColors.Surface`, border `CamColors.Hairline`.
- **Honest Status Pills:**
  - `Photo`: `● ACTIVE ROUTE` (`CamColors.Sage`).
  - `Video`: `● ACTIVE ROUTE` (`CamColors.Sage`).
  - `Portrait` & `Night`: `PLANNED P2.3 (OEM EXTENSION)` (`CamColors.Secondary`).
  - `Pro Photo` & `Pro Video`: `PLANNED P2.4 (MANUAL CONTROLS)` (`CamColors.Secondary`).
  - `RAW / DNG` & `Document`: `PLANNED P2.4 (BAYER / PDF)` (`CamColors.Secondary`).
  - `Slow Motion`: `HARDWARE LOCKED (120FPS REQ)` (`CamColors.Alert`).
- **Action on Tap:** Tapping `Photo` or `Video` switches mode immediately and closes sheet. Tapping any planned mode opens an informative roadmap explanation dialog.

---

## 4. Prioritized Engineering Backlog for Codex

### Priority 1: Build-Ready Photo & Video Polish (Before 17:00 Test)
- [ ] **Task 1.1: Implement TopCapsule in `CameraScreen.kt`**
  - Replace the scattered top icon row with `TopCapsule`.
  - Connect Flash toggle, resolution telemetry, and Quick Settings disclosure.
- [ ] **Task 1.2: Refactor `ModeNavigation` in `VideoControls.kt`**
  - Implement horizontal snap styling for `PHOTO`, `VIDEO`, and `MODES` with the sage highlight and gold pip.
  - Disable mode switching during `video.busy` and `photo.busy`.
- [ ] **Task 1.3: Refactor `VideoCaptureDeck` in `VideoControls.kt`**
  - Implement `80dp` outer ring, shape-morphing inner rounded square (`32dp`), and dedicated pause/resume button.
  - Ensure still capture button is absent.
- [ ] **Task 1.4: Refactor `VideoStatus` into `VideoRecordingHud`**
  - Render blinking red dot + `REC 00:14` + `MIC ACTIVE` pill.
  - Ensure HUD activates immediately upon `RecordingState.RECORDING` and `PAUSED`.

### Priority 2: Next Mode Foundations (Post-Test Sprint)
- [ ] **Task 2.1: Portrait Mode OEM Extension Hook**
  - Connect CameraX `ExtensionMode.PORTRAIT` probe in `AndroidCapabilityProbe.kt`.
  - Implement `BlurStrengthSlider` (0% to 100%) in `CameraControls.kt`.
- [ ] **Task 2.2: Night Mode OEM Extension Hook**
  - Connect CameraX `ExtensionMode.NIGHT` probe.
  - Implement countdown exposure ring in shutter button.
- [ ] **Task 2.3: Pro Photo Verified Manual Controls Hook**
  - Inspect `controls.manualExposure` and `controls.exposureCompensation`.
  - Implement horizontal vernier dial ribbon in `ProControls.kt`.

Codex, this backlog equips you with exact, unambiguous guidance to make the camera interface build-ready and physically verifiable.
