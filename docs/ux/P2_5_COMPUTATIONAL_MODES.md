# Precision Cam — P2.5 Computational Photography Modes Specification

**Document Version:** 2.5.0  
**Status:** AUTHORITATIVE DESIGN & ARCHITECTURE SPECIFICATION  
**Lead Design Authority:** Antigravity (Product Design & UX Architecture)  
**Engineering Authority:** Codex (Android Compose & Camera Runtime)  
**Working Branch:** `p1/antigravity-camera-ux`  
**Design Reference HEAD:** `b43054bb936966aa5ab90f56b7e538d8f1a0a914`

---

## 1. Executive Summary & Computational Philosophy

In consumer camera applications, advanced modes often rely entirely on proprietary OEM vendor extensions (such as CameraX `BOKEH`, `NIGHT`, or `HDR`). On devices where the manufacturer omitted these libraries (such as the Infinix X6840), conventional apps either disable the mode entirely or deceptively simulate the effect using generic image filters.

**Precision Cam rejects both approaches.**

As established in **Correction 1** of [P2_5_OBSIDIAN_OPTICS_2_2.md](P2_5_OBSIDIAN_OPTICS_2_2.md), an unsupported vendor extension does **not** mean the camera sensor is incapable. It simply means the proprietary vendor shortcut is absent. 

This specification establishes the user experience architecture for Precision Cam's **independent, software-driven computational photography pipelines**:
1. **Computational Portrait Mode** (Neural segmentation + progressive depth falloff).
2. **Computational Night Mode** (Multi-frame burst acquisition + gyro-stabilized alignment + stacking).
3. **Computational HDR Mode** (Exposure-bracketed fusion + deghosting).
4. **Computational Document Mode** (Quad corner detection + perspective rectification + enhancement).

---

## 2. Computational Portrait Mode

```
       ┌─────────────────────────────────────────────────────────────┐
       │                LIVE VIEWFINDER STAGE (3:4)                  │
       │                                                             │
       │            [ Subject Detected: Person · 94% ]               │
       │                                                             │
       │                 ( Neural Depth Guide )                      │
       │                                                             │
       └─────────────────────────────────────────────────────────────┘
                                      │
                                      ▼
       ┌─────────────────────────────────────────────────────────────┐
       │            HONEST BLUR STRENGTH VERNIER SLIDER              │
       │   BLUR: < 0% ─── 25% ─── [ 50% ] ─── 75% ─── 100% >        │
       └─────────────────────────────────────────────────────────────┘
                                      │
                                      ▼
       ┌─────────────────────────────────────────────────────────────┐
       │            OPTIONS: [ Save Original Unblurred ]             │
       └─────────────────────────────────────────────────────────────┘
```

### 2.1 Subject Identification & Depth Segmentation
* **Machine Learning Model:** Operates via an on-device neural inference model (e.g. MediaPipe Selfie Segmentation or MobileNetV3) running on an isolated CPU/GPU background thread.
* **Segmentation Confidence Indicator:**
  * When a primary human or animal subject is isolated with $\ge 85\%$ confidence, a subtle green pill illuminates at the top of the viewfinder: `PORTRAIT · SUBJECT ACQUIRED (92%)`.
  * If confidence drops below 60% (e.g. subject too far, low contrast, crowded background), the pill updates honestly: `PORTRAIT · MOVE CLOSER TO SUBJECT`.

### 2.2 Realistic Optical Falloff vs. Fake Apertures
* **Strict Terminology Rule:** Software background blur must **never** be labeled with physical optical $f$-stop numbers ($f/1.4 - f/16$). The lens on mobile cameras has a fixed physical aperture.
* **Control Geometry:** An honest **Blur Strength (0% to 100%)** vernier slider, defaulting to `50%`.
* **Realistic Depth Falloff:** Rather than applying a flat Gaussian blur to the background, the computational engine calculates a gradient distance map:
  * Foreground subject: Sharp (0% blur).
  * Near background: Soft initial defocus (20–40% blur).
  * Distant background: Deep progressive bokeh (100% blur).
* **Fine Structure & Edge Refinement:** The segmentation mask is refined using an edge-aware guided filter to preserve fine hair strands, transparent glasses, and complex boundaries without plastic cut-out halos.

### 2.3 Failure Handling & Original Preservation
* **Segmentation Failure:** If the neural model fails to isolate the subject at capture time, the application does not crash or emit an artificial blotch. It gracefully saves the clean, sharp **Natural JPEG** and notifies the user:
  `"Portrait depth could not be isolated. Original sharp photo saved."`
* **Dual-Buffer Preservation:** An option in Quick Settings (`Keep unblurred original`) ensures that both the bokeh-rendered portrait and the unblurred sensor original are retained in private storage or exported to the Gallery.

---

## 3. Computational Night Mode

```
       ┌─────────────────────────────────────────────────────────────┐
       │                LIVE VIEWFINDER STAGE (3:4)                  │
       │                                                             │
       │                  HOLD STEADY · CAPTURING                    │
       │                 [ ● ] Level Horizon Pip                     │
       │                                                             │
       │              ( Radial Progress: Frame 4 of 8 )              │
       │                                                             │
       └─────────────────────────────────────────────────────────────┘
                                      │
                                      ▼
       ┌─────────────────────────────────────────────────────────────┐
       │                  DYNAMIC TIME ESTIMATE                      │
       │           Estimated capture: ~2.4s (Low Light)              │
       └─────────────────────────────────────────────────────────────┘
```

### 3.1 Low-Light Capture Planning & Dynamic Exposure
* **Zero Hardcoded Exposure Promises:** Night mode does **not** promise a fixed 5-second capture on every phone. Exposure duration is dynamically calculated from scene luminance:
  $$\text{Target Duration} = f(\text{Sensor Lux}, \text{Max Clean ISO}, \text{OIS Capability})$$
  * Moderate dusk: ~1.2s (4 burst frames).
  * Deep night / Indoor low-light: ~2.8s (8 burst frames).
  * Extreme low-light (< 1 lux): Up to 4.5s (12 burst frames).

### 3.2 Multi-Frame Acquisition & Gyro Stabilization
* **Burst Acquisition:** Rather than holding the physical shutter open for multiple seconds (which causes motion blur from hand tremor), the engine captures a rapid burst of short, underexposed frames.
* **Gyro-Assisted Motion Guide:**
  * During acquisition, an artificial horizon crosshair and motion dot appear on screen.
  * If device hand tremor exceeds $1.5^\circ/\text{s}$, the crosshair turns amber with the warning: `HOLD STEADY`.
* **Progressive Visual Countdown:**
  * A circular radial progress ring sweeps clockwise around the shutter button, displaying exact frame completion (`Frame 5 / 8`).

### 3.3 Frame Alignment, Stacking & Deghosting
* **Homography Registration:** Frames are aligned using affine corner feature matching to cancel hand movement between exposures.
* **Temporal Deghosting:** If a moving object (e.g. passing pedestrian, moving car) appears in only a subset of frames, those pixels are rejected from the stacking accumulator to prevent ghosting artifacts.
* **Noise Reduction Fusion:** Aligned frames are averaged using a weighted spatial filter:
  $$\text{SNR Gain} \approx \sqrt{N} \quad (\text{where } N = \text{number of clean stacked frames})$$

### 3.4 Failure Recovery & Original Preservation
* **Abrupt Motion Abort:** If the device experiences violent motion (e.g. user drops phone or turns abruptly), multi-frame fusion automatically terminates.
* **Graceful Single-Frame Fallback:** The application saves the sharpest single frame captured before the motion event, notifying the user:
  `"Capture interrupted by movement. Best single exposure saved."`

---

## 4. Computational HDR Mode (High Dynamic Range)

### 4.1 Truthful Availability Gate
> [!IMPORTANT]
> HDR mode is **only** marked available when an active, qualified capture and fusion pipeline exists. It is never offered as a decorative label over standard single-frame capture.

### 4.2 Exposure Bracketing Strategy
* When triggered, the engine executes a rapid 3-exposure bracket:
  1. **Underexposed Frame ($-\text{EV}$):** Fast shutter speed to capture highlight detail in sky and light sources without sensor saturation.
  2. **Neutral Base Frame ($0\text{ EV}$):** Balanced exposure capturing midtones.
  3. **Overexposed Frame ($+\text{EV}$):** Slower shutter speed / higher gain to extract deep shadow detail without noise.

### 4.3 Fusion Tone Mapping & Ghosting Mitigation
* **Luminance Merging:** Frames are blended using an exposure-fusion algorithm that samples the best-exposed pixels across the bracket.
* **Scene Motion Fallback:** If high-speed scene motion (e.g. running child, waving foliage) prevents accurate alignment between the 3 brackets, the engine drops the $-\text{EV}$ and $+\text{EV}$ frames and returns the neutral $0\text{ EV}$ frame, ensuring zero motion ghosting.

---

## 5. Computational Document Mode

```
       ┌─────────────────────────────────────────────────────────────┐
       │                DOCUMENT SCANNER VIEWFINDER                  │
       │                                                             │
       │       ( Quad Corner Detection Overlay: 4 Green Pips )       │
       │       ┌──────────────────────────────────────────────┐      │
       │       │ ◉                                          ◉ │      │
       │       │                                              │      │
       │       │ ◉                                          ◉ │      │
       │       └──────────────────────────────────────────────┘      │
       │                                                             │
       └─────────────────────────────────────────────────────────────┘
                                      │
                                      ▼
       ┌─────────────────────────────────────────────────────────────┐
       │              INTERACTIVE CROP & CORNER ADJUST               │
       │    [ Enhance: Color ]    [ B&W Text ]    [ Clean Photo ]    │
       └─────────────────────────────────────────────────────────────┘
                                      │
                                      ▼
       ┌─────────────────────────────────────────────────────────────┐
       │               EXPORT: [ Multi-Page PDF ]  [ JPEG ]          │
       └─────────────────────────────────────────────────────────────┘
```

### 5.1 Realtime Corner Detection & Quad Framing
* **Canny Edge & Contour Extraction:** When pointed at a document, book, or receipt on a contrasting surface, the pipeline identifies the four corners of the primary rectangular contour.
* **Viewfinder Guidance:** Green corner target brackets track the document in real time. When the rectangle is stable for $> 400\text{ms}$, the reticle locks and illuminates: `DOCUMENT DETECTED · TAP SHUTTER`.

### 5.2 Perspective Rectification & Homography Unwarping
* **Perspective Transform:** Following capture, the 4 detected corners are mapped to a standardized rectangular coordinate space via a planar homography matrix:
  $$\begin{bmatrix} x' \\ y' \\ 1 \end{bmatrix} = \mathbf{H} \begin{bmatrix} x \\ y \\ 1 \end{bmatrix}$$
* **Interactive Corner Fine-Tuning:** The user is presented with a full-screen review dialog featuring draggable magnifying loupe handles at each corner to adjust crop boundaries manually.

### 5.3 Enhancement Modes & PDF Export
* **Enhancement Presets:**
  * **`Color Document`**: Boosts contrast, cleans paper yellowing, and sharpens text characters.
  * **`B&W High Contrast`**: Adaptive Otsu binarization converting text to crisp black ink on pure white paper.
  * **`Neutral Photo`**: Rectifies perspective while preserving photographic color and gradients.
* **Export Formats:**
  * **High-Resolution JPEG**: Single rectified image.
  * **Multi-Page PDF**: Appends scanned pages into a standard PDF document container.
* **Explicit OCR Truthfulness:** Document mode is an **optical image scanner**. Text extraction (OCR) is a separate, future machine-learning module and is **never** implicitly promised in this mode.
