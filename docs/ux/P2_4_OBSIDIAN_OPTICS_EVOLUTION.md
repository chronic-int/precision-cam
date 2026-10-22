# Precision Cam — P2.4 Obsidian Optics Evolution Specification

**Document Version:** 2.4.0  
**Status:** AUTHORITATIVE DESIGN SPECIFICATION  
**Lead Design Authority:** Antigravity (Product Design & UX Architecture)  
**Engineering Authority:** Codex (Android Compose & Camera Runtime)  
**Working Branch:** `p1/antigravity-camera-ux`  
**Target Baseline:** Camera Source `6ae8b646eb2433575690654b5382a8bd0d09519e` / Codex Doc HEAD `eecca3f8e69072e18dba2a84ec8096c0e142e1f5`  
**Design Reference HEAD:** `ffb64e6f1eae4d339e3c2b519fe83b0b2a24c8a1`

---

## 1. Executive Summary & Design Vision

**Precision Cam** is engineered as a professional optical instrument for Android. It rejects the disposable consumer aesthetics, skeuomorphic noise, and deceptive marketing claims common in mobile photography. 

The **Obsidian Optics 2.0** design language was established in P2.0–P2.2. Following rigorous physical device validation on the Infinix X6840 (Android 16, API 36, 720×1576 display @ 1.75 density) in P2.3, this specification establishes **P2.4 — Obsidian Optics Evolution**. 

P2.4 is not an incremental cosmetic cleanup. It is an authoritative design elevation that addresses six physically verified ergonomic and linguistic defects ([UX-01 through UX-06](#3-authoritative-resolution-of-physical-ux-findings-ux-01ux-06)), matures the visual and motion design system, introduces an honest 5-state mode architecture, specifies a resilient media-recovery user experience, and provides future-facing interaction models for professional manual capture without faking unbuilt capabilities.

```
       ┌─────────────────────────────────────────────────────────────┐
       │                   TOP INSTRUMENT CAPSULE                    │
       │    [ Flash / Lab Pill ]  [ NATURAL · 8.0 MP ]  [ QuickGear ] │
       └─────────────────────────────────────────────────────────────┘
                                      │
                                      ▼
       ┌─────────────────────────────────────────────────────────────┐
       │                                                             │
       │               ACTIVE VIEWFINDER STAGE                       │
       │           • Photo: 3:4 Portrait (412 × 549 dp)              │
       │           • Video: 9:16 Portrait (412 × 732 dp)             │
       │           • Center Metering Reticle / Golden Ratio Grid     │
       │                                                             │
       └─────────────────────────────────────────────────────────────┘
                                      │
                                      ▼
       ┌─────────────────────────────────────────────────────────────┐
       │                 VERNIER CONTROL CAPSULE                     │
       │           [ 1× WIDE ]       [ 2× CROP ]       [ EV ]        │
       └─────────────────────────────────────────────────────────────┘
                                      │
                                      ▼
       ┌─────────────────────────────────────────────────────────────┐
       │                 KINETIC MODE CAROUSEL                       │
       │                  PHOTO   |   VIDEO   |   MODES              │
       └─────────────────────────────────────────────────────────────┘
                                      │
                                      ▼
       ┌─────────────────────────────────────────────────────────────┐
       │                 PRIMARY SHUTTER DECK                        │
       │     [ Media Gallery ]    [ Shutter 80dp ]    [ Switch Cam ] │
       │     (Async Thumbnail)     (Photo/Video)       (Front/Rear)  │
       └─────────────────────────────────────────────────────────────┘
```

---

## 2. Design System Evolution (Obsidian Optics 2.1)

Obsidian Optics 2.1 refines the core visual language into an uncompromising, functional dark instrument aesthetic. Every color token, surface elevation, and typography tier serves an operational purpose.

### 2.1 Semantic Color Tokens

| Token Name | Hex Value | Purpose / Optical Rationale |
|:---|:---|:---|
| `CamColors.Base` | `#080B09` | Ultra-deep obsidian floor; provides infinite contrast against viewfinder content. |
| `CamColors.Surface` | `#111613` | Primary structural surface (capsule, sheets, bottom deck, cards). |
| `CamColors.Glass` | `rgba(17, 22, 19, 0.82)` | Frosted telemetry surfaces overlaid across live camera preview. Blur: 16dp. |
| `CamColors.Hairline` | `rgba(255, 255, 255, 0.08)` | Micro-borders (1dp) separating tactile zones without visual visual clutter. |
| `CamColors.Ink` | `#F4F7F5` | Primary text and icons; crisp neutral white for instant optical legibility. |
| `CamColors.Secondary` | `#8C9992` | Secondary labels, units, and inactive states. 4.5:1 contrast against `#111613`. |
| `CamColors.DisabledSurface`| `#0D110F` | Non-executable mode cards and muted controls. |
| `CamColors.Gold` | `#E5B869` | Tactile accent: manual focus, active EV vernier, active zoom crop indicator. |
| `CamColors.Sage` | `#96C4A6` | Optical health accent: active mode badge, session binding confirmation. |
| `CamColors.RecordingRed` | `#E53935` | Video recording pulse, live shutter inner pip, recording timer badge. |
| `CamColors.Amber` | `#F59E0B` | Laboratory build badge, private retained media indicator, thermal warnings. |
| `CamColors.Alert` | `#EF4444` | Critical errors, sensor disconnections, storage exhaustion warnings. |

### 2.2 Surface Elevation & Hierarchy

1. **Elevation 0 (Camera Stage):** Live preview output (`PreviewView`), framed cleanly via `FIT_CENTER` in sensor-accurate proportions.
2. **Elevation 1 (Glass Chrome):** Top Instrument Capsule, Zoom Hub, and Recording HUD hovering over the preview with `CamColors.Glass` background and subtle 1dp hairline border.
3. **Elevation 2 (Tactile Base):** Shutter Deck and Mode Carousel anchored to the bottom thumb zone with solid `CamColors.Base` background.
4. **Elevation 3 (Sheets & Overlays):** Mode Library, Unified Settings, Retained Media Recovery, and Technical Panel rendered inside bottom sheets with `CamColors.Surface`, soft 24dp top corner radius, and dimmed backdrop.

### 2.3 Typography Scale (Optical Instrument Type)

All typography utilizes clean, modern sans-serif typography with strict tabular numeric alignment for live values to prevent layout jitter:

```kotlin
object CamTypography {
    val Headline = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp)
    val TitleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp)
    val BodyMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)
    val BodySmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.2.sp)
    val Telemetry = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, fontFamily = FontFamily.Monospace, letterSpacing = 0.5.sp)
    val TimerLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, letterSpacing = 1.0.sp)
    val BadgeMicro = TextStyle(fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
}
```

---

## 3. Authoritative Resolution of Physical UX Findings (UX-01–UX-06)

Physical validation on the Infinix X6840 established six actionable defects in `ui/ObsidianChrome.kt`, `ui/CameraScreen.kt`, and `ui/VideoControls.kt`. The following sections define their authoritative design solutions.

---

### UX-01: Truthful Mode-Card State Language

#### Problem
In `ObsidianChrome.kt`, mode cards displayed `"Session required"` unconditionally for executable modes (Photo and Video), even when the mode was actively running and bound to the sensor. Planned modes displayed `"Planned · not active"`. This created confusion and contradicted the live viewfinder state.

#### Authoritative 5-State Hierarchy

Every mode card in the catalog must dynamically resolve into one of five verified operational states:

```
┌───────────────────────────────────────────────────────────────────┐
│                      MODE CARD STATE ENGINE                       │
├────────────────────────────────┬──────────────────────────────────┤
│ 1. CURRENTLY ACTIVE            │ SAGE BORDER · "CURRENTLY ACTIVE" │
│    mode == current & active    │ Subtitle: "Bound · 8.0 MP JPEG"  │
├────────────────────────────────┼──────────────────────────────────┤
│ 2. READY TO SWITCH             │ WHITE BORDER · "READY TO SWITCH" │
│    executable & session idle   │ Subtitle: "Tap to switch route"  │
├────────────────────────────────┼──────────────────────────────────┤
│ 3. TEMPORARILY BLOCKED         │ MUTED · "LOCKED DURING RECORDING"│
│    recording / busy in-flight  │ Subtitle: "Stop recording first" │
├────────────────────────────────┼──────────────────────────────────┤
│ 4. HARDWARE UNSUPPORTED        │ MUTED · "SENSOR EXTENSION ABSENT"│
│    OEM query returned negative │ Subtitle: "OEM Bokeh unsupported"│
├────────────────────────────────┼──────────────────────────────────┤
│ 5. PLANNED ROADMAP             │ MUTED · "PLANNED IN ROADMAP"     │
│    roadmap mode, no adapter    │ Subtitle: "Architecture defined" │
└────────────────────────────────┴──────────────────────────────────┘
```

#### State Definitions & Copywriting Rules

1. **State 1: `CURRENTLY_ACTIVE`**
   - **Condition:** `model.camera.mode == mode && model.camera.preview == PreviewLifecycle.ACTIVE`
   - **Badge:** `CURRENTLY ACTIVE` (accented with `CamColors.Sage` indicator dot).
   - **Subtitle:** Sensor-bound context:
     - For Photo: `String.format(locale, "Bound to %s · %.1f MP", facingName, mp)`
     - For Video: `String.format(locale, "Bound to %s · %s SDR", facingName, quality)`
   - **Visual Styling:** Container `CamColors.Surface`, 1.5dp border in `CamColors.Sage`.
   - **Interaction:** Tap dismisses sheet and returns to active viewfinder.
   - **Semantics:** `contentDescription = "${modeTitle} is currently active and bound to camera."`

2. **State 2: `READY_TO_SWITCH`**
   - **Condition:** `mode in setOf(CameraMode.PHOTO, CameraMode.VIDEO) && model.camera.mode != mode && navigationEnabled(model)`
   - **Badge:** `READY · TAP TO SWITCH` (accented in `CamColors.Ink`).
   - **Subtitle:** Actionable summary:
     - For Photo: `"Switch to still photo capture"`
     - For Video: `"Switch to SDR video recording"`
   - **Visual Styling:** Container `CamColors.Surface`, 1dp border in `CamColors.Hairline`.
   - **Interaction:** Tap selects mode, triggers haptic tick (`CLOCK_TICK`), and dismisses library.
   - **Semantics:** `contentDescription = "Switch to ${modeTitle} mode."`

3. **State 3: `TEMPORARILY_BLOCKED`**
   - **Condition:** `mode in setOf(CameraMode.PHOTO, CameraMode.VIDEO) && !navigationEnabled(model)` (e.g. video actively recording, capture in flight, or thermal throttling).
   - **Badge:** `LOCKED` (accented in `CamColors.Amber`).
   - **Subtitle:** Reason for lockout:
     - If video busy: `"Stop video recording before switching"`
     - If capture in flight: `"Processing image..."`
     - If thermal throttled: `"Camera cooling required"`
   - **Visual Styling:** Container `CamColors.DisabledSurface`, opacity 0.6.
   - **Interaction:** Non-clickable; announces lockout reason.

4. **State 4: `HARDWARE_UNSUPPORTED`**
   - **Condition:** `mode in setOf(CameraMode.PORTRAIT, CameraMode.NIGHT)` where OEM extension query was executed and returned `ExtensionAvailability.UNSUPPORTED`.
   - **Badge:** `UNSUPPORTED ON SENSOR` (accented in `CamColors.Secondary`).
   - **Subtitle:** `"OEM extension unavailable on this camera"`
   - **Visual Styling:** Container `CamColors.DisabledSurface`, muted text.
   - **Interaction:** Tap opens informational explanation dialog detailing that the hardware vendor did not implement OEM CameraX extensions on this device.

5. **State 5: `PLANNED_ROADMAP`**
   - **Condition:** All remaining 9 modes (`Pro Photo`, `Pro Video`, `Panorama`, `Time-lapse`, `Slow Motion`, `Macro`, `High Resolution`, `RAW/DNG`, `Document`).
   - **Badge:** `PLANNED IN ROADMAP` (accented in `CamColors.Secondary`).
   - **Subtitle:** `"Architecture defined · Planned"`
   - **Visual Styling:** Container `CamColors.DisabledSurface`, muted text.
   - **Interaction:** Tap opens roadmap explanation dialog.

---

### UX-02: Top Instrument Capsule at 200% Font Scale

#### Problem
In `ObsidianChrome.kt`, `TopInstrumentCapsule` hardcoded `widthIn(max = 360.dp)` with a rigid 48dp left box for the experimental build badge (`P2.3 LAB`). At 200% font scale, the text wrapped tightly against the outer capsule border, causing visual collisions and text clipping.

#### Authoritative Responsive Layout Rules

```
100% Font Scale (Standard):
┌──────────────────────────────────────────────────────────────────┐
│  [ P2.3 LAB ]       NATURAL · JPEG · 8.0 MP        [ QuickGear ] │
└──────────────────────────────────────────────────────────────────┘

200% Font Scale (Adaptive Wrap & Priority Tiering):
┌──────────────────────────────────────────────────────────────────┐
│  [ P2.3 LAB ]                                      [ QuickGear ] │
│  NATURAL · 8.0 MP                                                │
└──────────────────────────────────────────────────────────────────┘
```

1. **Fluid Capsule Geometry:**
   - Replace fixed `widthIn(max = 360.dp)` with:
     ```kotlin
     Modifier
         .fillMaxWidth()
         .padding(horizontal = 12.dp)
         .widthIn(max = 420.dp)
         .heightIn(min = CamMetrics.TouchTarget)
     ```
   - In landscape orientation, max width expands to `480.dp`.

2. **Font Scale Detection & Dynamic Layout:**
   - Observe `LocalDensity.current.fontScale`:
     ```kotlin
     val fontScale = LocalDensity.current.fontScale
     val isLargeFont = fontScale >= 1.3f
     ```
   - When `isLargeFont == false`: Render single-row layout (`Row` with Left Pill, Center Telemetry, Right Settings).
   - When `isLargeFont == true`: Switch to adaptive two-tier vertical flow (`Column` inside capsule) to prevent horizontal collision.

3. **Content Priority Tiering under Enlarged Fonts:**
   - **Lab Badge:** Wrap inside an auto-expanding pill with `padding(horizontal = 10.dp, vertical = 4.dp)` instead of a rigid 48dp square box.
   - **Telemetry String Abbreviation:**
     - 100% scale: `NATURAL · JPEG · 8.0 MP`
     - 200% scale: `NATURAL · 8.0 MP` (omits redundant `JPEG` token to preserve primary optical recipe and resolution).
     - Video 100% scale: `VIDEO · FHD SDR`
     - Video 200% scale: `REC · FHD` or `VIDEO · FHD`.

4. **Touch Target Guarantee:**
   - Both Flash toggle and Settings gear maintain an unclipped minimum 48×48 dp clickable bounding box regardless of text scaling.

---

### UX-03: Truthful Video Quality Selection Copywriting

#### Problem
In `UnifiedSettingsSheet`, `model.recording.qualityReason?.name?.replace('_', ' ')` printed raw Kotlin enum names such as `"EXPLICIT"`. When an existing quality setting was re-bound upon camera switch or relaunch, the UI displayed `EXPLICIT. Advertised profiles require a successful session; no FPS or stabilization guarantee.`, confusing the user into thinking an active manual selection had just been made.

#### Authoritative Translation Mapping

The raw enum values of `QualitySelectionReason` must be mapped to honest, user-centered explanations:

| QualitySelectionReason | Display Heading | Descriptive Body Copy |
|:---|:---|:---|
| `BALANCED_CANDIDATE` | **Automatic Selection** | *Balanced for device memory and camera sensor headroom.* |
| `RESOURCE_FALLBACK` | **Resource-Optimized Profile** | *Selected to maintain steady recording within thermal and memory limits.* |
| `EXPLICIT` | **Configured Quality Preference** | *Retained preference verified against this sensor's advertised profiles.* |
| `REQUEST_UNAVAILABLE` | **Quality Fallback Active** | *Requested quality is unsupported by this sensor. Safe available profile active.* |
| `NO_SAFE_CANDIDATE` | **Recording Blocked** | *No advertised profile meets device safety admission criteria.* |
| `null` (Awaiting) | **Discovering Capabilities** | *Negotiating camera recording profile...* |

#### Truthfulness Disclaimers
Below the quality chips, the UI must include the standardized physical capability notice:
> *"Advertised SDR profiles require an active recording session. Actual frame rate and electronic stabilization vary by sensor and device thermal state."*

---

### UX-04: Understandable and Truthful Zoom Semantics

#### Problem
In `CameraScreen.kt`, line 132 set `contentDescription = "Zoom ${model.zoom}"`. Because `model.zoom` is a raw 32-bit float, TalkBack announced strings like `"Zoom 2.1000003814697265"`. Furthermore, neither the visual UI nor the spoken announcement distinguished between an optical lens switch and a digital sensor crop.

#### Authoritative Formatting & Optical Truth Rules

1. **Visible Formatting:**
   - Always formatted to one decimal place: `String.format(locale, "%.1f×", model.zoom)`.
   - **Optical Truth Badge:**
     - On devices with a single physical rear lens (e.g. Infinix X6840):
       - At 1.0×: Display `1.0× WIDE` (Optical Base).
       - At > 1.0×: Display `2.0× CROP` or `%.1f× CROP` (Digital Crop).
     - On devices with verified multiple physical lenses (verified via `LogicalMultiCamera` characteristics):
       - Display `0.6× ULTRA WIDE` (Optical), `1.0× WIDE` (Optical), `3.0× TELE` (Optical).
       - In-between values display `1.5× DIGITAL CROP`.

2. **TalkBack Accessibility Semantics:**
   - **Zoom Button:**
     ```kotlin
     val opticalStatus = when {
         isVerifiedMultiCamera && isOpticalFocalLength -> "optical lens"
         model.zoom > 1.05f -> "digital sensor crop"
         else -> "standard wide lens"
     }
     val spokenZoom = String.format(locale, "Zoom %.1f times, %s. Tap to adjust.", model.zoom, opticalStatus)
     ```
   - **Zoom Slider:**
     ```kotlin
     Slider(
         value = desiredZoom ?: model.zoom,
         onValueChange = { desiredZoom = it },
         modifier = Modifier.clearAndSetSemantics {
             contentDescription = "Zoom level"
             stateDescription = String.format(locale, "%.1f times, %s", desiredZoom ?: model.zoom, opticalStatus)
             progressBarRangeInfo = ProgressBarRangeInfo(
                 current = desiredZoom ?: model.zoom,
                 range = zoom.minRatio.toFloat()..zoom.maxRatio.toFloat()
             )
         }
     )
     ```

---

### UX-05: Truthful Video Media Preview & Lifecycle Deck

#### Problem
In `VideoControls.kt`, the video gallery deck used a generic icon (`CamIconButton("Review video", CameraGlyph.GALLERY, ...)`) rather than an actual video thumbnail. There was no distinct visual handling for finalizing videos, private retained media, decoding failures, or empty states.

#### Authoritative 6-State Video Preview Architecture

The Video Media Preview slot (48×48 dp) must handle all phases of the Recorder and storage lifecycle:

```
┌───────────────────────────────────────────────────────────────────┐
│              VIDEO MEDIA PREVIEW DECK (6 STATES)                  │
├───────────────────────┬───────────────────────────────────────────┤
│ 1. EMPTY / NO RECORDING│ Muted slot · Translucent gallery icon     │
├───────────────────────┼───────────────────────────────────────────┤
│ 2. FINALIZING (BUSY)  │ Pulsing ring · Amber spinner · Not saved  │
├───────────────────────┼───────────────────────────────────────────┤
│ 3. PUBLISHED VIDEO    │ Decoded video frame + Mini play badge     │
├───────────────────────┼───────────────────────────────────────────┤
│ 4. DECODING IN FLIGHT │ Shimmer skeleton · Loading frame          │
├───────────────────────┼───────────────────────────────────────────┤
│ 5. DECODE FAILED      │ Filmstrip icon + Subtle warning dot       │
├───────────────────────┼───────────────────────────────────────────┤
│ 6. PRIVATE RETAINED   │ Amber document icon + Retained badge      │
└───────────────────────┴───────────────────────────────────────────┘
```

#### Detailed State Specifications

1. **State 1: Empty / No Previous Media**
   - **Condition:** `model.recording.lastPublished == null && model.recording.retained.isEmpty()`
   - **Visual:** Dark circular slot (`CamColors.DisabledSurface`), 1dp border (`CamColors.Hairline`), muted gallery glyph (opacity 0.24).
   - **Semantics:** `contentDescription = "No recorded videos in gallery"`, `enabled = false`.

2. **State 2: Video Finalizing (Crucial Rule: Never show incomplete media as saved)**
   - **Condition:** `phase == RecordingState.FINALIZING || model.recording.storageBusy`
   - **Visual:** 48dp slot with dark glass fill; circular progress indicator (`strokeWidth = 2.dp`, `color = CamColors.Amber`) rotating over a dimmed film glyph.
   - **Badge:** Pulsing amber outline.
   - **Semantics:** `contentDescription = "Finalizing video, not yet saved to gallery. Please wait."`, `enabled = false`.

3. **State 3: Published Video Available**
   - **Condition:** `model.recording.lastPublished != null && !model.recording.storageBusy`
   - **Visual:** 48×48 dp rounded square (`CornerRadius = 12.dp`), displaying an asynchronously decoded video frame thumbnail.
   - **Overlay Badge:** Mini play triangle badge (`6×6 dp` glyph inside an `18×18 dp` translucent pill) positioned in the bottom-right corner to distinguish video from still photos.
   - **Semantics:** `contentDescription = "Review last recorded video in gallery"`, `role = Role.Button`, `onClick = { review(lastPublished) }`.

4. **State 4: Thumbnail Decoding in Flight**
   - **Condition:** Valid `lastPublished` URI exists, but asynchronous frame extraction via `MediaMetadataRetriever` / `ContentResolver.loadThumbnail` is ongoing.
   - **Visual:** Smooth pulse shimmer on dark surface with subtle play glyph silhouette.
   - **Semantics:** `contentDescription = "Loading video thumbnail"`.

5. **State 5: Thumbnail Decoding Failure**
   - **Condition:** Frame extraction threw an exception or returned null (e.g. unsupported codec or header corruption), but URI is registered.
   - **Visual:** Neutral dark surface with film reel glyph and a discrete amber warning pip (4dp) in top-right corner.
   - **Semantics:** `contentDescription = "Review last recorded video in gallery (preview frame unavailable)"`, `onClick = { review(lastPublished) }`.

6. **State 6: Private Retained Video (Interrupted Recording)**
   - **Condition:** `model.recording.lastPublished == null && model.recording.retained.isNotEmpty()`
   - **Visual:** Amber outline slot (1.5dp `CamColors.Amber`), document recovery icon, amber badge count pill (`e.g. "1"`).
   - **Semantics:** `contentDescription = "Review private retained video (${model.recording.retained.size} items pending recovery)"`, `onClick = { openRetainedDialog() }`.

---

### UX-06: Distinct Session Telemetry vs. Historical Capture Provenance

#### Problem
In `CameraScreen.kt`, the Technical Information panel displayed `Last Photo capture (not a quality score)` directly underneath current camera extensions and capabilities. If a user captured a photo on the front camera, then switched to the rear camera or entered Video mode, opening the technical panel displayed front-camera measurements without indicating that they belonged to an earlier capture on a different sensor.

#### Authoritative Two-Section Architecture

The Technical Information panel must strictly partition current live session state from historical capture provenance:

```
┌──────────────────────────────────────────────────────────────────┐
│                    TECHNICAL INFORMATION PANEL                   │
├──────────────────────────────────────────────────────────────────┤
│ SECTION 1: CURRENT LIVE SESSION BINDING                          │
│   • Sensor: REAR CAMERA (Logical ID: 0)                          │
│   • Mode: VIDEO · FHD SDR                                        │
│   • Session Token: b4f1-98a2 (Active)                            │
│   • Framing: FIT_CENTER · 9:16 Portrait Viewfinder               │
│   • Live Thermal: NORMAL (100% Workload Budget)                  │
├──────────────────────────────────────────────────────────────────┤
│ SECTION 2: LAST CAPTURE PROVENANCE (HISTORICAL RECORD)           │
│   [!] Historical record from previous capture. Does not reflect  │
│       current session parameters if camera was switched.         │
│   • Origin: FRONT CAMERA (Fixed Focus)                           │
│   • Mode: NATURAL JPEG PHOTO                                     │
│   • Dimensions: 3264 × 2448 (7.99 MP)                           │
│   • Timestamp: 2026-10-21 23:42:15 UTC                           │
│   • Measurements: Exposure 1/33s, ISO 420, Commit Latency 210ms  │
└──────────────────────────────────────────────────────────────────┘
```

#### Content and Copywriting Specifications

1. **Section 1: Current Live Session Binding**
   - **Header:** `CURRENT SESSION BINDING` with green status dot (`CamColors.Sage`).
   - **Fields:**
     - **Active Camera:** `Rear Camera` or `Front Camera` with physical hardware facing and sensor ID.
     - **Active Mode:** Current `CameraMode` enum name.
     - **Bound Geometry:** Active preview aspect ratio and resolution.
     - **Focus & Exposure Capabilities:** Advertised focus range and EV index bounds.
     - **Thermal State:** Current thermal state and clip length limits.

2. **Section 2: Last Capture Provenance (Historical Record)**
   - **Header:** `LAST CAPTURE PROVENANCE (HISTORICAL RECORD)` with clock glyph.
   - **Provenance Callout Banner:**
     > *"This section records metadata from your most recent capture. These values remain fixed and do not represent the current camera session if you have switched cameras or modes."*
   - **Fields:**
     - **Captured Sensor:** Explicitly labeled: `CAPTURED WITH: FRONT CAMERA` or `REAR CAMERA`.
     - **Capture Mode:** `Photo (Natural JPEG)` or `Video (SDR MP4)`.
     - **Output Dimensions:** Exact pixel width × height and mega-pixel rating.
     - **Timings:** Acquisition latency, encoding duration, MediaStore commit time.
   - **Empty State:** If no capture occurred in the current app process, display:
     `"No capture has been recorded in this session yet."`

---

## 4. Comprehensive Product Experience Audit & Refinement

Beyond the six physical defects, an exhaustive UX audit of the entire Obsidian Optics interface establishes the following refinements:

### 4.1 Viewfinder and Composition (The Stage)
- **Dominant Photographic Subject:** Viewfinder chrome must never obscure the subject. Top Capsule and Bottom Deck reside in dedicated letterbox margins where possible.
- **Aspect Ratio Disambiguation:**
  - Photo mode enforces sensor-native **3:4 portrait stage** (`412 × 549 dp` on a 412×915 display).
  - Video mode enforces **9:16 portrait video stage** (`412 × 732 dp`).
  - Viewfinder framing strictly uses `FIT_CENTER` with zero non-uniform stretching.
- **Composition Aids:**
  - Golden Ratio Grid toggleable in Quick Settings with 1dp hairline lines (`rgba(255, 255, 255, 0.18)`).
  - Level Indicator: Subtle artificial horizon bar (24dp) at center screen that illuminates `CamColors.Gold` when within ±0.5° of level.

### 4.2 Top Instrument Capsule
- **Unified Controls:** Housing Flash toggle (left), telemetry status (center), and Quick Settings chevron (right).
- **Expandable Quick Settings Tray:** Drops down smoothly below the capsule as a non-modal glass panel, allowing EV adjustment, grid toggle, and audio toggle without losing sight of the live scene.

### 4.3 Two-Tier Mode Navigation
- **Tier 1 (Kinetic Bottom Carousel):**
  - Displays primary executable modes and library trigger: `PHOTO` · `VIDEO` · `MODES`.
  - Snaps with haptic tick (`CLOCK_TICK`).
  - Active mode highlighted in `CamColors.Ink` with gold underline pip; inactive modes at 0.40 opacity.
- **Tier 2 (Tactical Mode Library Sheet):**
  - Triggered by selecting `MODES` or swiping up on the carousel.
  - Presents a two-column grid of all 13 canonical modes with truthful 5-state cards.

### 4.4 Shutter & Thumb Ergonomics
- **Primary Shutter:** 80dp circular touch target positioned within the optimal one-handed thumb sweep zone (y: 760 to 840 dp).
- **Kinetic Feedback:** Depressing the shutter provides instant `CONFIRM` haptic pulse; releasing triggers capture and a subtle 60ms white border pulse around the viewfinder.
- **Lockout Safety:** When recording video, the still capture trigger and camera switch button are completely removed from the UI. Switching camera or modes during recording is physically impossible, preventing state corruption.

### 4.5 Video Recording HUD & Lifecycle
- **Recording HUD:** Positioned in place of the Top Capsule during video capture:
  - Blinking red pip (1.0s infinite loop).
  - High-visibility tabular timecode: `REC 00:14`.
  - Quality and audio badge: `FHD · MIC ACTIVE` or `FHD · SILENT`.
- **Dedicated Shutter Deck:**
  - Shutter transforms into an 80dp red ring with a central 32dp rounded square (Stop).
  - Secondary button transforms into Pause / Resume toggle (`PLAY` / `PAUSE` glyphs).
  - Gallery button disabled during recording.

### 4.6 Private Media Recovery Architecture
When an interrupted or unfinalized recording is detected upon app launch:
- A non-intrusive amber recovery banner appears above the Shutter Deck:
  `"1 unfinalized recording recovered. Tap to inspect."`
- Tapping opens the **Private Video Recovery Sheet**:
  - Displays file display name, file size, and error reason (e.g. `System crash during encoding`).
  - Actions: **Review Retained Video** (plays via private URI), **Retry Publication** (re-attempts MediaStore insert), **Export Video** (SAF storage picker), and **Discard**.
  - Explicit warning: *"Interrupted MP4 files may have missing index headers and may not play on all external players."*

---

## 5. Advanced Modes Design Readiness (13-Mode Roadmap)

Precision Cam maintains a comprehensive 13-mode roadmap. Photo and Video are the verified executable routes. The remaining 11 modes are in architecture and specification stages.

### 5.1 The 13 Canonical Modes

| Mode | Roadmap ID | Status in Current Build | Architectural Dependency |
|:---|:---|:---|:---|
| **Photo** | `PHOTO` | **EXECUTABLE & VERIFIED** | Real CameraX JPEG capture engine |
| **Video** | `VIDEO` | **EXECUTABLE & VERIFIED** | Real CameraX Recorder SDR engine |
| **Portrait** | `PORTRAIT` | Planned Specification | OEM CameraX Bokeh Extension query |
| **Night** | `NIGHT` | Planned Specification | OEM CameraX Night Extension query |
| **Pro Photo** | `PRO_PHOTO` | Future-Facing Specification | Camera2 Manual Sensor Request Keys |
| **Pro Video** | `PRO_VIDEO` | Planned Specification | Camera2 Manual Exposure + Audio Gain |
| **Panorama** | `PANORAMA` | Planned Specification | Realtime sensor IMU + Frame stitcher |
| **Time-lapse** | `TIMELAPSE` | Planned Specification | Frame decimator + Fixed FPS encoder |
| **Slow Motion**| `SLOW_MOTION` | Planned Specification | High-speed 120/240fps capture session |
| **Macro** | `MACRO` | Planned Specification | Minimum focus distance diopter gating |
| **High Res** | `HIGH_RES` | Planned Specification | OEM remosaic / 50MP raw stream adapter |
| **RAW/DNG** | `RAW` | Future-Facing Specification | `RAW_SENSOR` stream + DngCreator |
| **Document** | `DOCUMENT` | Planned Specification | Edge detection + Perspective rectifying |

---

### 5.2 Future-Facing Pro Photo & RAW Workflow Specification

> [!IMPORTANT]
> **Strict Truthfulness Constraint:** The Pro Photo and RAW workflows described below are **future-facing architectural specifications**. They must **NOT** be enabled in executable builds until Codex implements verified Camera2 manual sensor pipelines. The current application must never disguise ordinary JPEG capture under the Pro Photo mode name.

```
┌──────────────────────────────────────────────────────────────────┐
│              PRO PHOTO INTERACTION SPECIFICATION                 │
├──────────────────────────────────────────────────────────────────┤
│ TOP CAPSULE: [ RAW+JPEG ]   [ HISTOGRAM MINI ]   [ WB: 5200K ]   │
├──────────────────────────────────────────────────────────────────┤
│ LIVE VIEWFINDER:                                                 │
│   • Focus Peaking Highlights (Green edge detection overlay)     │
│   • Realtime Monochrome Luminance Histogram (Bottom Left)        │
│   • Zebra Stripes for Clipping (> 95% IRE)                       │
├──────────────────────────────────────────────────────────────────┤
│ MANUAL PARAMETER VERNIER ARC (Directly above carousel):          │
│   [ EV ]    [ ISO ]    [ SHUTTER ]    [ WB ]    [ MF ]           │
│   ┌────────────────────────────────────────────────────────────┐ │
│   │ < ··· 1/125s ··· [ 1/250s ] ··· 1/500s ··· 1/1000s ··· >  │ │
│   └────────────────────────────────────────────────────────────┘ │
│   • Tap parameter chip (e.g. ISO) to expand horizontal vernier.  │
│   • Slide to select exact value; tap "AUTO" chip to return to AE │
└──────────────────────────────────────────────────────────────────┘
```

#### Control Ergonomics & Parameter Presentation

1. **Parameter Selector Bar:**
   Positioned above the Mode Carousel in the prime thumb sweep zone. Five tactile parameter chips:
   - **`EV`**: Exposure Value (-4.0 to +4.0 in 1/3 EV steps).
   - **`ISO`**: Sensor Sensitivity (ISO 100 to ISO 3200, or verified sensor range).
   - **`S`**: Shutter Speed (1/4000s to 1s).
   - **`WB`**: White Balance (2500K to 8000K Kelvin vernier + Presets: Daylight, Cloudy, Tungsten, Fluorescent).
   - **`MF`**: Manual Focus (0.0 diopters [Infinity] to maximum diopter [Macro]).

2. **Horizontal Vernier Dial:**
   Tapping any parameter chip smoothly slides up a rotary vernier dial with subtle tick marks. Sliding across the dial produces haptic feedback on major stops. Tapping an **`AUTO`** button restores automatic exposure/focus for that individual parameter.

3. **Capability Gating:**
   If the active camera sensor does not advertise manual sensor control keys (`CaptureRequest.SENSOR_EXPOSURE_TIME`, `CaptureRequest.SENSOR_SENSITIVITY`, or `CaptureRequest.LENS_FOCUS_DISTANCE`), those chips are visually disabled with a padlock badge and an explanation label: `"Fixed on front camera"`.

4. **RAW / DNG Format Selector:**
   In Pro Photo mode, the top capsule presents an interactive format toggle:
   - `JPEG` (Processed 8-bit natural image).
   - `RAW` (Uncompressed 16-bit DNG file).
   - `RAW + JPEG` (Simultaneous capture of raw sensor buffer and natural processed preview).

---

## 6. Motion Design System

Motion in Obsidian Optics must feel physical, damped, and instantaneous. Animations must never introduce perceptible lag or delay camera shutter execution.

### 6.1 Motion Tokens

```kotlin
object CamMotion {
    // Durations
    const val Instant = 50       // Micro-feedback, state pips
    const val Quick = 120         // Shutter compression, chip taps
    const val Standard = 240      // Vernier slider expansion, sheet open
    const val Smooth = 350        // Mode carousel transition, camera switch

    // Easing Curves
    val DecelerateEasing = CubicBezierEasing(0.0f, 0.0f, 0.2f, 1.0f)
    val AnticipateOvershoot = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1.0f)
    val SharpEasing = CubicBezierEasing(0.4f, 0.0f, 0.6f, 1.0f)
}
```

### 6.2 Microinteraction Specifications

1. **Shutter Press:**
   - On pointer down: Outer ring scales down from 80dp to 74dp (`Quick` duration).
   - On pointer release: Shutter snaps back to 80dp with subtle overshoot (`AnticipateOvershoot`).
   - Capture Flash: Viewfinder border flashes white (`CamColors.Ink`, 1.5dp) for 60ms, then fades out smoothly.

2. **Mode Carousel Transition:**
   - Swiping horizontal carousel glides with spring snapping.
   - Text scales smoothly from 13sp (inactive) to 15sp (active).
   - Viewfinder briefly crossfades between camera use cases using a 120ms black veil to hide CameraX surface rebinding glitches.

3. **Reduced Motion Alternative:**
   - When the user enables Android System Reduced Motion (`Settings.Global.TRANSITION_ANIMATION_SCALE == 0`):
     - All sliding and scaling animations are disabled.
     - Mode transitions and sheet appearances become instant zero-duration opacity swaps.

---

## 7. Accessibility Architecture

Obsidian Optics 2.1 is designed to be fully accessible to users with vision, motor, and cognitive impairments.

### 7.1 Dynamic Scaling (100% to 200% Font Scale)
- All text styles use `sp` units.
- All structural containers use `dp` with adaptive constraints (`widthIn`, `heightIn`) rather than rigid fixed dimensions.
- Top Capsule, Quick Settings, and Mode Library automatically adopt stacked column layouts when `fontScale >= 1.3f`.

### 7.2 Touch Target Geometry
- Every actionable icon, chip, and switch has a minimum hit target of **48 × 48 dp** (84 × 84 px at 1.75 density), satisfying WCAG 2.5.5.
- The Primary Shutter maintains an expansive **80 × 80 dp** hit area (140 × 140 px at 1.75 density).

### 7.3 TalkBack Semantics & Focus Order
- **Top-to-Bottom Logical Traversal:**
  1. Top Instrument Capsule (Flash toggle -> Telemetry status -> Quick Settings).
  2. Viewfinder Center (Tap-to-meter reticle announcement).
  3. Vernier Controls (Zoom level -> EV level).
  4. Mode Carousel (Active mode selector).
  5. Shutter Deck (Gallery preview -> Shutter trigger -> Camera switcher).
- **Descriptive Announcements:** Every control announces its live state and action:
  - *"Flash mode: Off. Tap to turn on."*
  - *"Record video with audio, 80 dp button. Tap to start recording."*
  - *"Zoom 1.0 times, standard wide lens. Tap to open vernier slider."*

---

## 8. Summary of Deliverables & Document Hierarchy

The complete P2.4-B Obsidian Optics Evolution package comprises four authoritative documents:

1. [P2_4_OBSIDIAN_OPTICS_EVOLUTION.md](P2_4_OBSIDIAN_OPTICS_EVOLUTION.md) — Comprehensive design system, UX-01–UX-06 resolutions, component redesigns, and future-facing specifications.
2. [P2_4_UX_AUDIT.md](../qa/P2_4_UX_AUDIT.md) — Pixel-level defect audit of physical evidence and source code, mapping findings to exact source lines.
3. [P2_4_VISUAL_ACCEPTANCE_MATRIX.md](../qa/P2_4_VISUAL_ACCEPTANCE_MATRIX.md) — Measurable criteria, test protocols, and accessibility benchmarks.
4. [P2_4_UX_IMPLEMENTATION_HANDOFF.md](../coordination/P2_4_UX_IMPLEMENTATION_HANDOFF.md) — Prioritized engineering blueprint with Jetpack Compose code anatomies and state machines for Codex.
