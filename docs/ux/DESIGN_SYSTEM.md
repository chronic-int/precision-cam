# Precision Cam — Design System Specification

**Document status:** P0 Supporting Deliverable (Prompt B — Antigravity)
**Version:** 1.0 — 2026-10-19
**Owner:** Antigravity (UX & Compatibility Lead)
**Target implementation module:** `feature:camera-ui` (reserved until P1 Task 7 assignment)
**Aligned contracts:** `docs/product/EXPERIENCE_REQUIREMENTS.md`, `core/contracts` (`CameraState`, `PhotoProfile`, `Support`, `ThermalState`)

---

## 1. Visual Direction & Brand Ethos: "Field-Grade Optical Instrument"

Precision Cam's visual identity is inspired by dedicated optical field instruments (spot meters, cinema rangefinders, machined anodized aluminum barrels, and high-contrast OLED viewfinders) rather than consumer phone-manufacturer skins or playful social filter apps.

### Core Design Principles
1. **Achromatic Surround Neutrality:** The UI frame around the viewfinder must be chromatically neutral (deep obsidian/carbon) so ambient UI color never biases the photographer's perception of white balance, skin tones, or shadow detail in the live preview.
2. **Optical Honesty Over Decoration:** Every badge, numeral, and toggle reflects a verified hardware or pipeline state (`Support.VERIFIED`). We never display decorative fake dials, simulated bokeh rings, or "AI" badges when no model or multi-frame fusion is active.
3. **Tactile Calm Under Pressure:** Controls are weighted toward the lower thumb arc, using tabular numerals, clear geometry, high-contrast scrims, and restrained motion that never competes with the live subject.
4. **Glanceable Hierarchy in Sunlight & Low Light:** High-contrast typography (`>= 4.5:1` for normal text, `>= 7:1` for primary telemetry badges) ensures legibility both in direct 10,000-lux daylight and dark environments without blinding night adaptation.

---

## 2. Color Tokens (Compose `ColorScheme` & Semantic Camera Tokens)

Precision Cam is **permanently dark-themed** inside the camera capture experience (regardless of the OS light/dark system toggle) to preserve viewfinder contrast and color neutrality. Settings and diagnostic export screens use the same dark neutral palette for visual continuity.

### 2.1 Surface & Scrim Tokens

| Token Name | Hex / ARGB | Compose Role / Usage | Contrast & Rationale |
| :--- | :--- | :--- | :--- |
| `CamSurfaceBase` | `#FF0B0D0C` | Primary app background behind viewfinder letterbox/pillarbox bars | Near-black with negligible chroma (`C < 1.5` in OKLCH); prevents OLED smearing while keeping letterbox bars distinct from pure `#000000` sensor blackout |
| `CamSurfaceElevated` | `#FF101412` | Bottom control deck, quick-settings drawer, modal sheets (matches P0 shell `0xFF101412`) | Subtle luminance step above base surface |
| `CamSurfaceContainer` | `#FF1A201D` | Inactive pill backgrounds, mode drawer cards, settings group containers | Clear card boundary without heavy borders |
| `CamScrimTranslucent` | `#BF0B0D0C` (75% alpha) | Floating HUD pills (zoom bar, top status strip, toast banners) over 16:9 / full-bleed preview | Guarantees `>= 4.5:1` text contrast even over blown-out white sky regions in the live preview |
| `CamScrimHeavy` | `#E60B0D0C` (90% alpha) | Permission rationale overlay, thermal cooldown blocker, error recovery sheet | Blocks distracting background state when user action is mandatory |
| `CamBorderHairline` | `#33E4EAE6` (20% alpha) | 1 dp optical framing line around viewfinder and active control pills | Defines the exact captured sensor crop boundary in dark environments |

### 2.2 Content & Accent Tokens

| Token Name | Hex / ARGB | Semantic Meaning | Accessibility & Usage Rules |
| :--- | :--- | :--- | :--- |
| `CamInkPrimary` | `#FFF2F5F3` | Primary text, active icons, shutter outer ring | `17.8:1` on `CamSurfaceBase`; crisp off-white avoids halation |
| `CamInkSecondary` | `#FFB5C0BA` | Inactive mode labels, secondary metadata, unit suffixes (`EV`, `mm`, `s`) | `10.4:1` on `CamSurfaceBase`; passes AAA contrast |
| `CamInkDisabled` | `#FF68736D` | Unavailable/locked controls (accompanied by status icon or label) | `4.1:1` on `CamSurfaceBase`; never rely on dimming alone to explain unavailability |
| `CamAccentVerified` | `#FFB4D6BE` | **Verified / Ready / Active Precision Adaptive state** (matches P0 shell `0xFFB4D6BE`) | `12.6:1` on `CamSurfaceBase`; calm optical sage green signals verified session state |
| `CamAccentPrecision` | `#FF68B684` | Active toggle fill, verified focus lock (`AF/AE LOCKED`), completed progress ring | `8.1:1` on `CamSurfaceBase` |
| `CamAccentOverride` | `#FFE5A93C` | **Manual Override / Fallback Warning / Warm Thermal (`MODERATE`/`SEVERE`)** | `9.6:1` on `CamSurfaceBase`; optical amber signals non-default EV, Pro manual overrides, or `FallbackReason` |
| `CamAccentRecording` | `#FFE05246` | **Active Video Recording (`RECORDING`) / Critical Error (`CRITICAL_THERMAL`, `STORAGE_FULL`)** | `5.3:1` on `CamSurfaceBase`; unmistakable tally red; always paired with timer text or error icon for color-blind safety |
| `CamFocusActive` | `#FFF7D154` | Active tap-to-focus / AE metering reticle | High-visibility rangefinder yellow with 1 dp inner black keyline (`#CC000000`) for visibility on bright subjects |

> [!IMPORTANT]
> **Non-Color Redundancy Rule:** No camera state may be communicated by color alone.
> - **Recording:** Tally red (`#FFE05246`) + morphing circle-to-rounded-square stop icon + incrementing `00:00` tabular timer + `REC` badge.
> - **Fallback / Degraded Profile:** Amber (`#FFE5A93C`) + explicit text pill (e.g., `Natural · Baseline fallback`).
> - **Focus Lock:** Sage/Yellow reticle + lock padlock glyph + `AF/AE LOCKED` pill + TalkBack announcement.

---

## 3. Typography & Scannable Numerals

Camera interfaces are read at arm's length, often in motion. Typography must prioritize **tabular figures (`fontFeatureSettings = "tnum"`)** so shutter speeds, ISO values, zoom ratios, and video timers never jitter horizontally as digits change.

| Style Token | Font Family / Weight | Default Size / Line Height | Letter Spacing | Usage |
| :--- | :--- | :--- | :--- | :--- |
| `CamDisplayHero` | System Sans (`Roboto` / `Google Sans`), SemiBold (600) | `24.sp` / `30.sp` | `-0.2.sp` | Permission screens, empty/error state headlines |
| `CamTitleMode` | System Sans, SemiBold (600), Uppercase | `13.sp` / `18.sp` | `+1.2.sp` | Mode carousel labels (`PHOTO`, `VIDEO`, `PRO`, `RAW`) |
| `CamTelemetryValue` | System Monospace / Sans with `"tnum"`, Medium (500) | `14.sp` / `18.sp` | `+0.4.sp` | ISO, shutter speed (`1/250`), EV (`+0.7`), zoom (`1.0x`), video timer (`01:24`) |
| `CamTelemetryLabel` | System Sans, Bold (700), Uppercase | `10.sp` / `12.sp` | `+0.8.sp` | Micro-headers above Pro dials (`SHUTTER`, `ISO`, `WB`, `FOCUS`, `PROFILE`) |
| `CamBodyPrimary` | System Sans, Regular (400) | `15.sp` / `22.sp` | `0.sp` | Settings rows, permission rationale, error recovery descriptions |
| `CamBodyCaption` | System Sans, Medium (500) | `12.sp` / `16.sp` | `+0.2.sp` | Toast pills, fallback reason banners, capability source badges |

### 200% Text Scaling Resilience (`fontScale` up to `2.0f`)
- **Viewfinder HUD Pills (Zoom, EV, Timer):** Clamp maximum `fontScale` multiplication inside compact viewfinder floating pills to `1.35f` while providing an expandable **Large Readout Overlay** on long-press or in Accessibility high-visibility mode so floating pills never occlude >25% of the live viewfinder.
- **Settings, Mode Drawer, Permission & Error Recovery Screens:** Respect the full OS `fontScale` up to `2.0f`. All rows use vertical `FlowRow` or `Column` wrapping when text scales above `1.3f`, preventing horizontal clipping or ellipsis on critical recovery buttons (`Open Settings`, `Export Temp Photo`, `Retry Camera`).

---

## 4. Layout Grid, Ergonomics & System Insets

### 4.1 Four-Zone Camera Architecture (Portrait Standard)

The portrait screen is divided into four functional bands that respect `WindowInsets.safeDrawing` and `WindowInsets.displayCutout`:

```text
+--------------------------------------------------+
| [System Status Bar / Cutout Safe Zone]           |
|--------------------------------------------------|
| ZONE 1: TOP STATUS & QUICK CONTROLS (56.dp)      |
| [Flash] [Profile Pill] [Video Spec]  [Settings]  |
|--------------------------------------------------|
|                                                  |
|                                                  |
| ZONE 2: LIVE VIEWFINDER STAGE                    |
| (4:3 default photo stage; 16:9 video stage)      |
| - 1.dp CamBorderHairline frame                   |
| - Optional 3x3 rule-of-thirds / level overlay    |
| - Non-blocking status pill (top-center inside VF)|
| - Tap AF/AE reticle + vertical EV scrub track    |
|                                                  |
|                 [0.6x] [1.0x] [2x]               | <-- Lens/Zoom arc (bottom of VF)
|--------------------------------------------------|
| ZONE 3: MODE SELECTOR STRIP (44.dp)              |
|        VIDEO    [ PHOTO ]    PRO    MORE         |
|--------------------------------------------------|
| ZONE 4: PRIMARY CAPTURE DECK (112.dp + nav inset)|
|   [Gallery]        (( SHUTTER ))      [Flip Cam] |
|    (56.dp)            (76.dp)          (56.dp)   |
+--------------------------------------------------+
```

### 4.2 Touch Target & Spacing Rules
- **Minimum interactive hit target:** `48.dp x 48.dp` for every tappable element (top bar icons, lens pills, mode labels, EV reset button). Visual pill size may be `32.dp` high, achieved via `Modifier.minimumInteractiveComponentSize()`.
- **Primary Shutter Button:** `76.dp x 76.dp` outer ring (`3.dp` stroke `CamInkPrimary`), `62.dp` inner solid disc. Minimum `24.dp` clear margin around the shutter so rapid thumb taps never accidentally trigger camera flip or mode change.
- **Secondary Deck Controls (Gallery Thumbnail & Camera Switch):** `56.dp x 56.dp` touch target (`48.dp` visual circle) centered horizontally in the left and right thirds of Zone 4.
- **Minimum Inter-Target Gap:** `8.dp` between adjacent interactive targets in the top bar and lens bar.

### 4.3 Aspect Ratio & Cutout Handling
- **4:3 Sensor Native (Default Photo):** Positioned between Zone 1 and Zone 3 without overlapping either bar. The viewfinder is never cropped by a camera punch-hole or notch.
- **16:9 / Full-Frame Video:** Expands behind Zone 1 (which gains `CamScrimTranslucent` pill backgrounds), while Zone 1 and Zone 4 remain strictly padded outside `WindowInsets.displayCutout` so no button sits underneath a punch-hole or curved waterfall edge.
- **Landscape Orientation (Handset & Tablet/Foldable):**
  - On standard phones (`sw < 600.dp`), when the device rotates to 90° or 270°, the **Primary Capture Deck (Zone 4)** docks to the right (or camera-grip edge), the **Top Status Strip (Zone 1)** docks to the opposite edge, and all icons/telemetry labels counter-rotate smoothly (`150ms` `FastOutSlowInEasing`) without triggering an expensive camera session rebind unless the display size itself reconfigures.
  - On large screens/foldables (`sw >= 600.dp`, API 36/37 unrestricted orientation), the layout adapts dynamically via `WindowSizeClass` with a side-docked vertical control rail.

---

## 5. Component Specifications & State Tokens

### 5.1 Shutter & Recording Button States (`CameraState` Driven)

| `CameraState` / Condition | Visual Representation | Interactive Behavior | TalkBack / ContentDescription |
| :--- | :--- | :--- | :--- |
| `DISCOVERING` / `BINDING` | Dimmed outer ring (`#68736D`), hollow center | Disabled (`enabled = false`); prevents blind shutter taps before first preview frame arrives | `"Camera starting, shutter unavailable"` |
| `PREVIEWING` (Photo ready) | Crisp white outer ring (`#F2F5F3`), solid white inner circle (`#F2F5F3`) | Enabled; tap dispatches single serialized capture request | `"Take photo"` (or `"Take RAW photo"` / `"Take Night photo"`) |
| `CAPTURING` (Exposure in progress) | Inner circle scales to `85%` (`#B4D6BE` sage tint); outer ring shows animated indeterminate arc if exposure > 150 ms | Disabled for duplicate taps (single in-flight capture in P1); informs user to hold steady | `"Capturing photo, hold steady"` |
| `SAVING` (Exposure done, writing/processing) | Viewfinder remains live; shutter inner circle is translucent (`40%` alpha) with subtle spinning ring in P1 single-in-flight mode; gallery thumbnail shows active progress ring | Disabled in P1 until publication completes; user is free to move phone once exposure finishes | `"Saving photo"` |
| `PREVIEWING` (Video idle) | White outer ring (`#F2F5F3`), inner `28.dp` red circle (`#E05246`) | Enabled; tap requests `RecordingSession.start()` | `"Start video recording"` |
| `RECORDING` (After Recorder `Start` event) | White outer ring pulses subtly; inner circle morphs into `26.dp` rounded red square (`8.dp` corner radius) | Enabled; tap requests `RecordingSession.stop()`. Only activates **after** actual recorder start callback, never optimistically on tap | `"Stop recording, elapsed time {mm:ss}"` |
| `FINALIZING` (Stopping video) | Inner square dims with spinning border arc | Disabled until `RecordingResult` returns | `"Finalizing video recording"` |
| `ERROR` / `CRITICAL_THERMAL` | Hidden or replaced by explicit error recovery action button inside Zone 2 | Disabled | Announced by error banner |

### 5.2 Gallery Thumbnail & Save Confirmation Component
- **Empty State (No session captures yet or permission restricted):** Displays a clean framed photo-stack glyph (`"Open gallery"`).
- **In-Flight `SAVING` State:** Displays the previous thumbnail (or neutral placeholder) wrapped in a `2.dp` animated `CamAccentVerified` circular progress stroke. **Never** pops the new thumbnail into place on shutter click.
- **Published `CaptureOutcome.Saved(contentUri)` State:** Only after `MediaStore` `IS_PENDING` is cleared (or legacy write verified) does the new thumbnail animate in (`180ms` scale + fade) with a brief `CamAccentVerified` checkmark badge (`600ms`) and screen-reader announcement `"Photo saved to gallery"`.
- **Failed `CaptureOutcome.Failed` State:** Displays an amber warning badge (`!`) over the slot; tapping opens the **Save Recovery Sheet** (`Retry Save`, `Export via Files (SAF)`, or `View Error Details`).

### 5.3 Processing Profile Selector (`PhotoProfile`)
A compact pill in Zone 1 displays the active profile preference and its **actual runtime execution status**:
- **`NAT` (`PhotoProfile.NATURAL`):** Single-frame verified hardware JPEG route. Pill color: neutral `CamInkPrimary`.
- **`ADP` (`PhotoProfile.PRECISION_ADAPTIVE`):**
  - When `PhotoDecision.Available.pipeline == MULTI_FRAME`: Pill shows `ADP · Multi-frame` in `CamAccentVerified` (`#B4D6BE`).
  - When `fallback != null` (e.g., `ENGINE_NOT_VALIDATED`, `YUV_SESSION_NOT_VERIFIED`, `BUDGET_LIMIT`): Pill shows `ADP -> NAT` with an amber dot (`#E5A93C`). Tapping the pill opens a clear popover explaining the exact fallback reason (e.g., *"Using Natural baseline: Multi-frame engine is not active in this build"* or *"Using Natural baseline: Device is warm"*).
- **`MAX` (`PhotoProfile.MAXIMUM_QUALITY`):** Same truthful fallback disclosure; never displays an active enhancement badge if `fallback != null`.

---

## 6. Motion, Animation & Haptic Vocabulary

### 6.1 Motion Rules
- **No Fake Shutter Blackout:** Do not blank the entire viewfinder to black for 300 ms to simulate a DSLR mirror slap. Instead, use a `90ms` `1.5.dp` inset white/sage border pulse around the viewfinder frame (`alpha 0.8f -> 0.0f`) at the exact moment sensor exposure completes.
- **Mode & Lens Transitions:** Cross-dissolve viewfinder overlay (`150ms`) on camera/lens rebind while `CameraState == BINDING` so the user knows the surface is reconfiguring and does not see a frozen stale frame as live.
- **Reduced Motion Support:** Respect `Settings.Global.TRANSITION_ANIMATION_SCALE == 0f` by replacing spring/scale transitions with instant state changes.

### 6.2 Haptic Feedback Mapping (Graceful No-Op on Devices Without Vibrator)
All haptics use standard `HapticFeedbackConstants` with hardware capability checks (`Vibrator.hasVibrator()`):

| User Action / Event | Android Constant | Fallback if Unsupported |
| :--- | :--- | :--- |
| Shutter press accepted (`CAPTURING`) | `CONFIRM` (API 30+) / `KEYBOARD_TAP` (API 23+) | Visual border pulse + shutter scale |
| Exposure completed (long exposure / Night) | `CLOCK_TICK` | Visual exposure ring completion + audio/visual cue |
| Video recording started (`RECORDING` event) | `LONG_PRESS` | Red tally timer start + border indicator |
| Video recording stopped (`FINALIZING`) | `REJECT` / double tick | Red square morphs to circle + timer stops |
| Pro dial / Zoom discrete optical detent (`1.0x`, `2.0x`) | `SEGMENT_FREQUENT_TICK` (API 34+) / `CLOCK_TICK` | Visual tick highlight |
| AF/AE Lock engaged | `LONG_PRESS` | Yellow padlock badge + scale bounce |

---

## 7. Accessibility Contract (WCAG 2.1 AA / Android TalkBack & Switch Access)

1. **Logical Focus Order (Top-to-Bottom, Left-to-Right):**
   - Zone 1 (Flash -> Profile -> Video Resolution -> Settings) -> Zone 2 (Viewfinder canvas with custom accessibility actions: `"Center focus"`, `"Increase exposure"`, `"Decrease exposure"`, `"Zoom in"`, `"Zoom out"`) -> Lens Selector (`0.6x`, `1x`, `2x`) -> Zone 3 (Mode Strip with `Role.Tab`) -> Zone 4 (Gallery -> **Shutter** -> Switch Camera).
2. **Switch Access & No-Gesture Alternatives:**
   - Every pinch or drag gesture (pinch-to-zoom, vertical drag for EV compensation, swipe to change mode) has an explicit **single-tap button equivalent**:
     - Tapping the active zoom pill (`1.0x`) opens discrete zoom step buttons (`-`, `1.0x`, `1.5x`, `2.0x`, `+`).
     - Tapping the mode pills directly switches modes without swiping.
     - Focusing via accessibility actions exposes `+0.3 EV` / `-0.3 EV` buttons.
3. **Live Region Announcements (`LiveRegionMode.Polite` / `Assertive`):**
   - `Polite`: Camera switched (`"Back camera, 1x wide"`), Mode changed (`"Photo mode"`), Fallback engaged (`"Using Natural baseline due to thermal limit"`), Photo saved (`"Photo saved"`).
   - `Assertive`: Recording started/stopped, Critical thermal shutdown, Storage full error.
