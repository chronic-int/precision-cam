# Precision Cam — P1.10 Premium Experience Evolution & UI Polish

**Document Status:** Approved P1.10 UX Architecture & Implementation Audit (Agent B — Antigravity)
**Version:** 1.1 — 2026-10-20 (Technical Alignment with Codex Reference `5386a88`)
**Reviewed Implementation Baseline:** `p1/codex-camera-runtime` (`e33f123d1c651594b347edcc2b7d3d23e16fb5a9`, `5386a888dcb1a92c2a9afcbf70fd960c4912fac9`)
**Target Module:** `app/src/main/kotlin/com/precisioncam/app/ui/`
**Owner:** Antigravity (UX, QA & Performance Design Lead)
**Technical Lead:** Codex

---

## 1. Executive Summary & Design Vision

The initial implementation of the **Obsidian Optics** redesign in Jetpack Compose by Codex represents a major leap forward over the initial functional shell. It successfully eliminates the clunky 80dp text header, introduces a true 4:3 `FIT_CENTER` letterboxed viewfinder, establishes a tactile two-piece mechanical shutter, decodes real JPEG thumbnails with EXIF orientation handling off the main thread, and provides comprehensive safety panels and privacy-safe feedback reporting.

Moving toward an **unmistakably premium daily driver**—matching the ergonomics, visual calmness, and fluidity of the iPhone Camera, Google Pixel Camera, and Samsung Galaxy Camera while maintaining Precision Cam's authentic optical identity—requires continuous, rigorous refinement.

This document performs an exhaustive audit of the actual Compose codebase, identifies subtle ergonomic frictions, and provides concrete, performance-conscious polish specifications aligned with Codex's technical architecture.

---

## 2. Audit of the Actual Compose Implementation

A line-by-line architectural review of the core UI files on `origin/p1/codex-camera-runtime` reveals the following real-world implementation characteristics:

```
+--------------------------------------------------------------------------------------------------+
| IMPLEMENTATION AUDIT SUMMARY (Codex P1.9 Baseline & Technical Alignment)                         |
+--------------------------------------------------------------------------------------------------+
| File                   | Implemented Features            | Identified Frictions & Polish Gaps     |
+------------------------+---------------------------------+----------------------------------------+
| ObsidianTheme.kt       | Pure color tokens, typography   | Standardize surface tokens;            |
|                        | with tnum monospace, dark theme | avoid contrast drift across screens    |
| PhotoThumbnail.kt      | IO-thread decode, sample sizing | Thumbnail scale-in and flare not tied   |
|                        | to <=256px, EXIF matrix rotate  | to Compose publication event           |
| CameraSafetyPanels.kt  | Cooling screen, Retained panel, | Dialogs use standard Material styling  |
|                        | permission flow, camera notices | rather than Obsidian glass treatment   |
| CameraViewfinder.kt    | FIT_CENTER stage, pinch zoom,   | EV scrubber auto-dismiss paused on     |
|                        | Rangefinder reticle, 90ms pulse | contact (implemented in 5386a88)       |
| CameraControls.kt      | Vector glyphs, 48dp icon btns,  | Static "PHOTO" text adds visual weight |
|                        | mechanical shutter, rotating flip| Zoom pill lacks verified optical steps |
| CameraScreen.kt        | Top rail, gesture coalescing,   | Transient notices moved to top; bottom |
|                        | sliding tray, technical dialog  | EV drawer kept for TalkBack access     |
+------------------------+---------------------------------+----------------------------------------+
```

### 2.1 File-by-File Technical Findings

#### 1. `ObsidianTheme.kt`
- **Strengths:** Zero bitmap dependencies, clean dark color scheme using `CamColors.Void` (`#050706`), `CamColors.Base` (`#0A0D0B`), and `CamColors.Elevated` (`#121614`). `CamTelemetry` properly configures tabular numbers (`tnum`) and monospace typography.
- **Weaknesses / Polish Gaps:** Color alphas are scattered inline throughout `CameraScreen.kt`. Standardizing surface elevation tokens (`CamSurfaceDim`, `CamSurfaceGlass`, `CamSurfaceHairline`) will eliminate inconsistent contrast.

#### 2. `PhotoThumbnail.kt`
- **Strengths:** Highly defensive, memory-safe architecture. Bounded allocation (`maxOf(w, h) / sample > 256`), proper `use` block on `InputStream`, off-main coroutine execution, and complete EXIF orientation matrix handling (including mirror/flip cases 2, 4, 5, 7).
- **Weaknesses / Polish Gaps:** The UI treats the thumbnail purely as a static image without entry transition choreography when a new photo is published.

#### 3. `CameraSafetyPanels.kt`
- **Strengths:** Hardware truthfulness. `RetainedMediaPanel` clearly explains data loss risk upon app uninstall, separates decodable from corrupted media, and offers private review, gallery retry, and SAF export. `cameraNotice(model)` maps states accurately to string resources.
- **Weaknesses / Polish Gaps:** `AlertDialog` containers look like standard Material dialogs rather than custom optical instrument sheets.

#### 4. `CameraViewfinder.kt`
- **Strengths:** Implementation of the `FIT_CENTER` contract via `nativeRatio` calculation from `model.previewDimensions`. Viewfinder shutter pulse (`90ms` white frame border) is implemented without frame blackout. Spring animation on the reticle (`56f` -> `44f`) provides tactile feedback.
- **Codex Alignment:** In response to audit feedback, Codex implemented a 4.5s inactivity timer that pauses throughout native preview or contextual EV contact, resetting upon generation invalidation (`39f2919`, `bc442ec`).

#### 5. `CameraControls.kt`
- **Strengths:** Pure programmatic vector rendering in `CamIcon` with zero asset overhead. Shutter button incorporates a two-piece mechanical design with spring scale (`0.88f`) and distinct loading spinner during capture. Camera flip icon rotates 180° on toggle.
- **Weaknesses / Polish Gaps:**
  - The static green text `"PHOTO"` sits prominently above the shutter. Because P1 implements baseline photo mode only, having a permanent mode label creates unnecessary visual weight. It should be subdued or integrated into the top telemetry capsule.

#### 6. `CameraScreen.kt`
- **Strengths:** Gesture coalescing (`desiredZoom`, `desiredEv`) prevents flooding CameraX while maintaining UI responsiveness. Stale generations cleanly discard pending inputs. BackHandler dismisses trays predictably.
- **Codex Alignment:** Non-urgent transient notices were moved to the top bar to resolve bottom HUD overcrowding. The bottom EV drawer is intentionally retained to preserve accessibility, keyboard navigation, and TalkBack pathways, as contextual EV requires qualified metering first.

---

## 3. Component-by-Component Polish Specifications

### 3.1 Viewfinder Proportions & Stage Geometry
1. **True Symmetrical Letterboxing:**
   - On 20:9 displays, a 4:3 native preview horizontally occupies 100% of display width and leaves ~28% vertical letterbox space.
   - Symmetrical vertical alignment is mandatory: top status rail occupies the top letterbox; capture deck occupies the bottom letterbox.
   - Zero overlap of persistent controls onto the active photographic image area.
2. **Composition Grid Enhancements:**
   - The Rule of Thirds grid lines must be rendered with `CamColors.Hairline.copy(alpha = 0.25f)` at exactly `0.75.dp` stroke width.
   - Grid lines must be clipped strictly within the computed `stageWidth` and `stageHeight` bounds, never bleeding into the black letterbox borders.

```
+-------------------------------------------------------------+
| TOP LETTERBOX (48.dp): Flash | Telemetry Pill | Settings    |
+-------------------------------------------------------------+
|                                                             |
|                                                             |
|                 ACTIVE 4:3 SENSOR VIEWFINDER                |
|                    (1:1 WYSIWYG FRAMING)                    |
|                                                             |
|                                                             |
+-------------------------------------------------------------+
| BOTTOM OVERLAYS (Floating 24.dp above deck): Zoom Pill      |
+-------------------------------------------------------------+
| BOTTOM LETTERBOX (104.dp): Gallery | Shutter | Switch       |
+-------------------------------------------------------------+
```

### 3.2 Top Instrument Bar Refinement
The top bar must be transformed into a cohesive, quiet telemetry rail:
- **Unified Center Telemetry Capsule:**
  Replace naked floating text with a rounded glass pill (`CamColors.Glass`, `16.dp` height padding, `RoundedCornerShape(20.dp)`):
  ```
  [ FLASH ]      [ NATURAL · JPEG · 12.2 MP ]      [ (Archive) ] [ v ]
  ```
- **Telemetry Pill Content:**
  - Displays the active profile (`NATURAL`), output format (`JPEG`), and sensor resolution (e.g. `12.2 MP`, bounded by the `12.9 MP` ordinary ceiling).
  - Clicking this capsule opens the Quick Settings / Telemetry tray directly.
- **Flash Toggle:**
  - Left-aligned 48.dp touch target (`CamIconButton`).
  - States: `FLASH_OFF` (faint hairline), `FLASH_ON` (solid gold icon). (Note: AUTO flash is not exposed without hardware driver qualification).
- **Secondary Actions:**
  - If retained media exists, display `CamGlyph.ARCHIVE` in Amber with unexported count badge.
  - Quick Settings chevron `[v]` on the far right.

### 3.3 Focus Reticle & EV Interaction
1. **Primary Interaction (In-Viewfinder Scrubber):**
   - Tap anywhere on the active viewfinder centers the Rangefinder Reticle.
   - Contextual vertical slider appears adjacent to the focus point.
   - Scrubber range uses verified rational step/range from `ExposureCompensation` (never an assumed +/-2 EV).
   - Inactivity timer is 4.5s and pauses during contact.
2. **Dual Exposure Path for Accessibility:**
   - The in-viewfinder scrubber provides visual contextual adjustment.
   - The top bar and drawer EV controls are preserved for TalkBack, keyboard, and non-touch accessibility access.

### 3.4 Zoom Control Evolution
1. **Single-Lens Hardware (Default / Baseline):**
   - Single glass pill displaying current digital zoom (e.g., `1.0×`).
   - Tapping toggles the accessible zoom slider.
2. **Verified Multi-Camera Hardware (Future-Proofed Specification):**
   - When multiple physical cameras are verified via `SessionGeneration`, discrete optical detents (`.5`, `1x`, `2x`) may be exposed. Under unverified or single-camera hardware, optical detents remain prohibited.

### 3.5 Shutter Microinteractions & Gallery Flow
1. **Shutter Press Dynamics:**
   - Press down: Inner core compresses smoothly from `60.dp` to `52.dp` (`scale 0.88f`) over `70ms` with `FastOutSlowInEasing`.
   - Release: Core springs back to `60.dp` with `spring(dampingRatio = 0.6f, stiffness = 800f)`.
   - Haptic Feedback: `performHapticFeedback(HapticFeedbackConstants.CONFIRM)` on release; falls back to `VIRTUAL_KEY` on older APIs.
2. **Acquisition Signal (Zero Blackout):**
   - Viewfinder border pulses with `1.5.dp` solid white border for exactly `90ms`.
   - Zero full-screen blackouts or blank frames, ensuring the photographer never loses subject tracking.
3. **Thumbnail Ingestion Choreography:**
   - When capture is in flight, the gallery thumbnail displays a rotating `2.dp` `CamColors.Sage` circular border progress indicator.
   - Upon `CaptureOutcome.Published`, the newly decoded thumbnail scales in from `0.92f` to `1.0f` over `180ms`.

---

## 4. Responsive & Ergonomic Layouts

```
+--------------------------------------------------------------------------------------------------+
| RESPONSIVE LAYOUT SPECIFICATIONS                                                                 |
+--------------------------------------------------------------------------------------------------+
| Configuration      | Viewfinder Placement        | Primary Controls       | Ergonomic Zone       |
+--------------------+-----------------------------+------------------------+----------------------+
| Portrait (20:9)    | Centered 4:3 (letterboxed)  | Bottom 104.dp Deck     | Lower 35% thumb arc  |
| Compact (<640dp)   | Centered 4:3 (compact)      | Bottom 88.dp Deck      | Compact 48dp targets |
| Landscape (Right)  | Left-aligned 4:3            | Right 104.dp Column    | Right grip thumb arc |
| Tablet (>=600dp)   | Center Stage 4:3            | Right Shutter Rail     | Left Secondary Rail  |
| Foldable Tabletop  | Top Half (above hinge)      | Bottom Half (deck/tray)| Split Hinge Protocol |
+--------------------------------------------------------------------------------------------------+
```

### 4.1 Landscape Layout (Right-Handed Grip Rail)
- Viewfinder stage is anchored to the left of the screen with `FIT_CENTER` aspect ratio preserved.
- Capture Deck moves to a vertical 104.dp column on the right edge:
  - Top: Camera Switch (`CamGlyph.SWITCH`)
  - Center: 76.dp Shutter Button (directly under right thumb)
  - Bottom: 48.dp Gallery Thumbnail
- Top Status Rail remains horizontally oriented at the top edge.

### 4.2 Large Screen & Tablet Layout (Two-Handed Split Rail)
- When `LocalConfiguration.current.smallestScreenWidthDp >= 600`:
  - Viewfinder occupies center 4:3 stage.
  - Right rail houses the shutter button and zoom controls.
  - Left rail houses flash, format indicators, settings, and gallery review.

### 4.3 Foldable / Tabletop Posture
- When posture is detected as half-folded (`FoldingFeature.State.HALF_OPENED`):
  - Viewfinder is rendered strictly in the upper display portion above the hinge.
  - Full capture deck, zoom dial, and quick settings are laid out on the bottom flat surface.

---

## 5. Dynamic Type & Accessibility Hardening

1. **Font Scale Resilience:**
   - All text labels must use `fontSize = 12.sp` or `14.sp` with `maxLines = 1` and `TextOverflow.Ellipsis`.
   - Never constrain parent containers with fixed heights if they contain dynamic text. The 48.dp and 104.dp decks use `heightIn(min = 48.dp)` to allow vertical expansion rather than clipping.
2. **Strict Touch Target Enforcement:**
   - Every interactive touch target is certified `>= 48.dp × 48.dp` per WCAG 2.1 Success Criterion 2.5.5.
   - Programmatic icons (`24.dp`) are wrapped in `Box(Modifier.size(48.dp))` with `Role.Button`.
3. **TalkBack Semantics:**
   - Shutter button announces `"Take photo"` when idle; `"Capturing photo, please wait"` when busy.
   - Gallery button announces `"Review photo"` when media exists; `"No photos taken"` when empty.
   - Status changes (exposure complete, save complete, thermal cooling) emit `LiveRegionMode.Polite` announcements.
