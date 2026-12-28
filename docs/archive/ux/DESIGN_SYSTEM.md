# Precision Cam — Design System Specification

**Document status:** P0/P1 Design System Foundation — Evolved for P1 Real Camera UI (Agent B — Antigravity)
**Version:** 1.4 — 2026-10-19 (Approved P0 Baseline `5030c2648eedda8e81121e0ebd9c9cfcb7878990`)
**Owner:** Antigravity (UX, QA & Website Lead)
**Target implementation module:** `feature:camera-ui` (reserved until P1 Task 7 assignment; only `:app` and `:core:contracts` exist at P1 start)
**Aligned contracts:** [P2_OBSIDIAN_OPTICS_2_DESIGN_SYSTEM.md](P2_OBSIDIAN_OPTICS_2_DESIGN_SYSTEM.md), [P2_PRODUCT_DESIGN_VISION.md](P2_PRODUCT_DESIGN_VISION.md), [P1_12_VISUAL_POLISH_HANDOFF.md](P1_12_VISUAL_POLISH_HANDOFF.md), [P1_10_PREMIUM_POLISH.md](P1_10_PREMIUM_POLISH.md), [HIGH_RESOLUTION_CAMERA_UX.md](HIGH_RESOLUTION_CAMERA_UX.md), [ADAPTIVE_QUALITY_EXPERIENCE.md](ADAPTIVE_QUALITY_EXPERIENCE.md), [P1_PREMIUM_REDESIGN.md](P1_PREMIUM_REDESIGN.md), [P1_CAMERA_LAYOUT_SPECIFICATION.md](P1_CAMERA_LAYOUT_SPECIFICATION.md), [P1_INTERACTION_AND_MOTION_SPEC.md](P1_INTERACTION_AND_MOTION_SPEC.md), [P1_CAMERA_EXPERIENCE.md](P1_CAMERA_EXPERIENCE.md), [P1_CAMERA_STATES_AND_INTERACTIONS.md](P1_CAMERA_STATES_AND_INTERACTIONS.md), [EXPERIENCE_REQUIREMENTS.md](../product/EXPERIENCE_REQUIREMENTS.md), [CAPABILITY_CONTRACT.md](../architecture/CAPABILITY_CONTRACT.md), [MEDIA_AND_PRIVACY_CONTRACT.md](../architecture/MEDIA_AND_PRIVACY_CONTRACT.md), `docs/coordination/P0_TECHNICAL_TRUTH_LEDGER.md`, `:core:contracts` (`CameraState`, `CameraReducer`, `PhotoPolicy`, `StillOutput`, `PhotoProfile`, `PhotoDecision`, `Support`, `EvidenceOrigin`, `ThermalState`)

---

## 1. Visual Direction & Brand Ethos: "Field-Grade Optical Instrument"

Precision Cam's visual identity is inspired by dedicated optical field instruments (spot meters, cinema rangefinders, machined anodized aluminum barrels, and high-contrast OLED viewfinders) rather than consumer phone-manufacturer skins or playful social filter apps.

> [!NOTE]
> **P0/P1 Specification Status:** This document defines the multi-milestone design system (`P1` through `1.0`), while [P1_CAMERA_EXPERIENCE.md](P1_CAMERA_EXPERIENCE.md) delivers the complete P1-scoped Jetpack Compose token, control, animation, and responsive layout specification for the real P1 Photo camera. Physical-device validation remains `NOT RUN` until P1 runtime execution.

### Core Design Principles
1. **Achromatic Surround Neutrality:** The UI frame around the viewfinder must be chromatically neutral (deep obsidian/carbon) so ambient UI color never biases the photographer's perception of white balance, skin tones, or shadow detail in the live preview.
2. **Optical Honesty Over Decoration (`QA-05`):** Every badge, numeral, and toggle reflects a verified hardware or pipeline state (`Support.VERIFIED` with `EvidenceOrigin.DEVICE_OBSERVATION` for the current `SessionGeneration`, never inferred from `HardwareLevel`). We never display decorative fake dials, simulated bokeh rings, or "AI" badges when no model or multi-frame fusion is active.
3. **Tactile Calm Under Pressure:** Controls are weighted toward the lower thumb arc, using tabular numerals, clear geometry, high-contrast scrims, and restrained motion that never competes with the live subject.
4. **Glanceable Hierarchy in Sunlight & Low Light:** High-contrast typography (`>= 4.5:1` for normal text, `>= 7:1` for primary telemetry badges) ensures legibility both in direct 10,000-lux daylight and dark environments without blinding night adaptation.

---

## 2. Color Tokens (Compose `ColorScheme` & Semantic Camera Tokens)

Precision Cam is **permanently dark-themed** inside the camera capture experience (regardless of the OS light/dark system toggle) to preserve viewfinder contrast and color neutrality. Settings, diagnostic export screens, and the companion distribution website use the same dark neutral palette for visual continuity.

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
| `CamAccentOverride` | `#FFE5A93C` | **Manual Override / Fallback Warning / Throttled Thermal (`SEVERE`) / Private Retention Warning** | `9.6:1` on `CamSurfaceBase`; optical amber signals non-default EV, Pro manual overrides, `PhotoDecision.fallbackReasons`, or `CaptureOutcome.Retained` |
| `CamAccentRecording` | `#FFE05246` | **Active Video Recording (`RecordingState.RECORDING`) / Critical Error (`CRITICAL_THERMAL`, `STORAGE_FULL`)** | `5.3:1` on `CamSurfaceBase`; unmistakable tally red; always paired with timer text or error icon for color-blind safety |
| `CamFocusActive` | `#FFF7D154` | Active tap-to-focus / AE metering reticle | High-visibility rangefinder yellow with 1 dp inner black keyline (`#CC000000`) for visibility on bright subjects |

> [!IMPORTANT]
> **Non-Color Redundancy Rule:** No camera state may be communicated by color alone.
> - **Recording:** Tally red (`#FFE05246`) + morphing circle-to-rounded-square stop icon + incrementing `00:00` tabular timer + `REC` badge.
> - **Fallback / Degraded Profile:** Amber (`#FFE5A93C`) + explicit text pill (e.g., `ADP -> NAT · Baseline`).
> - **Private Retention (`CaptureOutcome.Retained`):** Amber (`#FFE5A93C`) + archive/export icon + explicit count pill (`N unexported`).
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

## 4. Layout Grid, One-Handed Ergonomics, Foldables & System Insets

### 4.1 Four-Zone Camera Architecture & One-Handed Thumb Reach (Portrait Standard)

The portrait screen is divided into four functional bands that respect `WindowInsets.safeDrawing` and `WindowInsets.displayCutout`:

```text
+--------------------------------------------------+
| [System Status Bar / Cutout Safe Zone]           |
|--------------------------------------------------|
| ZONE 1: TOP STATUS & QUICK CONTROLS (56.dp)      |
| [Flash] [Profile Pill] [Timer/Spec]  [Settings]  |
|--------------------------------------------------|
|                                                  |
| ZONE 2: LIVE VIEWFINDER STAGE                    |
| (4:3 default photo stage; 16:9 video stage)      |
| - 1.dp CamBorderHairline frame                   |
| - Optional 3x3 rule-of-thirds / level overlay    |
| - Swipe-down anywhere in VF opens Zone 1         |
|   Quick-Settings Tray at thumb height            |
| - Tap AF/AE reticle + vertical EV scrub track    |
|                                                  |
|                 [0.6x] [1.0x] [2x]               | <-- Lens/Zoom arc (bottom of VF)
|--------------------------------------------------| <-- THUMB-ARC ERGONOMIC HORIZON
| ZONE 3: MODE SELECTOR STRIP (44.dp)              |     (Bottom ~42% of height)
|               VIDEO      [ PHOTO ]               |
|--------------------------------------------------|
| ZONE 4: PRIMARY CAPTURE DECK (112.dp + nav inset)|
|   [Gallery]        (( SHUTTER ))      [Flip Cam] |
|    (56.dp)            (76.dp)          (56.dp)   |
+--------------------------------------------------+
```

- **One-Handed Quick-Settings Pull-Down:** Because modern `20:9` handsets make top-bar controls (`Zone 1`) hard to reach with one thumb, **swiping down vertically on the viewfinder stage (or tapping the active status badge above Zone 3)** expands a compact **Quick-Settings Tray immediately above Zone 3** (within the lower thumb arc) containing Flash, Profile (`NAT`/`ADP`/`MAX`), Timer, Aspect Ratio, and Grid toggles.

### 4.2 Touch Target & Spacing Rules
- **Minimum interactive hit target:** `48.dp x 48.dp` for every tappable element (top bar icons, lens pills, mode labels, EV reset button). Visual pill size may be `32.dp` high, achieved via `Modifier.minimumInteractiveComponentSize()`.
- **Primary Shutter Button:** `76.dp x 76.dp` outer ring (`3.dp` stroke `CamInkPrimary`), `62.dp` inner solid disc. Minimum `24.dp` clear margin around the shutter so rapid thumb taps never accidentally trigger camera flip or mode change.
- **Secondary Deck Controls (Gallery Thumbnail & Camera Switch):** `56.dp x 56.dp` touch target (`48.dp` visual circle) centered horizontally in the left and right thirds of Zone 4.
- **Minimum Inter-Target Gap:** `8.dp` between adjacent interactive targets in the top bar and lens bar.

### 4.3 Aspect Ratio, Cutout, Landscape & Foldable/Tablet Adaptive Postures
- **4:3 Sensor Native (Default Photo):** Positioned between Zone 1 and Zone 3 without overlapping either bar. The viewfinder is never cropped by a camera punch-hole or notch.
- **16:9 / Full-Frame Video:** Expands behind Zone 1 (which gains `CamScrimTranslucent` pill backgrounds), while Zone 1 and Zone 4 remain strictly padded outside `WindowInsets.displayCutout` so no button sits underneath a punch-hole or curved waterfall edge.
- **Landscape Handset (`WindowWidthSizeClass.Compact` / `Medium` rotated 90° or 270°):**
  - The **Primary Capture Deck (Zone 4)** docks to the right (or camera-grip edge, `96.dp` rail width), the **Mode Selector (Zone 3)** docks as an inner vertical column (`56.dp` width) beside Zone 4, and the **Top Status Strip (Zone 1)** docks to the opposite cutout-safe edge.
  - When rotating between portrait and landscape on a fixed-size display, icons and telemetry labels counter-rotate smoothly (`150ms` `FastOutSlowInEasing`) while `DisplayListener` updates `ImageCapture.targetRotation` without dropping the bound camera preview session.
- **Foldables & Tablets (`WindowSizeClass` + `FoldingFeature` Adaptation — Planned for P1+, TargetSdk 37 Ready, `T-16`):**
  - *P0 Manifest Note:* In P0 ([AndroidManifest.xml](../../../app/src/main/AndroidManifest.xml)), `MainActivity` has **no** portrait orientation lock (`ADR 0003`); however, runtime camera `DisplayListener` / `targetRotation` coordination and adaptive `WindowSizeClass` / `FoldingFeature` layouts are planned P1+ tasks (`compileSdk 37` / `targetSdk 37` in `app/build.gradle.kts` are build configuration properties, not physical hardware compatibility proof).
  - **Tabletop / Half-Opened Horizontal Hinge (`FoldingFeature.State == HALF_OPENED`, `Orientation == HORIZONTAL`):** Viewfinder stage is confined strictly to the upper half above `foldingFeature.bounds`; Zone 1, Zone 3, Zone 4, and Pro sliders arrange into an ergonomic control deck on the flat lower half below the hinge crease.
  - **Book / Unfolded Dual-Pane (`WindowWidthSizeClass.Medium` / `Expanded` with vertical hinge):** Left pane holds quick settings, Pro telemetry, or optional last-shot review; right pane holds the unobstructed 4:3 viewfinder and right-edge thumb capture rail.
  - **Expanded Tablet (`WindowWidthSizeClass.Expanded`, `sw >= 840.dp`):** Uses a **Split Two-Handed Instrument Rail**: Left vertical rail (`72.dp` wide, within left thumb reach) holds Flash, Profile, Lens/Zoom pills, and Settings; Center stage holds the 4:3/16:9 viewfinder; Right vertical rail (`96.dp` wide, within right thumb reach) holds Mode Strip, Shutter (`76.dp`), Camera Switch, and Gallery thumbnail. No interactive control sits stranded in the middle bottom edge of a wide tablet.

---

## 5. Component Specifications & State Tokens (`Contract v0.2`)

### 5.1 Shutter & Recording Button States ([CameraState.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/CameraState.kt) Driven)

| `CameraState` Sub-States | Visual Representation | Interactive Behavior | TalkBack / ContentDescription |
| :--- | :--- | :--- | :--- |
| `preview in {DISCOVERING, BINDING}` | Dimmed outer ring (`#68736D`), hollow center | Disabled (`enabled = false`); prevents blind shutter taps before `PreviewStarted(generation)` | `"Camera starting, shutter unavailable"` |
| `preview == ACTIVE` & `!photo.busy` & `!video.busy` (Photo mode) | Crisp white outer ring (`#F2F5F3`), solid white inner circle (`#F2F5F3`) | Enabled; tap dispatches `CameraEvent.Shutter(id)` | `"Take photo"` (or `"Take RAW photo"` / `"Take Night photo"`) |
| `photo.exposure == EXPOSING` | Inner circle scales to `85%` (`#B4D6BE` sage tint); outer ring shows animated indeterminate arc if exposure > 150 ms | Disabled for duplicate taps (`photo.busy == true`); informs user to hold steady until `ExposureCompleted` | `"Capturing photo, hold steady"` |
| `photo.exposure == COMPLETE` & (`photo.processing == RUNNING` or `photo.saving == WRITING`) | Viewfinder remains `ACTIVE`; shutter inner circle is translucent (`40%` alpha) with subtle spinning ring in P1 serialized mode; gallery thumbnail shows active progress ring | Disabled in P1 until terminal `MediaPublished`/`MediaRetained`/`PhotoFailed`; user is free to move phone after `ExposureCompleted` | `"Saving photo"` |
| `preview == ACTIVE` & `video.phase == IDLE` (Video mode) | White outer ring (`#F2F5F3`), inner `28.dp` red circle (`#E05246`) | Enabled; tap dispatches `CameraEvent.VideoStartRequested(id)` and `RecordingSession.start()` | `"Start video recording"` |
| `video.phase == STARTING` | White outer ring with subtle pulsing red dot | Disabled while awaiting encoder/muxer start (`VideoStarted`) | `"Starting video recording"` |
| `video.phase == RECORDING` (After `CameraEvent.VideoStarted`) | White outer ring pulses subtly; inner circle morphs into `26.dp` rounded red square (`8.dp` corner radius) | Enabled; tap dispatches `CameraEvent.VideoStopRequested` (`RecordingSession.stop()`). Only activates **after** actual `VideoStarted` callback | `"Stop recording, elapsed time {mm:ss}"` |
| `video.phase == FINALIZING` | Inner square dims with spinning border arc | Disabled until `CameraEvent.VideoFinalized(id, result)` returns | `"Finalizing video recording"` |
| `preview == ERROR` or `thermalBlocked == true` (`RecoveryState.COOLING_DOWN`) | Hidden or replaced by explicit error recovery action button inside Zone 2 | Disabled | Announced by error/thermal banner |

### 5.2 Gallery Thumbnail & Save Confirmation Component ([MediaOutcome.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/media/MediaOutcome.kt))
- **Empty State (No session captures yet or permission restricted):** Displays a clean framed photo-stack glyph (`"Open gallery"`).
- **In-Flight `MediaSavingState.WRITING` State:** Displays the previous thumbnail (or neutral placeholder) wrapped in a `2.dp` animated `CamAccentVerified` circular progress stroke. **Never** pops the new thumbnail into place on `Shutter` or `ExposureCompleted`.
- **Published `CaptureOutcome.Published(media, applied)` State (`MediaSavingState.PUBLISHED`):** Only after `PublishedMedia(uri: MediaUri, kind = PHOTO)` is confirmed by the repository does the new thumbnail animate in (`180ms` scale + fade) with a brief `CamAccentVerified` checkmark badge (`600ms`) and screen-reader announcement `"Photo saved to gallery"`.
- **Retained Private `CaptureOutcome.Retained(media: RecoverableMedia)` State (`MediaSavingState.RECOVERABLE`):** Displays an amber archive/export badge (`#E5A93C`) over the slot and increments the top-bar `unexportedPrivateMediaCount` banner. **Never** announces `"Photo saved to gallery"`; tapping opens the **Private Media Export Sheet** (`Export via SAF`).
- **Failed `CaptureOutcome.Failed(error)` State (`MediaSavingState.FAILED`):** Displays a red/amber warning badge (`!`) over the slot; tapping opens the **Save Recovery Sheet** (`Retry Save` or `View Error Details`).

### 5.3 Processing Profile & Output Selector (`StillOutput`, `PhotoProfile`, & `PhotoDecision`)
A compact pill in Zone 1 displays the user's requested `StillOutput` (`JPEG` vs. `RAW_DNG`) and `PhotoProfile` (`NATURAL`, `PRECISION_ADAPTIVE`, `MAXIMUM_QUALITY`) alongside its **planned and applied runtime status** evaluated by `PhotoPolicy.select(...)`:
- **`NAT` (`PhotoProfile.NATURAL`):** Verified 2-output OEM/Camera2 hardware JPEG route (`PhotoPipeline.BASELINE_JPEG` for `StillOutput.JPEG`, or `PhotoPipeline.BASELINE_RAW` for `StillOutput.RAW_DNG`) with `fallbackReasons = emptySet()`. Note (`T-19`): `NATURAL` JPEG is the standard OEM/Camera2 JPEG path without custom post-processing, not unprocessed sensor data or a zero-shutter-lag guarantee. Pill color: neutral `CamInkPrimary`.
- **`ADP` (`PhotoProfile.PRECISION_ADAPTIVE`):**
  - When `PhotoDecision.Available.pipeline == MULTI_FRAME` and `plannedProfile == PRECISION_ADAPTIVE`: Pill shows `ADP · Multi-frame` in `CamAccentVerified` (`#B4D6BE`).
  - When `fallbackReasons.isNotEmpty()` (`plannedProfile == NATURAL`): Pill shows `ADP -> NAT` (or `RAW · ADP -> NAT` when `StillOutput.RAW_DNG` adds `RAW_BYPASSES_PROCESSING`) with an amber dot (`#E5A93C`). Tapping the pill opens a clear popover listing the exact `FallbackReason` set from all 15 Contract v0.2 values (`PROFILE_NOT_QUALIFIED`, `PIPELINE_NOT_IMPLEMENTED`, `ENGINE_UNAVAILABLE`, `SYNTHETIC_QUALIFICATION`, `QUALIFICATION_MISMATCH`, `PROFILE_RECIPE_IDENTICAL`, `RUNTIME_UNAVAILABLE`, `YUV_SESSION_NOT_VERIFIED`, `MEMORY_LIMIT`, `TIME_LIMIT`, `FRAME_LIMIT`, `THERMAL_UNKNOWN`, `THERMAL_UNQUALIFIED`, `THERMAL_THROTTLED`, or `RAW_BYPASSES_PROCESSING`).
- **`MAX` (`PhotoProfile.MAXIMUM_QUALITY`):** Same truthful fallback disclosure (`MAX -> NAT`), including `FallbackReason.PROFILE_RECIPE_IDENTICAL` if a candidate shares the same execution signature (`RecipeSpec.sameExecutionAs`) as `PRECISION_ADAPTIVE`. When `PhotoPolicy.select(...)` returns `PhotoDecision.Unavailable(reason)`, `fallbackReasons` does not exist on that branch; instead the UI presents the exact `UnavailableReason` (`CAMERA_PERMISSION`, `CRITICAL_THERMAL`, `RECORDING_ACTIVE`, `STALE_GENERATION`, or `OUTPUT_NOT_VERIFIED`).

---

## 6. Motion, Mode-Switch Debouncing & Haptic Vocabulary

### 6.1 Motion & Smooth Mode-Switching Rules
- **No Fake Shutter Blackout:** Do not blank the entire viewfinder to black for 300 ms to simulate a DSLR mirror slap. Instead, use a `90ms` `1.5.dp` inset white/sage border pulse around the viewfinder frame (`alpha 0.8f -> 0.0f`) at the exact moment `CameraEvent.ExposureCompleted` is emitted.
- **Debounced Mode Scrubbing (`120 ms` Settle Window):** When the user swipes or taps across multiple modes in Zone 3 (`Video -> Photo -> Pro`), the UI pill highlight and haptic tick respond instantaneously (`< 16 ms`), but the camera coordinator waits **`120 ms`** for selection to settle before invalidating `SessionGeneration` and issuing the serialized `PreviewLifecycle.BINDING` session rebind.
- **Mode & Lens Rebind Cross-Dissolve:** Cross-dissolve a subtle frosted viewfinder overlay (`150ms`) while `preview == PreviewLifecycle.BINDING` so the user knows the surface is reconfiguring and never mistakes a frozen frame for a live preview.
- **Reduced Motion Support:** Respect `Settings.Global.TRANSITION_ANIMATION_SCALE == 0f` by replacing spring/scale transitions with instant state changes.

### 6.2 Haptic Feedback Mapping (Graceful No-Op on Devices Without Vibrator)
All haptics use standard `HapticFeedbackConstants` with hardware capability checks (`Vibrator.hasVibrator()`):

| User Action / Event | Android Constant | Fallback if Unsupported |
| :--- | :--- | :--- |
| Shutter press accepted (`ExposureState.EXPOSING`) | `CONFIRM` (API 30+) / `KEYBOARD_TAP` (API 23+) | Visual shutter scale |
| Sensor acquisition completed (`CameraEvent.ExposureCompleted`) | `CLOCK_TICK` | `90ms` viewfinder border pulse + exposure ring completion |
| Video recording started (`CameraEvent.VideoStarted`) | `LONG_PRESS` | Red tally timer start + border indicator |
| Video recording stopped (`RecordingState.FINALIZING`) | `REJECT` / double tick | Red square morphs to circle + timer stops |
| Mode scrub / Pro dial / Zoom optical detent (`1.0x`, `2.0x`) | `SEGMENT_FREQUENT_TICK` (API 34+) / `CLOCK_TICK` | Visual tick highlight |
| AF/AE Lock engaged | `LONG_PRESS` | Yellow padlock badge + scale bounce |

---

## 7. Accessibility Contract (WCAG 2.1 AA / Android TalkBack & Switch Access)

1. **Logical Focus Order (Top-to-Bottom, Left-to-Right):**
   - Zone 1 (Flash -> Profile -> Video Resolution -> Settings) -> Zone 2 (Viewfinder canvas with custom accessibility actions: `"Center focus"`, `"Increase exposure"`, `"Decrease exposure"`, `"Zoom in"`, `"Zoom out"`, `"Open quick settings"`) -> Lens Selector (`0.6x`, `1x`, `2x`) -> Zone 3 (Mode Strip with `Role.Tab`) -> Zone 4 (Gallery -> **Shutter** -> Switch Camera).
2. **Switch Access & No-Gesture Alternatives:**
   - Every pinch, swipe, or drag gesture (pinch-to-zoom, vertical drag for EV compensation, swipe to change mode, swipe-down for quick settings) has an explicit **single-tap button equivalent**:
     - Tapping the active zoom pill (`1.0x`) opens discrete zoom step buttons (`-`, `1.0x`, `1.5x`, `2.0x`, `+`).
     - Tapping the mode pills directly switches modes without swiping.
     - Focusing via accessibility actions exposes `+1 step` / `-1 step` EV buttons using `ExposureCompensation.evAt(index)`.
3. **Live Region Announcements (`LiveRegionMode.Polite` / `Assertive`):**
   - `Polite`: Camera switched (`"Back camera, 1x wide"`), Mode changed (`"Photo mode"`), Fallback engaged (`"Using Natural baseline"`), Photo published (`"Photo saved to gallery"`), Photo retained privately (`"Photo retained in private app storage, export required"`).
   - `Assertive`: Recording started/stopped, Critical thermal shutdown (`RecoveryState.COOLING_DOWN`), Storage full error.
