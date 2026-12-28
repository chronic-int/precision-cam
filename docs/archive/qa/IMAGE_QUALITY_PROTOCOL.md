# Precision Cam — Controlled Image Quality & Benchmark Protocol

**Document status:** P0 Supporting Deliverable — Final Contract v0.2 Alignment (Agent B — Antigravity)
**Version:** 1.3 — 2026-10-19
**Owner:** Antigravity (UX, QA & Website Lead)
**Aligned contracts:** [QUALITY_GATES.md](../architecture/QUALITY_GATES.md), [PRECISION_ENGINE_CONTRACT.md](../../architecture/PRECISION_ENGINE_CONTRACT.md), [MEDIA_AND_PRIVACY_CONTRACT.md](../architecture/MEDIA_AND_PRIVACY_CONTRACT.md), [PRODUCT_REQUIREMENTS.md](../product/PRODUCT_REQUIREMENTS.md), [DEVICE_TEST_MATRIX.md](DEVICE_TEST_MATRIX.md), `docs/coordination/P0_TECHNICAL_TRUTH_LEDGER.md`, `:core:contracts` (`v0.2`)

---

## 1. Scientific Integrity & Non-Superiority Rule (`QA-06`)

1. **No Unverified Stock-Camera Claims:** Precision Cam never claims superiority or parity against a device's built-in OEM stock camera without repeatable, controlled side-by-side evidence executed under this protocol ([QUALITY_GATES.md](../architecture/QUALITY_GATES.md)).
2. **Acknowledge OEM Asymmetry:** Built-in OEM cameras frequently access private multi-frame ZSL buffers, proprietary ISP tuning, and hidden sensor modes unavailable to third-party Camera2/CameraX apps. When a stock camera uses an opaque multi-frame HDR merge or different default exposure/FOV that cannot be forced to single-frame equivalence, the test log must explicitly record **`NON-EQUIVALENT OEM PIPELINE`** rather than misrepresenting the comparison. Note (`T-19`) that Precision Cam's `PhotoProfile.NATURAL` uses the camera's standard verified OEM/Camera2 JPEG route (`PhotoPipeline.BASELINE_JPEG`) without custom app post-processing; it is not unprocessed sensor data (`StillOutput.RAW_DNG`).
3. **Proposed Target Status (`QA-06`):** All numeric latency, MTF/overshoot, and SNR thresholds in this document are **proposed P0 engineering targets pending physical benchmarking and owner approval**. Advanced modes (`Night`, `Maximum Quality`, `High Resolution`) are unimplemented in P0/P1 and have no achieved performance claims.
4. **Current P0 Execution Status:** All physical image-quality benchmarks are **`NOT RUN`** in P0 (no camera implementation or connected device).

---

## 2. Controlled Capture Setup & Equivalence Methodology (`QA-01`, `QA-02`)

### 2.1 Rig, Lighting, and Independent Thermal/Temperature Logging
- **Mounting:** Rigid dual-phone tripod clamp (or single-phone quick-release Arca-Swiss plate for sequential captures on the exact same physical phone) to guarantee identical camera position and framing.
- **Thermal & Battery Pre-Conditioning (`QA-01`, `QA-02`):**
  - **Read-Only Monitoring Only (`QA-01`):** Never run `cmd thermalservice override-status` during image quality or latency benchmarks. Query thermal and battery state via read-only `adb shell dumpsys thermalservice` and `adb shell dumpsys battery`.
  - **Independent Signals (`QA-02`):** Record Android's OS thermal status (`ThermalState.NOMINAL` via `PowerManager.getCurrentThermalStatus()` on API 29+; `UNKNOWN` on API 23–28) and physical temperature telemetry (`dumpsys battery` temperature in `°C` and optional IR skin thermometer in `°C`) as **separate, independent signals**. Do not equate a specific battery/skin temperature threshold with `ThermalState.NOMINAL`.
  - Start every benchmark block only when OS thermal status is `NOMINAL` (on API 29+), physical battery temperature has stabilized at ambient room baseline after a **5-minute unplugged cool-down**, and battery level is `>= 60%`.
  - **Randomize App Order (AB / BA):** Alternate whether Precision Cam or the Stock Camera captures first across scenes to eliminate thermal warm-up or ambient light drift bias.
- **Photometric Logging:** Record illuminance (`lux` via calibrated lux meter or reference exposure) and correlated color temperature (`CCT` in Kelvin) for every scene.

### 2.2 Focus, FOV, and Exposure Equivalence Rules
For each test scene, capture two comparison sets where supported:
1. **Default Auto-vs-Auto Comparison (Real-World User Experience):**
   - Both apps in default `Photo` mode (`1.0x` primary lens, `4:3` full sensor aspect ratio), tapping the exact same center target for AF/AE metering.
   - Log resulting EXIF `ExposureTime`, `ISOSpeedRatings`, `FNumber`, and `FocalLength` from both outputs (preserved per [MEDIA_AND_PRIVACY_CONTRACT.md](../architecture/MEDIA_AND_PRIVACY_CONTRACT.md)).
2. **Locked Exposure Equivalence Comparison (Pipeline & Sensor Truth, `T-21`):**
   - When `Pro Photo` (`controls.manualExposure?.availableFor(current) != null`) is available on both apps, lock identical `ISO` (`sensitivityIso`) and `Shutter Speed` (`exposureTimeNanos`) — and `White Balance (Kelvin)` once the proposed 1.0 white-balance control contract is implemented — to isolate demosaicing, noise reduction, sharpening, and tone-mapping differences from auto-exposure metering choices.

---

## 3. Standard Test Scene Matrix (`IQ-SCENES`)

| Scene ID | Scene Description & Target | Lighting Condition | Mounting & Motion | Primary Quality Dimensions Evaluated | P0 Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **IQ-S01 (Daylight High-DR)** | Outdoor architectural scene with bright cloud detail and deep shaded foliage (`>= 12 EV` scene dynamic range) | `5,000–30,000 lux`, `~5500K` | Tripod + Handheld | Highlight retention, shadow detail/noise, halo prevention around roofline against sky, color neutrality | `NOT RUN` |
| **IQ-S02 (Resolution & Color Lab)** | Slanted-edge ISO 12233 resolution chart + 24-patch X-Rite ColorChecker Classic + fine Siemens star | Controlled `1,000 lux`, `5000K` (`CRI >= 95`) | Tripod (`3s` timer) | MTF50 spatial frequency, oversharpening ringing/halos, chroma/luma noise (`SNR`), ColorChecker `ΔE00` | `NOT RUN` |
| **IQ-S03 (Indoor Mixed & Skin Tones)** | Human subjects across diverse skin tones (**Fitzpatrick types I–VI**) under mixed warm indoor + window light | `150–400 lux`, `3000K–4500K` mixed | Handheld | Natural skin texture (pores/fine hair without plastic smoothing), predictable skin hue/undertone, AWB stability | `NOT RUN` |
| **IQ-S04 (Low-Light Static)** | Night street / dim room scene with specular neon/lamp highlights and dark textured shadows | `5–20 lux` | Tripod + Handheld | Luma/chroma denoise vs texture retention, black-point preservation (night looks like night), flare/blooming | `NOT RUN` |
| **IQ-S05 (Low-Light Moving Subject)** | Metronome pendulum (`120 BPM`) or walking person in dim indoor lighting | `20–50 lux` | Handheld | Shutter-speed/ISO trade-off, motion blur vs multi-frame **ghosting / double-edge rejection** (`PrecisionEngine`) | `NOT RUN` |
| **IQ-S06 (Fine Text & Anti-Hallucination Audit)** | Multi-scale typography chart (4 pt to 24 pt serif/sans-serif, serial numbers, handwritten notes) at near & far distances | `300 lux` & `15 lux` | Handheld | **Truthfulness Gate:** Verify zero AI-invented characters, zero fabricated textures on unreadable small fonts | `NOT RUN` |
| **IQ-S07 (RAW / DNG Fidelity)** | Scene `IQ-S02` + `IQ-S01` captured in `StillOutput.RAW_DNG` vs `StillOutput.JPEG` (`NATURAL` & `PRECISION_ADAPTIVE`) | `1,000 lux` & `20 lux` | Tripod | Linear highlight recovery (`+2.0 EV` headroom), absence of baked-in ISP sharpening (`BASELINE_RAW`; `RAW_BYPASSES_PROCESSING` when non-`NATURAL` profile is requested), DNG metadata validity | `NOT RUN` |

---

## 4. Evaluation Methodology: Quantitative & Blind Subjective

### 4.1 Quantitative Measurements (When Ground Truth Exists)
Quantitative metrics are valid **only** on registered tripod chart scenes (`IQ-S02`, `IQ-S07`). We never report unaligned handheld `PSNR`/`SSIM` as an image quality score ([QUALITY_GATES.md](../architecture/QUALITY_GATES.md)).

| Metric | Method / Tool | Proposed Target / Interpretation (`QA-06`) |
| :--- | :--- | :--- |
| **Spatial Resolution (`MTF50`)** | Slanted-edge SFR calculation on `IQ-S02` center and 70% corner ROI | Compare `Natural` vs `Precision Adaptive` vs `Stock`; verify corner-to-center consistency |
| **Oversharpening Overshoot (`%`)** | Edge-spread function peak overshoot across slanted step edge | **Proposed target: `<= 10%` overshoot** for `Natural` / `Precision Adaptive` (prevents crunchy dark/white halos) |
| **Color Accuracy (`Mean ΔE00`)** | CIEDE2000 chromaticity error across 18 chromatic patches of ColorChecker (`IQ-S02`) normalized for exposure | Report mean and max `ΔE00`, plus specific skin-patch (`#1 Dark Skin`, `#2 Light Skin`) hue angle stability |
| **Visual Noise (`SNR` dB)** | Standard deviation of luminance (`Y`) and chrominance (`Cb`, `Cr`) across neutral gray patches (`#19–#24`) | Measure noise reduction gain of `Precision Adaptive` over `Natural` without texture erasure on dead-leaves / fine-fabric target |
| **DNG Structural Compliance** | Adobe `dng_validate` / LibRaw parse on 20 captured `.dng` files per verified lens | **Proposed gate: `100%` pass rate** (0 fatal/warning tags on CFA, black/white levels, color matrices, or active array bounds) |

### 4.2 Blind Subjective Comparison Protocol
To eliminate confirmation bias when comparing `Precision Cam (Natural)`, `Precision Cam (Precision Adaptive)`, and `Stock Camera`:
1. **Anonymization:** A script copies each scene's outputs into a randomized review folder with UUID filenames (`img_8f2a.jpg`, `img_3c91.jpg`), stripping identifying EXIF `Software` tags from the viewing copies only (never mutating the original archive captures).
2. **Viewing Environment:** Calibrated sRGB / Display P3 monitor in dim ambient lighting, inspected at both **Fit-to-Screen (overall tone/color impression)** and **100% / 200% 1:1 Pixel Crop (texture, noise, halos, ghosting)**.
3. **Structured 7-Dimension Rubric (1–5 Scale + Mandatory Artifact Check):**
   - **D1 — Exposure & Dynamic Range Balance:** Natural contrast without crushed shadows or clipped skies.
   - **D2 — Color & White Balance Truthfulness:** Realistic scene tint; zero unnatural magenta/green cast.
   - **D3 — Skin Tone & Texture Authenticity:** Natural pores and complexion (`Fitzpatrick I–VI`); automatic **FAIL** if plastic airbrushing or blotchy posterization occurs.
   - **D4 — Fine Detail vs. Noise Trade-Off:** Pleasant organic grain preferred over watercolor smudging or crunchy oversharpening halos.
   - **D5 — Motion & Multi-Frame Integrity:** Zero double-edges, severed limbs, or ghosted moving objects (`IQ-S05`).
   - **D6 — Optical & Algorithmic Artifact Freedom:** Check for purple fringing, banding, maze demosaicing artifacts, or tone-map haloing.
   - **D7 — Anti-Hallucination Compliance (Pass/Fail Hard Gate):** Inspect `IQ-S06` (text) and `IQ-S03` (faces/eyes/hair). **Any invented character, fabricated eyelash/iris pattern, or synthetic texture that does not exist in the optical anchor frame triggers an immediate `FAIL` and rejects the candidate `RecipeQualification` (`correctnessPassed = false` per [PRECISION_ENGINE_CONTRACT.md](../../architecture/PRECISION_ENGINE_CONTRACT.md)).**

---

## 5. System Cost Accounting: Latency, Non-Overlapping Memory, Battery & Thermal (`QA-02`, `QA-03`, `QA-06`, `T-10`, `T-11`)

Every image quality test run must record its physical resource cost alongside the visual score:

| Cost Metric | Measurement Method (`Contract v0.2`) | Proposed Reporting & Gate Requirement |
| :--- | :--- | :--- |
| **Shutter-to-Exposure-Completed Latency (`ms`)** | Monotonic timestamp delta: `CameraEvent.Shutter -> CameraEvent.ExposureCompleted` (`p50`, `p95`, `max`) | **Proposed baseline target:** warm `p95 <= 500 ms` ([QUALITY_GATES.md](../architecture/QUALITY_GATES.md)); report separately per profile |
| **Exposure-to-Published Latency (`ms`)** | Monotonic timestamp delta: `CameraEvent.ExposureCompleted -> CameraEvent.MediaPublished` (`p50`, `p95`, `max`) | **Proposed baseline target:** `p95 <= 1.5 s`. Future multi-frame recipes must stay within their qualified `ProcessingCost.p95Millis <= WorkloadBudget.maxProcessingMillis` deadline (`QA-06`) |
| **Process Memory Profile & Split Leases (`KB` — Non-Overlapping, `QA-03`, `T-10`, `T-11`)** | Record **separate columns** from `dumpsys meminfo`: `Java Heap PSS`, `Native Heap PSS`, `Graphics PSS`, `TOTAL PSS` (aggregate), and `Total RSS`, plus in-app `ProcessingCost(frames, fixedMemoryBytes, bytesPerFrame, p95Millis)` and split lease counters (`cameraOwnedLeaseCount` and `processingWorkerLeaseCount`) | **Never sum component PSS with `TOTAL PSS` (`QA-03`).** Peak native/processing allocation must satisfy `WorkloadBudget.assess(spec.cost, qualification.measuredThermalStates)` (`ResourceLimit.MEMORY` absent); `cameraOwnedLeaseCount` must equal `0` after `RELEASE_CAMERA`, and `processingWorkerLeaseCount` must return to `0` when `!state.photo.busy` or upon processing worker completion/cancellation |
| **Energy / Battery Drain** | `BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER` (`nWh`) / `CHARGE_COUNTER` (`µAh`) across a standardized **50-photo sequence** and a **10-minute 1080p/30 video** | Report mAh and battery `%` consumed per 50 shots (`Natural` vs `Precision Adaptive` vs `Stock`) |
| **OS Thermal Status (`ThermalState`, `QA-02`)** | `PowerManager.getCurrentThermalStatus()` / read-only `dumpsys thermalservice` before, during, and after the 50-shot sequence (API 29+) | Record exact OS status transitions (`NOMINAL`, `LIGHT`, `MODERATE`, `SEVERE`, `CRITICAL`) and verify documented `PhotoPolicy.select(...)` / `WorkloadBudget.assess(spec.cost, qualification.measuredThermalStates)` fallback reasons (`THERMAL_UNQUALIFIED`, `THERMAL_THROTTLED`) |
| **Physical Temperature Delta (`Δ°C`, `QA-02`)** | Read-only `dumpsys battery` (`temperature / 10.0` in `°C`) and optional IR skin temperature before and after the 50-shot sequence | Recorded as a **separate physical signal** from `ThermalState` (`QA-02`) |
