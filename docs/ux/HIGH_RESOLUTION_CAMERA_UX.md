# Precision Cam — High-Resolution Photographic Experience & Resolution Truth

**Document Status:** Approved P1.10 UX Specification (Agent B — Antigravity)  
**Version:** 1.0 — 2026-10-20  
**Aligned Contracts:** [CAPABILITY_CONTRACT.md](../architecture/CAPABILITY_CONTRACT.md), [PRECISION_ENGINE_CONTRACT.md](../architecture/PRECISION_ENGINE_CONTRACT.md), [IMAGE_QUALITY_PROTOCOL.md](../qa/IMAGE_QUALITY_PROTOCOL.md), `:core:contracts` (`v0.2`)  
**Owner:** Antigravity (UX, QA & Performance Design Lead)  
**Technical Lead:** Codex  

---

## 1. The Photographic Resolution Contract & The Megapixel Myth

Modern smartphone cameras are aggressively marketed with sensor figures such as **50 MP, 108 MP, or 200 MP**. However, in physical reality, the vast majority of these sensors utilize color filter arrays with pixel binning (Quad Bayer 4-in-1, Nonacell 9-in-1, or Tetra²pixel 16-in-1). Under standard shooting conditions, the hardware outputs binned **12 MP or 12.5 MP** images with superior dynamic range, reduced noise, and manageable memory consumption.

Precision Cam adheres to **uncompromising photographic truthfulness (`QA-05`)**:
1. **Never Display Unbinned Sensor Marketing Numbers as Active Resolution:** The application will **never** label a camera "50 MP" or "200 MP" simply because the underlying sensor silicon has that raw photodiode count.
2. **Explicit Separation of Five Resolution Domains:**
   - **Actual Saved JPEG Resolution:** The measured pixel dimensions of the encoded image (e.g., `4032 × 3024` = 12.2 MP).
   - **Selected Resolution Mode:** The user-configured intent (e.g., `STANDARD` vs future `HIGH_RES`).
   - **Normal vs Optional High-Resolution Capabilities:** Normal binned output vs genuine remosaiced sensor capture.
   - **High-Resolution Unavailable or Unverified State:** Clear indication when full-sensor readout is not supported or not yet verified on the active device.
   - **Reduced Resolution Restrictions:** Automatic fallback when memory budgets, thermal headroom, or API constraints force downsampling.
3. **No Placebo or Fake Clickable Modes:** A High-Resolution mode switch must **never** be exposed as clickable if the underlying CameraX/Camera2 pipeline has not verified and admitted remosaiced high-res capture on the active `SessionGeneration`.

---

## 2. Five-State Resolution Architecture

```
+--------------------------------------------------------------------------------------------------+
| FIVE SEPARATED RESOLUTION STATES                                                                 |
+--------------------------------------------------------------------------------------------------+
| State                      | UI Badge Representation       | Technical Condition                 |
+----------------------------+-------------------------------+-------------------------------------+
| 1. STANDARD_BINNED (Active)| [ 12 MP ]                     | Default 4:3 binned JPEG (12-12.5 MP)|
| 2. HIGH_RES_ACTIVE (Future)| [ 50 MP · HIGH RES ]          | Verified remosaic stream admitted   |
| 3. HIGH_RES_UNAVAILABLE    | [ 12 MP ] (High Res Locked)   | Sensor lacks remosaic or unverified |
| 4. REDUCED_COMPATIBILITY   | [ 8 MP · COMPAT ]             | Limited by device memory or API23   |
| 5. THERMAL_THROTTLED       | [ 12 MP · COOLING ]           | High-res throttled to standard bin  |
+--------------------------------------------------------------------------------------------------+
```

### 2.1 State 1: Standard Binned (Baseline P1 Reality)
- **Visual Display:** `[ 12 MP ]` or `[ 12.2 MP ]` inside the top telemetry capsule.
- **Contract Reality:** CameraX negotiates the maximum standard 4:3 JPEG stream up to 12.5 MP (e.g. `4032 × 3024` on Pixel/Galaxy, `4000 × 3000` on Xiaomi/Sony).
- **Behavior:** Instant capture latency, zero thermal strain, full dynamic range.

### 2.2 State 2: Verified High-Resolution (Future Milestone)
- **Visual Display:** `[ 50 MP · HIGH RES ]` in amber/gold telemetry pill.
- **Contract Reality:** Device supports `REQUEST_AVAILABLE_CAPABILITIES_ULTRA_HIGH_RESOLUTION_SENSOR` (Android 12+ / API 31+) or Camera2 vendor remosaic extensions, with confirmed sustained memory allocation (`WorkloadBudget.assess()`).
- **Behavior:** Discloses estimated capture delay (e.g. `~1.8s capture`); warning regarding low-light noise penalties.

### 2.3 State 3: High-Resolution Unavailable or Unverified
- **Visual Display:** The standard resolution pill displays `[ 12 MP ]`. In the Technical Info / Quick Settings panel, the High Resolution option is explicitly marked:
  ```
  High Resolution: UNVERIFIED ON THIS DEVICE
  Sensor advertised: 50 MP Quad-Bayer (Binned to 12.5 MP)
  Status: Standard 12 MP mode active. Full-sensor remosaic is not admitted.
  ```
- **Interaction Rule:** The control is rendered in disabled state (`alpha = 0.38f`, non-clickable). It does **not** permit user toggling.

### 2.4 State 4: Reduced Resolution (Compatibility / Memory Constraint)
- **Visual Display:** `[ 8 MP · COMPAT ]` or `[ 5 MP · LOW MEM ]` in muted secondary color.
- **Contract Reality:** Device has low RAM (< 2GB) or older Android version (API 23-25) where buffer allocation failed for 12MP streams.
- **Behavior:** Transparently explains the reason in the Technical Info panel without masking the limitation.

### 2.5 State 5: Thermal Throttling Fallback
- **Visual Display:** `[ 12 MP · THERMAL THROTTLED ]` in amber warning pill.
- **Contract Reality:** If High-Res mode was active and device thermal status elevates to `ThermalState.MODERATE` or `SEVERE`, the pipeline immediately reverts to standard binned 12 MP.
- **Behavior:** Displays an ephemeral polite notice: `"High resolution paused to protect device thermals"`.

---

## 3. UI Presentation & Telemetry Placement

```
PORTRAIT VIEW: TOP HUD TELEMETRY CAPSULE
+-----------------------------------------------------------------------+
|  [ FLASH ]          [ NATURAL · JPEG · 12.2 MP ]          [ (i) ] [v] |
+-----------------------------------------------------------------------+
```

### 3.1 Telemetry Pill Format
The center top capsule combines format and resolution truth:
- Baseline: `NATURAL · JPEG · 12 MP`
- Verified High-Res (future): `NATURAL · JPEG · 50 MP HR`
- Fallback State: `NATURAL · JPEG · 12 MP (HR FALLBACK)`

### 3.2 Technical Information Sheet Disclosure
Within the Technical Info dialog (`TechnicalPanel`), resolution is dissected transparently:
- **Negotiated Preview Resolution:** e.g., `1440 × 1080 (4:3)`
- **Negotiated JPEG Resolution:** e.g., `4032 × 3024 (12.2 MP)`
- **Actual Encoded JPEG Dimensions:** e.g., `4032 × 3024 (4,812,410 bytes)`
- **Sensor Native Array Size:** e.g., `4032 × 3024 active array (hardware binning active)`
- **Remosaic Capability:** `UNSUPPORTED / NOT ADMITTED`

---

## 4. Forward-Looking High-Res Mode Model (Future P2+ Implementation)

When High-Resolution mode is eventually implemented in a future milestone, it must adhere to the following interaction rules:

```mermaid
stateDiagram-v2
    [*] --> CheckCapability
    CheckCapability --> HighResDisabled : !supportsUltraHighRes
    CheckCapability --> HighResEligible : supportsUltraHighRes && RAM >= 4GB
    HighResDisabled --> StandardOnly : Show "Unverified / Not Supported"
    HighResEligible --> HighResOff : Default 12MP Binned
    HighResOff --> HighResOn : User Toggles High-Res Pill
    HighResOn --> HighResOff : ThermalElevated / LowLightDetected
```

1. **Pre-Capture Assessment:**
   Before exposing the High-Res toggle, the coordinator must verify:
   - `CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_ULTRA_HIGH_RESOLUTION_SENSOR` present.
   - Device available memory exceeds `180 MB` headroom.
   - Device thermal state is `ThermalState.NOMINAL` or `LIGHT`.
2. **Post-Capture Truth Verification:**
   - If the saved JPEG is measured at `4032 × 3024` despite High-Res being requested (e.g. driver silently defaulted to binned stream), the UI **must immediately update** to display `12.2 MP (Actual)` and log a fallback reason `HARDWARE_STREAM_OVERRIDE`.
