# Precision Cam — High-Resolution Photographic Experience & Resolution Truth

**Document Status:** Approved P1.10 UX Specification (Agent B — Antigravity)
**Version:** 1.1 — 2026-10-20 (Technical Alignment with Codex Reference `5386a88`)
**Aligned Contracts:** [CAPABILITY_CONTRACT.md](../architecture/CAPABILITY_CONTRACT.md), [PRECISION_ENGINE_CONTRACT.md](../../architecture/PRECISION_ENGINE_CONTRACT.md), [IMAGE_QUALITY_PROTOCOL.md](../qa/IMAGE_QUALITY_PROTOCOL.md), `:core:contracts` (`JpegCapturePolicy`, `JpegResolutionInventory`, `JpegAdmission`, `WorkloadBudget`)
**Owner:** Antigravity (UX, QA & Performance Design Lead)
**Technical Lead:** Codex

---

## 1. The Photographic Resolution Contract & The Megapixel Myth

Modern smartphone cameras are aggressively marketed with sensor figures such as **50 MP, 108 MP, or 200 MP**. However, in physical reality, the vast majority of these sensors utilize color filter arrays with pixel binning (Quad Bayer 4-in-1, Nonacell 9-in-1, or Tetra²pixel 16-in-1). Under standard shooting conditions, the hardware outputs binned images bounded by the ordinary capture ceiling of **12.9 MP** (`JpegCapturePolicy.MAX_PIXELS = 12_900_000L`). Actual output may be lower (e.g., 12.2 MP, 12.0 MP, 8.0 MP) depending on device-advertised sizes and stream negotiation.

Precision Cam adheres to **uncompromising photographic truthfulness (`QA-05`)**:
1. **Never Display Unbinned Sensor Marketing Numbers as Active Resolution:** The application will **never** label a camera "50 MP" or "200 MP" simply because the underlying sensor silicon has that raw photodiode count. Sensor array dimensions and default pixel modes alone do not prove binning state.
2. **Explicit Separation of Five Resolution Domains:**
   - **Actual Saved JPEG Resolution:** The measured pixel dimensions of the encoded image (e.g., `4032 × 3024` = 12.2 MP).
   - **Selected Resolution Mode:** The user-configured intent (e.g., standard ordinary JPEG vs. future high-resolution capture).
   - **Normal vs. Optional High-Resolution Capabilities:** Normal capture (up to 12.9 MP ceiling) vs. genuine remosaiced sensor capture.
   - **High-Resolution Unavailable or Unverified State:** Clear indication when full-sensor readout or slow high-resolution stream combination is unverified on the active device and session generation.
   - **Reduced Resolution Restrictions:** Notice when advertised driver tables, memory limits (`JpegAdmission.assess()`), or session combinations constrain output to lower resolutions.
3. **No Placebo or Fake Clickable Modes:** A High-Resolution mode switch must **never** be exposed as clickable if the underlying CameraX/Camera2 pipeline has not verified and admitted remosaiced high-res capture on the active `SessionGeneration`. Maximum sensor maps and capability flags (`maximumSensorCapabilityAdvertised`, `slowHighResolution`) in `JpegResolutionInventory` represent advertised discovery only, not proof of capture execution.

---

## 2. Five-State Resolution Architecture

```
+--------------------------------------------------------------------------------------------------+
| FIVE SEPARATED RESOLUTION STATES                                                                 |
+--------------------------------------------------------------------------------------------------+
| State                      | UI Badge Representation       | Technical Condition                 |
+----------------------------+-------------------------------+-------------------------------------+
| 1. STANDARD_ORDINARY       | [ 12.2 MP ]                   | Preferred 4:3 JPEG <= 12.9 MP       |
|    (P1 Baseline Active)    |                               | (JpegCapturePolicy.MAX_PIXELS)      |
| 2. HIGH_RES_ACTIVE (Future)| [ 50 MP · HIGH RES ]          | Verified remosaic stream admitted   |
|                            |                               | via device evidence & budget        |
| 3. HIGH_RES_UNAVAILABLE    | [ 12.2 MP ] (High Res Locked) | Sensor lacks remosaic or unverified |
|                            |                               | on current SessionGeneration        |
| 4. REDUCED_COMPATIBILITY   | [ 8 MP · CONSTRAINED ]        | Device advertised sizes or heap     |
|                            |                               | budget restrict dimensions          |
| 5. THERMAL_THROTTLED       | [ 12.2 MP · COOLING ]         | Elevated thermal state restricts    |
|                            |                               | high-resolution operation           |
+--------------------------------------------------------------------------------------------------+
```

### 2.1 State 1: Standard Ordinary Capture (Baseline P1 Reality)
- **Visual Display:** `[ 12.2 MP ]` or negotiated dimension in the top telemetry capsule.
- **Contract Reality:** CameraX selects the preferred 4:3 JPEG stream bounded by `JpegCapturePolicy.MAX_PIXELS = 12_900_000L` (12.9 MP).
- **Behavior:** Standard camera pipeline. Capture is subject to sensor exposure, driver delays, memory availability, and thermal state (capture is blocked if `ThermalState == CRITICAL`).

### 2.2 State 2: Verified High-Resolution (Future Milestone Target)
- **Visual Display:** `[ 50 MP · HIGH RES ]` in amber/gold telemetry pill.
- **Contract Reality:** Device advertises `REQUEST_AVAILABLE_CAPABILITIES_ULTRA_HIGH_RESOLUTION_SENSOR` (API 31+) or vendor remosaic streams, with verified physical device qualification (`EvidenceOrigin.DEVICE_OBSERVATION`) and validated memory budget (`WorkloadBudget.assess()`).
- **Behavior:** Discloses estimated capture delay; warns regarding noise characteristics in low-light environments.

### 2.3 State 3: High-Resolution Unavailable or Unverified
- **Visual Display:** Standard resolution pill displays actual ordinary resolution (e.g. `[ 12.2 MP ]`). In the Technical Info panel, the status is explicitly documented:
  ```
  High Resolution: UNVERIFIED ON THIS DEVICE
  Advertised maximum mode: Advertised discovery only
  Status: Standard JPEG active (<= 12.9 MP ceiling).
  ```
- **Interaction Rule:** The control is rendered in disabled state (`alpha = 0.38f`, non-clickable). It does **not** permit user toggling.

### 2.4 State 4: Reduced Resolution (Compatibility / Memory Constraint)
- **Visual Display:** `[ 8 MP · CONSTRAINED ]` in muted secondary color.
- **Contract Reality:** Device advertised resolution lists or heap reserve checks (`JpegAdmission.assess()`) require a smaller stream.
- **Behavior:** Transparently explains the constraint in the Technical Info panel without masking the limitation.

### 2.5 State 5: Thermal Throttling Fallback
- **Visual Display:** `[ 12.2 MP · COOLING ]` in amber warning pill.
- **Contract Reality:** When thermal state is `ThermalState.SEVERE` or `MODERATE`, high-resolution modes cannot be admitted. Note: If thermal state reaches `ThermalState.CRITICAL`, capture is blocked entirely (`UnavailableReason.CRITICAL_THERMAL` or `CameraError.THERMAL_LIMIT`).
- **Behavior:** Displays an ephemeral polite notice: `"High resolution restricted: device is cooling down"`.

---

## 3. UI Presentation & Telemetry Placement

```
PORTRAIT VIEW: TOP HUD TELEMETRY CAPSULE
+-----------------------------------------------------------------------+
|  [ FLASH ]          [ NATURAL · JPEG · 12.2 MP ]          [ (i) ] [v] |
+-----------------------------------------------------------------------+
```

### 3.1 Telemetry Pill Format
The center top capsule reflects verified runtime truth:
- Baseline Ordinary: `NATURAL · JPEG · 12.2 MP` (reflecting actual negotiated dimension)
- Verified High-Res (future target): `NATURAL · JPEG · 50 MP HR`
- Constrained State: `NATURAL · JPEG · 8 MP (CONSTRAINED)`

### 3.2 Technical Information Sheet Disclosure
Within the Technical Info dialog (`TechnicalPanel`), resolution is dissected transparently:
- **Negotiated Preview Resolution:** e.g., `1440 × 1080 (4:3)`
- **Negotiated JPEG Resolution:** e.g., `4032 × 3024 (12.2 MP, <= 12.9 MP limit)`
- **Actual Encoded JPEG Payload:** e.g., `4032 × 3024 (4,812,410 bytes)`
- **Sensor Native Array Size:** Advertised discovery array (not proof of active binning mode)
- **High-Resolution Stream Status:** `UNVERIFIED / NOT ADMITTED`

---

## 4. Forward-Looking High-Res Mode Model (Future Architecture)

When High-Resolution mode is eventually developed, it must adhere to verified capability qualification rather than arbitrary device heuristics:

```mermaid
stateDiagram-v2
    [*] --> CheckDiscovery
    CheckDiscovery --> HighResDisabled : !maximumSensorCapabilityAdvertised
    CheckDiscovery --> CheckQualification : maximumSensorCapabilityAdvertised
    CheckQualification --> HighResDisabled : qualification != DEVICE_OBSERVATION
    CheckQualification --> CheckBudget : physical qualification verified
    CheckBudget --> HighResEligible : budget.assess() == emptySet
    CheckBudget --> HighResDisabled : ResourceLimit detected
    HighResEligible --> HighResOff : Default Ordinary (<= 12.9 MP)
    HighResOff --> HighResOn : User Toggles High-Res
    HighResOn --> HighResOff : ThermalThrottled / Critical
```

1. **Pre-Capture Assessment:**
   Before exposing a High-Res toggle, the coordinator must verify:
   - Advertised capability in `JpegResolutionInventory`.
   - Verified physical device qualification (`EvidenceOrigin.DEVICE_OBSERVATION`).
   - Validated workload budget (`WorkloadBudget.assess()`) confirming heap and thermal headroom.
   - Thermal state is not `SEVERE` or `CRITICAL`.
2. **Post-Capture Truth Verification:**
   - If the saved JPEG measures at ordinary resolution despite High-Res intent, the UI updates immediately to display the actual saved resolution (e.g. `12.2 MP (Actual)`) and logs the appropriate `FallbackReason` (`YUV_SESSION_NOT_VERIFIED`, `MEMORY_LIMIT`, etc.).
