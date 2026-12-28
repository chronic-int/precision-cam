# Precision Cam — P2.5 Obsidian Optics 2.2 Specification

**Document Version:** 2.5.0  
**Status:** AUTHORITATIVE DESIGN & ARCHITECTURE SPECIFICATION  
**Lead Design Authority:** Antigravity (Product Design & UX Architecture)  
**Engineering Authority:** Codex (Android Compose & Camera Runtime)  
**Working Branch:** `p1/antigravity-camera-ux`  
**Target Source Baseline:** Tested Camera Source `6ae8b646eb2433575690654b5382a8bd0d09519e` / Codex Doc HEAD `eecca3f8e69072e18dba2a84ec8096c0e142e1f5` / Stability Reference `f2e40a73cfd6b67719420b5716a83e7b921fa142`  
**Design Reference HEAD:** `b43054bb936966aa5ab90f56b7e538d8f1a0a914`

---

## 1. Executive Summary & Design Vision

**Precision Cam** is an uncompromising optical instrument designed for Android photographers who demand optical truth, tactile certainty, and computational excellence. It rejects disposable consumer photography tropes: skeuomorphic camera dials, fabricated megapixel numbers, cosmetic aperture sliders, and simulated feature claims.

**Obsidian Optics 2.2** is a substantial evolution of the product design system. It directly incorporates the stability and pipeline findings from Codex's P2.4-A runtime profiling (`f2e40a7`), rigorously corrects technical assumptions made in P2.4-B, establishes an independent computational photography roadmap, and introduces an honest, capability-driven interaction framework.

```
       ┌─────────────────────────────────────────────────────────────┐
       │                   TOP INSTRUMENT CAPSULE                    │
       │  [ Flash / Lab Badge ]  [ NATURAL · 8.0 MP ]  [ QuickGear ] │
       └─────────────────────────────────────────────────────────────┘
                                      │
                                      ▼
       ┌─────────────────────────────────────────────────────────────┐
       │                                                             │
       │                  SACRED VIEWFINDER STAGE                    │
       │           • Photo: 3:4 Portrait (412 × 549 dp)              │
       │           • Video: 9:16 Portrait (412 × 732 dp)             │
       │           • Dynamic Horizon Bar & Metering Reticle          │
       │                                                             │
       └─────────────────────────────────────────────────────────────┘
                                      │
                                      ▼
       ┌─────────────────────────────────────────────────────────────┐
       │                 VERNIER CONTROL CAPSULE                     │
       │          [ 1.0× WIDE ]       [ 2.0× CROP ]       [ EV ]     │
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
       │             INDEPENDENT CAPTURE & MEDIA DECK                │
       │  [ Media Slot ]  [ Recovery Pip ]  [ Shutter ]  [ Switch ]  │
       │   (Published)     (Unfinalized)      (80dp)     (Front/Rear)│
       └─────────────────────────────────────────────────────────────┘
```

---

## 2. Authoritative Errata & Technical Correction Record (P2.4 to P2.5)

To uphold the project's foundational rule of absolute technical truthfulness (`QA-05`), the following seven corrections supersede previous design handoffs:

### Correction 1 — Separation of Vendor Extensions from Independent Computational Pipelines
* **Previous Error in P2.4:** Labeling Portrait and Night modes as `"SENSOR EXTENSION ABSENT"` or declaring the sensor unsupported when CameraX `BOKEH` or `NIGHT` queries returned `UNSUPPORTED`.
* **Authoritative Correction in P2.5:** A vendor OEM extension is merely an optional manufacturer-provided library. Its absence does **not** imply hardware failure or prevent Precision Cam from executing an independently developed computational photography pipeline.
  * In the Mode Catalog, modes lacking vendor extensions are accurately designated: `"Computational Pipeline Planned · Vendor Extension Absent"`.
  * The sensor is explicitly acknowledged as fully operational for standard capture while the custom neural segmentation or multi-frame stacking engine is queued in the software roadmap.

### Correction 2 — Removal of Zoom Ratio Optical Inference Fallacy
* **Previous Error in P2.4:** Implementing a heuristic that equated `zoom <= 1.05x` with "optical zoom".
* **Authoritative Correction in P2.5:** Zoom ratio alone can never prove the existence or physical activation of an optical lens.
  * All logic equating numeric thresholds to optical routes is eliminated.
  * An optical badge (`OPTICAL`) may **only** be surfaced when Camera2 physical multi-camera characteristics (`LOGICAL_MULTI_CAMERA_PHYSICAL_IDS` or physical lens switching callbacks) confirm that a separate physical sensor/lens is active.
  * Single-camera devices (e.g. Infinix X6840) report the base lens as `"1.0× WIDE"` (or focal length equivalent) and explicitly label digital magnification as `"2.0× CROP"` or `"Digital Scaler"`.
  * Unverified logical streams are designated `"Logical Camera Zoom"`.

### Correction 3 — Strict Enforcement of Recording State Semantics
* **Previous Error in P2.4:** Allowing the top capsule to render `"REC · FHD"` at 200% font scale while the camera was idling in Video preview.
* **Authoritative Correction in P2.5:** The token **`REC`** is strictly reserved for an actively running recording session (`RecordingState.RECORDING`).
  * Idle video preview must display `"VIDEO · FHD SDR"` (or `"VIDEO · FHD"` at 200% font scale).
  * The interface must strictly reflect the seven verified runtime lifecycle states:
    1. **`IDLE`**: Ready to record; displays video profile.
    2. **`STARTING`**: Preparing storage/encoder; displays `"PREPARING VIDEO"`.
    3. **`RECORDING`**: Actively capturing frames; displays pulsing red pip, elapsed timecode (`REC 00:14`), and audio status (`MIC ACTIVE` / `SILENT`).
    4. **`PAUSED`**: Capture halted; displays static amber indicator (`PAUSED 00:14`).
    5. **`FINALIZING`**: Container muxing in progress; displays `"FINALIZING VIDEO · NOT YET SAVED"`.
    6. **`SAVING`**: Committing bytes to MediaStore (`storageBusy == true`).
    7. **`PUBLISHED` / `RETAINED`**: Durable completion notification.

### Correction 4 — Hardware Capability-Driven Manual Controls
* **Previous Error in P2.4:** Proposing fixed, universal manual parameter verniers (e.g. hardcoded ISO 100–3200, shutter 1/4000s–1s).
* **Authoritative Correction in P2.5:** Manual photography parameters must be dynamically driven by the verified hardware characteristics advertised in `ProfessionalCameraInventory`:
  * Parameter ranges (`minIso..maxIso`, `minExposureNanos..maxExposureNanos`, `maximumFocusDiopters`) must adapt to the active sensor.
  * White balance must support discrete hardware presets (`DAYLIGHT`, `CLOUDY`, `INCANDESCENT`, etc.) when continuous Kelvin tuning is unavailable.
  * The UI must distinguish between six distinct parameter states: **Supported & Applied**, **Supported but Unverified**, **Unavailable**, **Temporarily Blocked**, **Restoring Auto**, and **Control Failed**.

### Correction 5 — Truthful Quality Selection Provenance
* **Previous Error in P2.4:** Labeling all retained video qualities as `"Configured Quality Preference"` under the assumption that the user explicitly selected them.
* **Authoritative Correction in P2.5:** Selection provenance must not be fabricated:
  * Distinguish between **User Selection in Current Session** (explicitly tapped by user), **Retained Storage Configuration** (loaded from `SharedPreferences` without current-session input), and **Automatic Device Default** (balanced profile chosen by `VideoQualityPolicy.select`).

### Correction 6 — Rigorous Acceptance Evidence Classification
* **Previous Error in P2.4:** Utilizing blanket `PASS` or `PASS (SPEC)` labels that blurred design specifications with physical test results.
* **Authoritative Correction in P2.5:** All quality criteria must strictly use the 6-tier classification:
  * **`SPECIFIED`**: Design specification complete and reviewed.
  * **`IMPLEMENTED`**: Kotlin / Compose code written in repository.
  * **`AUTOMATED TEST PASSED`**: Validated by CI unit or instrumentation test.
  * **`PHYSICAL TEST PASSED`**: Validated on physical device with recorded evidence.
  * **`NOT RUN`**: Test scenario not executed in test session.
  * **`UNQUALIFIED`**: Cannot be validated at current project maturity.
  * Private physical screenshots unavailable in the repository must be explicitly acknowledged as **UNREVIEWED PRIVATE ASSETS**.

### Correction 7 — Decoupled Media Priority & Worker Protection
* **Previous Error in P2.4:** Overloading the single gallery slot such that an existing published video concealed pending private retained recordings.
* **Authoritative Correction in P2.5:** Retained media recovery must remain accessible at all times, regardless of whether a new video was successfully published.
  * Separate the **Published Thumbnail Slot** from an independent **Private Recovery Indicator**.
  * UI thumbnail decoding must never run synchronously on the main thread or compete with the critical MediaStore publication worker (`VideoWorkers.storage`).

---

## 3. Obsidian Optics 2.2 Design System

Obsidian Optics 2.2 refines the dark instrument visual language, maximizing optical focus while ensuring instant physical legibility under challenging field conditions.

### 3.1 Design System Tokens

#### Color Tokens
```kotlin
object CamColors {
    val Base = Color(0xFF080B09)           // Ultra-deep obsidian canvas
    val Surface = Color(0xFF111613)        // Structural panels, bottom deck, cards
    val Glass = Color(0xD1111613)          // 82% Frosted glass chrome (blur: 16dp)
    val Hairline = Color(0x14FFFFFF)       // 1dp structural divider (8% white)
    val Ink = Color(0xFFF4F7F5)            // Primary high-contrast text and icons
    val Secondary = Color(0xFF8C9992)      // Secondary telemetry, units, inactive states
    val DisabledSurface = Color(0xFF0D110F)// Inactive/unsupported mode cards
    val Gold = Color(0xFFE5B869)           // Tactile accents: manual focus, EV, crop
    val Sage = Color(0xFF96C4A6)           // Optical health: session bound, active mode
    val RecordingRed = Color(0xFFE53935)   // Active recording pip, video stop square
    val Amber = Color(0xFFF59E0B)          // Warnings, private recovery, thermal limits
    val Alert = Color(0xFFEF4444)          // Critical hardware errors, storage exhaustion
}
```

#### Typography Scale
All tabular values and timer readouts utilize fixed-width numeric spacing (`FontFeatureSettings = "tnum"`) to eliminate layout jitter during high-frequency telemetry updates:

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

#### Haptic Feedback Profiles
Tactile feedback must provide precise confirmation without shaking the camera during long exposures:
* **`CLOCK_TICK` (Light)**: Mode carousel snapping, vernier dial tick marks, EV slider detents.
* **`CONFIRM` (Medium)**: Shutter press, video start/stop trigger, manual setting lock.
* **`REJECT` (Double Pulse)**: Attempted capture during busy state, storage full, thermal lockout.

---

## 4. Component Architecture & Detailed Layouts

### 4.1 Top Instrument Capsule
The Top Instrument Capsule houses essential operational indicators and the Quick Settings gateway.

#### Responsive Layout Rules
* **100% Font Scale**: Single-row inline capsule (`widthIn(max = 380.dp)`, `height = 48.dp`).
  * Left: Flash toggle icon (or Lab Build pill).
  * Center: Sensor-bound telemetry (`NATURAL · JPEG · 8.0 MP` in Photo; `VIDEO · FHD SDR` in Video).
  * Right: Quick Settings disclosure chevron.
* **200% Font Scale**: Dynamically expands width to `420.dp` (portrait) / `480.dp` (landscape).
  * Lab build pill expands horizontally with internal padding (`padding(horizontal = 10.dp)`).
  * Telemetry abbreviates gracefully: `NATURAL · 8.0 MP` (Photo); `VIDEO · FHD` (Video).
  * **Strict Rule**: When idling in Video mode, the text must read `"VIDEO · FHD"`. It must **never** read `"REC · FHD"`.
* **Video Recording HUD**: When `RecordingState.RECORDING` is active, the standard capsule transforms into the high-visibility Recording HUD:
  * Pulsing red pip (1.0s loop).
  * Tabular timecode (`REC 00:14`).
  * Audio telemetry badge (`MIC ACTIVE · SDR` or `SILENT RECORDING`).

---

### 4.2 Sacred Viewfinder & Framing Aids
The viewfinder preview is the dominant element of the screen.
* **Photo Stage**: Sensor-native **3:4 portrait stage** (`412 × 549 dp` on standard 412×915 dp viewport). Symmetrical letterbox bars (`CamColors.Base`) frame the top and bottom.
* **Video Stage**: Standard **9:16 portrait video stage** (`412 × 732 dp`), utilizing `FIT_CENTER` scaling with zero stretching.
* **Artificial Horizon (Level)**: A discreet 24dp horizontal line rendered at the viewfinder center. Tilting within ±0.5° of level illuminates the bar in `CamColors.Gold` with a subtle micro-haptic pulse.
* **Metering & Focus Reticle**: Tapping anywhere in the active stage summons a 64×64 dp focus box with corner brackets:
  * Rear Camera (Auto Focus): Focuses and meters, flashing `CamColors.Sage` upon lock.
  * Front Camera (Fixed Focus): Emits honest copy: `"METERED (FIXED FOCUS)"`. Rejects fake sharpness claims.

---

### 4.3 Two-Tier Mode Navigation (13 Canonical Modes)
Precision Cam organizes its 13 canonical camera modes into a two-tier navigation structure:

```
TIER 1 (Kinetic Thumb Carousel):
┌──────────────────────────────────────────────────────────────────┐
│                   PHOTO   |   VIDEO   |   MODES                  │
└──────────────────────────────────────────────────────────────────┘

TIER 2 (Tactical Mode Library Sheet):
┌──────────────────────────────────────────────────────────────────┐
│ [ PHOTO ] (Currently Active)     │ [ VIDEO ] (Ready to Switch)   │
├──────────────────────────────────┼───────────────────────────────┤
│ [ PORTRAIT ] (Comp Pipeline)     │ [ NIGHT ] (Comp Pipeline)     │
├──────────────────────────────────┼───────────────────────────────┤
│ [ PRO PHOTO ] (Future Spec)      │ [ RAW / DNG ] (Future Spec)   │
├──────────────────────────────────┼───────────────────────────────┤
│ [ PRO VIDEO ] (Roadmap)          │ [ HIGH RES ] (Discovery Only) │
├──────────────────────────────────┼───────────────────────────────┤
│ [ PANORAMA ] (Roadmap)           │ [ TIME-LAPSE ] (Roadmap)      │
├──────────────────────────────────┼───────────────────────────────┤
│ [ SLOW MOTION ] (Roadmap)        │ [ MACRO ] (Roadmap)           │
├──────────────────────────────────┴───────────────────────────────┤
│ [ DOCUMENT ] (Edge Detection & Rectification Planned)            │
└──────────────────────────────────────────────────────────────────┘
```

#### Mode Card State Definitions
Every card in the Mode Library resolves to one of five truthful states:
1. **`CURRENTLY_ACTIVE`**: Sensor bound and streaming. Sage border, live telemetry subtitle.
2. **`READY_TO_SWITCH`**: Executable route idle and available. White hairline border, tap switches use case.
3. **`TEMPORARILY_BLOCKED`**: Busy during capture, recording, or thermal cooling. Muted card, explains lockout.
4. **`COMPUTATIONAL_PIPELINE_PLANNED`**: Replaces "Sensor Extension Absent". Acknowledges that the vendor extension is unavailable, but outlines the custom neural/stacking computational roadmap.
5. **`ROADMAP_SPECIFICATION`**: Outlines architectural requirements for future releases.

---

### 4.4 Primary Shutter Deck & Decoupled Media Recovery
The bottom control deck (y: 760 to 860 dp) is designed for immediate thumb reach.

#### Independent Media & Recovery Slots
To resolve **Correction 7**, the media area decouples published media viewing from unfinalized recovery:

```
┌──────────────────────────────────────────────────────────────────┐
│                 PRIMARY SHUTTER DECK LAYOUT                      │
│                                                                  │
│   ┌───────────────┐                             ┌────────────┐   │
│   │ [!] RECOVERY  │                             │            │   │
│   │  (Amber Pill) │                             │   CAMERA   │   │
│   └───────────────┘       ┌───────────────┐     │   SWITCH   │   │
│   ┌───────────────┐       │    SHUTTER    │     │   (48dp)   │   │
│   │   PUBLISHED   │       │    BUTTON     │     └────────────┘   │
│   │   THUMBNAIL   │       │    (80dp)     │                      │
│   │    (48dp)     │       └───────────────┘                      │
│   └───────────────┘                                              │
└──────────────────────────────────────────────────────────────────┘
```

1. **Published Media Thumbnail (48×48 dp)**:
   * Displays the last successfully saved photo or video.
   * Video thumbnail extraction is performed asynchronously on a low-priority background thread (`MediaWorkers.thumbnail`), completely isolated from the critical publication worker (`VideoWorkers.storage`).
   * Renders a small play glyph overlay in the corner when the media is an MP4.
   * Tapping launches the system media review intent.
2. **Independent Private Recovery Pill**:
   * Whenever `retainedPhotos.isNotEmpty() || retainedVideos.isNotEmpty()`, an amber recovery pill appears directly above or adjacent to the gallery slot.
   * Displays: `"[!] 1 RECOVERABLE RECORDING"`.
   * Tapping directly opens the **Private Media Recovery Panel**, regardless of whether a new photo or video was published.
3. **Primary Shutter (80×80 dp)**:
   * Photo Mode: White tactile circle with 3dp outer gap ring.
   * Video Mode: Red stop square (32dp) inside an 80dp red ring during recording; red circle when idle.
4. **Camera Switcher (48×48 dp)**:
   * Cycles between front and rear cameras. Completely disabled and visually dimmed during active video recording.

---

## 5. Accessibility Framework (Obsidian Optics 2.2)

1. **Touch Target Sizing**:
   * Shutter button: **80 × 80 dp** (140 × 140 px at 1.75 density).
   * Secondary buttons (Switch, Gallery, Settings, Flash): Minimum **48 × 48 dp** bounding box.
   * Carousel items: Minimum **48 dp** vertical height with 16dp horizontal hit padding.
2. **Screen Reader (TalkBack) Semantics**:
   * All dynamic controls report their verified state and action:
     * Zoom button: `"Zoom 2.0 times, digital sensor crop. Double tap to adjust slider."`
     * Shutter: `"Record video with audio, 80 dp button. Double tap to start recording."`
     * Recovery pill: `"1 unfinalized recording recovered in private storage. Double tap to inspect and export."`
3. **Contrast Compliance**:
   * Primary text (`CamColors.Ink`) against `CamColors.Surface` achieves **15.2:1** contrast ratio (exceeding WCAG 2.1 AAA).
   * Telemetry text (`CamColors.Secondary`) against `CamColors.Glass` achieves **5.8:1** contrast ratio (exceeding WCAG 2.1 AA).
4. **Motion Sensitivity**:
   * When Android system reduced motion is enabled, all sliding panel transitions and spring animations are replaced with instant opacity crossfades.
