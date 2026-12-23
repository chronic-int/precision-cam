# Precision Cam — 13-Mode Detailed Experience Specification

**Document Status:** Approved Architecture & Specification — Canonical 13 Modes  
**Version:** 2.0 — 2026-10-21  
**Author:** Antigravity (Lead Product Designer & UX Architect)  
**Technical Alignment:** Codex (Android Camera Runtime Lead)  
**Target Milestone:** Precision Cam P2 Platform Architecture  
**Governing Contract:** `:core:contracts` (`v0.2`)  

---

## 1. Master Mode Directory & Engineering Blueprint

This specification details the end-to-end user experience, interactive controls, visual feedback, hardware prerequisites, and failure modes for all thirteen canonical capture modes in Precision Cam.

```
┌────────────────────────────────────────────────────────────────────────┐
│                        CANONICAL MODE DIRECTORY                        │
├───────────────────────────────────┬────────────────────────────────────┤
│ TIER 1: PRIMARY CAROUSEL          │ TIER 2: TACTICAL MODE LIBRARY      │
│  01. Photo (Everyday Anchor)      │  06. Pro Video (Cinema Manual)     │
│  02. Video (Motion & Audio)       │  07. Panorama (Wide Sweep)         │
│  03. Portrait (Optical Isolation) │  08. Time-lapse (Interval Motion)  │
│  04. Night (Low-Light Fusion)     │  09. Slow Motion (High-Speed Action│
│  05. Pro Photo (Manual Stills)    │  10. Macro (Close Focus Texture)   │
│                                   │  11. High Resolution (Max Detail)  │
│                                   │  12. RAW / DNG (Direct Sensor)     │
│                                   │  13. Document (Perspective Scan)   │
└───────────────────────────────────┴────────────────────────────────────┘
```

---

## Mode 01: Photo (`Everyday Natural Still Photography`)

### 1. User Goal & Entry/Exit
- **User Goal:** Capture dependable, high-fidelity, naturally exposed still photographs instantly with one hand in any lighting condition.
- **Entry Path:** Default landing mode on application launch (`Intent.ACTION_MAIN`, `MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA`). Center item in Tier 1 Carousel.
- **Exit Path:** Swipe carousel to adjacent mode (`Portrait`, `Video`, `Pro`), tap Gallery thumbnail, or background application.

### 2. Preview Design & Viewport
- **Aspect Framing:** Sensor-native 4:3 orientation in portrait hold is displayed as **3:4** (`width : height = 3 : 4`, `412 × 549 dp` on 412 × 915 screen; landscape hold is `4 : 3`). Symmetrical letterbox bars in `CamColors.Void` (`#040605`).
- **Overlays:** Zero static chrome inside the live image rectangle. Clean optical view.

### 3. Capture Controls & Shutter Deck
- **Primary Trigger:** Kinetic Shutter Trigger (Outer ring `80dp`, solid white inner core `66dp`). Press scales core to `0.88×`; release fires capture.
- **Left Wing:** Media Review Portal (`48dp` rounded thumbnail well). Displays last captured photo thumbnail or loading spinner during write.
- **Right Wing:** Optical Lens Switcher / Camera Flip (`48dp` circular button).

### 4. Secondary Controls & Telemetry
- **Top Instrument Capsule:** `[ Flash Auto ] · [ NATURAL · 8.0 MP ] · [ ⌄ Quick Settings ]`.
- **Viewfinder Reticle:** Tap anywhere creates an AF/AE bracket reticle (`64dp`) with vertical EV compensation scrub slider.
- **Lens Switcher Hub:** Centered above carousel: `( 1× WIDE )` optical base, with digital zoom presets clearly badged (`[ 2× CROP ]`). Multi-lens physical routes appear only when verified on hardware.

### 5. Visual Feedback & Lifecycle
```mermaid
stateDiagram-v2
    [*] --> PREVIEW_ACTIVE
    PREVIEW_ACTIVE --> EXPOSING : Shutter Clicked
    EXPOSING --> CAPTURE_FEEDBACK : 80ms Viewfinder Flash
    CAPTURE_FEEDBACK --> PROCESSING : Background Write / Retain
    PROCESSING --> PUBLISHED : MediaStore Entry Created
    PUBLISHED --> PREVIEW_ACTIVE
```
- **Shutter Flash:** An `80ms` subtle white wash (`40%` opacity) over the preview provides instantaneous tactile confirmation of optical exposure.
- **Thumbnail Animation:** Upon capture, a micro-thumbnail shrinks from the center of the viewfinder and flies into the lower-left review portal (`200ms`, `FastOutSlowInEasing`).

### 6. Error & Recovery Experience
- **Storage Full:** Shutter button displays subtle red border; Top Capsule displays `[ ⚠️ STORAGE FULL ]`. Tapping shutter opens Media Management Sheet.
- **Camera Disconnected:** Viewfinder freezes on last frame with amber banner: `"Camera hardware disconnected. Re-initializing sensor..."` with automatic retry button.

### 7. Hardware Prerequisites & Contracts
- **Mandatory:** `android.permission.CAMERA`, at least one accessible camera with verified `baselineStillSession(OutputFormat.JPEG, current)`.
- **Optional:** `Feature.FLASH`, `VerifiedControl<FocusCapability>`, `VerifiedControl<ZoomCapability>`.

---

## Mode 02: Video (`High-Definition Video Recording`)

### 1. User Goal & Entry/Exit
- **User Goal:** Record smooth, stable high-definition video with clean synchronized audio, zero dropped frames, and predictable storage management.
- **Entry Path:** Swipe right on carousel from `Photo` to `Video`.
- **Exit Path:** Swipe carousel away (blocked during active recording) or exit application.

### 2. Preview Design & Viewport
- **Aspect Framing:** Standard 16:9 video in portrait orientation is displayed as **9:16 portrait video** (`width : height = 9 : 16`, `412 × 732 dp`).
- **Overlays:** During recording, a subtle `1.5dp` pulsing red border surrounds the active viewfinder frame.

### 3. Capture Controls & Shutter Deck
- **Idle State:** Outer ring `80dp` white; Inner core solid `CamColors.RecordingRed` circle (`66dp`).
- **Recording State:** Inner core morphs into a `32dp × 32dp` rounded square (`CamColors.RecordingRed`). Outer ring pulses gently (0.5 Hz).
- **Secondary Trigger:** Dedicated Pause / Resume trigger (`40dp` button) appears on the right wing. No still snapshot button is rendered during recording, matching `CameraReducer` still-lockout rules.

### 4. Secondary Controls & Telemetry
- **Top Instrument Capsule (Idle):** `[ FHD · 30fps · H.264 ] · [ Audio ON ]`.
- **Recording HUD (Top Bar during Record):**
  - Left: Blinking red recording dot + Running timecode (`CamTelemetry.Large`: `REC 00:14`).
  - Center: Audio status pill: `[ MIC ACTIVE · SDR ]` or `[ SILENT RECORDING ]`.
  - Right: Quality & storage status: `[ FHD · STORAGE OK ]`.

### 5. Lifecycle & Finalization
```mermaid
stateDiagram-v2
    [*] --> IDLE
    IDLE --> STARTING : Shutter Pressed
    STARTING --> RECORDING : Encoder Surface Bound
    RECORDING --> PAUSED : Pause Tapped
    PAUSED --> RECORDING : Resume Tapped
    RECORDING --> FINALIZING : Stop Pressed
    FINALIZING --> FINALIZED : MP4 Container Muxed
    FINALIZED --> IDLE : Thumbnail Updated
```
- **Deterministic Finalization:** When Stop is pressed, the UI shows a graceful circular spinner on the stop button (`"Finalizing clip..."`). The camera does not allow starting a new recording until the MP4 moov atom is written and closed, preventing corrupt zero-byte videos.

### 6. Error & Recovery Experience
- **Audio Permission Denied:** Warning pill appears: `[ Silent Recording Only: Mic Permission Denied ]`. Recording is allowed with explicit video-only flag.
- **Thermal Critical:** If device temperature hits critical during recording, the encoder stops gracefully, finalizes the current file safely, and locks new recording with: `[ Cooldown Required: Device Hot ]`.

### 7. Hardware Prerequisites & Contracts
- **Mandatory:** Verified `VideoProfile` (`Preview + PRIVATE_ENCODER`, `RecordingSession`).
- **Audio:** `android.permission.RECORD_AUDIO` for sound; fallback to silent capture if denied.

---

## Mode 03: Portrait (`Optical Subject Isolation`)

### 1. User Goal & Entry/Exit
- **User Goal:** Create expressive portraits with natural, shallow depth-of-field separation and organic optical bokeh.
- **Entry Path:** Accessible via Tactical Mode Catalog (Planned P2.3).

### 2. Preview Design & Viewport
- **Aspect Framing:** Standard 3:4 portrait aspect ratio.
- **Framing Guide:** Subtle subject guide outline assisting with distance and composition without claiming unverified facial landmark locks.

### 3. Capture Controls & Secondary Telemetry
- **Shutter:** Standard white photo shutter.
- **Blur Strength Vernier Dial:** Positioned above the mode carousel: Horizontal control for simulated depth of field from `0%` (sharp background) to `100%` (maximum bokeh). Default anchor: `50%`. Replaces fake optical f-stop numbers.
- **Status Identity Pill:** Floating below top capsule: `[ PORTRAIT · OEM BOKEH ]`.
  - `"Move closer"` (Subject further than 3.0m).
  - `"Ready — Depth Acquired"` in `CamColors.Sage`.

### 4. Hardware Prerequisites & Honest Fallback
- **Prerequisites:** OEM CameraX Bokeh Extension (`ExtensionMode.PORTRAIT`) or verified depth stream (`YUV_420_888` + depth point cloud).
- **Honest Fallback (`QA-05`):** If the device hardware lacks physical depth sensing or OEM Bokeh extensions, the mode displays an amber diagnostic banner: `"Hardware Bokeh Unavailable: Capturing Natural Focus"`. No fake or low-quality Gaussian blur is applied.

---

## Mode 04: Night (`Low-Light Computational Fusion`)

### 1. User Goal & Entry/Exit
- **User Goal:** Capture clean, noise-free, blur-free photographs in dim environments without harsh flash.
- **Entry Path:** Swipe carousel to `NIGHT`.

### 2. Preview Design & Viewport
- **Aspect Framing:** Standard 4:3.
- **Dark Scene Optimization:** Preview brightness is computationally gained up on screen for framing assistance while preserving true exposure in capture.

### 3. Capture Controls & Exposure Countdown
- **Shutter Trigger:** Displays a small crescent moon icon inside the inner core.
- **Dynamic Capture Window:** When pressed, an outer circular progress ring fills smoothly over the computed exposure duration (`1.0s – 4.0s`).
- **Hold Still Guidance:** The center of the viewfinder displays a subtle gyroscopic horizon crosshair and the prompt: `"Hold device steady..."`.
- **Safe Cancellation:** Tapping the stop button mid-exposure safely cancels remaining burst frames and immediately develops a photo from the already captured frames.

### 4. Hardware Prerequisites & Contracts
- **Prerequisites:** Verified `ExtensionMode.NIGHT` (`Feature.NIGHT_EXTENSION`) or qualified multi-frame burst recipe in `PhotoPolicy`.

---

## Mode 05: Pro Photo (`Manual Still Camera`)

### 1. User Goal & Entry/Exit
- **User Goal:** Complete creative control over photographic variables: shutter speed, sensor sensitivity (ISO), manual focus distance, exposure compensation, and white balance.
- **Entry Path:** Select `PRO` on the carousel.

### 2. Preview Design & Pro Overlays
- **Aspect Framing:** Standard 4:3.
- **Live Luminance Histogram:** Small semi-transparent histogram (`90dp × 40dp`) anchored in the top-right viewfinder corner with RGB clipping indicators.
- **Focus Peaking:** In manual focus mode, in-focus high-contrast edges are highlighted in bright neon green/cyan.
- **Zebra Stripes:** Over-exposed highlight regions (> 95% IRE) display animated diagonal zebra stripes.

### 3. Vernier Parameter Selector Ribbon
Above the carousel sits the Pro Parameter Selector with 5 switchable dials:
1. **EXP (EV):** $-3.0$ to $+3.0$ in $1/3$ EV steps.
2. **SEC (Shutter Speed):** Auto, `1/8000s` down to `30s`.
3. **ISO:** Auto, `50`, `100`, `200`, `400`, `800`, `1600`, `3200`, `6400`.
4. **AF (Focus):** Auto AF-C, AF-S, down to Manual Vernier (`Macro 0.0` to `Infinity 1.0`).
5. **WB (White Balance):** Auto AWB, Daylight (5500K), Cloudy (6500K), Shade (7500K), Tungsten (3200K), Fluorescent (4000K), or Custom Kelvin Vernier (`2000K – 10000K`).

---

## Mode 06: Pro Video (`Cinema Manual Capture`)

### 1. User Goal & Overview
- **User Goal:** Precision manual videography with locked shutter angle (180° rule), manual audio gain, and false color exposure evaluation.
- **Entry Path:** Accessible via Tactical Mode Library ("More").

### 2. Key Controls & Features
- **180° Shutter Angle Calculator:** Automatically pairs shutter speed to double the framerate (`1/48s` for 24fps; `1/60s` for 30fps).
- **Pro Audio Hub:** Visual stereo VU meters with peak hold indicators and manual microphone input gain slider (`-12 dB` to `+12 dB`).
- **Format Toggle:** Quick toggle between 1080p, 4K (if verified), and framerates (24fps, 25fps, 30fps, 60fps).

---

## Mode 07: Panorama (`Assisted Gyro Panoramic Sweep`)

### 1. User Goal & Sweep Guidance
- **User Goal:** Capture ultra-wide horizontal or vertical landscapes by panning the device smoothly across an arc.
- **Preview UI:** Viewfinder displays a central alignment track with an animated guide arrow and horizon level.
- **Capture Process:** Press shutter and pan smoothly. Gyroscopic sensors register frame overlap. If panning too quickly, the UI warns: `"Slow down"`.
- **Live Seam Preview:** A thumbnail ribbon builds progressively at the bottom of the screen as new sectors are stitched.

---

## Mode 08: Time-lapse (`Interval Motion Acceleration`)

### 1. User Goal & Controls
- **User Goal:** Record prolonged events (sunsets, cloud movement, city traffic) and compress them into high-speed video clips.
- **Configurable Speed Factors:**
  - `10×` (Athletics / walking).
  - `30×` (Moving traffic / crowds).
  - `60×` (Sunsets / shifting shadows).
  - `120×` (Stars / blooming flowers).
- **Session Duration Calculator:** Interactive indicator displays: `"Recording 10 min = 20 sec video clip"`.

---

## Mode 09: Slow Motion (`High-Frame-Rate Action Analysis`)

### 1. User Goal & Prerequisite Gating
- **User Goal:** Capture fast-moving subjects (sports, water splashes, flight) at high frame rates for butter-smooth playback.
- **Framerate Selection:** `120 fps` (4× slow) or `240 fps` (8× slow).
- **Hardware Gating (`QA-05`):** Strictly checks Camera2 `REQUEST_AVAILABLE_CAPABILITIES_CONSTRAINED_HIGH_SPEED_VIDEO`. If unverified on the active sensor, mode is visibly disabled with diagnostic explanation.

---

## Mode 10: Macro (`Extreme Close-Focus Optics`)

### 1. User Goal & Mechanics
- **User Goal:** Capture microscopic detail of insects, plant structures, jewelry, and textiles.
- **Optical Route:** Automatically binds to dedicated optical macro lens if present, or sets variable focus lens to maximum diopter (`minimumFocusDistanceDiopters`).
- **Focus Assist:** Auto-magnifies the center 2× crop in the viewfinder while adjusting focus to verify crisp sharpness.

---

## Mode 11: High Resolution (`Full Sensor Unbinned Detail`)

### 1. User Goal & Sensor Truth
- **User Goal:** Capture the absolute maximum physical resolution of the sensor (e.g. 48MP, 50MP, 108MP) by bypassing pixel binning.
- **Hardware Truth:** Operates only when `SensorMode.MAXIMUM_RESOLUTION` is verified.
- **Processing Disclosure:** Displays a brief processing notice: `[ Processing High-Res Bayer Matrix... ]` (typically 1.5s–3.0s depending on ISP memory).

---

## Mode 12: RAW / DNG (`Unprocessed Sensor Data`)

### 1. User Goal & Adobe DNG Storage
- **User Goal:** Record pristine, uncompressed 10-bit or 12-bit linear Bayer sensor data into industry-standard Adobe DNG format for non-destructive color grading in Lightroom/Photoshop.
- **Capture Path:** Direct `RAW_SENSOR` buffer capture paired with verified `TotalCaptureResult` metadata.
- **Viewfinder Indicator:** Top capsule displays `[ DNG RAW · 12-BIT ]`.

---

## Mode 13: Document (`Precision Boundary Quad Scan`)

### 1. User Goal & Homography Rectification
- **User Goal:** Digitize documents, contracts, receipts, and whiteboards with automatic perspective flattening and contrast enhancement.
- **Live Boundary Quad:** Real-time corner detection algorithm draws an animated green bounding polygon around detected paper edges.
- **Post-Capture Review Sheet:**
  - Manual Corner Adjustment: 4 corner handles with magnifying loupes for millimeter-accurate positioning.
  - Filter Selection: `Color Document`, `Grayscale`, `B&W High-Contrast Threshold`.
  - Multi-Page Flow: Tap `"Add Page"` or `"Finish & Save PDF"` (compiles standard scanned image PDF; no unverified OCR or PDF/A claimed).
