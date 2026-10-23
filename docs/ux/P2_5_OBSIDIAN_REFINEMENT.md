# Precision Cam — P2.5 Obsidian Optics Refinement & Adaptive Architecture

**Document Version:** 2.5.0  
**Status:** AUTHORITATIVE DESIGN & ARCHITECTURE SPECIFICATION  
**Lead Design Authority:** Antigravity (Product Design & UX Architecture)  
**Engineering Authority:** Codex (Android Compose & Camera Runtime)  
**Working Branch:** `p1/antigravity-camera-ux`  
**Governing Contracts:** `:core:contracts` (`CameraState.kt`, `AdvancedCameraCapabilities.kt`, `VideoQualityPolicy.kt`, `WorkloadBudget.kt`)  
**Design Reference HEAD:** `f23649c1df9b6fc54f9ed6a07a46ad5239ce8b21`

---

## 1. Executive Critique of Existing Obsidian Optics Implementation

An objective architectural critique of the checked-in Compose implementation (`app/src/main/kotlin/com/precisioncam/app/ui/` at `44a1fb0`) highlights several significant triumphs alongside concrete ergonomic opportunities:

### 1.1 Confirmed Architectural Triumphs
* **Dominant Viewfinder Framing:** `CameraViewfinder` strictly enforces `FIT_CENTER` aspect ratio scaling, completely eliminating non-uniform sensor image stretching.
* **Decoupled Media & Recovery Architecture:** Codex's implementation of `VideoGallery.kt` and `VideoThumbnail.kt` successfully decoupled the published media thumbnail from the private retained media recovery action, resolving the data-loss risk identified in P2.4.
* **Truthful Status Copywriting:** Integration of `p25_strings.xml` removed misleading `"Session required"` labels and enforced honest `oem_absent_planned` messaging.

### 1.2 Identified Ergonomic Opportunities for Refinement
1. **Focus Reticle & EV Vernier Collision:** Tapping to focus near the bottom of the viewfinder currently spawns the reticle, while opening the exposure compensation slider spawns a bottom sheet or floating slider that collides with the Mode Carousel.
   * *Refinement:* Co-locate the EV adjustment slider directly alongside the active focus reticle as an integrated vertical vernier handle.
2. **Left-Handed Thumb Reach:** On large devices (> 6.5 inches), one-handed operation favors the right hand by default.
   * *Refinement:* Introduce a non-intrusive Handedness Preference in Quick Settings that swaps the positions of the Gallery preview and Camera Switcher, ensuring the most frequent secondary action is within thumb sweep.
3. **Capsule Information Density:** At 200% font scale, displaying multiple telemetry parameters simultaneously can crowd the top bar.
   * *Refinement:* Enforce strict priority tiering: under extreme font scaling, display only active mode and sensor resolution, suppressing redundant tokens.

---

## 2. Refined Component Ergonomics & Spatial Geometries

```
       ┌─────────────────────────────────────────────────────────────┐
       │                   TOP INSTRUMENT CAPSULE                    │
       │    [ Flash / Lab Pill ]  [ NATURAL · 8.0 MP ]  [ QuickGear ] │
       └─────────────────────────────────────────────────────────────┘
                                      │
                                      ▼
       ┌─────────────────────────────────────────────────────────────┐
       │                  SACRED VIEWFINDER STAGE                    │
       │                                                             │
       │                      ┌───────────────┐ [ +0.7 ]             │
       │                      │   [  ●  ]     │   │                  │
       │                      │ Focus Reticle │   ▲ EV Vernier       │
       │                      └───────────────┘   ▼ (Integrated)     │
       │                                                             │
       └─────────────────────────────────────────────────────────────┘
                                      │
                                      ▼
       ┌─────────────────────────────────────────────────────────────┐
       │                 VERNIER CONTROL CAPSULE                     │
       │          [ 1.0× WIDE ]       [ 2.0× CROP ]                  │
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

### 2.1 Coexistent Focus Reticle with Integrated Vertical EV Vernier
To eliminate layout clutter and prevent secondary controls from obscuring the shutter deck, exposure compensation is integrated directly into the tap-to-focus reticle:
* **Tap-to-Focus Reticle (64 × 64 dp):** Tapping anywhere in the preview positions the bracketed reticle and triggers Camera2 AF/AE metering.
* **Vertical EV Slider (Right of Reticle, 16 × 96 dp):**
  * Spawns an unobtrusive vertical track adjacent to the reticle.
  * Dragging vertically adjusts EV smoothly from `minIndex` to `maxIndex` with real-time numeric badge (`+0.7 EV`, `0.0 EV`, `-1.3 EV`).
  * Emits subtle `CLOCK_TICK` haptics on whole EV integer boundaries.
  * Auto-dismisses after $3.0\text{s}$ of inactivity, locking the selected exposure.

### 2.2 Reversible Capture Deck (Left / Right Handed Adaptation)
In `UnifiedSettingsSheet`, an optional toggle (`Thumb Reach: Right / Left`) mirrors the secondary action buttons:
* **Standard Right-Handed (Default):**
  `[ Gallery Thumbnail & Recovery ] ─────── [ 80dp Shutter ] ─────── [ Camera Switcher ]`
* **Left-Handed Mode:**
  `[ Camera Switcher ] ─────── [ 80dp Shutter ] ─────── [ Gallery Thumbnail & Recovery ]`
* **Ergonomic Rationale:** Left-handed photographers can review their latest photograph or recover media with their left thumb without reaching across the primary shutter button.

---

## 3. One Application, Many Devices (Capability-Adaptive Architecture)

Precision Cam rejects building separate, fragmented app flavors for different smartphone price tiers. Instead, the application employs a unified **Capability-Adaptive Interface** that dynamically tunes its complexity to the active device's verified hardware profile.

```
┌───────────────────────────────────────────────────────────────────┐
│              CAPABILITY-ADAPTIVE PROFILES (6 TIERS)               │
├─────────────────────┬───────────────────────┬─────────────────────┤
│ TIER 1: ENTRY-LEVEL │ TIER 2: MID-RANGE     │ TIER 3: FLAGSHIP    │
│ Baseline JPEG/Video │ Qualified CPU denoise │ Multi-cam optical   │
│ Single lens crop    │ Discovered SDR video  │ Native 50MP stream  │
│ Low memory budget   │ Neural portrait depth │ Camera2 manual keys │
├─────────────────────┼───────────────────────┼─────────────────────┤
│ TIER 4: NO OEM EXT  │ TIER 5: NO RAW/MANUAL │ TIER 6: SINGLE LENS │
│ Computational path  │ Streamlined Natural   │ Honest "CROP" badge │
│ Vendor absent truth │ Pro dials hidden/info │ Zero fake tele lens │
└─────────────────────┴───────────────────────┴─────────────────────┘
```

### 3.1 Adaptive Capability Profiles

#### Profile 1: Entry-Level Android Device (e.g. 2GB–3GB RAM, Single Core ISP)
* **Active UI Features:** Baseline Photo and Video capture.
* **Adaptive Constraints:**
  * Top capsule simplifies to: `PHOTO · 8.0 MP` and `VIDEO · HD SDR`.
  * Mode Library highlights Photo and Video; complex computational modes display educational roadmap cards.
  * Video quality restricted to resource-admitted profiles (HD / SD) via `VideoQualityPolicy.select`.
  * Multi-frame capture and background neural processing are completely suppressed to prevent OS low-memory killer (OOM) termination.

#### Profile 2: Mid-Range Device (e.g. 4GB–8GB RAM, Infinix X6840 / Helio G99)
* **Active UI Features:** Full Natural JPEG capture, FHD SDR Video, CPU-assisted neural denoising, software portrait depth.
* **Adaptive Constraints:**
  * Single rear lens honestly labeled: `1.0× WIDE` and `2.0× CROP`. No fake optical telephoto buttons.
  * Discovered video qualities (`FHD`, `HD`) available in Quick Settings with truthful memory-admitted indicators.
  * Private media recovery fully enabled with asynchronous thumbnail extraction.

#### Profile 3: High-Capability Flagship (e.g. Snapdragon 8 / Dimensity 9300, Verified Multi-Cam)
* **Active UI Features:** Verified multi-camera optical switching, native high-resolution streams, manual Camera2 parameters, RAW/DNG stream capture.
* **Adaptive UI Unlocks:**
  * Zoom Hub displays verified discrete optical stops: `[ 0.6× ULTRA WIDE ]`, `[ 1.0× WIDE ]`, `[ 3.0× TELE ]`.
  * Resolution Sheet unlocks native unbinned high-resolution capture (e.g. `50.0 MP · 8160 × 6120`) with explicit tradeoff notices.
  * Pro Photo Mode unlocks dynamic ISO, Shutter, Kelvin WB, and Manual Focus diopter verniers.

#### Profile 4: Devices Lacking Vendor Extensions (Absence of CameraX BOKEH/NIGHT)
* **Behavior:** In accordance with **Correction 1**, the absence of proprietary OEM extensions does not disable the mode or insult the sensor.
* **UI Representation:** Mode Library displays:
  `"Computational Pipeline Planned · Vendor Extension Absent"`.
  The camera remains 100% operational for baseline photography.

#### Profile 5: Devices Without Manual Sensor Request Keys
* **Behavior:** Front-facing selfie cameras and budget rear sensors often lack Camera2 manual sensor keys (`SENSOR_EXPOSURE_TIME`, `SENSOR_SENSITIVITY`).
* **UI Representation:** When Pro Photo mode is selected, unavailable dials are cleanly hidden or rendered with a padlock icon: `"Fixed Focus / Auto Exposure Sensor"`. The clean Natural Photo workflow is never compromised.

#### Profile 6: Devices with Limited Zoom Ranges
* **Behavior:** If a sensor advertises a narrow zoom range (e.g. $1.0\times - 4.0\times$):
* **UI Representation:** The Fluid Zoom Vernier clamps its slider track strictly to the sensor's advertised range (`minRatio..maxRatio`). It never allows the user to drag past the physical sensor boundary.

---

## 4. The 13 Canonical Camera Modes (Readiness Architecture)

Precision Cam maintains a comprehensive 13-mode roadmap across all device profiles. Every mode is classified by an explicit readiness state:

| Mode # | Canonical Mode Name | Current Architectural Readiness | Primary Hardware / Runtime Dependency |
|:---:|:---|:---|:---|
| **1** | **Photo** | **EXECUTABLE & QUALIFIED** | CameraX ImageCapture pipeline (`Natural JPEG`). |
| **2** | **Video** | **EXECUTABLE & QUALIFIED** | CameraX Recorder pipeline (`SDR MP4`). |
| **3** | **Portrait** | **SUPPORTED (COMPUTATIONAL ROADMAP)** | On-device neural depth segmentation model. |
| **4** | **Night** | **SUPPORTED (COMPUTATIONAL ROADMAP)** | Multi-frame burst acquisition & stacking engine. |
| **5** | **Pro Photo** | **PLANNED SPECIFICATION** | Camera2 manual sensor capture request keys. |
| **6** | **Pro Video** | **PLANNED SPECIFICATION** | Camera2 manual exposure + audio gain controls. |
| **7** | **Panorama** | **PLANNED SPECIFICATION** | Real-time gyro IMU tracking & image stitcher. |
| **8** | **Time-lapse** | **PLANNED SPECIFICATION** | Frame rate decimator & constant-framerate encoder. |
| **9** | **Slow Motion** | **PLANNED SPECIFICATION** | High-speed 120/240fps constrained capture session. |
| **10** | **Macro** | **PLANNED SPECIFICATION** | Close-focus optical lens / minimum focus diopter gating. |
| **11** | **High Resolution** | **QUALIFIED (DISCOVERY ONLY)** | Vendor stream allocation for unbinned remosaic readout. |
| **12** | **RAW / DNG** | **PLANNED SPECIFICATION** | Camera2 `RAW_SENSOR` buffer + `DngCreator`. |
| **13** | **Document** | **SUPPORTED (COMPUTATIONAL ROADMAP)** | Canny edge corner detection & planar homography unwarp. |

---

## 5. Performance, Thermal & Zero-Jank Guidelines

1. **Zero Decorative Lag:** Viewfinder live feed must never be burdened with decorative GPU post-processing effects, bloom, or fake lens vignettes that reduce preview frame rate below 30 fps.
2. **Animation Throttling:** On low-power devices, all Compose microinteractions (capsule expansion, vernier slide) execute with lightweight layout invalidations.
3. **Thermal Escalation Response:**
   * `ThermalState.MODERATE`: Video clips clamped to 60s; high-res capture disabled; digital zoom capped at 3×.
   * `ThermalState.SEVERE`: All recording and capture blocked; capsule displays amber alert: `"Thermal Cooling Required"`.
