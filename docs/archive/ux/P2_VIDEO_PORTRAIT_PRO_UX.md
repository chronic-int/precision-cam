# Precision Cam — Deep-Dive Experience Specifications: Video, Portrait, Pro & Document

**Document Status:** Approved Architecture & Specification — Flagship Mode Experiences  
**Version:** 2.0 — 2026-10-21  
**Author:** Antigravity (Lead Product Designer & UX Architect)  
**Technical Alignment:** Codex (Android Camera Runtime Lead)  
**Target Milestone:** Precision Cam P2 Platform Architecture  
**Governing Contracts:** `:core:contracts` (`RecordingSession.kt`, `CameraState.kt`, `Controls.kt`)  

---

## 1. Executive Summary & Purpose

While everyday still photography (`Photo` mode) serves as the daily foundation of Precision Cam, the product's reputation as a professional-grade optical instrument is defined by its specialized flagship experiences:
- **Video:** Motion capture, audio telemetry, and deterministic finalization.
- **Portrait:** Optical subject isolation and organic depth mapping.
- **Pro Photo & Pro Video:** Precision manual verniers, live histograms, and clipping tools.
- **Document:** Computer vision-assisted boundary rectification and document generation.

This document establishes the exhaustive user experience, visual design specifications, component anatomies, and state machines for these four core specialized experiences.

---

## 2. Dedicated Video Capture Experience

Video in Precision Cam is an autonomous media pipeline with independent encoder surfaces, thread pools, and audio multiplexing, strictly aligned with `com.precisioncam.core.video.RecordingSession`.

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

### 2.1 The Recording HUD Architecture
When recording is initiated, the standard top bar transforms into the **High-Visibility Recording HUD**:
1. **Pulsing Recording Status & Timecode:**
   - An active red circular pip (`CamColors.RecordingRed`, `10dp`) pulses via a sine curve (1.2s cycle) next to the active timecode.
   - Timecode is formatted in `CamTelemetry.Large` as `REC %02d:%02d` (e.g. `REC 00:14`) reading native `video.elapsedNanos`.
2. **Truthful Audio Feedback:**
   - Center pill displays `[ MIC ACTIVE · SDR ]` when microphone permission is granted and audio requested, or `[ SILENT RECORDING ]` when mic is denied or disabled. No fake stereo VU meters.
3. **Discovered Quality & Storage Headroom:**
   - Right pill displays verified CameraX SDR quality (`FHD`, `HD`, `SD`) and storage status (`STORAGE OK` or `LOW STORAGE`). No fake minute-remaining estimates.

### 2.2 Shutter & Control Deck
- **Stop Trigger (Center):** The outer `80dp` ring pulses gently in red; the inner core is a `32dp × 32dp` rounded square (`CamColors.RecordingRed`, corner radius `6dp`). Tapping immediately triggers finalization.
- **Pause / Resume Trigger (Right Wing):** A `44dp` circular button with pause bars (`||`) when recording or play triangle (`▶`) when paused. Tapping toggles `RecordingState.PAUSED` without closing the output file container.
- **Still Snapshot Trigger Removed:** In accordance with `CameraReducer` still-lockout rules, still capture during video recording is disabled.
- **Control Lockouts:** Mode switching, camera flip, and gallery review are visibly locked and disabled (`alpha = 0.35`) during recording.

### 2.3 Audio Permissions & Silent Recording Protocol
- If `RECORD_AUDIO` permission is not granted, Precision Cam does **not** crash or block video capture.
- Instead, the UI displays an amber notification pill: `[ Mic Permission Denied: Recording Silent Video ]`.
- An audio toggle icon in the top capsule displays `MUTE`, ensuring complete user awareness.

### 2.4 Resilient File Finalization State Machine
```mermaid
stateDiagram-v2
    IDLE --> STARTING : User taps Record
    STARTING --> RECORDING : MediaCodec surface active
    RECORDING --> PAUSED : User taps Pause
    PAUSED --> RECORDING : User taps Resume
    RECORDING --> FINALIZING : User taps Stop / Thermal / Storage Limit
    FINALIZING --> FINALIZED : MP4 moov atom written & closed
    FINALIZED --> IDLE : Media committed to MediaStore
    FINALIZING --> FAILED : Disk error / crash
    FAILED --> RECOVERY : Partial stream recovery via RetainedVideo
```

---

## 3. Portrait & Depth Isolation Experience

The Portrait experience is designed around verified OEM CameraX Bokeh extensions (`ExtensionMode.PORTRAIT`) or verified depth streams.

```
┌─────────────────────────────────────────────────────────────┐
│                 [ PORTRAIT · OEM BOKEH ]                    │
├─────────────────────────────────────────────────────────────┤
│                                                             │
│                         ┌──────┐                            │
│                         │ [👤] │                            │
│                         └──────┘                            │
│                   Subject Framing Guide                     │
│                                                             │
├─────────────────────────────────────────────────────────────┤
│                 BLUR STRENGTH VERNIER DIAL                  │
│             BLUR   ───●──────────   50%                     │
├─────────────────────────────────────────────────────────────┤
│         [ Gallery ]         (( SHUTTER ))         [ Flip ]  │
└─────────────────────────────────────────────────────────────┘
```

### 3.1 Subject Framing Guide
- As the user frames a subject, a subtle framing guide reticle assists with subject positioning.
- No unverified "Face Acquired" or "Depth Acquired" status is displayed unless real Camera2/OEM extension metadata is emitted.

### 3.2 Honest Blur Strength Vernier Control
Phone cameras have fixed physical apertures. To maintain total technical truth, the fake "$f/1.4 - f/16$" aperture dial is replaced with an honest **Blur Strength** control:
- Range: `0%` (sharp optical focal plane) to `100%` (maximum qualified bokeh separation).
- Default preset: `50%`.
- Numeric readout badge displays exact percentage with tactile micro-detents (`CLOCK_TICK`).

### 3.3 Honest Fallback for Unsupported Hardware (`QA-05`)
If the host device lacks an active OEM Bokeh extension (`Feature.PORTRAIT_EXTENSION`) and cannot compute a depth map:
- The blur strength slider is disabled with a subtle lock icon.
- An informative diagnostic message appears: `"Hardware Bokeh Unavailable on this sensor. Capturing standard optical focal plane."`
- The system never applies crude whole-image Gaussian blur.

---

## 4. Pro Photo & Pro Video Manual Vernier Experience

The Pro experience transforms the smartphone into a precision manual camera. Rather than clumsy vertical sliders that block the subject, Obsidian Optics 2.0 introduces the **Pro Vernier Ribbon**.

```
┌─────────────────────────────────────────────────────────────┐
│ [ HISTOGRAM ] ▇▅▃▂           [ ISO 100 ] [ 1/250s ] [ EV 0] │
├─────────────────────────────────────────────────────────────┤
│                                                             │
│                                                             │
│                  FOCUS PEAKING (CYAN EDGES)                 │
│                 ZEBRA STRIPES (HIGHLIGHT CLIPPING)          │
│                                                             │
│                                                             │
├─────────────────────────────────────────────────────────────┤
│   [ EV ]      [ SEC ]     [ (ISO) ]     [ AF ]      [ WB ]  │
├─────────────────────────────────────────────────────────────┤
│                 TACTILE HORIZONTAL VERNIER                  │
│       50    ·    [ 100 ]    ·    200    ·    400    ·   800 │
│                   │ Center Hairline │                       │
├─────────────────────────────────────────────────────────────┤
│         [ Gallery ]         (( SHUTTER ))         [ Reset ] │
└─────────────────────────────────────────────────────────────┘
```

### 4.1 Pro Parameter Selector Tabs
Located above the vernier ribbon, five illuminated chips allow rapid parameter selection:
1. **EV (Exposure Value):** $-3.0$ to $+3.0$ in $1/3$ stops.
2. **SEC (Shutter Speed):** Auto, $1/8000s$, $1/4000s$, $1/2000s$, $1/1000s$, $1/500s$, $1/250s$, $1/125s$, $1/60s$, $1/30s$, $1/15s$, $1/8s$, $1/4s$, $1/2s$, $1s$ up to $30s$.
3. **ISO (Sensitivity):** Auto, $50$, $100$, $200$, $400$, $800$, $1600$, $3200$, $6400$.
4. **AF (Manual Focus):** Auto, or continuous scale from Macro ($0.0$) to Infinity ($1.0$).
5. **WB (White Balance):** Auto, Daylight ($5500K$), Cloudy ($6500K$), Shade ($7500K$), Tungsten ($3200K$), Fluorescent ($4000K$), or Manual Kelvin Ribbon ($2000K – 10000K$).

### 4.2 Pro Telemetry & Assistive Overlays
- **Real-Time Luminance & RGB Histogram:** Renders a 60fps graph in the top corner showing tone distribution. Highlights clipping with a flashing amber indicator.
- **Focus Peaking Assist:** High-frequency, in-focus contrast edges are rendered with a bright cyan/green outline (`1.5dp` stroke) using a GPU Laplacian edge detection pass.
- **Zebra Clipping Stripes:** Overexposed areas (where luminance exceeds 95% IRE) are dynamically covered with moving 45-degree diagonal stripes to alert against blown highlights.

---

## 5. Document Scanning & Homography Experience

Document mode is designed for digitizing contracts, whiteboards, notes, and receipts into crisp, perspective-corrected PDF and JPEG files.

```
┌─────────────────────────────────────────────────────────────┐
│ ───                 DOCUMENT DETECTED                   ─── │
├─────────────────────────────────────────────────────────────┤
│                                                             │
│              ●───────────────────────────●                  │
│             ╱                             ╲                 │
│            ╱     PERSPECTIVE QUADRANGLE    ╲                │
│           ╱       (Active Green Wire)       ╲               │
│          ●───────────────────────────────────●              │
│                                                             │
├─────────────────────────────────────────────────────────────┤
│   [ Auto Snap: ON ]                        [ Torch: OFF ]   │
├─────────────────────────────────────────────────────────────┤
│         [ Cancel ]          (( SCAN ))         [ 3 Pages ]  │
└─────────────────────────────────────────────────────────────┘
```

### 5.1 Real-Time Boundary Quadrangle Tracking
- A lightweight edge-detection algorithm identifies the four corners of paper documents against background surfaces.
- Renders an animated polygon outline (`CamColors.Sage`, `2dp` stroke) with circular corner anchor points (`8dp`).
- **Auto-Capture Mode:** When the document is stable, well-lit, and un-tilted for $600ms$, the camera automatically takes the photo with a satisfying paper-rustle haptic.

### 5.2 Post-Capture Perspective Rectification Sheet
Immediately following capture, the user is presented with a full-screen review sheet:
1. **Four-Corner Magnification Loupe:** Dragging any corner anchor displays a circular $2.5\times$ magnified loupe above the photographer's finger, enabling pixel-perfect alignment with document corners.
2. **Document Processing Filters:**
   - *Natural Color:* Preserves original photographic tones.
   - *Enhanced Document:* Cleans background shadows, whitens paper, sharpens text.
   - *B&W Threshold:* High-contrast black-and-white photocopy effect, ideal for signatures and text.
3. **Multi-Page Sequencing & Export:**
   - Single tap on `"Add Page"` returns to the viewfinder to scan subsequent pages.
   - Tap `"Finish"` compiles all scanned pages into a standard **Scanned Image PDF** (or high-contrast JPEG sequence) stored in the public `Documents/Precision Cam/` directory. No unverified OCR text layer or PDF/A conformance is claimed.
