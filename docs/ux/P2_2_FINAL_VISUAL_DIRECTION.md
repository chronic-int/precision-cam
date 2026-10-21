# Precision Cam — P2.2 Final Visual Direction & Build-Ready Specification

**Document Status:** Approved Master Specification — P2.2 Build-Ready Final Direction  
**Version:** 2.2 — 2026-10-21  
**Author:** Antigravity (Lead Product Designer & UX Architect)  
**Technical Authority:** Codex (Android Camera Runtime Lead — P2.1 Checkpoint `f1f3599`)  
**Design System Codename:** `Obsidian Optics 2.0`  
**Governing Branch:** `p1/antigravity-camera-ux`  

---

## 1. Executive Mandate & Product Architecture

Precision Cam is an uncompromising, professional-grade optical instrument. It rejects the visual clutter, deceptive beauty filters, simulated lens physics, and fake computational badges common in consumer smartphone camera apps.

This document establishes the **authoritative, build-ready visual direction** for Precision Cam P2.2. It synthesizes the empirical ground truth of the **Infinix X6840 (Android 16)** physical device test with the executable CameraX 1.6.2 architecture implemented by Codex in P2.1 (`f1f3599`).

```mermaid
flowchart TD
    subgraph "Obsidian Optics 2.0 Architecture"
        V1["1. Sacred Viewfinder<br/>(True Aspect Stage · Zero Chrome)"]
        V2["2. Instrument Capsule<br/>(Unified Top Telemetry & Settings)"]
        V3["3. Command & Capture Deck<br/>(Lower Thumb-Arc Ergonomics)"]
        V4["4. Two-Tier Mode Engine<br/>(Carousel + Tactical Catalog)"]
        V5["5. Radical Technical Truth<br/>(QA-05 Three-State Gating)"]
    end

    V1 --- V2
    V1 --- V3
    V3 --- V4
    V2 --- V5
```

---

## 2. Authoritative Errata & Factual Correction Record

To ensure strict engineering and scientific truthfulness across the entire product specification, this section formally records and corrects previous design assumptions against the real Android runtime:

```
┌────────────────────────────────────────────────────────────────────────┐
│               P2.2 ERRATA & FACTUAL CORRECTION RECORD                  │
├────┬─────────────────────────────┬────────────────────────────────────┤
│ #  │ Previous Assumption / Asset │ Factual Correction & P2.2 Reality   │
├────┼─────────────────────────────┼────────────────────────────────────┤
│ 01 │ Conflated sensor 4:3 with   │ Sensor is natively 4:3 landscape.  │
│    │ portrait-screen 3:4 aspect. │ In portrait phone orientation, it  │
│    │                             │ displays as 3:4 (3000 × 4000).     │
├────┼─────────────────────────────┼────────────────────────────────────┤
│ 02 │ Video preview geometry      │ 16:9 requested video in portrait   │
│    │ shown as arbitrary window.  │ orientation is 9:16 (412 × 732 dp).│
│    │                             │ Sits between 91dp matte bars.      │
├────┼─────────────────────────────┼────────────────────────────────────┤
│ 03 │ Claimed FIT_CENTER matches  │ FIT_CENTER avoids UI crop, but OEM │
│    │ saved photo byte-for-byte.  │ EIS and distortion algorithms crop │
│    │                             │ FOV. UI honestly discloses this.   │
├────┼─────────────────────────────┼────────────────────────────────────┤
│ 04 │ Displayed 0.6×/1×/2×/5× as  │ Physical lenses require verified   │
│    │ multiple optical lenses.    │ physicalRoutes. Digital zoom must  │
│    │                             │ be clearly labeled (e.g. 2× CROP). │
├────┼─────────────────────────────┼────────────────────────────────────┤
│ 05 │ Simulated aperture dial     │ Phone cameras have fixed physical  │
│    │ with f/1.4 to f/16 stops.   │ aperture. Replaced with honest     │
│    │                             │ Blur Strength (0% to 100%) slider. │
├────┼─────────────────────────────┼────────────────────────────────────┤
│ 06 │ Viewfinder displayed        │ No depth/face status without real  │
│    │ "READY — DEPTH ACQUIRED".   │ Camera2 telemetry. Replaced with   │
│    │                             │ honest OEM Bokeh mode badge.       │
├────┼─────────────────────────────┼────────────────────────────────────┤
│ 07 │ Video HUD showed stereo VU  │ No fake audio meters. UI discloses │
│    │ meters and "28 MIN FREE".   │ exact state: MIC ACTIVE or SILENT, │
│    │                             │ and real elapsed time (%02d:%02d). │
├────┼─────────────────────────────┼────────────────────────────────────┤
│ 08 │ Video HUD had still         │ Still capture during video is not  │
│    │ snapshot camera button.     │ supported in CameraX session. The  │
│    │                             │ button is removed from video deck. │
├────┼─────────────────────────────┼────────────────────────────────────┤
│ 09 │ Manual Pro controls assumed │ Pro controls must inspect verified │
│    │ available on all sensors.   │ ManualExposure & FocusCapability.  │
│    │                             │ Fixed-focus hides manual focus.    │
├────┼─────────────────────────────┼────────────────────────────────────┤
│ 10 │ Planned modes marked        │ In P2.1, only Photo and Video are  │
│    │ "READY FOR TEST" in QA.     │ implemented. The other 11 modes    │
│    │                             │ are PLANNED SPECIFICATIONS.        │
├────┼─────────────────────────────┼────────────────────────────────────┤
│ 11 │ Document mode promised      │ No OCR or PDF/A engine exists.     │
│    │ "Searchable PDF or PDF/A".  │ Document mode specifies standard   │
│    │                             │ scanned image PDF and JPEG export. │
├────┼─────────────────────────────┼────────────────────────────────────┤
│ 12 │ Stated universal 60fps &    │ Performance values are design      │
│    │ latency guarantees.         │ requirements, not physical device  │
│    │                             │ benchmarks, until test validation. │
└────┴─────────────────────────────┴────────────────────────────────────┘
```

---

## 3. Build-Ready Photo Experience (`Everyday Still Photography`)

The Photo experience is the primary daily-driver anchor of Precision Cam.

```
┌─────────────────────────────────────────────────────────────┐
│             [ FLASH ]   [ TOP CAPSULE ]   [ SETTINGS ]      │
│                         [ NATURAL · 8.0 MP ]                │
├─────────────────────────────────────────────────────────────┤
│                                                             │
│                                                             │
│               SACRED VIEWFINDER (3:4 PORTRAIT)              │
│                 Sensor 4:3 in Portrait Hold                 │
│                 Zero Persistent Push Buttons                │
│                 Symmetrical Obsidian Matte                  │
│                                                             │
│                                                             │
├─────────────────────────────────────────────────────────────┤
│                     HONEST ZOOM SELECTOR                    │
│                    ( 1× WIDE )    [ 2× CROP ]               │
├─────────────────────────────────────────────────────────────┤
│                    PRIMARY MODE CAROUSEL                    │
│                 [ PHOTO ]    VIDEO    MODES                 │
│                     •                                       │
├─────────────────────────────────────────────────────────────┤
│         [ Gallery ]         (( SHUTTER ))         [ Flip ]  │
└─────────────────────────────────────────────────────────────┘
```

### 3.1 Viewfinder Geometry & Optical Framing
- **Display Aspect:** Sensor 4:3 orientation displayed vertically as **3:4** (`width : height = 3 : 4`). On standard 412 × 915 modern Android viewports, the active preview occupies `412 × 549 dp` (anchored at `y = 88dp` to `y = 637dp`).
- **Framing Disclosure:** Top Instrument Capsule labels image format truthfully: `[ NATURAL · JPEG · 8.0 MP ]` (reflecting actual `3264 × 2448` sensor output on Infinix X6840).
- **Rule of Non-Occlusion:** The live optical rectangle is 100% free of static control buttons. The AF/AE target reticle (64dp bracket) appears only upon touch and vanishes after 3 seconds.

### 3.2 Top Instrument Capsule (`TopCapsule`)
- **Dimensions:** Width `220dp`, Height `40dp`, Corner Radius `20dp`.
- **Styling:** `CamColors.Glass` (`#0A0D0BE6`) with `1dp` border of `CamColors.Hairline`.
- **Contents:**
  - Flash trigger left: `CamColors.Gold` bolt when active, `CamColors.Ink` when off.
  - Centered Telemetry: `CamTelemetry.Small` (`11sp`, tabular figures).
  - Disclosure chevron right: Expands the Quick Settings Tactical Sheet.

### 3.3 Shutter & Lower Command Deck
- **Kinetic Shutter Trigger:** Outer anchor ring `80dp` (stroke `3dp`, `CamColors.Ink`). Inner core `66dp` solid circle (`CamColors.Ink`). Press scales core to `0.88×` with instant spring return (`Damping = 0.75`).
- **Lens & Zoom Hub:** Positioned `16dp` above carousel. If only a single physical rear camera exists, it displays `( 1× WIDE )` in gold and `[ 2× CROP ]` with clear crop disclosure.
- **Media Review Portal:** `52dp × 52dp` thumbnail well with `14dp` corner radius. Shows last captured photo thumbnail or animated spinner during write. An amber exclamation dot indicates unexported private media.

---

## 4. Dedicated Video Capture Experience

Video is an autonomous media pipeline governed by `VideoFeatureController` and `RecordingSession.kt`. It is a dedicated recording instrument, not a simple photo shutter recolor.

```
┌─────────────────────────────────────────────────────────────┐
│ 🔴 REC 00:14     [ MIC ACTIVE · SDR ]      [ FHD · OK ]     │
├─────────────────────────────────────────────────────────────┤
│                                                             │
│                                                             │
│                 VIEWFINDER (9:16 PORTRAIT VIDEO)            │
│                 1.5dp Pulsing Recording Border              │
│                                                             │
│                                                             │
├─────────────────────────────────────────────────────────────┤
│                    PRIMARY MODE CAROUSEL                    │
│                 PHOTO    [ VIDEO ]    MODES                 │
│                              •                              │
├─────────────────────────────────────────────────────────────┤
│                                                             │
│         [ Gallery ]             [ ⏹ ]              ( ⏸ )     │
│          (Locked)               STOP               Pause    │
│                                                             │
└─────────────────────────────────────────────────────────────┘
```

### 4.1 Portrait Video Geometry
- **Aspect Framing:** Standard 16:9 video recorded in portrait phone orientation produces a **9:16** vertical video stream (`width : height = 9 : 16`, `412 × 732 dp` on 412 × 915 screen).
- **Pulsing Border:** A thin `1.5dp` border in `CamColors.RecordingRed` (`#E02E2E`) with a gentle 1.2s sine wave pulse frames the active video recording stage.

### 4.2 High-Visibility Recording HUD (Top Bar)
- **Timecode & Rec Dot:** Left-aligned blinking red pip (`10dp`) with real elapsed time formatted in `CamTelemetry.Large`: `REC 00:14` (reading native `video.elapsedNanos`).
- **Honest Audio Feedback:** Center pill displays `[ MIC ACTIVE · SDR ]` when microphone permission is granted and audio is selected, or `[ SILENT RECORDING ]` when audio is denied or off. No fake stereo VU meters.
- **Discovered Quality & Storage:** Right pill displays discovered CameraX SDR quality and storage status: `[ FHD · STORAGE OK ]` (or `[ SD ]` / `[ HD ]` / `[ UHD ]`).

### 4.3 Recording Deck & Control Lockouts
- **Stop Button:** Outer `80dp` ring pulses red; inner core morphs via shape animation into a `32dp × 32dp` rounded square (`CamColors.RecordingRed`, corner radius `6dp`).
- **Pause / Resume Trigger:** Positioned on the right wing (`44dp` button). Tapping toggles `RecordingState.PAUSED` without closing the MP4 container.
- **Still Snapshot Button Removed:** In strict adherence to runtime truth, still capture is disabled during active video recording.
- **Control Lockouts During Recording:** Mode switching, camera flipping, lens switching, and gallery review are visibly locked (`alpha = 0.35`) during `STARTING`, `RECORDING`, `PAUSED`, and `FINALIZING` states to prevent race conditions in CameraX.
- **Deterministic Finalization:** On Stop, the button displays a circular spinner (`"Finalizing video..."`). The session does not admit new recordings until the MP4 moov atom is securely closed and verified.

---

## 5. Two-Tier Mode Navigation Engine

Precision Cam structures all 13 canonical modes into a frictionless hierarchy that avoids cognitive overload:

```
┌─────────────────────────────────────────────────────────────┐
│  TIER 1: PRIMARY LOWER CAROUSEL                             │
│       PRO      PORTRAIT      [ PHOTO ]      VIDEO      MODES│
│                                  •                          │
├─────────────────────────────────────────────────────────────┤
│  TIER 2: TACTICAL MODE CATALOG (Slide-Up Sheet)             │
│   ┌──────────────────────────┐   ┌────────────────────────┐ │
│   │ [👤] PORTRAIT (P2.3)     │   │ [🌙] NIGHT (P2.3)      │ │
│   │ OEM Bokeh extension      │   │ OEM Low-light burst    │ │
│   └──────────────────────────┘   └────────────────────────┘ │
│   ┌──────────────────────────┐   ┌────────────────────────┐ │
│   │ [🎛️] PRO PHOTO (P2.4)    │   │ [🎥] PRO VIDEO (P2.4)  │ │
│   │ Manual ISO / Shutter     │   │ Cinema manual controls │ │
│   └──────────────────────────┘   └────────────────────────┘ │
│   ┌──────────────────────────┐   ┌────────────────────────┐ │
│   │ [🎞️] RAW / DNG (P2.4)    │   │ [📄] DOCUMENT (P2.4)   │ │
│   │ Direct Bayer buffer      │   │ Scanned image PDF      │ │
│   └──────────────────────────┘   └────────────────────────┘ │
│   ┌──────────────────────────┐   ┌────────────────────────┐ │
│   │ [💎] HIGH-RES (Req Qual) │   │ [⚡] SLOW-MO (HW Lock) │ │
│   │ Max sensor resolution    │   │ High-speed 120fps      │ │
│   └──────────────────────────┘   └────────────────────────┘ │
└─────────────────────────────────────────────────────────────┘
```

### 5.1 Mode Identity & Status Taxonomy
Every mode in the catalog displays its genuine engineering status:
1. **IMPLEMENTED & ACTIVE:** `Photo` (baseline JPEG) and `Video` (CameraX Recorder SDR). Fully interactive.
2. **PLANNED IN THIS BUILD (Stage Gate):** `Portrait`, `Night`, `Pro Photo`, `Pro Video`, `RAW / DNG`, `Document`, `Time-lapse`, `Panorama`. Labeled `PLANNED P2.3+` with roadmap dialog.
3. **HARDWARE LOCKED (Capability Gate):** Modes requiring verified hardware absent on active sensor (e.g. `Slow Motion` without high-speed buffers). Labeled `HARDWARE LOCKED` with diagnostic sheet.

---

## 6. Interaction Specifications for Next Priority Modes

### 6.1 Mode: Portrait (`OEM Bokeh Extension Path`)
- **Primary Route:** CameraX `ExtensionMode.PORTRAIT` (`Feature.PORTRAIT_EXTENSION`).
- **Preview UI:** Standard 3:4 portrait stage with subtle subject framing guide wireframe.
- **Blur Strength Control:** A dedicated horizontal slider above the carousel: `BLUR STRENGTH: 0% — 100%` (default `50%`), with haptic detents (`CLOCK_TICK`). Replaces fake optical f-stop numbers.
- **Honest Fallback:** If `Feature.PORTRAIT_EXTENSION` is unverified on the active camera, the mode displays an amber diagnostic banner: `"Hardware Bokeh Unavailable: Capturing Standard Focal Plane"`. Never applies crude full-screen Gaussian blur.

### 6.2 Mode: Night (`Low-Light Computational Fusion`)
- **Primary Route:** CameraX `ExtensionMode.NIGHT` (`Feature.NIGHT_EXTENSION`) or qualified burst recipe.
- **Capture Experience:** Crescent moon icon in shutter. Pressing shutter initiates dynamic circular countdown ring (1s–4s).
- **Steady Horizon Crosshair:** Center reticle displays gyroscopic horizon guide with prompt: `"Hold device steady..."`.
- **Safe Cancellation:** Tapping Stop mid-exposure halts remaining burst frames safely and develops image from captured frames.

### 6.3 Mode: Pro Photo (`Verified Manual Still Camera`)
- **Capability Inspection:** Pro controls only activate for verified descriptors (`ManualExposure`, `ExposureCompensation`, `FocusCapability`).
- **Tactile Vernier Ribbon:** Horizontal rolling vernier dial above carousel with major/minor ticks and center gold hairline indicator.
- **Parameters:**
  - `EV`: $-3.0$ to $+3.0$ in $1/3$ stops (via `ExposureCompensation`).
  - `SEC`: Auto, $1/8000s$ to $30s$ (via `ManualExposure`).
  - `ISO`: Auto, $50$ to $6400$ (via `ManualExposure`).
  - `AF`: Auto to Manual Vernier ($0.0$ Macro to $1.0$ Infinity). Omitted if focus is `FocusType.FIXED`.
  - `WB`: Auto, Daylight, Cloudy, Shade, Tungsten, Fluorescent.
- **Assistive Overlays:** Real-time luminance histogram (`100dp × 48dp`), zebra clipping stripes on highlights (> 95% IRE), and neon cyan focus peaking contours.

### 6.4 Mode: Document (`Scanned Image PDF & JPEG`)
- **Boundary Quad Detection:** Computer vision edge-tracker draws an animated green polygon around detected document corners.
- **Auto-Snap:** Captures automatically when document is stable and un-tilted for 600ms.
- **Post-Capture Crop Sheet:** 4 corner drag handles with $2.5\times$ magnifying loupes for millimeter-accurate positioning.
- **Export Pipeline:** Compiles scanned pages into standard **Scanned Image PDF** (without claiming unverified OCR or PDF/A conformance) or high-contrast JPEG.

### 6.5 Mode: RAW / DNG (`Sensor Bayer Buffer`)
- **Primary Route:** `StreamRole.STILL` with `OutputFormat.RAW_SENSOR`.
- **Packaging:** Assembles linear 10/12-bit sensor Bayer matrix with paired `TotalCaptureResult` metadata into compliant Adobe DNG files.
- **Telemetry:** Top Capsule displays `[ DNG RAW · 12-BIT LINEAR ]`.

### 6.6 Mode: Time-lapse (`Interval Frame Sequencing`)
- **Primary Route:** Interval frame acquisition muxed via hardware `MediaCodec` into standard MP4.
- **Speed Factors:** Segmented selector chips: `10×`, `30×`, `60×`, `120×`.
- **Duration Calculator:** Real-time calculator: `"Recording 10 min = 20 sec video clip"`.

---

## 7. Performance & Accessibility Standards

1. **Touch Target Sizing:** Every interactive element maintains a minimum touch target hit-box of **`48dp × 48dp`** (e.g. 24dp icons padded with 12dp internal margins).
2. **Dynamic Font Scaling:** Supports system font scaling up to **`200%`**. When typography exceeds horizontal space, carousels expand and wrap safely without clipping text or dropping buttons.
3. **TalkBack Semantics:** Complete semantic labeling, button roles, live region polite announcements (`LiveRegionMode.Polite`), and logical top-to-bottom traversal order.
4. **Design Target Framing:** Performance metrics (e.g. 60fps UI composition, < 100ms shutter dispatch) are stated as **design requirements**, never as unmeasured device guarantees.
