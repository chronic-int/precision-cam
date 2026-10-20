# Precision Cam — P1.8 Premium Redesign: Obsidian Optics Architecture

**Document Status:** Approved Design Blueprint — Implementation Ready (Agent B — Antigravity)  
**Version:** 1.8 — 2026-10-20  
**Target Milestone:** P1.8 Premium Camera Experience  
**Author:** Antigravity (Senior Product & UX Design Architect)  
**Technical Lead:** Codex (`p1/codex-camera-runtime`)  
**Repository:** `chronic-int/precision-cam`  
**Working Branch:** `p1/antigravity-camera-ux`  

---

## 1. Executive Summary & Design Rationale

### 1.1 The Problem: Rejection of the Initial Functional Interface
The functional P1 milestone demonstrated real CameraX/Camera2 preview and JPEG capture on emulators and physical hardware. However, the interface was rejected by the project owner for appearing **antiquated, cluttered, and overly technical**. 

An objective teardown of the initial UI revealed severe usability and visual deficiencies:
1. **Intrusive Technical Header:** A heavy banner displaying `"Precision Cam"`, `"P1 / Internal Camera Alpha"`, `"NATURAL · JPEG"`, and verbose diagnostic strings consumed valuable vertical real estate.
2. **Cramped, Compromised Viewfinder:** The camera preview was visually confined by bulky toolbars and lacked full immersion.
3. **Crude Text-Button Controls:** Essential photographic functions were rendered as generic developer buttons: `"Zoom -"`, `"Zoom +"`, `"Exp -"`, `"Exp +"`, `"Focus / meter center"`, `"Review"`, and `"Switch"`.
4. **Disproportionate Bottom Panel:** The lower deck was excessively tall, loose, and unbalanced, lacking standard ergonomic groupings.
5. **Absence of a Visual Gallery Thumbnail:** Users had no immediate visual confirmation of the captured image, having to click a text button labeled `"Review"` instead of interacting with an image thumbnail.
6. **Disconnection from Premium Optical Benchmarks:** The app felt like an internal engineering test fixture rather than a refined, focused optical instrument.

### 1.2 The Solution: "Obsidian Optics"
Precision Cam P1.8 introduces **Obsidian Optics**—a sophisticated, minimalist visual and interaction language designed specifically for tactile, distraction-free photography. 

The objective is not to clone Apple's Camera app, but to **match or exceed its level of refinement, ergonomics, fluidity, and tactile feedback** while maintaining Precision Cam's distinctive character: honest hardware truth, zero artificial processing placebos, and uncompromising optical fidelity.

```
+---------------------------------------------------------------------------------+
|                               OBSIDIAN OPTICS                                   |
|                                                                                 |
|   1. THE PHOTOGRAPH IS THE HERO                                                 |
|      The preview commands the stage. Zero decorative clutter or fake dials.     |
|                                                                                 |
|   2. GLANCEABLE, TACTILE CHROME                                                 |
|      Controls float on micro-glass surfaces (CamGlass) with high contrast.      |
|                                                                                 |
|   3. ERGONOMIC LOWER THUMB ARC                                                  |
|      Every primary capture action is reachable with one hand in under 16ms.     |
|                                                                                 |
|   4. UNCOMPROMISING WYSIWYG FRAMING                                             |
|      Zero distortion, zero hidden crop. What you frame is what is saved.        |
|                                                                                 |
|   5. HARDWARE TRUTH PRESERVED                                                   |
|      Only verified hardware capabilities appear. No fake optical zoom pills.    |
+---------------------------------------------------------------------------------+
```

---

## 2. Objective Comparative Matrix: Current UI vs. P1.8 Obsidian Optics

| Interface Element | Current Functional Implementation (Rejected) | P1.8 Obsidian Optics Redesign (Approved Target) | Photographic & Usability Benefit |
| :--- | :--- | :--- | :--- |
| **Top Header** | Heavy column: `"Precision Cam"`, `"P1 / Internal Camera Alpha"`, `"NATURAL · JPEG"`, diagnostic notice text | Ultra-compact `44.dp` status rail: Flash icon, subtle EV offset badge (only when non-zero), Quick Settings pull-down indicator | Reclaims `64.dp+` of vertical space; eliminates developer jargon from the viewfinder. |
| **Viewfinder Framing** | Box with standard border, arbitrary margins, text buttons floating over preview | Edge-to-edge optical stage with precision `0.75.dp` hairline frame, crop-accurate corner tick marks, and optional 3×3/golden grid | Complete immersion. Unobstructed view of the photographic subject. |
| **Zoom Control** | Separate text buttons: `[ Zoom - ]` and `[ Zoom + ]` | Compact circular optical pill `[ 1× ]` floating above the mode horizon. Smooth pinch-to-zoom and long-press micro-dial | Instant one-touch zoom selection; tactile haptic ticks at optical thresholds. |
| **Focus & Exposure** | Static text button: `[ Focus / meter center ]` and `[ Exp - ]` / `[ Exp + ]` | Direct viewfinder tap: dynamic `44.dp` rangefinder reticle at tap coordinates with an integrated vertical micro-scrubber for EV bias | Intuitive point-of-interest metering; eliminates hunting for separate buttons. |
| **Shutter Button** | Flat Canvas circle with basic circular progress indicator | Precision 2-piece mechanical shutter: outer aerospace-grade ring (`76.dp`), inner tactile core (`60.dp`), spring dampening | Tactile physical feedback; communicates readiness, exposure, and save states instantly. |
| **Camera Switch** | Generic text button: `[ Switch ]` | Tactile `48.dp` circular aluminum button with high-contrast dual-axis curved arrows (`[ ↻ ]`) | Universal optical muscle memory; smooth `180°` micro-rotation on tap. |
| **Gallery Access** | Text button: `[ Review ]` | Squircle thumbnail (`48.dp`, `12.dp` radius) displaying the actual decoded bitmap of the last shot | Immediate visual confirmation of capture; morphs in with an optical exposure animation. |
| **Quick Settings** | Modal alert dialog with extensive vertical scroll | Pull-down semi-transparent Obsidian Glass tray (`CamGlassTray`) anchored at top or thumb height | One-handed adjustments of flash, grid, timer, and aspect without leaving capture mode. |

---

## 3. Visual Language: Obsidian Optics Design System

### 3.1 Color Palette & Surface Tokens
The camera operates in a **permanent achromatic dark environment** (`C < 1.0` in OKLCH space). Neutral obsidian surfaces prevent chromatic bias, ensuring the photographer's perception of skin tones, shadow warmth, and color temperature remains true to the scene.

```kotlin
// Compose Color Palette: Obsidian Optics
val CamObsidianVoid         = Color(0xFF050706) // Absolute deep surround behind letterbox
val CamObsidianBase         = Color(0xFF0A0D0B) // Main camera stage background
val CamObsidianElevated     = Color(0xFF121614) // Toolbars and card backgrounds
val CamObsidianContainer    = Color(0xFF1B211D) // Inactive control pill background

// Micro-Glass Translucency (Over Preview)
val CamGlassPill            = Color(0xB3121614) // 70% alpha micro-glass for HUD pills
val CamGlassTray            = Color(0xD90A0D0B) // 85% alpha glass for Quick Settings drawer
val CamGlassScrimHeavy      = Color(0xEB050706) // 92% alpha for blocking recovery/alerts

// Precision Hairline Strokes
val CamHairlineSubtle       = Color(0x26E2E8E4) // 15% alpha optical frame
val CamHairlineActive       = Color(0x66E2E8E4) // 40% alpha active pill border
val CamHairlineFocus        = Color(0xFFF7D154) // 100% Gold Rangefinder Reticle
val CamHairlineKeyline      = Color(0x80000000) // Inner/outer contrast shadow for reticle

// Ink & Photographic Accents
val CamInkPrimary           = Color(0xFFF5F7F6) // Pure optical white (18.2:1 contrast)
val CamInkSecondary         = Color(0xFFA6B2AC) // Muted metallic label (10.1:1 contrast)
val CamInkDisabled          = Color(0xFF55605A) // Disabled control text (4.5:1 contrast)

val CamAccentOpticalSage    = Color(0xFFB4D6BE) // Verified readiness & completed save
val CamAccentPrecisionGold  = Color(0xFFF7D154) // AF/AE reticle & manual lock
val CamAccentWarningAmber   = Color(0xFFE5A93C) // Active EV bias & private retention warning
val CamAccentAlertCrimson   = Color(0xFFE05246) // Storage full, hardware error, thermal alert
```

### 3.2 Typography: Tabular Photographic Geometry
All telemetry readouts (zoom ratios, EV values, timer counts, frame dimensions) **must utilize tabular numerals (`tnum`)** to guarantee that digits never cause horizontal layout shifts.

- **`CamHeroDisplay`**: 20.sp / 26.sp, SemiBold (600), LetterSpacing `-0.2.sp` — Mode titles, primary error headlines.
- **`CamTelemetryMain`**: 14.sp / 18.sp, Monospace / Sans with `fontFeatureSettings = "tnum"`, Medium (500) — Zoom pills (`1.0×`), EV indicator (`+0.7 EV`), Timer (`3s`).
- **`CamTelemetryMicro`**: 11.sp / 14.sp, Sans with `fontFeatureSettings = "tnum"`, SemiBold (600), Tracking `+0.6.sp` — Micro-badges (`DIGITAL`, `AF-L`, `RAW`, `HDR`).
- **`CamModeLabel`**: 13.sp / 16.sp, Sans, SemiBold (600), Uppercase, Tracking `+1.4.sp` — Central mode carousel (`PHOTO`).
- **`CamBodyRegular`**: 14.sp / 20.sp, Sans, Normal (400) — Rationale, error descriptions, settings options.

---

## 4. Re-Engineering the Primary Components

```
+---------------------------------------------------------------------------------+
| [ ⚡ Auto ]                   [ ⌄ Quick Settings ]                  [ +0.7 EV ] | <-- Top Instrument Bar
+---------------------------------------------------------------------------------+
|                                                                                 |
|                                                                                 |
|                           ┌─────────────────────┐                               |
|                           │        ( + )        │ ☀️ [+0.7]                     |
|                           └─────────────────────┘   │                           |
|                             Tap AF/AE Reticle       ●                           |
|                                                     │                           |
|                                                  EV Slider                      |
|                                                                                 |
|                                                                                 |
|                                    [ 1× ]                                       | <-- Zoom Pill
+---------------------------------------------------------------------------------+
|                                   P H O T O                                     | <-- Mode Indicator
+---------------------------------------------------------------------------------+
|       ┌────────┐                 ┌─────────┐                 ┌────────┐         |
|       │ [IMG]  │                 │   ( )   │                 │  [↻]   │         | <-- Capture Deck
|       └────────┘                 └─────────┘                 └────────┘         |
|      Recent Media                  Shutter                  Lens Switch         |
+---------------------------------------------------------------------------------+
```

### 4.1 Top Instrument Bar: From Technical Banner to Contextual HUD
- **Height & Insets:** Compact `44.dp` horizontal bar respecting `WindowInsets.statusBars` and `WindowInsets.displayCutout`.
- **Left Slot (Flash):** Discrete `36.dp` capsule pill. Displays `⚡ Off`, `⚡ Auto`, `⚡ On`, or `⚡ Torch`. Only rendered when `camera.supports(Feature.FLASH, current)` is verified.
- **Center Slot (Quick Settings Indicator):** Sleek chevron pill `[ ⌄ ]`. Tapping or swiping down smoothly drops the Quick Settings drawer. When a non-default setting is active (e.g. 3s timer), displays `[ ⏱ 3s · ⌄ ]`.
- **Right Slot (Contextual Badging):**
  - **EV Offset:** When EV compensation is not `0.0`, displays amber pill `[ +0.7 EV ]`. Tapping resets EV immediately to `0.0`.
  - **Private Retention Badge:** When unexported photos exist (`unexportedPrivateMediaCount > 0`), displays amber archive pill `[ ⚠️ 3 Saved Privately ]`. Tapping opens the SAF Export Sheet.
  - **Developer State:** The label `"P1 / Internal Alpha"` is removed from the live HUD and moved into an elegant **About & Technical Truth Sheet** accessible via Quick Settings -> `[ ℹ ]`.

### 4.2 The Live Viewfinder: Optical Immersion & WYSIWYG Contract
- **Screen Geometry:** Designed to maximize preview size while preserving a strict **1:1 framing match (What You See Is What You Get)**:
  - **4:3 Sensor Native (Default):** Fits perfectly between the Top Instrument Bar (`44.dp`) and Mode Horizon (`32.dp`), utilizing 100% of the display width. Letterbox bars house the controls naturally.
  - **Viewfinder Framing:** Framed by a subtle `0.75.dp` `CamHairlineSubtle` border with precision optical corner ticks (`4.dp` length).
  - **Optional 3×3 Grid & Level:** Rendered with hairline strokes (`0.75.dp` at `18%` opacity). When the phone is level (pitch/roll within `±0.5°`), the center horizon line snaps to `CamAccentOpticalSage`.
  - **Preview Mode Contract (FIT_CENTER vs FILL_CENTER):**
    - `FIT_CENTER` is the mandatory default for optical accuracy.
    - If a user chooses 16:9 or Full-Bleed preview mode, the UI displays clear shaded crop bars showing exactly what portion of the native 4:3 sensor image will be saved, ensuring zero surprise edge-clipping.

### 4.3 Zoom Interface: Minimalist Optical Pills & Haptic Dial
- **Eliminating Text Buttons:** The crude `[ Zoom - ]` and `[ Zoom + ]` buttons are entirely eliminated.
- **Discrete Optical Pills:**
  - Placed `16.dp` above the mode horizon inside the lower viewfinder boundary.
  - On single-lens hardware: displays a single, sleek `32.dp` circular glass pill: **`[ 1× ]`**.
  - On multi-camera devices with verified physical lens routes (`ControlCapabilities.physicalRoutes`): displays discrete optical pills (e.g., `[ 0.6× ]`, `[ 1× ]`, `[ 3× ]`).
- **Interactive Gestures:**
  - **Pinch-to-Zoom:** Direct two-finger pinch on the viewfinder smoothly adjusts the zoom ratio between `ZoomCapability.minRatio` and `maxRatio`.
  - **Slide-to-Zoom (Micro-Dial):** Long-pressing or dragging the `[ 1× ]` pill horizontally expands a precision radial arc ruler. Sliding the thumb scrubs zoom smoothly with `CLOCK_TICK` haptics at `0.1×` intervals.
  - **Digital Crop Disclosure:** Whenever zoom ratio exceeds verified optical limits, the readout displays `1.8×` with a micro-caption `DIGITAL`, fulfilling the hardware truth contract without visual clutter.

### 4.4 Focus and Exposure: Precision Rangefinder Reticle & Micro-Scrubber
- **Viewfinder Tap Action:**
  - Tapping anywhere in the active viewfinder immediately positions a **Rangefinder Reticle** at `(x, y)`.
  - **Reticle Geometry:** `44.dp x 44.dp` rounded square with corner brackets and a center micro-dot (`1.5.dp` `CamHairlineFocus` with outer shadow keyline for visibility against bright white subjects).
  - **Animation:** Reticle springs from `56.dp` down to `44.dp` over `140ms` (`FastOutSlowInEasing`). When focus lock is confirmed by CameraX, the reticle pulses `CamAccentOpticalSage` for `100ms`.
- **Integrated EV Micro-Scrubber:**
  - Immediately to the right of the reticle (`12.dp` offset), a vertical sun icon `☀️` and a `64.dp` scrub track appear.
  - Dragging up/down adjusts exposure compensation smoothly, updating the live EV readout (`+0.3`, `+0.7`, `-1.0`).
- **Persistence & Lock:**
  - If untouched for `3.0 seconds`, the reticle and EV slider smoothly fade out (`alpha -> 0.0f` over `200ms`).
  - **Long-Press (500ms):** Engages **`AF/AE LOCK`**. The reticle turns solid gold with a `[ 🔒 AF/AE LOCKED ]` micro-capsule. Focus and exposure remain pinned across shots until tapped again.

### 4.5 The Capture Deck: Tactile Console Architecture
The lower console is redesigned as a compact, balanced, high-ergonomics deck (`88.dp` height + navigation bar insets):

```
+---------------------------------------------------------------------------------+
|                                   P H O T O                                     | <-- Mode Horizon (28.dp)
+---------------------------------------------------------------------------------+
|                                                                                 |
|        ┌─────────┐                 ┌─────────┐                 ┌─────────┐      |
|        │  [IMG]  │                 │   ( )   │                 │   [↻]   │      | <-- Deck Controls
|        └─────────┘                 └─────────┘                 └─────────┘      |
|      Gallery Slot                    Shutter                   Camera Switch    |
|     (48.dp Squircle)             (76.dp Console)              (48.dp Circle)    |
|                                                                                 |
+---------------------------------------------------------------------------------+
```

#### A. Gallery Slot (Left, `48.dp` Squircle)
- Renders the actual bitmap thumbnail of the most recently published photo, clipped to `RoundedCornerShape(12.dp)` with a `1.dp` `CamHairlineSubtle` border.
- **In-Flight Save State:** When `MediaSavingState.WRITING` is active, a `2.dp` `CamAccentOpticalSage` circular progress arc sweeps the perimeter of the thumbnail.
- **Terminal Publication:** Upon `MediaPublished`, the new thumbnail scales in (`0.85f -> 1.0f`, `160ms`) with an optical flare border.
- **Private Retention Warning:** If `unexportedPrivateMediaCount > 0`, an amber archive badge `!` overlays the corner.
- **Tap Action:** Launches the system photo viewer for `PublishedMedia.uri` or opens the SAF Export Sheet for retained media.

#### B. The Obsidian Shutter (Center, `76.dp` Console)
- **Geometry:** 
  - Outer ring: `76.dp` diameter, `3.5.dp` stroke in crisp `CamInkPrimary`.
  - Inner tactile core: `60.dp` solid white disc with a `4.dp` breathing gap.
- **Choreography:**
  - **Touch Down:** Inner disc scales to `88%` with mechanical spring response.
  - **Sensor Capture (`ExposureCompleted`):** Zero full-screen blackout. A `90ms` `1.5.dp` inset border pulse flashes around the viewfinder frame, signaling the sensor read is complete.
  - **Saving:** Shutter inner core returns to `1.0f` at `40%` opacity while `photo.busy == true`, immediately readying for the next shot without blocking preview.

#### C. Camera Switch (Right, `48.dp` Circle)
- Circular micro-glass button (`CamGlassPill`) with a precision dual-axis curved arrow icon (`[ ↻ ]`).
- **Interaction:** Tapping triggers `HapticFeedbackConstants.CLOCK_TICK`, smoothly rotates the icon `180°`, advances `SessionGeneration`, and cross-dissolves the viewfinder cleanly to the alternate lens.
- Hidden automatically on single-camera hardware.

---

## 5. Quick Settings: The Precision Instrument Tray

Replacing the disruptive alert dialog, the **Precision Instrument Tray** is a semi-transparent obsidian drawer (`CamGlassTray`) that glides down smoothly over the top of the viewfinder:

```
+---------------------------------------------------------------------------------+
|                               Q U I C K   S E T T I N G S                       |
+---------------------------------------------------------------------------------+
|  FLASH           [ Auto ]        [ On ]        [ Off ]        [ Torch ]         |
|  GRID            [ Off ]         [ 3×3 ]       [ Golden ]     [ Level ]         |
|  TIMER           [ Off ]         [ 3s ]        [ 10s ]                          |
|  FRAMING         [ 4:3 (Full) ]  [ 16:9 ]      [ 1:1 ]                          |
|  MIRROR FRONT    [ Off ]         [ On ]                                         |
+---------------------------------------------------------------------------------+
|  [ ℹ System & Sensor Information ]                   [ ✖ Close Tray ]           |
+---------------------------------------------------------------------------------+
```

- **Trigger:** Swipe down on the upper half of the viewfinder, or tap the top status bar chevron.
- **Ergonomics:** Dismisses with a swipe up or tap outside. Zero occlusion of primary shutter controls.
- **Technical Integrity:** Every toggle maps directly to verified capabilities (`Feature.FLASH`, CameraX grid lines, timer coroutines). The `[ ℹ ]` button opens the detailed diagnostics sheet containing hardware level, camera ID, sensor resolution, and software commit SHA.

---

## 6. Implementation Architecture & Codex Work Breakdown

To ensure rapid, safe execution without breaking existing contracts or regressions, Codex can implement this redesign in **five focused, incremental pull requests**:

```mermaid
graph TD
    PR1[PR 1: Obsidian Optics Theme & Compose Tokens] --> PR2[PR 2: Top HUD & Quick Settings Tray]
    PR2 --> PR3[PR 3: Viewfinder Reticle & Tap Exposure Scrub]
    PR3 --> PR4[PR 4: Capture Deck Console & Gallery Thumbnail]
    PR4 --> PR5[PR 5: Motion, Polish & Visual Acceptance Sign-off]
```

1. **Phase 1 — Design Tokens & Surface System:** Introduce `ObsidianTheme.kt` with the complete color, typography, shape, and micro-glass tokens.
2. **Phase 2 — Top HUD & Quick Settings:** Replace the bulky `MainActivity` header with the compact `44.dp` `TopInstrumentBar` and slide-down `QuickSettingsTray`.
3. **Phase 3 — Interactive Viewfinder Overlays:** Implement the `RangefinderReticle` with spring physics and the vertical `ExposureMicroScrubber`.
4. **Phase 4 — Capture Deck & Real Gallery Thumbnail:** Build the 3-piece `CaptureDeck` with real thumbnail bitmap loading (`PhotoRepository.latestThumbnail`), squircle clip, and mechanical shutter.
5. **Phase 5 — Polish, Haptics & Verification:** Wire `HapticFeedbackConstants`, verify `FIT_CENTER` aspect accuracy, and execute visual acceptance tests.
