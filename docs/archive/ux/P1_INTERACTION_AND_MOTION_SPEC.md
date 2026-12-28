# Precision Cam — P1.8 Interaction, Motion & Tactile Feedback Specification

**Document Status:** Approved Motion Blueprint — Implementation Ready (Agent B — Antigravity)  
**Version:** 1.8 — 2026-10-20  
**Target Milestone:** P1.8 Premium Camera Experience  
**Author:** Antigravity (Senior Product & UX Design Architect)  
**Technical Lead:** Codex (`p1/codex-camera-runtime`)  
**Repository:** `chronic-int/precision-cam`  
**Working Branch:** `p1/antigravity-camera-ux`  

---

## 1. Interaction & Motion Philosophy: "Mechanical Precision"

In an optical instrument, motion is not decorative; it is **tactile telemetry**. Every transition, scale change, and haptic impulse communicates physical state:
1. **Zero Fake Shutter Blackout:** High-end mirrorless cameras and pro smartphone sensors do not drop frames or black out during capture. Precision Cam never blacks out the screen for 300ms. Viewfinder continuity is preserved at all times.
2. **Instantaneous Response (`< 16ms` Touch Latency):** Interactive elements respond on the very first display frame (`16.6ms` at 60Hz, `8.3ms` at 120Hz).
3. **No Heavy GPU Blur Passes:** Real-time preview frames are never passed through expensive multi-pass Gaussian blur shaders that degrade thermal headroom or reduce camera frame rate. Translucent micro-surfaces use pre-composited alpha colors (`CamGlassPill`, `CamGlassTray`).
4. **Physical Mechanical Resistance:** Gestures use subtle spring damping (`DampingRatioLowBouncy`, `StiffnessMediumLow`) to feel like precision-machined mechanical metal rather than loose digital web elements.

---

## 2. Shutter Interaction & Capture Choreography

```
+-----------------------------------------------------------------------------------------+
|                              SHUTTER CAPTURE TIMELINE                                   |
|                                                                                         |
|  [ Finger Down ]                                                                        |
|        │                                                                                |
|        ▼ (0ms - 60ms)                                                                   |
|   Scale 1.0 -> 0.88                                                                     |
|   Haptic: KEYBOARD_TAP                                                                  |
|        │                                                                                |
|        ▼ (t_exposure ~ 30-150ms)                                                        |
|   Exposure in progress (EXPOSING)                                                       |
|   Inner disc: CamAccentOpticalSage (#B4D6BE)                                            |
|        │                                                                                |
|        ▼ (t_completed)                                                                  |
|   ExposureCompleted Callback from Sensor                                                |
|   Haptic: CLOCK_TICK                                                                    |
|   90ms Inset Frame Pulse (Viewfinder perimeter flashes 1.5.dp CamInkPrimary)           |
|   VIEWFINDER REMAINS 100% ACTIVE!                                                       |
|        │                                                                                |
|        ▼ (t_writing ~ 200-800ms)                                                        |
|   Shutter returns to 1.0 scale at 40% alpha                                             |
|   Gallery Slot: 2.dp CamAccentOpticalSage circular progress ring sweeps perimeter       |
|        │                                                                                |
|        ▼ (t_published)                                                                  |
|   MediaPublished Callback                                                               |
|   Shutter: Restores to 100% solid white (Ready for next capture)                        |
|   Gallery Slot: New thumbnail scales in (0.85 -> 1.0, 160ms) + 600ms corner checkmark   |
|   A11y: TalkBack announces "Photo saved to gallery"                                     |
+-----------------------------------------------------------------------------------------+
```

### 2.1 The Four-Stage Shutter Pipeline

#### Stage 1: Finger Touch Down (`t = 0ms`)
- **Visual:** Inner white disc (`60.dp`) scales smoothly down to `0.88f` using a mechanical spring (`stiffness = StiffnessMedium, dampingRatio = DampingRatioNoBouncy`).
- **Tactile:** Dispatches `HapticFeedbackConstants.CONFIRM` (or `KEYBOARD_TAP` on legacy Android).
- **Event:** Coordinator prepares capture payload and submits request to CameraX `ImageCapture`.

#### Stage 2: Sensor Acquisition (`ExposureState.EXPOSING`)
- **Visual:** Inner core shifts tint to `CamAccentOpticalSage` (`#FFB4D6BE`).
- **Low-Light / Long Exposure (if exposure > 150ms):** Outer `76.dp` ring sweeps an indeterminate clockwise arc (`3.dp` stroke) and the top HUD briefly surfaces a subtle micro-toast: `[ Capturing — Hold steady ]`.
- **Viewfinder:** Preview continues streaming live frames. Zero screen blackout.

#### Stage 3: Exposure Completed (`CameraEvent.ExposureCompleted`)
- **Trigger:** CameraX callback confirms raw sensor readout is complete. The user may now lower or move the phone without causing motion blur.
- **Visual (The Inset Shutter Pulse):** 
  - A `1.5.dp` border immediately inside the viewfinder frame flashes `CamInkPrimary` (`#FFF2F5F3` at `85%` alpha) and decays to `0%` over **`90ms`** (`LinearEasing`).
  - This mimics the tactile optical feedback of a rangefinder focal-plane shutter curtain without blinding the user.
- **Tactile:** Crisp mechanical `CLOCK_TICK` haptic impulse.

#### Stage 4: Background Writing & Gallery Ingestion (`MediaSavingState.WRITING -> PUBLISHED`)
- **Shutter Disc:** Returns to `1.0f` scale at `40%` opacity (`#66F2F5F3`). Shutter is disabled only for the microsecond required by single-in-flight queueing, returning to active readiness instantly.
- **Gallery Slot Ingestion:**
  - During write: A `2.dp` circular stroke in `CamAccentOpticalSage` rotates smoothly around the squircle perimeter (`1200ms` per revolution).
  - On `MediaPublished`: 
    - The new thumbnail bitmap scales in from `0.85f` to `1.0f` over `160ms` (`FastOutSlowInEasing`).
    - An optical flare border flashes `CamAccentOpticalSage` for `600ms`.
    - TalkBack emits a polite live announcement: `"Photo saved to gallery"`.

---

## 3. Focus & Exposure Micro-Interactions

```
+-----------------------------------------------------------------------------------------+
|                           RANGEFINDER RETICLE & EV SCRUB                                |
|                                                                                         |
|       TAP ON PREVIEW AT (X, Y)                                                          |
|            │                                                                            |
|            ▼ (0ms - 140ms)                                                              |
|       Reticle springs in from 56.dp -> 44.dp                                            |
|       Haptic: CLOCK_TICK                                                                |
|       Color: CamHairlineFocus (#FFF7D154)                                               |
|            │                                                                            |
|            ▼ (AF Converged)                                                             |
|       Reticle pulses CamAccentOpticalSage (#B4D6BE) for 100ms                           |
|       Vertical EV slider appears 12.dp to the right: ☀️ [ +0.0 ]                        |
|            │                                                                            |
|            ├──────────────────────┬─────────────────────────┐                           |
|            ▼                      ▼                         ▼                           |
|     [ User Drags Up/Down ]    [ Long Press 500ms ]     [ Inactivity 3.0s ]              |
|     EV values scrub live      AF/AE LOCK engaged       Reticle & EV slider              |
|     Haptic: FREQUENT_TICK     Reticle turns gold       fade to 0% alpha                 |
|     EV badge updates          Padlock pill: [🔒AF-L]   over 200ms                       |
|     in Top HUD                Haptic: LONG_PRESS                                        |
+-----------------------------------------------------------------------------------------+
```

### 3.1 Dynamic Rangefinder Reticle
1. **Touch Ingestion:** A single tap anywhere in the 4:3 viewfinder captures coordinates `(x, y)` normalized to `0.0..1.0`.
2. **Appearance Physics:**
   - Starts at `56.dp` with `alpha = 0.0f` and scales to `44.dp` with `alpha = 1.0f` over `140ms` using `Spring(stiffness = StiffnessMediumLow, dampingRatio = DampingRatioLowBouncy)`.
   - Corner brackets (`4.dp` length, `1.5.dp` stroke) frame the point of interest with an outer shadow keyline (`#80000000`) for guaranteed contrast against white subjects.
3. **AF Convergence Cue:** When CameraX reports AF status `LOCKED` or `CONVERGED`, the reticle stroke pulses `CamAccentOpticalSage` for `100ms` before returning to gold.

### 3.2 Integrated Vertical EV Micro-Scrubber
1. **Appearance:** Positioned `12.dp` to the right of the reticle (or `12.dp` to the left if tap is within `80.dp` of the right screen edge).
2. **Elements:**
   - Sun icon `☀️` (`16.dp` diameter) anchored at the top of the track.
   - Vertical hairline track (`64.dp` height, `1.5.dp` width).
   - Circular thumb knob (`12.dp` diameter).
   - Numerical floating pill: `[ +0.7 ]` in tabular numerals (`tnum`).
3. **Scrubbing Physics:**
   - Dragging vertically adjusts exposure compensation in discrete steps governed by `ExposureCompensation.step` (e.g. `1/3 EV` or `1/6 EV`).
   - Every step detent fires `HapticFeedbackConstants.SEGMENT_FREQUENT_TICK` (API 34+) or `CLOCK_TICK`.
   - Top Instrument Bar mirrors the active offset with the amber `[ +0.7 EV ]` pill.

### 3.3 Auto-Dismissal & AF/AE Lock
- **Auto-Dismiss:** If the user does not drag EV or tap again, the reticle and EV slider smoothly fade out after **`3.0 seconds`** (`alpha -> 0.0f` over `200ms`).
- **Long-Press Lock (`500ms`):**
  - Holding the finger down for `500ms` triggers `HapticFeedbackConstants.LONG_PRESS`.
  - Reticle locks permanently, displaying a gold padlock badge: **`[ 🔒 AF/AE LOCKED ]`**.
  - Panning the camera does not alter focus or exposure. Tapping anywhere else on the viewfinder unlocks and re-meters.

---

## 4. Zoom & Lens Switching Transitions

### 4.1 Optical Pill Selection
- Tapping a discrete optical pill (e.g. `[ 1× ]` or `[ 2× ]`):
  - Active pill scales from `1.0f` to `0.92f` on down-press, springing back to `1.0f` with an active `CamAccentOpticalSage` hairline border.
  - Viewfinder smoothly scales preview texture using hardware linear filtering (`120ms`, `FastOutSlowInEasing`).
  - Haptic: `HapticFeedbackConstants.CLOCK_TICK`.

### 4.2 Pinch-to-Zoom Gesture Physics
- Two-finger pinch on the viewfinder calculates focal point and delta scale.
- **Velocity Damping:** Pinch scaling applies an exponential moving average (`alpha = 0.25`) to prevent optical jitter.
- **Detent Snapping:** When pinching within `±0.05×` of an optical boundary (e.g. `0.95×..1.05×`), the zoom ratio gently snaps to `1.0×` with a `HapticFeedbackConstants.CLOCK_TICK`.

### 4.3 Slide-to-Zoom Micro-Dial
- Dragging horizontally from the `[ 1× ]` pill reveals a radial ruler arc with millimeter tick marks.
- The readout displays real-time zoom (e.g. `1.8× · DIGITAL`), auto-collapsing back to the pill `1.5s` after touch release.

---

## 5. Camera Lens Flip & Orientation Motion

### 5.1 Front / Rear Camera Flip (`[ ↻ ]`)
- **Icon Choreography:** The dual-arrow flip icon rotates **`180°`** clockwise (`200ms`, `FastOutSlowInEasing`).
- **Viewfinder Surface Transition:**
  - Viewfinder does not flash white or freeze on an old frame.
  - A subtle frosted obsidian cross-dissolve (`alpha = 0.0f -> 0.7f -> 0.0f` over `160ms`) masks the CameraX session unbind/rebind.
  - Live preview resumes cleanly with the alternate camera's native characteristics.

### 5.2 Device Rotation (Portrait to Landscape)
- When the device is rotated 90°:
  - The Activity does **not** restart or drop camera frames (`android:configChanges="orientation|screenSize"`).
  - All icons (Flash, Settings, Zoom Pill, Shutter glyphs, Thumbnail) counter-rotate in place by **`90°`** over `150ms` (`FastOutSlowInEasing`).
  - `ImageCapture.targetRotation` is updated atomically in the background.

---

## 6. Haptic Vocabulary & Tactile Feedback Ledger

Every haptic impulse is strictly audited, non-intrusive, and guarded by `Vibrator.hasVibrator()`:

| Action / Event | Android Haptic Constant (API 30+) | Legacy Fallback (API 23–29) | Purpose & Sensation |
| :--- | :--- | :--- | :--- |
| **Shutter Press** | `HapticFeedbackConstants.CONFIRM` | `KEYBOARD_TAP` | Crisp, solid mechanical button click |
| **Exposure Readout Complete** | `HapticFeedbackConstants.CLOCK_TICK` | `CLOCK_TICK` | Subtle metallic tick (safe to move phone) |
| **Reticle Focus Lock** | `HapticFeedbackConstants.CLOCK_TICK` | `CLOCK_TICK` | Light confirmation tick |
| **AF/AE Long-Press Lock** | `HapticFeedbackConstants.LONG_PRESS` | `LONG_PRESS` | Deep solid vibration confirming lock |
| **EV / Zoom Detent Step** | `HapticFeedbackConstants.SEGMENT_FREQUENT_TICK` | `CLOCK_TICK` | Fine mechanical gear teeth resistance |
| **Camera Switch Tap** | `HapticFeedbackConstants.CLOCK_TICK` | `CLOCK_TICK` | Satisfying toggle click |
| **Error / Storage Full Alert** | `HapticFeedbackConstants.REJECT` | Triple short pulse | Urgent double/triple warning buzz |

---

## 7. Reduced-Motion & Accessibility Enforcement

When the user enables **Remove animations** in Android Accessibility settings (`Settings.Global.TRANSITION_ANIMATION_SCALE == 0f`):
1. **Instant State Swaps:** All spring, scale, and cross-dissolve durations are clamped to **`0ms`**. State changes occur instantaneously.
2. **No Rotating Arcs:** Spinning progress indicators during writing are replaced with a static high-contrast icon (`CamAccentOpticalSage` solid dot).
3. **No Flashing Pulses:** The `90ms` exposure frame pulse is replaced with an accessible static border color swap (`CamHairlineSubtle` -> `CamAccentOpticalSage` -> `CamHairlineSubtle`) to prevent photosensitive flash triggers.
4. **Haptic & Audible Equivalence:** Haptic clicks and TalkBack announcements remain fully active, ensuring that motion reduction does not degrade tactile awareness.
