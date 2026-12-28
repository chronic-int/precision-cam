# Precision Cam — P1 Real Camera Experience & Visual Design System

**Document status:** P1 UX & Visual Design Specification — Implementation Ready (Agent B — Antigravity)
**Version:** 1.0 — 2026-10-19
**Branch:** `p1/antigravity-camera-ux` (Started from approved P0 SHA `5030c2648eedda8e81121e0ebd9c9cfcb7878990`)
**Owner:** Antigravity (UX Design & Quality Assurance Lead)
**Technical Lead:** Codex (`P1 — Real Camera Foundation`)
**Aligned contracts:**
- [CameraState.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/CameraState.kt)
- [CaptureSession.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/CaptureSession.kt)
- [PhotoPolicy.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/PhotoPolicy.kt)
- [Capabilities.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Capabilities.kt)
- [Controls.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Controls.kt)
- [MediaOutcome.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/media/MediaOutcome.kt)
- [WorkloadBudget.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/performance/WorkloadBudget.kt)
- [P1_IMPLEMENTATION_PLAN.md](../roadmap/P1_IMPLEMENTATION_PLAN.md), [MASTER_PRODUCT_ROADMAP.md](../roadmap/MASTER_PRODUCT_ROADMAP.md), [DESIGN_SYSTEM.md](DESIGN_SYSTEM.md), [UX_FOUNDATION.md](UX_FOUNDATION.md), [P1_CAMERA_STATES_AND_INTERACTIONS.md](P1_CAMERA_STATES_AND_INTERACTIONS.md)

---

## 1. P1 Experience Mandate & Product Scope

### 1.1 "Field-Grade Optical Instrument" Ethos
Precision Cam's P1 camera screen transforms the static P0 foundation shell into a **real, responsive, native Jetpack Compose optical instrument** backed by CameraX/Camera2. Rather than imitating consumer social-camera skins or cluttering the frame with unverified badges, the P1 interface prioritizes:
1. **Unobstructed Live Viewfinder Primacy:** A chromatically neutral obsidian surround (`CamSurfaceBase` `#FF0B0D0C`) frames the live sensor feed with a `1.dp` optical hairline border (`CamBorderHairline`) and zero decorative GPU shaders, blur passes, or floating promotional chrome over the active preview stream.
2. **Truthful Hardware & Pipeline Representation:** Every control on screen is governed by live `EvidenceOrigin.DEVICE_OBSERVATION` proofs on the current `SessionGeneration(cameraId, processNonce, number)`. No control is inferred from `HardwareLevel`, OEM brand, or logical zoom bounds (`CAPABILITY_CONTRACT.md`).
3. **Orthogonal Capture Feedback:** The UI visually and accessibly separates **sensor exposure** (`ExposureState.EXPOSING` -> `CameraEvent.ExposureCompleted`), **background saving** (`MediaSavingState.WRITING` while `PreviewLifecycle.ACTIVE` continues uninterrupted), **confirmed gallery publication** (`CaptureOutcome.Published`), **private recoverable retention** (`CaptureOutcome.Retained`), and **capture/save failure** (`CaptureOutcome.Failed`).
4. **One-Handed Thumb Ergonomics:** Primary capture controls (shutter, camera switch, gallery thumbnail, zoom/lens selection, EV scrub, and swipe-down Quick Settings) reside within the lower thumb arc in portrait and dock to the grip rail in landscape, tablet, and foldable postures.

### 1.2 Strict P1 Functional Scope & 13-Mode Vision Preservation
Per [MASTER_PRODUCT_ROADMAP.md](../roadmap/MASTER_PRODUCT_ROADMAP.md) and [P1_IMPLEMENTATION_PLAN.md](../roadmap/P1_IMPLEMENTATION_PLAN.md):
- **All 13 Camera Modes Are Preserved in the Product Vision:** `Photo`, `Portrait`, `Video`, `Pro Photo`, `Pro Video`, `Night`, `Panorama`, `Time-lapse`, `Slow Motion`, `Macro`, `High Resolution`, `RAW/DNG`, and `Document` remain fully specified in [MODE_SPECIFICATIONS.md](../modes/MODE_SPECIFICATIONS.md).
- **P1 Implements Only the Baseline `Photo` Experience:**
  - **Active P1 Pipeline:** `StillOutput.JPEG` with `PhotoProfile.NATURAL` -> `PhotoPipeline.BASELINE_JPEG` via `camera.baselineStillSession(OutputFormat.JPEG, current)` (`StreamRole.PREVIEW` `OutputFormat.PRIVATE_PREVIEW` + `StreamRole.STILL` `OutputFormat.JPEG`, `DynamicRange.SDR`, `ExtensionMode.NONE`, `SensorMode.DEFAULT`, `highSpeed = false`).
  - **No Operational Mode Switching for Unimplemented Modes in P1:** Zone 3 displays the fixed **`[ PHOTO ]`** instrument indicator only. Do **not** render tappable `VIDEO`, `RAW/DNG`, `PRO`, `PORTRAIT`, `NIGHT`, or `MORE` mode-switching tabs in the P1 capture deck. `Video` belongs to the **MVP** milestone; `RAW/DNG`, `Pro Photo`, `Portrait`, and `Night` belong to the **Public 1.0** proposal; the remaining 7 modes (`Pro Video`, `Panorama`, `Time-lapse`, `Slow Motion`, `Macro`, `High Resolution`, `Document`) remain **`OWNER DECISION REQUIRED`**.
  - **No False RAW, Night, HDR, Portrait, or AI Functionality:** In P1, `recipes` is `emptyList()` and `runtime` is `null`. If the user inspects processing profiles in the P1 info/settings sheet, `PhotoProfile.NATURAL` is the active verified path, while `PRECISION_ADAPTIVE` and `MAXIMUM_QUALITY` explicitly display `"Not active in P1 build (FallbackReason.PROFILE_NOT_QUALIFIED -> Natural Baseline JPEG)"`.

---

## 2. Five-State Control Operational Taxonomy

Every P1 UI component must deterministically render one of five operational states derived from `CameraState`, `CameraCapabilities`, `ControlCapabilities`, and `PhotoDecision`:

| Operational State | Contract Condition (`:core:contracts`) | Visual Treatment | Interactive & Accessibility Behavior |
| :--- | :--- | :--- | :--- |
| **1. `AVAILABLE`** | `preview == PreviewLifecycle.ACTIVE`, `!photo.busy`, `!video.busy`, `!thermalBlocked`, and control proof is verified (`camera.supports(feature, current)` or `VerifiedControl<T>.availableFor(current) != null`) | Crisp `CamInkPrimary` (`#FFF2F5F3`) or `CamAccentVerified` (`#FFB4D6BE`) when active; `CamSurfaceContainer` (`#FF1A201D`) / `CamScrimTranslucent` (`#BF0B0D0C`) pill background with `1.dp` `CamBorderHairline` | `enabled = true`; minimum `48.dp x 48.dp` hit target; full TalkBack `contentDescription` and `stateDescription` |
| **2. `UNAVAILABLE`** *(Hardware or Route Absent)* | `camera.supports(feature, current) == false`, `VerifiedControl<T>.availableFor(current) == null`, `< 2` accessible cameras for camera switch, or `FocusType.FIXED` (`supportsTapAf == false`) | **Omitted from primary HUD** (Flash button hidden when `!supports(Feature.FLASH, current)`; Camera Switch hidden when `< 2` cameras; optical lens route pills omitted when `physicalRoutes` has no verified secondary route). In diagnostic/capabilities sheet, listed as `UNSUPPORTED` / `UNKNOWN` | Not focusable as a broken button on the live capture deck; eliminates dead taps |
| **3. `DISABLED`** *(Precondition or Lifecycle Gate)* | `preview in {CLOSED, AWAITING_PERMISSION, DISCOVERING, BINDING, SUSPENDED, ERROR}` or `thermalBlocked == true` | Foreground rendered in `CamInkDisabled` (`#FF68736D`, `4.1:1` on base surface); shutter inner disc hollow (`0%` fill) with `2.dp` `#FF68736D` ring | `enabled = false`; TalkBack announces exact precondition (e.g., `"Shutter unavailable, camera starting"`) |
| **4. `BUSY`** *(In-Flight Capture or Save)* | `photo.busy == true` (`photo.id != null && photo.saving !in {RECOVERABLE, PUBLISHED, FAILED}`) | **During `ExposureState.EXPOSING`:** Shutter inner disc scales to `85%` (`#FFB4D6BE`); top bar & camera switch locked.<br>**During `MediaSavingState.WRITING`:** Viewfinder stays `ACTIVE`; shutter inner disc at `40%` alpha with `2.dp` rotating `CamAccentVerified` arc; gallery slot shows `2.dp` circular progress stroke | Duplicate `CameraEvent.Shutter` taps are ignored (`enabled = false` in P1 single-in-flight mode); user can freely pan/compose in the live viewfinder after `ExposureCompleted` |
| **5. `RECOVERING`** *(Actionable Interruption or Retention)* | `recovery in {PERMISSION_REQUIRED, RETRY_AVAILABLE, USER_ACTION_REQUIRED, COOLING_DOWN}` OR `photo.saving in {RECOVERABLE, FAILED}` OR `PrivateMediaInventory.unexportedPrivateMediaCount > 0` | Viewfinder stage displays structured `CamScrimHeavy` recovery panel (for preview interruptions) or persistent `CamAccentOverride` (`#FFE5A93C`) / `CamAccentDanger` (`#FFE05246`) status banner + gallery badge (for media retention/save errors) | Exposes explicit single-tap primary recovery CTA (`[ Grant Camera Access ]`, `[ Open App Settings ]`, `[ Try Again ]`, `[ Export Retained Photos ]`, or `[ Retry Save ]`); announced via `LiveRegionMode` |

---

## 3. Evolved Visual Design System for Native Jetpack Compose

### 3.1 Color Tokens & Contrast Specification

The P1 camera screen enforces a **permanent dark optical theme** so surrounding UI chrome never shifts the user's chromatic adaptation while judging exposure and white balance. All Compose `Color` tokens below are defined as immutable `val` constants:

| Token Name | ARGB Hex | Compose `Color(...)` | Semantic Role in P1 Camera UI | Contrast vs. `CamSurfaceBase` |
| :--- | :--- | :--- | :--- | :--- |
| `CamSurfaceBase` | `#FF0B0D0C` | `Color(0xFF0B0D0C)` | Root window background & letterbox/pillarbox surround (`OKLCH C < 1.5`) | `1.0:1` (Base) |
| `CamSurfaceElevated` | `#FF101412` | `Color(0xFF101412)` | Zone 1 Top Bar, Zone 4 Capture Deck, Quick-Settings tray, modal recovery sheets | `1.12:1` |
| `CamSurfaceContainer` | `#FF1A201D` | `Color(0xFF1A201D)` | Inactive control pills, settings cards, error panel container | `1.35:1` |
| `CamSurfaceInteractivePressed` | `#FF252D29` | `Color(0xFF252D29)` | Pressed/ripple fill for `AVAILABLE` pills and secondary deck buttons | `1.68:1` |
| `CamScrimTranslucent` | `#BF0B0D0C` | `Color(0xBF0B0D0C)` | `75%` alpha floating HUD pill background (zoom pills, EV badge, status toast) | Guarantees `>= 4.5:1` over `100%` white preview regions |
| `CamScrimHeavy` | `#E60B0D0C` | `Color(0xE60B0D0C)` | `90%` alpha full-stage scrim for permission, thermal cooldown, and camera error panels | Blocks background clutter during blocking recovery |
| `CamBorderHairline` | `#33E4EAE6` | `Color(0x33E4EAE6)` | `1.dp` (`20%` alpha) framing stroke around the 4:3 viewfinder and pill outlines | Subtle structural definition |
| `CamBorderFocus` | `#FFB4D6BE` | `Color(0xFFB4D6BE)` | `2.dp` keyboard/Switch-Access/TalkBack focus indicator ring and `ExposureCompleted` pulse | `12.6:1` |
| `CamInkPrimary` | `#FFF2F5F3` | `Color(0xFFF2F5F3)` | Primary text, active icons, ready shutter outer ring & inner disc | **`17.8:1` (AAA)** |
| `CamInkSecondary` | `#FFB5C0BA` | `Color(0xFFB5C0BA)` | Secondary labels, unit suffixes (`EV`, `x`), rationale body copy | **`10.4:1` (AAA)** |
| `CamInkDisabled` | `#FF68736D` | `Color(0xFF68736D)` | `DISABLED` control icons/labels (always paired with non-color status text/icon) | **`4.1:1`** |
| `CamAccentVerified` | `#FFB4D6BE` | `Color(0xFFB4D6BE)` | Verified camera state (`PreviewLifecycle.ACTIVE`), active lens pill, `WRITING` progress arc, `Published` checkmark | **`12.6:1` (AAA)** |
| `CamAccentPrecision` | `#FF68B684` | `Color(0xFF68B684)` | Confirmed `AF/AE LOCKED` pill border and verified status indicator dot | **`8.1:1` (AAA)** |
| `CamAccentOverride` | `#FFE5A93C` | `Color(0xFFE5A93C)` | Non-zero EV compensation (`+0.7 EV`), Flash `ON`/`TORCH` active badge, `CaptureOutcome.Retained` private media warning, `ThermalState.SEVERE` notice | **`9.6:1` (AAA)** |
| `CamAccentDanger` | `#FFE05246` | `Color(0xFFE05246)` | `CaptureOutcome.Failed`, `CameraError.STORAGE_FULL`, `RecoveryState.COOLING_DOWN` (`CRITICAL_THERMAL`), permanent permission/hardware failure icon | **`5.3:1` (AA)** |
| `CamFocusActive` | `#FFF7D154` | `Color(0xFFF7D154)` | Active tap-to-focus / AE reticle (`1.5.dp` stroke paired with `1.dp` `CamKeylineShadow` `#CC000000`) | **`14.1:1` (AAA)** |

### 3.2 Typography & Tabular Numeral System (`fontFeatureSettings = "tnum"`)

All numeric readouts (zoom ratio `1.0x`, EV compensation `+0.7 EV`, unexported media count, retry count) **must** enable OpenType tabular numerals (`fontFeatureSettings = "tnum"`) so digits never shift layout width horizontally during scrubbing or state updates.

| Style Token | Font Family & Weight | Size / Line Height | Letter Spacing | Feature Settings | P1 Usage |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `CamDisplayHero` | `FontFamily.SansSerif`, `FontWeight.SemiBold` (600) | `22.sp` / `28.sp` | `-0.2.sp` | Default | Permission, No-Camera, and Thermal Critical card titles |
| `CamTitlePanel` | `FontFamily.SansSerif`, `FontWeight.SemiBold` (600) | `17.sp` / `24.sp` | `0.sp` | Default | Recovery sheet titles (`Save Recovery`, `Private Media Export`, `Quick Settings`) |
| `CamTitleMode` | `FontFamily.SansSerif`, `FontWeight.SemiBold` (600), Uppercase | `13.sp` / `18.sp` | `+1.2.sp` | `"tnum"` | Zone 3 `[ PHOTO ]` instrument mode label |
| `CamTelemetryValue` | `FontFamily.Monospace` (or Sans with `"tnum"`), `FontWeight.Medium` (500) | `13.sp` / `18.sp` | `+0.3.sp` | `"tnum"` | Zoom pills (`1.0x`), EV badge (`+0.7 EV`), Flash mode label (`AUTO`), profile pill (`NAT`) |
| `CamTelemetryLarge` | `FontFamily.Monospace`, `FontWeight.SemiBold` (600) | `20.sp` / `26.sp` | `+0.4.sp` | `"tnum"` | Active zoom scrub readout (`2.4x Digital Crop`) & Large Readout Accessibility Overlay |
| `CamTelemetryLabel` | `FontFamily.SansSerif`, `FontWeight.Bold` (700), Uppercase | `10.sp` / `12.sp` | `+0.8.sp` | Default | Micro-labels (`EXPOSURE`, `ZOOM`, `OUTPUT`, `RETENTION`) |
| `CamBodyPrimary` | `FontFamily.SansSerif`, `FontWeight.Normal` (400) | `15.sp` / `22.sp` | `0.sp` | Default | Permission rationale, error explanations, private retention warnings |
| `CamBodyCaption` | `FontFamily.SansSerif`, `FontWeight.Medium` (500) | `12.sp` / `16.sp` | `+0.2.sp` | `"tnum"` | Status pills (`Inspecting camera…`, `Hold steady…`, `Saved to gallery`) |

#### `200%` Font Scaling (`fontScale` up to `2.0f`) Implementation Rules
1. **Floating Viewfinder HUD Pills (Zoom, EV, Status Toast):** Wrap with a local `CompositionLocalProvider(LocalDensity provides Density(density, fontScale = fontScale.coerceAtMost(1.35f)))` so floating pills never occlude more than `20%` of the live 4:3 viewfinder stage. When `LocalDensity.current.fontScale > 1.35f`, tapping or focusing any telemetry pill displays a centered, temporary **Large Readout Banner (`CamTelemetryLarge` at `24.sp`)** above Zone 3.
2. **Permission, Error, Recovery & Quick-Settings Panels:** Respect the full OS `fontScale` up to `2.0f` without clamping. Action buttons inside panels use `FlowRow` or vertical `Column(spacedBy(8.dp))` with `Modifier.fillMaxWidth()` when `fontScale >= 1.3f`, guaranteeing zero text truncation (`TextOverflow.Visible`) on `[ Grant Camera Access ]`, `[ Open App Settings ]`, `[ Try Again ]`, and `[ Export Retained Photos ]`.

---

## 4. Spatial Architecture, Safe Areas & Component Geometry

### 4.1 Portrait Four-Zone Grid (`WindowWidthSizeClass.Compact`)

```text
+-------------------------------------------------------------------+
|  [System Status Bar & Display Cutout Safe Padding]                |
+-------------------------------------------------------------------+
|  ZONE 1: TOP INSTRUMENT BAR (Height: 56.dp, Horizontal Pad: 16.dp)|
|  [⚡ Auto]        [NAT · JPEG]        [ +0.0 EV ]          [ ℹ️ ]  |
+-------------------------------------------------------------------+
|  ┌─────────────────────────────────────────────────────────────┐  |
|  │ ZONE 2: 4:3 LIVE VIEWFINDER STAGE (CamBorderHairline 1.dp)  │  |
|  │                                                             │  |
|  │  • PreviewView (FIT_CENTER, 4:3 sensor aspect ratio)        │  |
|  │  • Optional 3x3 Rule-of-Thirds Grid (#26F2F5F3, 1.dp)       │  |
|  │  • Swipe down anywhere -> drops Quick-Settings Tray         │  |
|  │    immediately above Zone 3 within thumb reach              │  |
|  │                                                             │  |
|  │                     ┌─────────┐   [+0.7 EV]                 │  |
|  │                     │  ( + )  │       │                     │  |
|  │                     └─────────┘       ●                     │  |
|  │                   Tap AF/AE Reticle   │                     │  |
|  │                                                             │  |
|  │                 ( 0.6x )  [ 1.0x ]  ( 2.0x )                │  |
|  └─────────────────────────────────────────────────────────────┘  |
+-------------------------------------------------------------------+
|  ZONE 3: MODE & STATUS HORIZON (Height: 44.dp)                    |
|                           [  PHOTO  ]                             |
|              (P1 Baseline: Photo Only; No Fake Modes)             |
+-------------------------------------------------------------------+
|  ZONE 4: PRIMARY CAPTURE DECK (Height: 112.dp + navBarInsets)     |
|                                                                   |
|      +----------+           ((#######))           +----------+    |
|      | [Recent] |          ((#########))          |  [ ↻ ]   |    |
|      +----------+           ((#######))           +----------+    |
|     56.dp Target            76.dp Target          56.dp Target    |
|    (48.dp Visual)          (62.dp Inner)         (48.dp Visual)   |
+-------------------------------------------------------------------+
|  [System Navigation / Gesture Indicator Safe Padding]             |
+-------------------------------------------------------------------+
```

### 4.2 Exact Component Dimensions, Shapes & Spacing Tokens

| Component | Touch Target (`dp`) | Visual Geometry (`dp`) | Corner Radius / Shape | Stroke & Elevation | Spacing / Margin Rules |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Primary Shutter Button** | `76.dp x 76.dp` | Outer ring: `76.dp` (`3.dp` stroke); Inner disc: `62.dp` (`5.dp` radial gap) | `CircleShape` (`50%`) | `0.dp` shadow (flat optical ring prevents GPU overdraw) | Minimum `24.dp` clear margin on all sides; centered on thumb axis |
| **Recent Media / Gallery Slot** | `56.dp x 56.dp` | `48.dp x 48.dp` clipped thumbnail or icon container | `RoundedCornerShape(12.dp)` | `1.5.dp` `CamBorderHairline` (or `2.dp` `CamAccentVerified` during `WRITING`) | Centered in left third of Zone 4 |
| **Camera Switch Button (`[ ↻ ]`)** | `56.dp x 56.dp` | `48.dp x 48.dp` circular surface (`CamSurfaceContainer`) | `CircleShape` | `1.dp` `CamBorderHairline` | Centered in right third of Zone 4; **hidden when `< 2` accessible cameras** |
| **Top Bar Instrument Pills** *(Flash, Profile, EV Reset, Info/Settings)* | `>= 48.dp x 48.dp` | `32.dp` height, `12.dp` horizontal padding, `18.dp` icon | `RoundedCornerShape(16.dp)` | `1.dp` `CamBorderHairline` on `CamSurfaceContainer` | Minimum `8.dp` horizontal gap between targets |
| **Zoom / Physical Lens Pills** | `48.dp x 48.dp` | `32.dp` circle (inactive) / `32.dp x 44.dp` capsule (active `[ 1.0x ]`) | `RoundedCornerShape(16.dp)` | Active: `1.dp` `CamAccentVerified` on `CamScrimTranslucent` | Docked `12.dp` above bottom edge of Zone 2 viewfinder |
| **Tap AF/AE Reticle** | `64.dp x 64.dp` | `64.dp x 64.dp` rounded square with `6.dp` inward ticks on 4 midpoints + `4.dp` center point | `RoundedCornerShape(8.dp)` | `1.5.dp` `CamFocusActive` (`#FFF7D154`) + `1.dp` `CamKeylineShadow` (`#CC000000`) | Clamped `>= 36.dp` inside viewfinder edges so EV slider never clips |
| **Vertical EV Scrub Track** | `48.dp x 148.dp` | `2.dp` vertical track (`120.dp` tall) + `14.dp` thumb knob + `[±0.0 EV]` readout pill | `RoundedCornerShape(8.dp)` | Track: `CamInkSecondary`; Active knob: `CamFocusActive` | Positioned `16.dp` to the right of AF/AE reticle (flips to left if tap is within `80.dp` of right edge) |
| **Blocking Recovery / Permission Card** | Full width (`max 420.dp`) | `24.dp` internal padding, icon (`32.dp`), title, body, primary/secondary CTA buttons (`48.dp` height) | `RoundedCornerShape(20.dp)` | `1.dp` `CamBorderHairline` on `CamSurfaceContainer` over `CamScrimHeavy` | Centered inside Zone 2 with `20.dp` horizontal margin |

---

## 5. Detailed Functional P1 Control Specifications & Micro-Interactions

### 5.1 Live Viewfinder (`PreviewView`) & Readiness Transition
1. **Surface Implementation:** Uses `androidx.camera.view.PreviewView` with `ScaleType.FIT_CENTER` inside the 4:3 Zone 2 container so the user sees **100% of the captured sensor frame** without hidden crop loss.
2. **Readiness Rule (`CameraEvent.PreviewStarted`):**
   - During `PreviewLifecycle.DISCOVERING` and `PreviewLifecycle.BINDING`, the viewfinder stage shows a calm `CamSurfaceBase` frame with `1.dp` `CamBorderHairline`. If discovery + binding takes longer than `200ms`, a centered `CamBodyCaption` pill (`"Starting camera…"`) fades in (`120ms`).
   - Codex's adapter **must** emit `CameraEvent.PreviewStarted(generation)` only when `PreviewView.previewStreamState` transitions to `PreviewStreamState.STREAMING` (first actual camera frame rendered) for the current `SessionGeneration`.
   - The Shutter button transitions from `DISABLED` (`#FF68736D`) to `AVAILABLE` (`#FFF2F5F3`) **only** when `state.preview == PreviewLifecycle.ACTIVE && !state.photo.busy && !state.video.busy && !state.thermalBlocked`.

### 5.2 Shutter Button & Three-Phase Capture Choreography
To preserve preview frame rate and give truthful physical feedback, the P1 shutter animation follows the exact `CameraReducer` photo lifecycle without fake DSLR blackout frames:

| Phase | Reducer State | Shutter & Viewfinder Visual Choreography | Haptic & Audio/A11y Cue |
| :--- | :--- | :--- | :--- |
| **1. Finger Down (`Press`)** | `PreviewLifecycle.ACTIVE`, `!photo.busy` | Inner `62.dp` white disc scales smoothly to `0.92f` (`60ms`, `LinearOutSlowInEasing`). | None yet (waits for accepted `Shutter` event). |
| **2. Acquisition Active (`CameraEvent.Shutter(id)`)** | `photo.exposure == ExposureState.EXPOSING` (`photo.busy == true`) | Inner disc scales to `0.85f` and shifts to `CamAccentVerified` (`#FFB4D6BE`). If sensor exposure remains in `EXPOSING` for `> 150ms` (low-light auto-exposure), the outer `76.dp` ring sweeps a `3.dp` `CamAccentVerified` indeterminate arc and a top toast pill displays `"Capturing — hold steady"`. | `HapticFeedbackConstants.CONFIRM` (API 30+) / `KEYBOARD_TAP` (API 23+); TalkBack: `"Capturing photo, hold steady"`. |
| **3. Sensor Exposure Complete (`CameraEvent.ExposureCompleted(id, false)`)** | `photo.exposure == ExposureState.COMPLETE`, `photo.processing == ProcessingState.COMPLETE` | **Viewfinder Frame Pulse (`90ms`):** A `1.5.dp` inset border inside Zone 2 flashes `CamInkPrimary` at `80%` alpha and decays to `0%` over `90ms`. **Live preview continues uninterrupted.** User may immediately lower or move the phone. | `HapticFeedbackConstants.CLOCK_TICK`. |
| **4. Media Writing (`CameraEvent.SaveStarted(id)`)** | `photo.saving == MediaSavingState.WRITING` (`photo.busy == true`) | Shutter inner disc returns to `1.0f` scale at `40%` alpha (`#66F2F5F3`) while `photo.busy` blocks a second concurrent capture in P1. The **Gallery Thumbnail Slot** renders an animated `2.dp` `CamAccentVerified` circular progress border around the previous thumbnail. | TalkBack (if focused): `"Saving photo"`. |
| **5a. Published (`CameraEvent.MediaPublished(id, media)`)** | `photo.saving == MediaSavingState.PUBLISHED`, `outcome = CaptureOutcome.Published(media, AppliedProcessing(NATURAL))` (`photo.busy == false`) | Shutter inner disc restores to `100%` `#FFF2F5F3` (`AVAILABLE`). New thumbnail scales into the Gallery Slot (`0.88f -> 1.0f`, `180ms`) with a `600ms` corner checkmark badge (`CamAccentVerified`). | TalkBack `LiveRegionMode.Polite`: `"Photo saved to gallery"`. |
| **5b. Retained Privately (`CameraEvent.MediaRetained(id, media)`)** | `photo.saving == MediaSavingState.RECOVERABLE`, `outcome = CaptureOutcome.Retained(media)` (`photo.busy == false`) | Shutter restores to `AVAILABLE`. Gallery Slot displays an **amber archive badge (`#FFE5A93C`)** and Zone 1 displays a persistent amber pill: **`[ ⚠️ {N} Unexported · Tap to Export ]`**. Never shows a green gallery checkmark. | TalkBack `LiveRegionMode.Polite`: `"Photo retained in private app storage. Export required to save to gallery."` |
| **5c. Capture / Save Failed (`CameraEvent.PhotoFailed(id, error)`)** | `photo.saving == MediaSavingState.FAILED`, `outcome = CaptureOutcome.Failed(error)` (`photo.busy == false`) | Shutter restores to `AVAILABLE`. Gallery Slot shows a red `!` badge (`#FFE05246`) and an inline recovery banner appears above Zone 3 with the exact typed `CameraError` explanation and recovery CTA. | `HapticFeedbackConstants.REJECT`; TalkBack `LiveRegionMode.Assertive` announces error and recovery action. |

### 5.3 Front / Rear / External Camera Switch (`[ ↻ ]`)
1. **Visibility & Capability Gate:**
   - Queries accessible cameras reported by the P1 device adapter (`Facing.BACK`, `Facing.FRONT`, `Facing.EXTERNAL`).
   - If the device has `0` or `1` accessible camera, the `[ ↻ ]` button in Zone 4 is **not rendered** (`UNAVAILABLE`), keeping the right third of Zone 4 clean.
   - If `>= 2` accessible cameras exist, `[ ↻ ]` is rendered (`56.dp` target) and enabled whenever `preview in {ACTIVE, ERROR}` and `!photo.busy && !video.busy && !thermalBlocked`.
2. **Transition & Generation Invalidation:**
   - Tapping `[ ↻ ]` advances `SessionGeneration` (`InvalidationReason.CAMERA_SWITCH` -> new `cameraId` and `number = previous.number + 1`) and dispatches `CameraEvent.Open(permissionGranted = true, generation = nextGeneration)`.
   - While `preview` transitions through `DISCOVERING -> BINDING`, the viewfinder stage applies a `150ms` cross-dissolve scrim (`#CC0B0D0C`) and rotates the `[ ↻ ]` icon `180°` (`FastOutSlowInEasing`).
   - All Zone 1 and Zone 2 controls (Flash, Zoom, Optical Lens Routes, Tap AF/AE, EV Compensation) are **re-evaluated from scratch** against the new camera's `CameraCapabilities` and `ControlCapabilities` for `nextGeneration`. A front camera never inherits rear flash, rear focus type, or rear zoom ratios (`QA-05`).
3. **Front Camera Mirroring Truthfulness:**
   - When `facing == Facing.FRONT`, the live `PreviewView` is horizontally mirrored by default (matching natural optical mirror expectation).
   - Saved JPEG output defaults to **un-mirrored (true optical orientation)** so text on signs or clothing is never saved backwards, with a clear toggle in Quick Settings (`"Mirror front camera saved photos"`, default `OFF`).

### 5.4 Supported Flash Control (`Feature.FLASH`)
1. **Visibility Gate:** Rendered in Zone 1 **only** when `camera.supports(Feature.FLASH, current) == true` (`Support.VERIFIED` with `EvidenceOrigin.DEVICE_OBSERVATION` for `current: SessionGeneration`). If `!camera.supports(Feature.FLASH, current)`, the button is hidden (`UNAVAILABLE`).
2. **Operating States (P1 Adapter Control Extension):**
   - Because `Feature.FLASH` in `Capabilities.kt` is a coarse boolean capability (`T-22`), Codex's P1 camera controller maintains the active flash mode for the current camera session (`OFF`, `AUTO`, `ON`, `TORCH` where supported by CameraX `ImageCapture` / `CameraControl`) and resets or validates it on camera switch:
     - **`OFF`:** Icon `⚡` with diagonal slash + text label `Off` (`CamInkSecondary`).
     - **`AUTO`:** Icon `⚡A` + text label `Auto` (`CamInkPrimary`).
     - **`ON` (Always Flash on Shutter):** Icon `⚡` + text label `On` on `CamAccentOverride` (`#FFE5A93C` at `20%` alpha fill, `#FFE5A93C` stroke & text).
     - **`TORCH` (Continuous LED Fill, when supported):** Icon `🔦` + text label `Torch` on `CamAccentOverride`.
3. **Interaction:** Single tap cycles `Off -> Auto -> On -> Torch -> Off` (or opens a 4-pill horizontal popover in Quick Settings) and triggers `HapticFeedbackConstants.CLOCK_TICK`.

### 5.5 Zoom & Physical Lens Route Controls (`ZoomCapability` & `PhysicalLensRoute`)
1. **Strict Separation of Optical Lens Routes vs. Logical Zoom (`CAPABILITY_CONTRACT.md`):**
   - **Verified Physical Lens Pills:** Discrete lens buttons (e.g., `0.6x`, `1.0x`, `3.0x`) are rendered **only** when `camera.controls.physicalRoutes` contains `VerifiedControl<PhysicalLensRoute>` entries whose `availableFor(current)` returns non-null.
   - **Single-Route / Logical-Only Cameras:** If `physicalRoutes` has `0` or `1` verified route, only a single `[ 1.0x ]` pill is displayed at the bottom of Zone 2 (or hidden entirely if `controls.zoom?.availableFor(current)` is null or has `minRatio == 1.0 && maxRatio == 1.0`). Logical `ZoomCapability(minRatio = 0.5, maxRatio = 8.0)` bounds **never** fabricate `0.5x` or `2.0x` optical lens pills.
2. **Pinch-to-Zoom & Accessible Step Bar:**
   - When ` val zoomCap = camera.controls.zoom?.availableFor(current)` is non-null and `zoomCap.maxRatio > zoomCap.minRatio`:
     - Pinching on Zone 2 smoothly adjusts zoom ratio within `zoomCap.minRatio..zoomCap.maxRatio`.
     - Tapping the active `[ 1.0x ]` pill expands an accessible **Discrete Zoom Step Bar** (`[ - ]`, `[ 1.0x ]`, `[ 1.5x ]`, `[ 2.0x ]`, `[ + ]`, filtered to `minRatio..maxRatio`) so Switch Access, TalkBack, and one-handed thumb users never need a two-finger pinch gesture.
     - Whenever the current zoom ratio is not backed by a dedicated verified `PhysicalLensRoute` at that focal length (e.g., `> 1.0x` on a single-lens camera), a subtle caption pill above the slider reads **`"1.8x · Digital Crop"`** so digital interpolation is never misrepresented as an optical lens.

### 5.6 Focus & Exposure Compensation Interaction (`FocusCapability` & `ExposureCompensation`)
1. **Capability Inspection (`Controls.kt`):**
   - Inspects `val focusCap = camera.controls.focus?.availableFor(current)` and `val evCap = camera.controls.exposureCompensation?.availableFor(current)`.
2. **Behavior by Verified `FocusCapability`:**
   - **Case A — Variable Focus with Tap AF (`focusCap != null && focusCap.type == FocusType.VARIABLE && focusCap.supportsTapAf`):**
     - **Single Tap at `(x, y)` in Zone 2:** Places the `64.dp` `CamFocusActive` reticle at `(x, y)` (clamped inside safe viewfinder margins) and triggers CameraX `FocusMeteringAction` (`FLAG_AF` + `FLAG_AE` if `focusCap.supportsTapAe`). Reticle scales `76.dp -> 64.dp` (`140ms`); when AF converges, reticle pulses `CamAccentVerified` (`#FFB4D6BE`) briefly.
     - **Long-Press (`500ms`) at `(x, y)`:** Triggers `AF/AE LOCKED`. Reticle border turns solid `2.dp` `CamFocusActive` with a top capsule badge `[ 🔒 AF/AE LOCKED ]` and `HapticFeedbackConstants.LONG_PRESS`. Focus and exposure remain locked across captures until the user taps elsewhere or taps the `[ 🔒 AF/AE LOCKED ]` pill to unlock.
   - **Case B — Fixed Focus with Tap AE (`focusCap != null && focusCap.type == FocusType.FIXED && focusCap.supportsTapAe`):**
     - Per `Controls.kt`, `FocusType.FIXED` enforces `supportsTapAf == false && minimumFocusDistanceDiopters == 0.0`, while `supportsTapAe` may be `true`.
     - Single tap at `(x, y)` places a **circular `56.dp` AE Metering Ring** labeled `"AE Spot"` (never a square rangefinder AF reticle and never an AF hunting/failure animation) and triggers point AE metering (`FLAG_AE` only).
   - **Case C — Fixed Focus without Tap AE (`focusCap == null || (!focusCap.supportsTapAf && !focusCap.supportsTapAe)`):**
     - Tapping the viewfinder does **not** place a point reticle; if `evCap != null`, tapping toggles the global EV compensation slider; if `evCap == null`, displays a brief non-intrusive caption `"Fixed focus & auto-exposure camera"`.
3. **Exposure Compensation Scrubbing (`ExposureCompensation(minIndex, maxIndex, step: EvStep)`):**
   - Rendered **only** when `evCap != null && (evCap.minIndex < 0 || evCap.maxIndex > 0)`.
   - All EV values are computed via `evCap.evAt(index)` (`index.toDouble() * (step.numerator.toDouble() / step.denominator)`), formatted as `+0.0 EV` / `-0.7 EV` using `"tnum"`. Never hardcode `±2.0 EV` or `1/3 EV` increments.
   - Whenever `currentEvIndex != 0`, Zone 1 displays an amber pill **`[ +0.7 EV ]`** (`CamAccentOverride`). Tapping that pill immediately resets exposure compensation to index `0` (`0.0 EV`).

### 5.7 Recent Media / Gallery Slot & Media Publishing / Retention UX (`MediaOutcome.kt`)
The left slot in Zone 4 (`56.dp` touch target) reflects the exact repository state from `CameraState.photo` and `PrivateMediaInventory`:

| Media State | Visual Slot Rendering | Top-Bar / Banner Indicator | User Tap Action |
| :--- | :--- | :--- | :--- |
| **1. No Session Captures Yet** | Framed photo-stack icon (`CamInkSecondary`) inside `48.dp` rounded square (`12.dp` radius) | None | Opens system gallery viewer (`Intent.ACTION_VIEW` on `MediaStore.Images.Media.EXTERNAL_CONTENT_URI`) if available, or shows `"No photos captured in this session"` toast |
| **2. `MediaSavingState.WRITING`** | Previous thumbnail (or icon) wrapped in `2.dp` animated `CamAccentVerified` circular progress arc | None (non-blocking) | Announces `"Saving photo in progress"` |
| **3. `CaptureOutcome.Published(PublishedMedia, AppliedProcessing)`** | Decoded center-cropped thumbnail of `PublishedMedia.uri` (`content://...`) + `600ms` `CamAccentVerified` checkmark badge on arrival | Optional `1.2s` polite pill `"Saved to gallery"` | Launches read-only viewer for `PublishedMedia.uri` (`content://...`) |
| **4. `CaptureOutcome.Retained(RecoverableMedia)` or `unexportedPrivateMediaCount > 0`** | Amber archive icon overlay (`#FFE5A93C`) + numeric count badge `{N}` in corner | Persistent Zone 1 amber pill: **`[ ⚠️ {N} Retained Privately · Export ]`** | Opens the **Private Media Recovery & Export Sheet** (see §5.8) |
| **5. `CaptureOutcome.Failed(CameraError)`** | Red warning glyph `!` (`#FFE05246`) | Dismissible error banner above Zone 3: `"Save failed: {error}"` + `[ Retry / Details ]` | Opens the **Save Error Recovery Sheet** |

### 5.8 Private Media Recovery & Export Sheet (`RecoverableMedia` & `PrivateMediaInventory`)
When shared publication is unavailable (e.g., `WRITE_EXTERNAL_STORAGE` denied on API 23–28) or a capture is held in `RetentionLocation.APP_PRIVATE_DURABLE`, `APP_CACHE`, or `PENDING_MEDIASTORE`:
- **Strict Path Privacy:** The UI references items strictly by `RecoverableMedia.token` (opaque repository token) and **never** displays internal filesystem paths (`/` or `\`).
- **Risk Disclosure derived from `RecoverableMedia` properties:**
  - If `media.atRiskOnUninstall == true` (`location != RetentionLocation.PENDING_MEDIASTORE`): Displays clear warning: *"Stored in private app storage. Uninstalling Precision Cam or clearing app data will permanently delete unexported photos."*
  - If `media.atRiskOnCacheEviction == true` (`location == RetentionLocation.APP_CACHE`): Displays urgent warning: *"Stored in temporary cache. Android may evict this file under low storage—export immediately."*
- **Actions:**
  - Primary CTA: **`[ Export to Device Storage (SAF) ]`** (`Intent.ACTION_CREATE_DOCUMENT` / `ACTION_OPEN_DOCUMENT_TREE`). Once the repository verifies the exported copy, `PrivateMediaInventory.unexportedPrivateMediaCount` decrements.
  - Secondary CTA: **`[ Discard Retained Copy ]`** (requires explicit confirmation dialog before deleting the user's only copy).

---

## 6. Adaptive Layouts: Landscape, Tablet, Foldable & Multi-Window

Because `MainActivity` is intentionally unlocked in [AndroidManifest.xml](../../../app/src/main/AndroidManifest.xml) (`ADR 0003` / `P1_IMPLEMENTATION_PLAN.md` Task 5), the P1 Compose screen adapts smoothly across all display orientations, window size classes, and foldable postures without activity restarts dropping the camera session:

### 6.1 Landscape Handset (`90°` or `270°` Display Rotation)
- **Layout Adaptation:**
  - **Left Rail (`56.dp` wide, padded outside `WindowInsets.displayCutout`):** Vertical stack of Flash, Profile (`NAT`), EV Reset, and Info/Settings buttons.
  - **Center Stage:** 4:3 Live Viewfinder (`ScaleType.FIT_CENTER`) with lens/zoom pills docked along the right inner edge of the viewfinder.
  - **Inner Mode Rail (`44.dp` wide):** Vertical `[ PHOTO ]` indicator.
  - **Right Grip Capture Deck (`96.dp` wide, padded outside `WindowInsets.displayCutout` and navigation bar):** Top: Camera Switch (`56.dp`); Center: Primary Shutter (`76.dp`); Bottom: Recent Media / Gallery Slot (`56.dp`).
- **Orientation Synchronization:** `DisplayListener` + `OrientationEventListener` update `ImageCapture.targetRotation` (`Surface.ROTATION_0`, `ROTATION_90`, `ROTATION_180`, `ROTATION_270`) dynamically on the bound session without rebinding `Preview` when only sensor orientation changes.

### 6.2 Expanded Tablet (`WindowWidthSizeClass.Expanded`, `sw >= 840.dp`)
- Uses the **Split Two-Handed Instrument Rail** so no control sits unreachable in the bottom center of a wide tablet:
  - **Left Thumb Rail (`72.dp` wide):** Flash, Profile (`NAT`), discrete Zoom step buttons (`+`, `1.0x`, `-`), EV step buttons (`+ EV`, `- EV`), and Settings.
  - **Center Stage:** Centered 4:3 Viewfinder with `24.dp` vertical padding.
  - **Right Thumb Rail (`96.dp` wide):** `[ PHOTO ]` badge, `76.dp` Shutter button, `56.dp` Camera Switch button, and `56.dp` Gallery Slot.

### 6.3 Foldable Postures (`androidx.window.layout.FoldingFeature`)
1. **Tabletop Posture (`FoldingFeature.State == HALF_OPENED` && `Orientation == HORIZONTAL`):**
   - **Upper Half (Above `foldingFeature.bounds`):** 100% unobstructed 4:3 Live Viewfinder stage. Zero buttons overlap the upper half.
   - **Hinge Safe Margin:** `16.dp` dead-zone buffer on both sides of `foldingFeature.bounds`.
   - **Lower Flat Half (Below `foldingFeature.bounds`):** Ergonomic tabletop deck containing Top Bar toggles, Zoom/EV step controls, and the Primary Capture Deck.
2. **Book Posture (`FoldingFeature.State == HALF_OPENED` && `Orientation == VERTICAL`):**
   - **Left Pane:** Quick Settings, live capability summary (`CameraCapabilities`), and last captured photo preview / retention status.
   - **Right Pane:** 4:3 Live Viewfinder + right-edge capture rail.
3. **Fold/Unfold Continuity:** Folding or unfolding triggers `InvalidationReason.CONFIGURATION_CHANGED` / `SURFACE_RECREATED`, advancing `SessionGeneration` and cleanly rebinding `Preview + ImageCapture` for the new display surface without crashing or leaking `FrameLease`s.

### 6.4 Multi-Window & Split-Screen (`Activity.isInMultiWindowMode`)
- When the window height or width is constrained (`< 480.dp` in split-screen or freeform windowing):
  - Zone 1 compacts into a single top-right `[ ⚙️ Quick Controls ]` overflow pill (`48.dp`) + `[ +0.0 EV ]` badge.
  - Zone 3 merges its `[ PHOTO ]` label into Zone 1.
  - Zone 4 reduces container height from `112.dp` to `84.dp` while preserving the **mandatory `48.dp x 48.dp` minimum touch target** on all buttons (`64.dp` shutter outer ring in ultra-compact `< 400.dp` height, `76.dp` otherwise).
  - The 4:3 `PreviewView` scales proportionally via `ScaleType.FIT_CENTER` so the entire sensor frame remains visible without cropping.

---

## 7. Haptics, Reduced Motion & Accessibility Specification

### 7.1 Haptic Feedback Contract (`Vibrator.hasVibrator()` Guarded)
Every haptic call checks `Vibrator.hasVibrator()` and respects system haptic settings; if absent or disabled, visual animations and TalkBack announcements provide 100% equivalent feedback:

| Interaction / Event | `HapticFeedbackConstants` Token | Visual Redundancy |
| :--- | :--- | :--- |
| `CameraEvent.Shutter(id)` accepted (`EXPOSING`) | `CONFIRM` (API 30+) / `KEYBOARD_TAP` (API 23–29) | Shutter inner disc scales to `85%` (`#FFB4D6BE`) |
| `CameraEvent.ExposureCompleted(id, false)` | `CLOCK_TICK` | `90ms` `1.5.dp` viewfinder inset border pulse |
| Tap-to-Focus / AE Reticle placed | `CLOCK_TICK` | `CamFocusActive` yellow reticle scales `76.dp -> 64.dp` |
| `AF/AE LOCKED` engaged (`500ms` long press) | `LONG_PRESS` | Solid reticle border + `[ 🔒 AF/AE LOCKED ]` pill |
| Zoom step / EV step / Flash toggle | `SEGMENT_FREQUENT_TICK` (API 34+) / `CLOCK_TICK` | Tabular numeral update + active pill highlight |
| `CameraEvent.PhotoFailed` / `CameraEvent.CameraFailed` | `REJECT` (API 30+) / no-op on legacy | Red warning badge + structured error banner/panel |

### 7.2 Reduced-Motion Accessibility (`TRANSITION_ANIMATION_SCALE == 0f`)
When the user enables **Remove animations** in Android Accessibility settings (`Settings.Global.TRANSITION_ANIMATION_SCALE == 0f`):
- All spring/tween scale animations (shutter `0.85f` press bounce, reticle `76.dp -> 64.dp` drop-in, camera switch `180°` icon spin, thumbnail scale-in) execute in `0ms` (instant state swap).
- Indeterminate spinning progress arcs during `EXPOSING` / `WRITING` are replaced with a static high-contrast status pill (`"Capturing…"` / `"Saving…"`).
- The `90ms` `ExposureCompleted` border pulse is replaced with a `150ms` static border color swap (`CamBorderHairline` -> `CamAccentVerified` -> `CamBorderHairline`) to prevent photosensitive flash triggers.

### 7.3 TalkBack Labels, State Descriptions & Custom Accessibility Actions

| UI Element | `contentDescription` | `stateDescription` | `CustomAccessibilityAction` / Role |
| :--- | :--- | :--- | :--- |
| **Viewfinder Stage (`Zone 2`)** | `"Live camera viewfinder, {Back/Front/External} camera, 4 by 3 framing"` | `"Active"` (or `"Starting"`, `"Paused"`, `"Error"`) | Actions: `"Center focus and exposure"`, `"Lock focus and exposure"`, `"Increase exposure"`, `"Decrease exposure"`, `"Reset exposure"`, `"Zoom in"`, `"Zoom out"`, `"Open quick settings"` |
| **Shutter Button (`Zone 4 Center`)** | `"Take photo"` | `"Ready"` (when `ACTIVE && !photo.busy`); `"Capturing, hold steady"` (`EXPOSING`); `"Saving photo"` (`WRITING`); `"Unavailable, {reason}"` (`DISABLED`) | `Role.Button` |
| **Camera Switch (`Zone 4 Right`)** | `"Switch camera"` | `"Current: Back camera. Double tap to switch to Front camera"` | `Role.Button` (omitted when `< 2` cameras) |
| **Recent Media Slot (`Zone 4 Left`)** | `"Recent photo"` (or `"Retained private photos, export required"`) | `"{N} unexported photos in private storage"` (when retained); `"Saving photo"` (`WRITING`); `"Last photo saved to gallery"` (`PUBLISHED`) | `Role.Button` |
| **Flash Button (`Zone 1 Left`)** | `"Flash"` | `"Auto"` / `"Off"` / `"On"` / `"Torch"` | `Role.Button` (omitted when `!supports(Feature.FLASH, current)`) |
| **Profile & Output Badge (`Zone 1 Center`)** | `"Capture pipeline status"` | `"Natural Baseline JPEG"` (or `"Fallback to Natural Baseline: {fallbackReasons}"`) | `Role.Button` (opens pipeline truth popover) |
| **EV Compensation Pill (`Zone 1` / `Zone 2`)** | `"Exposure compensation"` | `"{+0.7} EV. Double tap to reset to zero"` | `Role.Button` / `Role.Slider` (`setProgress` steps index by `±1`) |
| **Zoom / Lens Pill (`Zone 2 Bottom`)** | `"Zoom level"` | `"{1.0}x optical"` or `"{2.0}x digital crop"` | `Role.Button` (expands discrete `-` / `+` step buttons) |
