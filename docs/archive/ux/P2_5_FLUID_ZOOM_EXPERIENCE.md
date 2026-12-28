# Precision Cam — P2.5 Fluid Zoom Experience Specification

**Document Version:** 2.5.0  
**Status:** AUTHORITATIVE DESIGN & ARCHITECTURE SPECIFICATION  
**Lead Design Authority:** Antigravity (Product Design & UX Architecture)  
**Engineering Authority:** Codex (Android Compose & Camera Runtime)  
**Working Branch:** `p1/antigravity-camera-ux`  
**Target Source Baseline:** Tested Camera Source `6ae8b646eb2433575690654b5382a8bd0d09519e` / Stability Reference `44a1fb0933f19595557dd1b4b572f79c182cc361`  
**Design Reference HEAD:** `f23649c1df9b6fc54f9ed6a07a46ad5239ce8b21`

---

## 1. Executive Summary & Optical Philosophy

Zooming in mobile photography is frequently degraded by two opposing extremes:
1. **The Toy Interface:** Oversensitive sliders that jump erratically, fabricate non-existent optical lens labels, and conceal frame drops with artificial blur.
2. **The Clinical HUD:** Rigid text buttons that require multiple taps, emit unrounded internal floating-point values into accessibility services, and freeze during video capture.

**Precision Cam** introduces the **Fluid Zoom Experience** in Obsidian Optics 2.2. It is engineered as a mechanical-grade vernier instrument: continuous, tactile, responsive, and completely truthful to the underlying Camera2 sensor pipeline. It guarantees that the user always understands whether magnification is achieved via a dedicated physical optical lens or a digital sensor crop, while never stalling the viewfinder or masking hardware latency with misleading animations.

```
       ┌─────────────────────────────────────────────────────────────┐
       │                  SACRED VIEWFINDER STAGE                    │
       │                                                             │
       │           ( Pinch Gesture: Outward / Inward )               │
       │                                                             │
       │             ┌─────────────────────────────┐                 │
       │             │   2.0× CROP  [ PENDING ]    │                 │
       │             └─────────────────────────────┘                 │
       │                                                             │
       └─────────────────────────────────────────────────────────────┘
                                      │
                                      ▼
       ┌─────────────────────────────────────────────────────────────┐
       │                FLUID ZOOM VERNIER CAPSULE                   │
       │  [ 1.0× WIDE ]       < ··· [ 2.0× ] ··· >        [ 4.0× ]   │
       │  (Optical Base)        (Digital Crop)             (Max)     │
       └─────────────────────────────────────────────────────────────┘
                                      │
                                      ▼
       ┌─────────────────────────────────────────────────────────────┐
       │                       SHUTTER DECK                          │
       │     [ Media Slot ]        [ Shutter 80dp ]     [ Switch ]   │
       └─────────────────────────────────────────────────────────────┘
```

---

## 2. The 6 Operational States of Fluid Zoom

To ensure strict compliance with **QA-05 (Technical Truthfulness)**, the zoom interface must decouple user intent from sensor confirmation. The system recognizes six distinct operational states:

| State ID | Operational State | Visual Representation | Sensor & Controller Reality |
|:---|:---|:---|:---|
| **ZOM-S1** | **Hardware-Applied Ratio** | Solid Gold badge (`2.0× CROP`). Slider thumb steady. | Confirmed active on camera sensor via `boundCamera.cameraInfo.zoomState`. |
| **ZOM-S2** | **Temporarily Pending Target** | Subtle pulsing hairline border around zoom value. | User requested new ratio; proposal in flight to CameraX/Camera2 controller. |
| **ZOM-S3** | **Rapid Reversal / Scrub** | Smooth vernier track animation; thumb tracks touch immediately. | Multiple input events debounced with trailing-edge dispatch to prevent buffer overflow. |
| **ZOM-S4** | **Session Interruption** | Muted badge (`1.0× · RECONNECTING`). Slider disabled. | Camera session rebinding (mode switch, rotation, or lifecycle pause). |
| **ZOM-S5** | **Unsupported Zoom** | Hidden or muted pill (`1.0× FIXED FOCUS`). | Active sensor advertises `minRatio == maxRatio` (e.g. low-end fixed selfie camera). |
| **ZOM-S6** | **Hardware Failure / Timeout** | Amber alert indicator (`ZOOM FAILED`). Snaps back to last verified ratio. | Hardware rejected ratio or future timed out (> 4.0s) via `CameraNotice.CONTROL_FAILED`. |

> [!IMPORTANT]
> **Perceived Smoothness vs. Sensor Truth:** Fluid Zoom uses client-side spring smoothing for the visual thumb handle to ensure 60fps gesture tracking. However, the numeric readout and optical badge **must only update when the sensor confirms ratio application**. Perceived smoothness must never fabricate a zoom ratio that the hardware has not executed.

---

## 3. Multi-Modal Gesture Interaction System

Precision Cam supports three concurrent, intuitive interaction modes for adjusting focal magnification:

```
┌───────────────────────────────────────────────────────────────────┐
│                 FLUID ZOOM INTERACTION TRIAD                      │
├─────────────────────┬───────────────────────┬─────────────────────┤
│ 1. PINCH-TO-ZOOM    │ 2. QUICK-STEP CHIPS   │ 3. TOUCH & DRAG     │
│ Direct viewfinder   │ Single-tap discrete   │ Continuous vernier  │
│ two-finger gesture  │ optical/base stops    │ precision dial      │
└─────────────────────┴───────────────────────┴─────────────────────┘
```

### 3.1 Direct Viewfinder Pinch-to-Zoom
* **Gesture Detection:** Multi-touch scale detector applied to `CameraViewfinder`.
* **Velocity Scaling:** Exponential scaling mapping finger distance to zoom ratio:
  $$\text{Target Ratio} = \text{Initial Ratio} \times \left( \frac{\text{Current Distance}}{\text{Initial Distance}} \right)^{1.2}$$
* **HUD Overlay:** Pinching immediately summons the **Fluid Zoom HUD** above the finger midpoint. The HUD remains visible during the gesture and persists for $1.5\text{s}$ following pointer lift before gracefully fading out.
* **Deadband & Noise Threshold:** Minor finger jitter ($< 8\text{ dp}$ translation) is ignored to prevent accidental zoom drift during single-finger scene metering taps.

### 3.2 Quick-Step Optical & Anchor Chips
Directly above the Mode Carousel sits the resting Zoom Hub. On devices with a wide zoom range, it displays verified discrete stops:
* **Single-Camera Hardware (e.g. Infinix X6840):**
  * Displays: `[ 1.0× WIDE ]` (Optical Base) and `[ 2.0× CROP ]` (High-Quality Sensor Crop).
  * Tapping `1.0×` instantly snaps back to uncropped optical base.
  * Tapping `2.0×` snaps directly to 2.0× digital crop.
* **Verified Multi-Camera Hardware:**
  * Displays: `[ 0.6× ULTRA WIDE ]`, `[ 1.0× WIDE ]`, `[ 3.0× TELE ]`.
  * Physical camera switches occur strictly at verified hardware thresholds.

### 3.3 Touch-and-Drag Precision Vernier Dial
* Long-pressing any quick-step chip or swiping horizontally across the Zoom Hub expands the **Horizontal Vernier Dial** (380 × 52 dp).
* **Rotary Dial Aesthetic:** Features finely etched vertical tick marks:
  * Major stops (1.0×, 2.0×, 3.0×, 5.0×): Tall ticks with tabular numeric labels.
  * Minor increments (0.1×): Short hairline ticks.
* **Magnetic Snap Detent at 1.0×:** When scrubbing within $\pm 0.05\times$ of 1.0×, the vernier magnetically snaps to 1.0× with a tactile `CLOCK_TICK` haptic feedback, allowing effortless return to base without visual hunting.
* **Rapid Direction Reversal:** High-frequency back-and-forth scrubbing is rate-limited using a trailing-edge dispatch ($16\text{ ms}$ window), ensuring that the native Camera2 `setZoomRatio()` queue is never flooded.

---

## 4. Zoom Integration During Video Recording

Zooming during video recording presents unique visual and operational challenges:
1. **Jitter-Free Rate Limiting:** While photo zoom can snap rapidly, video zoom must execute with smooth acceleration and deceleration curves to prevent jarring frame cuts in the recorded MP4 file.
2. **Audio Motor Quietness:** On devices where physical lens switching produces mechanical motor noise, the UI visibly signals the transition (`SWITCHING SENSOR`) and avoids rapid cycling between adjacent lenses.
3. **Thermal Protection:** If device thermal state escalates to `MODERATE` or `SEVERE`, the maximum digital zoom ceiling is dynamically clamped (e.g. from 10× down to 3×) to reduce real-time image scaler processing workload.

---

## 5. Hardware Truthfulness: Multi-Camera vs. Digital Crop

In accordance with **Correction 2** of [P2_5_OBSIDIAN_OPTICS_2_2.md](P2_5_OBSIDIAN_OPTICS_2_2.md):
* **Optical Lens Truth:** The label `OPTICAL` is strictly prohibited unless Camera2 characteristics confirm a physical multi-camera routing switch:
  * Verified physical route: Labeled with verified focal equivalent (`24mm WIDE · OPTICAL` or `70mm TELE · OPTICAL`).
  * Digital crop / scaler: Labeled with honest crop tag (`2.5× CROP` or `DIGITAL SCALER`).
  * Unverified logical stream: Labeled as `2.5× LOGICAL ZOOM`.
* **Zero Invented Lens Names:** Never synthesize commercial marketing names (e.g. "Space Zoom", "Pro Lens", "Optical Quality").

---

## 6. Accessibility & TalkBack Semantics

1. **Clean Numeric Formatting:**
   * Visible formatting: `String.format(locale, "%.1f×", model.zoom)`.
   * Spoken formatting: `"Zoom %.1f times, %s. Double tap to adjust slider."` where `%s` is `"standard wide lens"`, `"optical telephoto lens"`, or `"digital sensor crop"`.
   * **Zero Float Leaks:** Under no circumstances may raw IEEE floats (e.g. `2.1000003814697265`) be exposed to TalkBack.
2. **Accessible Incremental Steppers:**
   * In addition to the continuous slider, the expanded vernier exposes discrete `[ - ]` and `[ + ]` accessibility action nodes that increment/decrement by `0.1×` (or `1.0×` on double-tap-and-hold), conforming to WCAG 2.5.5.
3. **Live Region Feedback:**
   * When zooming via pinch gesture, TalkBack announces ratio milestones at whole integer intervals (`"Zoom 2 times"`, `"Zoom 3 times"`) via a `LiveRegionMode.Polite` channel to avoid flooding the user with fractional updates.

---

## 7. Responsive Layouts: Portrait & Landscape

```
PORTRAIT ORIENTATION (412 × 915 dp):
┌──────────────────────────────────────────────────────────────────┐
│              SACRED VIEWFINDER (3:4 · 412 × 549 dp)              │
├──────────────────────────────────────────────────────────────────┤
│             [ 1.0× WIDE ]      [ 2.0× CROP ]                     │
├──────────────────────────────────────────────────────────────────┤
│                       PRIMARY SHUTTER DECK                       │
└──────────────────────────────────────────────────────────────────┘

LANDSCAPE ORIENTATION (915 × 412 dp):
┌────────────────────────────────────────────────────────┬─────────┐
│                                                        │ 1.0×    │
│              SACRED VIEWFINDER (4:3 FIT_CENTER)        │ 2.0×    │
│                                                        │ ─────── │
│                                                        │ SHUTTER │
└────────────────────────────────────────────────────────┴─────────┘
```

* **Portrait Mode:** Zoom Hub resides directly below the 3:4 viewfinder, in the natural thumb sweep arc.
* **Landscape Mode:** Zoom Hub rotates smoothly into a vertical thumb strip positioned adjacent to the primary shutter button on the right edge, enabling seamless one-handed index-finger or thumb zoom adjustment.
