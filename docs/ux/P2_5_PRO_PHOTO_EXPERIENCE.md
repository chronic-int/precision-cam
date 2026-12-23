# Precision Cam — P2.5 Pro Photo Experience Specification

**Document Version:** 2.5.0  
**Status:** AUTHORITATIVE DESIGN & ARCHITECTURE SPECIFICATION (FUTURE-FACING ROUTE)  
**Lead Design Authority:** Antigravity (Product Design & UX Architecture)  
**Engineering Authority:** Codex (Android Compose & Camera Runtime)  
**Working Branch:** `p1/antigravity-camera-ux`  
**Governing Contracts:** `:core:contracts` (`AdvancedCameraCapabilities.kt`, `CameraState.kt`, `Controls.kt`)  
**Design Reference HEAD:** `b43054bb936966aa5ab90f56b7e538d8f1a0a914`

---

## 1. Executive Summary & Philosophy

**Pro Photo Mode** transforms Precision Cam into a precision manual photographic tool. It is engineered for photographers who demand granular manual exposure, manual focus calibration, RAW sensor stream capture, and optical exposure analysis.

> [!IMPORTANT]
> **Strict Truthfulness Constraint:** Pro Photo Mode is an **architectural specification for future implementation**. It must **never** be exposed in executable builds as active until Codex implements verified Camera2 manual sensor pipelines. The current application must never disguise ordinary JPEG capture under the Pro Photo name.

```
       ┌─────────────────────────────────────────────────────────────┐
       │ TOP CAPSULE: [ RAW + JPG ]  [ HISTOGRAM MINI ]  [ WB 5200K ] │
       └─────────────────────────────────────────────────────────────┘
                                      │
                                      ▼
       ┌─────────────────────────────────────────────────────────────┐
       │               VIEWFINDER INSTRUMENT OVERLAYS                │
       │   • Focus Peaking Highlights (Green High-Pass Edges)        │
       │   • Zebra Overexposure Stripes (> 95% IRE Clipping)         │
       │   • Realtime Monochrome Luminance Histogram                 │
       └─────────────────────────────────────────────────────────────┘
                                      │
                                      ▼
       ┌─────────────────────────────────────────────────────────────┐
       │                 MANUAL PARAMETER SELECTOR                   │
       │     [ EV ]     [ ISO ]     [ SHUTTER ]     [ WB ]    [ MF ] │
       └─────────────────────────────────────────────────────────────┘
                                      │
                                      ▼
       ┌─────────────────────────────────────────────────────────────┐
       │               EXPANDED HORIZONTAL VERNIER                   │
       │    < ··· 1/125s ··· [ 1/250s ] ··· 1/500s ··· >   [ AUTO ]  │
       └─────────────────────────────────────────────────────────────┘
                                      │
                                      ▼
       ┌─────────────────────────────────────────────────────────────┐
       │                   PRIMARY SHUTTER DECK                      │
       │     [ Media Slot ]        [ Shutter 80dp ]     [ Switch ]   │
       └─────────────────────────────────────────────────────────────┘
```

---

## 2. Hardware Capability-Driven Parameter Engine

Pro Photo mode rejects hardcoded, universal slider ranges. All controls are dynamically bound to the active sensor's `ProfessionalCameraInventory` and validated against `ProControlPolicy.blockers()`.

### 2.1 The 6 Operational Parameter States

Every manual control in Pro Photo mode must dynamically resolve into one of six verified states:

| Parameter State | UI Appearance | Sensor Status | Interaction / Action |
|:---|:---|:---|:---|
| **1. Supported & Applied** | Gold border, bold white value (`ISO 400`). | Verified applied by Camera2 in `CaptureResult`. | Drag vernier to adjust; tap `AUTO` to release. |
| **2. Supported / Unverified** | Gold border, pulsing indicator. | Accepted by `ProControlPolicy`, awaiting `CaptureResult`. | Interaction allowed; shows pending feedback. |
| **3. Unavailable** | Muted surface, padlock icon (`ISO LOCKED`). | Key missing from `characteristics.availableCaptureRequestKeys`. | Non-interactive. Tapping explains sensor absence. |
| **4. Temporarily Blocked** | Amber border, dimmed text (`BUSY`). | Blocked by thermal escalation or capture in-flight. | Non-interactive. Displays lockout reason. |
| **5. Restoring Auto** | Green flash pip, transitions to `AUTO`. | `CONTROL_AE_MODE` re-engaged to `ON`. | Tapping chip re-opens manual vernier dial. |
| **6. Application Failure** | Amber warning dot, resets to `AUTO`. | Hardware timed out or rejected proposal (`CONTROL_FAILED`). | Emits warning notice; restores safe AE/AF. |

---

### 2.2 Manual Exposure Parameters

#### ISO Control (Sensor Sensitivity)
* **Hardware Binding:** `inventory.manualExposure.minIso .. inventory.manualExposure.maxIso`.
* **Vernier Step Scaling:** Standard 1/3 EV stops (`100`, `125`, `160`, `200`, `250`, `320`, `400`, `500`, `640`, `800`, `1000`, `1250`, `1600`, `3200`, etc.).
* **Auto Mode:** Tapping the `AUTO` button on the vernier dial relinquishes manual sensitivity to camera auto-exposure.

#### Shutter Speed (Exposure Time)
* **Hardware Binding:** `inventory.manualExposure.minExposureNanos .. inventory.manualExposure.maxExposureNanos`.
* **Human-Readable Formatting:**
  * $< 1\text{s}$: Fractional notation (`1/8000s`, `1/4000s`, `1/2000s`, `1/1000s`, `1/500s`, `1/250s`, `1/125s`, `1/60s`, `1/30s`, `1/15s`, `1/8s`, `1/4s`, `1/2s`).
  * $\ge 1\text{s}$: Decimal seconds with quote (`1.0"`, `2.0"`, `4.0"`, `8.0"`, `15"`).
* **Frame Duration Validation:** In accordance with `ProControlPolicy.blockers()`, the selected exposure time must never exceed `inventory.maximumFrameDurationNanos`.

#### Manual Focus (Focal Distance)
* **Hardware Binding:** `inventory.maximumFocusDiopters` and `inventory.focusCalibration`.
* **Calibration Truthfulness:**
  * `CALIBRATED`: Reports estimated distance in meters: $d = 1 / \text{diopters}$ (e.g. `0.25m`, `0.5m`, `1.0m`, `2.0m`, `∞`).
  * `APPROXIMATE` / `UNKNOWN`: Displays normalized vernier (`0.0` [Infinity] to `1.0` [Macro]) without claiming calibrated distance.
* **Auto Focus Restoration:** Tapping `AF` chip switches back to continuous auto-focus (`CONTROL_AF_MODE_CONTINUOUS_PICTURE`).

#### White Balance (Color Temperature & Presets)
* **Continuous Kelvin Tuning:** Available if `characteristics` supports continuous color temperature: Range $2500\text{K} - 8000\text{K}$ in 100K increments.
* **Discrete Hardware Presets:** Bound to `inventory.whiteBalancePresets`:
  * `DAYLIGHT` (5500K)
  * `CLOUDY_DAYLIGHT` (6500K)
  * `INCANDESCENT` (3200K)
  * `FLUORESCENT` (4000K)
  * `AUTO` (`CONTROL_AWB_MODE_AUTO`)

#### Exposure Compensation (EV)
* **Hardware Binding:** `controls.exposureCompensation.minIndex .. controls.exposureCompensation.maxIndex`.
* **Step Size:** Formatted in fractional stops: e.g. `-2.0`, `-1.7`, `-1.3`, `0.0`, `+0.3`, `+0.7`, `+1.0`, etc.

---

## 3. Analysis Instruments & Computational Overlays

> [!CAUTION]
> **Implementation Dependency Warning:** Realtime Histogram, Zebra stripes, and Focus Peaking are **computational image analysis features**, NOT currently implemented live measurements. Until the required runtime pipeline is implemented by Codex, these instruments must display: `"PREVIEW INSTRUMENT PLANNED · AWAITING ANALYSIS PIPELINE"`. The UI must never display simulated, static, or fake curves.

### 3.1 Realtime Luminance Histogram
* **Placement:** Bottom-left of active viewfinder stage (80 × 40 dp).
* **Visual Display:** 64-bin monochromatic area chart representing 0–255 luma values.
* **Runtime Dependency for Codex:** Requires a background `ImageAnalysis.Analyzer` or OpenGL fragment shader sampling the preview YUV buffer at 10–15 fps, computing a 64-bin luminance array:
  $$Y = 0.299R + 0.587G + 0.114B$$
* **Zero UI Thread Contention:** Bin computation must run entirely off the main thread; values delivered as an immutable `FloatArray(64)` via state flow.

### 3.2 Zebra Exposure Guidance (Clipping Mask)
* **Function:** Identifies overexposed highlights at risk of irreversible sensor clipping.
* **Visual Display:** Alternating 45° diagonal striped pattern across viewfinder pixels where luminance exceeds 95% IRE ($\text{Luma} \ge 242$).
* **Runtime Dependency for Codex:** Requires an active OpenGL ES 3.0 fragment shader pass on the viewfinder `SurfaceView` / `TextureView`.

### 3.3 Focus Peaking (Edge Detection)
* **Function:** Highlights sharp, in-focus subject edges during manual focus adjustment.
* **Visual Display:** High-contrast `CamColors.Sage` (green) micro-outlines (1px) outlining high-frequency spatial gradients.
* **Runtime Dependency for Codex:** Requires a spatial Laplacian or Sobel convolution filter applied to the downsampled preview stream or GPU shader.

---

## 4. Adaptive Ergonomics & Viewport Layouts

### 4.1 Compact vs. Expanded Layouts

```
COMPACT (Resting / Viewfinder Dominant):
┌──────────────────────────────────────────────────────────────────┐
│              SACRED VIEWFINDER (UNOBSTRUCTED)                    │
├──────────────────────────────────────────────────────────────────┤
│ [ EV: 0.0 ]   [ ISO: 400 ]   [ S: 1/250s ]   [ WB: 5200K ]  [ MF ]│
├──────────────────────────────────────────────────────────────────┤
│                       PRIMARY SHUTTER DECK                       │
└──────────────────────────────────────────────────────────────────┘

EXPANDED (Parameter Vernier Active):
┌──────────────────────────────────────────────────────────────────┐
│              SACRED VIEWFINDER (REDUCED HEIGHT)                  │
├──────────────────────────────────────────────────────────────────┤
│ [ EV: 0.0 ]   [ ISO: 400 ]*  [ S: 1/250s ]   [ WB: 5200K ]  [ MF ]│
├──────────────────────────────────────────────────────────────────┤
│  < ··· 200 ··· [ 400 ] ··· 800 ··· 1600 ··· >          [ AUTO ]   │
├──────────────────────────────────────────────────────────────────┤
│                       PRIMARY SHUTTER DECK                       │
└──────────────────────────────────────────────────────────────────┘
```

1. **Resting State (Thumb Arc Bar)**:
   * A single horizontal strip of 5 parameter chips rendered in `CamColors.Glass` directly above the Shutter Deck.
   * Viewfinder remains 100% visible and uncompressed.
2. **Active Vernier State (Single-Tap Expansion)**:
   * Tapping any chip (e.g. `ISO`) slides open an expanded horizontal rotary dial with tactile tick marks.
   * Sliding the dial adjusts the proposed value with `CLOCK_TICK` haptic feedback.
   * An explicit `AUTO` button on the far right allows instantaneous restoration of auto exposure/focus for that individual parameter.
   * Tapping anywhere in the viewfinder or tapping the active chip again collapses the vernier back to resting state.

---

## 5. RAW / DNG Format Architecture

### 5.1 Format Modes
* **`JPEG`**: Standard processed 8-bit Natural JPEG image.
* **`RAW (DNG)`**: Pure uncompressed 16-bit linear sensor Bayer data packaged in Adobe DNG format via Android `DngCreator`.
* **`RAW + JPEG`**: Dual-stream capture: simultaneous full-resolution DNG output and natural processed JPEG preview.

### 5.2 Capability Gating
* Format toggle is **only** enabled if:
  `inventory.rawAdvertised == true && inventory.rawSizes.isNotEmpty()`
* If the camera sensor does not advertise `RAW_SENSOR` support (such as many front-facing selfie cameras), the RAW toggle displays:
  `"RAW Sensor Format Unsupported on this Camera"`.
* Dual-stream capture requires separate buffer allocation checks in `WorkloadBudget` to prevent out-of-memory crashes on memory-constrained devices.
