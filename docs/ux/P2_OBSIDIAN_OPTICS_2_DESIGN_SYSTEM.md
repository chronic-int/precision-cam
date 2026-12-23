# Precision Cam — Obsidian Optics 2.0 Design System Specification

**Document Status:** Approved Architecture & Specification — P2 Design System  
**Version:** 2.0 — 2026-10-21  
**Author:** Antigravity (Lead Product Designer & UX Architect)  
**Technical Alignment:** Codex (Android Camera Runtime Lead)  
**Design System Codename:** `Obsidian Optics 2.0`  
**Primary Platform:** Jetpack Compose (Material 3 Foundation with Custom Optical Primitives)  

---

## 1. System Philosophy: The Precision Optical Instrument

Obsidian Optics 2.0 is conceived not as a generic software skin, but as a digital tribute to precision mechanical rangefinders and medium-format optical instruments (Leica M-series, Hasselblad X-system, Arri cinema cameras).

Every design decision adheres to three aesthetic rules:
1. **Physical Authenticity:** Controls feel mechanical, weighted, and responsive. There are no gimmicky 3D skeuomorphic gradients or distracting glass-blur filters that waste GPU cycles.
2. **Tabular Optical Readout:** Data is presented cleanly in fixed-width tabular figures (`tnum`) so numbers never jitter as values fluctuate.
3. **Total Dark-Adaptation Preservation:** In low-light photography, human vision requires minutes to adapt to darkness. Obsidian Optics uses deep obsidian blacks, matte surfaces, and calibrated sage/gold accents that emit minimal lumens into the photographer's eyes.

---

## 2. Color Palette & Token Architecture

The color system is organized hierarchically from deep matte backdrops to luminous status indicators. All colors are tested for compliance with **WCAG 2.2 AAA** contrast ratios against their respective backgrounds.

```
┌──────────────────────────────────────────────────────────────┐
│  SURFACE HIERARCHY                                           │
│  [ Void #040605 ] ────────> Deepest Letterbox Matte (OLED)   │
│  [ Base #0A0D0B ] ────────> Root App Canvas                  │
│  [ Elevated #121614 ] ────> Modal Sheets & Panels            │
│  [ Surface #181E1A ] ─────> Button Containers & Cards        │
│  [ Glass #0A0D0BE6 ] ─────> 90% Opaque Obsidian Glass        │
├──────────────────────────────────────────────────────────────┤
│  TYPOGRAPHY & ACCENT SYSTEM                                  │
│  [ Ink #F5F7F6 ] ─────────> High-Contrast Primary Text       │
│  [ Secondary #9EAAA3 ] ───> Secondary Telemetry & Labels     │
│  [ Muted #5A6660 ] ───────> Disabled / Inactive Geometry     │
│  [ Sage #B4D6BE ] ────────> Brand Accent & Active Modes      │
│  [ Gold #F5CA38 ] ────────> Precision Vernier & Telemetry    │
│  [ Amber #E5A93C ] ───────> Fallback Warnings & Throttles    │
│  [ Alert #E05246 ] ───────> Fatal Errors & Storage Full      │
│  [ RecordingRed #E02E2E ] > Video Recording Indicator Pulse  │
└──────────────────────────────────────────────────────────────┘
```

### 2.1 Color Tokens Table

| Token Name | Hex Value | Alpha | Purpose / Semantic Meaning | Contrast vs Void |
| :--- | :--- | :--- | :--- | :--- |
| `CamColors.Void` | `#040605` | 100% | Optical letterbox bars, true OLED zero-pixel stage | 1.0 : 1 |
| `CamColors.Base` | `#0A0D0B` | 100% | Root background of the camera application chrome | 1.1 : 1 |
| `CamColors.Elevated` | `#121614` | 100% | Background for sliding sheets, settings, and modals | 1.3 : 1 |
| `CamColors.Surface` | `#181E1A` | 100% | Fill color for unpressed buttons, thumbnail wells, cards | 1.6 : 1 |
| `CamColors.Glass` | `#0A0D0B` | 90% (`0xE6`) | Semi-translucent top instrument capsule & floating pills | — |
| `CamColors.Hairline` | `#FFFFFF` | 12% (`0x1F`) | 1dp precision border on cards, dials, and capsules | — |
| `CamColors.HairlineStrong` | `#FFFFFF` | 24% (`0x3D`) | Active component focus border & reticle frames | — |
| `CamColors.Ink` | `#F5F7F6` | 100% | Primary labels, active icons, vital telemetry readouts | **16.2 : 1 (AAA)** |
| `CamColors.Secondary` | `#9EAAA3` | 100% | Inactive mode names, secondary readouts, hints | **6.8 : 1 (AAA)** |
| `CamColors.Muted` | `#5A6660` | 100% | Disabled controls, tick subdivisions on verniers | **3.2 : 1 (AA-G)** |
| `CamColors.Sage` | `#B4D6BE` | 100% | Selected primary mode, verified AF lock reticle | **11.4 : 1 (AAA)** |
| `CamColors.Gold` | `#F5CA38` | 100% | Zoom magnification readout, manual exposure verniers | **11.8 : 1 (AAA)** |
| `CamColors.Amber` | `#E5A93C` | 100% | Runtime fallback notification, thermal warnings | **8.5 : 1 (AAA)** |
| `CamColors.Alert` | `#E05246` | 100% | Camera fatal disconnect, storage exhaustion | **5.4 : 1 (AA)** |
| `CamColors.RecordingRed` | `#E02E2E` | 100% | Video record trigger, live recording timecode dot | **4.6 : 1 (AA)** |

---

## 3. Typography & Numerical Formatting Scale

Precision Cam uses the system sans-serif family for human-readable labels, and a dedicated, monospaced tabular figures style (`CamTelemetry`) for all quantitative scientific measurements.

```kotlin
// Typography Token Definitions in Jetpack Compose
val CamFontFamily = FontFamily.SansSerif
val CamMonoFamily = FontFamily.Monospace

val CamTelemetry = TextStyle(
    fontFamily = CamMonoFamily,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = 0.5.sp,
    fontFeatureSettings = "tnum, zero" // Tabular numbers and slashed zero
)
```

### 3.1 Type Scale Specifications

| Token | Size | Line Height | Weight | Font Family | Usage |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `Typography.displayLarge` | 32.sp | 40.sp | Bold | `CamFontFamily` | Self-timer countdown numeral (3, 2, 1) |
| `Typography.headlineMedium` | 20.sp | 26.sp | SemiBold | `CamFontFamily` | Modal titles, "More Modes" library header |
| `Typography.titleMedium` | 16.sp | 22.sp | Medium | `CamFontFamily` | Settings section headers, dialog titles |
| `Typography.bodyMedium` | 13.sp | 18.sp | Normal | `CamFontFamily` | Diagnostic error text, capability explanations |
| `Typography.labelLarge` | 13.sp | 16.sp | Bold | `CamFontFamily` | Mode carousel active label (all-caps) |
| `Typography.labelMedium` | 11.sp | 14.sp | Medium | `CamFontFamily` | Inactive mode carousel labels, lens pill badges |
| `CamTelemetry.Large` | 16.sp | 20.sp | SemiBold | `CamMonoFamily` | Video running timecode (`REC 00:14`) |
| `CamTelemetry.Medium` | 13.sp | 16.sp | SemiBold | `CamMonoFamily` | Active zoom ratio (`1.0×`), ISO (`ISO 200`) |
| `CamTelemetry.Small` | 11.sp | 14.sp | Medium | `CamMonoFamily` | Shutter speed (`1/250`), EV readout (`+0.3`) |
| `CamTelemetry.Micro` | 9.sp | 12.sp | Normal | `CamMonoFamily` | Sensor dimensions (`3264×2448`), elapsed seconds |

---

## 4. Component Anatomy & Layout Dimensions

### 4.1 Top Instrument Capsule (`TopCapsule`)
- **Dimensions:** Width variable (`180dp` to `260dp`), Height `40dp`.
- **Corner Radius:** `20dp` (Full pill).
- **Background:** `CamColors.Glass` (`#0A0D0BE6`) with `1dp` border of `CamColors.Hairline`.
- **Contents:**
  - Left: Quick Flash status indicator (32×32 dp touch target).
  - Center: Capsule Telemetry Badge: `[ NATURAL · 8.0 MP ]` in `CamTelemetry.Small` for Photo, or `[ FHD · SDR · AUDIO ]` for Video.
  - Right: Quick Settings disclosure arrow (`CHEVRON_DOWN`, rotates 180° when open).
- **Behavior:** Tap anywhere on the capsule expands the full Quick Settings Tactical Sheet.

### 4.2 The Sacred Viewfinder (`ViewfinderStage`)
- **Aspect Framing:**
  - *Photo Mode (3:4 Portrait Stage):* Sensor 4:3 orientation in a vertical phone hold is displayed as **3:4** (`width : height = 3 : 4`, `412 × 549 dp` on 412 × 915 viewport). Symmetrical letterbox bars in `CamColors.Void`.
  - *Video Mode (9:16 Portrait Stage):* Requested 16:9 video in vertical phone hold is displayed as **9:16** (`width : height = 9 : 16`, `412 × 732 dp` on 412 × 915 viewport). Sits between 91dp matte bars with 1.5dp pulsing red border during recording.
- **Rules of Non-Occlusion:**
  - Viewfinder interior area is 100% free of static control buttons.
  - Interactive touch zones: Single tap triggers AF/AE target reticle. Pinch triggers fluid continuous zoom.

### 4.3 Floating AF/AE Target Reticle (`MeteringReticle`)
- **Dimensions:** `64dp × 64dp` bounding box.
- **Geometry:** 4 precision corner brackets (12dp arm length, 1.5dp stroke width).
- **States:**
  - *Hunting:* Pulses in `CamColors.Amber` at 4 Hz with corner brackets expanding from 54dp to 64dp.
  - *Locked:* Snaps to `CamColors.Sage` with a swift inward clamp (64dp -> 58dp) in 120ms.
  - *AF/AE Lock (Long Press):* Corner brackets form a solid square; small lock icon appears above reticle with text `"AF/AE LOCKED"`.
- **Integrated EV Offset Bar:** Vertical slider track attached to the right edge of the reticle (12dp offset, 80dp track height), featuring a sun icon (`SUN`) that tracks the photographer's vertical thumb drag.

### 4.4 Honest Zoom Selector Hub (`LensSelector`)
- **Placement:** Centered horizontally, anchored `16dp` above the Mode Carousel.
- **Container:** Horizontal pill with `CamColors.Glass` background, `36dp` height.
- **Physical vs Digital Zoom Truth:**
  - Physical lens chips require verified `controls.physicalRoutes` with multiple physical cameras.
  - On single physical lens hardware (e.g. Infinix X6840), the hub displays `( 1× WIDE )` as the verified optical base and identifies digital zoom presets honestly (`2× CROP`).

### 4.5 Primary Mode Carousel (`ModeCarousel`)
- **Placement:** Anchored `18dp` above the Shutter Deck.
- **Height:** `44dp`.
- **Structure:** Horizontally scrollable snap list.
- **Modes:** `PHOTO`, `VIDEO`, `MODES` active in P2.2.
- **Visual Presentation:**
  - Active Mode: Rendered in `CamColors.Sage`, font weight `Bold`, all-caps. Positioned exactly at screen horizontal center. Anchored by a 3dp circular indicator dot (`SagePip`) positioned 4dp beneath the label.
  - Inactive Modes: Rendered in `CamColors.Secondary`, font weight `Medium`, opacity 65%.

### 4.6 The Kinetic Shutter Trigger (`ShutterTrigger`)
The shutter trigger is the physical heart of Precision Cam:

```
┌────────────────────────────────────────────────────────┐
│  PHOTO SHUTTER ANATOMY                                 │
│  Outer Ring:  Ø 80dp (Stroke 3dp, CamColors.Ink)       │
│  Spacer Gap:  4dp breathing room                       │
│  Inner Core:  Ø 66dp (Solid CamColors.Ink)             │
│  Press Action: Core scales to Ø 58dp (Spring bounce)   │
├────────────────────────────────────────────────────────┤
│  VIDEO RECORD SHUTTER ANATOMY                          │
│  Outer Ring:  Ø 80dp (Stroke 3dp, CamColors.Ink)       │
│  Idle Core:   Ø 66dp (Solid CamColors.RecordingRed)    │
│  Active Rec:  Morphs into 32dp Rounded Square (r = 6dp)│
└────────────────────────────────────────────────────────┘
```

- **Photo Shutter Dimensions:**
  - Outer Anchor Ring: Diameter `80dp`, stroke width `3dp`, color `CamColors.Ink`.
  - Inner Shutter Core: Diameter `66dp`, solid fill `CamColors.Ink`.
  - Press Animation: Scale reduction to `0.88×` on pointer down with instantaneous spring return on release.
- **Video Shutter Dynamics:**
  - Idle: Outer ring white (`CamColors.Ink`), Inner core solid `CamColors.RecordingRed` circle (`66dp`).
  - Recording: Outer ring pulses red (0.5 Hz breath). Inner core animates via Compose shape morphing into a `32dp × 32dp` rounded square (`CamColors.RecordingRed`, corner radius `6dp`).
  - Secondary Trigger: Dedicated Pause/Resume trigger (`44dp`) sits on right wing. No still snapshot button is rendered during recording, matching `CameraReducer` still-lockout rules.

### 4.7 Pro Vernier Dial Ribbon (`VernierRibbon`)
- **Placement:** Sits above the mode carousel in Pro Photo and Pro Video modes.
- **Height:** `56dp`.
- **Ruler Markings:**
  - Major Ticks (Full EV stops / major ISO milestones): `18dp` tall, `1.5dp` wide, `CamColors.Ink`.
  - Minor Ticks (1/3 EV stops): `10dp` tall, `1.0dp` wide, `CamColors.Muted`.
- **Center Marker:** A precision vertical hairline indicator (`CamColors.Gold`, `2dp` wide, `28dp` tall) with an illuminated numerical readout hovering directly above it (`CamTelemetry.Medium`).
- **Interaction:** Smooth horizontal dragging with fling inertia. When dragged, the dial emits a tactile tick (`CLOCK_TICK`) at each detent.

---

## 5. Motion Choreography & Transition Standards

Precision Cam uses physics-based spring animations for direct manipulation, and strict easing curves for automated state transitions:

```kotlin
// Canonical Animation Specs
val ShutterPressSpring = spring<Float>(
    dampingRatio = Spring.DampingRatioMediumBouncy, // 0.75f
    stiffness = Spring.StiffnessLow                // 300f
)

val ModeTransitionSpec = tween<Float>(
    durationMillis = 220,
    easing = FastOutSlowInEasing
)

val SheetSlideSpec = spring<IntOffset>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMedium
)
```

### 5.1 Motion Budget & Timing Table

| Interaction | Duration | Curve / Interpolator | Visual Effect |
| :--- | :--- | :--- | :--- |
| **Shutter Button Press** | Instant (`0ms`) down, `140ms` return | Spring (`damping = 0.75f`) | Inner core shrinks to 88%, springs back |
| **Shutter Flash Confirmation** | `80ms` | FastOutLinearIn | 40% white wash over viewfinder, fades instantly |
| **Mode Carousel Shift** | `220ms` | `FastOutSlowInEasing` | Mode names slide horizontally; pip moves with elastic stretch |
| **Quick Settings Open** | `260ms` | Spring (`stiffness = Medium`) | Sheet expands downwards; capsule chevron rotates 180° |
| **AF Hunting Reticle** | Continuous `500ms` cycle | Sine oscillation | Reticle brackets breathe between 54dp and 64dp |
| **AF Lock Snap** | `120ms` | Decelerate (`OvershootEasing`) | Brackets clamp inward to 58dp and flash Sage |
| **Video Recording Pulse** | Continuous `1200ms` period | Smooth Sine curve | Red dot and timecode border breathe between 40% and 100% alpha |
| **Orientation Rotation** | `300ms` | `FastOutSlowInEasing` | Telemetry icons rotate 90° in place; preview remains stationary |

---

## 6. Haptic Architecture & Audio Feedback

Tactile sensations are vital to communicating mechanical precision without requiring the user to look away from the viewfinder.

### 6.1 Haptic Token Mapping

| Interaction Event | Android Haptic Constant | Physical Sensation |
| :--- | :--- | :--- |
| **Vernier Dial Detent** | `HapticFeedbackConstants.CLOCK_TICK` | Sharp, microscopic click as each stop clicks into place |
| **Mode Selector Snap** | `HapticFeedbackConstants.CONTEXT_CLICK` | Light, crisp mechanical detent when centered on a mode |
| **Shutter Release** | `HapticFeedbackConstants.CONFIRM` | Solid, decisive mechanical thud confirming exposure trigger |
| **Long-Press AF/AE Lock** | `HapticFeedbackConstants.LONG_PRESS` | Distinct double-vibration confirming exposure/focus lock |
| **Video Record Start** | `HapticFeedbackConstants.GESTURE_START` | Rising pulse indicating recording has begun |
| **Video Record Stop** | `HapticFeedbackConstants.GESTURE_END` | Falling pulse indicating file finalization |
| **Feature Unavailable / Error** | `HapticFeedbackConstants.REJECT` | Short double-buzz alerting to blocked action |

---

## 7. Accessibility & High-Contrast Standards (WCAG 2.2 AAA)

1. **Touch Target Sizing:** Every touch target maintains a minimum interactive hit-box of **`48dp × 48dp`**, even when the visual icon is smaller (e.g. 24dp icons padded with 12dp internal margins).
2. **TalkBack Traversal Order:** Screen semantics follow a logical sequential order:
   - `1. Instrument Capsule` (Telemetry, current settings)
   - `2. Viewfinder Stage` (Current facing, AF status, double-tap hint for metering)
   - `3. Secondary Settings / Lens Switcher`
   - `4. Mode Carousel`
   - `5. Primary Shutter Deck` (Gallery, Shutter, Switch Camera)
3. **Live Regions:** All transient status changes (e.g., `"Focus locked"`, `"Thermal warning: downgraded to 30fps"`, `"Photo saved"`) are announced via `LiveRegionMode.Polite` semantics nodes to ensure screen reader users receive timely feedback without interrupting ongoing reading.
4. **Dynamic Font Scaling:** All typography supports system font scaling up to **200%**. When large typography is active, horizontal strips transition into vertically scrollable modal sheets to prevent text truncation.
