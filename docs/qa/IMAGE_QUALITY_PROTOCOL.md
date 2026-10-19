# Precision Cam — Controlled Image Quality & Benchmark Protocol

**Document status:** P0 Supporting Deliverable (Prompt B — Antigravity)
**Version:** 1.0 — 2026-10-19
**Owner:** Antigravity (UX & Compatibility Lead)
**Aligned contracts:** `docs/architecture/QUALITY_GATES.md`, `docs/architecture/PRECISION_ENGINE_CONTRACT.md`, `docs/product/PRODUCT_REQUIREMENTS.md`

---

## 1. Scientific Integrity & Non-Superiority Rule

1. **No Unverified Stock-Camera Claims:** Precision Cam never claims superiority or parity against a device's built-in OEM stock camera without repeatable, controlled side-by-side evidence executed under this protocol (`QUALITY_GATES.md` Line 63).
2. **Acknowledge OEM Asymmetry:** Built-in OEM cameras frequently access private multi-frame ZSL buffers, proprietary ISP tuning, and hidden sensor modes unavailable to third-party Camera2/CameraX apps. When a stock camera uses an opaque multi-frame HDR merge or different default exposure/FOV that cannot be forced to single-frame equivalence, the test log must explicitly record **`NON-EQUIVALENT OEM PIPELINE`** rather than misrepresenting the comparison.
3. **Current P0 Execution Status:** All physical image-quality benchmarks are **`NOT RUN`** in P0 (no camera implementation or connected device).

---

## 2. Controlled Capture Setup & Equivalence Methodology

### 2.1 Rig, Lighting, and Thermal Standardization
- **Mounting:** Rigid dual-phone tripod clamp (or single-phone quick-release Arca-Swiss plate for sequential captures on the exact same physical phone) to guarantee identical camera position and framing.
- **Thermal & Battery Pre-Conditioning:**
  - Start every benchmark block at `ThermalState.NOMINAL` (`battery/skin temp <= 32°C`), unplugged, battery `>= 60%`.
  - Allow a mandatory **5-minute cool-down** between app runs (`Precision Cam` vs `Stock Camera`).
  - **Randomize App Order (AB / BA):** Alternate whether Precision Cam or the Stock Camera captures first across scenes to eliminate thermal warm-up or ambient light drift bias.
- **Photometric Logging:** Record illuminance (`lux` via calibrated lux meter or reference exposure) and correlated color temperature (`CCT` in Kelvin) for every scene.

### 2.2 Focus, FOV, and Exposure Equivalence Rules
For each test scene, capture two comparison sets where supported:
1. **Default Auto-vs-Auto Comparison (Real-World User Experience):**
   - Both apps in default `Photo` mode (`1.0x` primary lens, `4:3` full sensor aspect ratio), tapping the exact same center target for AF/AE metering.
   - Log resulting EXIF `ExposureTime`, `ISOSpeedRatings`, `FNumber`, and `FocalLength` from both outputs.
2. **Locked Exposure Equivalence Comparison (Pipeline & Sensor Truth):**
   - When `Pro Photo` (`Feature.MANUAL_EXPOSURE == VERIFIED`) is available on both apps, lock identical `ISO`, `Shutter Speed`, and `White Balance (Kelvin)` (e.g., `5500K` daylight / `3200K` tungsten) to isolate demosaicing, noise reduction, sharpening, and tone-mapping differences from auto-exposure metering choices.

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
| **IQ-S07 (RAW / DNG Fidelity)** | Scene `IQ-S02` + `IQ-S01` captured in `StillOutput.RAW_DNG` vs `JPEG` (`Natural` & `Adaptive`) | `1,000 lux` & `20 lux` | Tripod | Linear highlight recovery (`+2.0 EV` headroom), absence of baked-in ISP sharpening, DNG metadata validity | `NOT RUN` |

---

## 4. Evaluation Methodology: Quantitative & Blind Subjective

### 4.1 Quantitative Measurements (When Ground Truth Exists)
Quantitative metrics are valid **only** on registered tripod chart scenes (`IQ-S02`, `IQ-S07`). We never report unaligned handheld `PSNR`/`SSIM` as an image quality score (`QUALITY_GATES.md` Line 60).

| Metric | Method / Tool | Target / Interpretation |
| :--- | :--- | :--- |
| **Spatial Resolution (`MTF50`)** | Slanted-edge SFR calculation on `IQ-S02` center and 70% corner ROI | Compare `Natural` vs `Precision Adaptive` vs `Stock`; verify corner-to-center consistency |
| **Oversharpening Overshoot (`%`)** | Edge-spread function peak overshoot across slanted step edge | **`<= 10%` overshoot** for `Natural` / `Precision Adaptive` (prevents crunchy dark/white halos common in consumer cameras) |
| **Color Accuracy (`Mean ΔE00`)** | CIEDE2000 chromaticity error across 18 chromatic patches of ColorChecker (`IQ-S02`) normalized for exposure | Report mean and max `ΔE00`, plus specific skin-patch (`#1 Dark Skin`, `#2 Light Skin`) hue angle stability |
| **Visual Noise (`SNR` dB)** | Standard deviation of luminance (`Y`) and chrominance (`Cb`, `Cr`) across neutral gray patches (`#19–#24`) | Measure noise reduction gain of `Precision Adaptive` over `Natural` without texture erasure on dead-leaves / fine-fabric target |
| **DNG Structural Compliance** | Adobe `dng_validate` / LibRaw parse on 20 captured `.dng` files per verified lens | **`100%` pass rate** (0 fatal/warning tags on CFA, black/white levels, color matrices, or active array bounds) |

### 4.2 Blind Subjective Comparison Protocol
To eliminate confirmation bias when comparing `Precision Cam (Natural)`, `Precision Cam (Precision Adaptive)`, and `Stock Camera`:
1. **Anonymization:** A script copies each scene's outputs into a randomized review folder with UUID filenames (`img_8f2a.jpg`, `img_3c91.jpg`), stripping identifying EXIF `Software` tags from the viewing copies.
2. **Viewing Environment:** Calibrated sRGB / Display P3 monitor in dim ambient lighting, inspected at both **Fit-to-Screen (overall tone/color impression)** and **100% / 200% 1:1 Pixel Crop (texture, noise, halos, ghosting)**.
3. **Structured 7-Dimension Rubric (1–5 Scale + Mandatory Artifact Check):**
   - **D1 — Exposure & Dynamic Range Balance:** Natural contrast without crushed shadows or clipped skies.
   - **D2 — Color & White Balance Truthfulness:** Realistic scene tint; zero unnatural magenta/green cast.
   - **D3 — Skin Tone & Texture Authenticity:** Natural pores and complexion (`Fitzpatrick I–VI`); automatic **FAIL** if plastic airbrushing or blotchy posterization occurs.
   - **D4 — Fine Detail vs. Noise Trade-Off:** Pleasant organic grain preferred over watercolor smudging or crunchy oversharpening halos.
   - **D5 — Motion & Multi-Frame Integrity:** Zero double-edges, severed limbs, or ghosted moving objects (`IQ-S05`).
   - **D6 — Optical & Algorithmic Artifact Freedom:** Check for purple fringing, banding, maze demosaicing artifacts, or tone-map haloing.
   - **D7 — Anti-Hallucination Compliance (Pass/Fail Hard Gate):** Inspect `IQ-S06` (text) and `IQ-S03` (faces/eyes/hair). **Any invented character, fabricated eyelash/iris pattern, or synthetic texture that does not exist in the optical anchor frame triggers an immediate `FAIL` and rejects the candidate recipe (`PRECISION_ENGINE_CONTRACT.md` Line 95).**

---

## 5. System Cost Accounting: Latency, Battery & Thermal Impact

Every image quality test run must record its physical resource cost alongside the visual score:

| Cost Metric | Measurement Method | Reporting Requirement |
| :--- | :--- | :--- |
| **Shutter-to-Capture Latency (`ms`)** | Timestamp delta: `SHUTTER_TAP_ACCEPTED -> EXPOSURE_STARTED` (`p50`, `p95`, `max`) | Must remain `<= 500 ms` (warm `p95`) for baseline; report separately for each profile |
| **Capture-to-Published Latency (`ms`)** | Timestamp delta: `EXPOSURE_COMPLETED -> MEDIA_PUBLISHED` (`p50`, `p95`, `max`) | Baseline target `p95 <= 1.5 s`; multi-frame must respect `WorkloadBudget.maxProcessingMillis` |
| **Peak Memory Delta (`MB`)** | Peak `TOTAL PSS` + `Native Heap` + `Graphics` during burst processing | Must never exceed `WorkloadBudget.processingMemoryBytes` or trigger GC/LMK stalls |
| **Energy / Battery Drain** | `BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER` (`nWh`) / `CHARGE_COUNTER` (`µAh`) across a standardized **50-photo burst sequence** and a **10-minute 1080p/30 video** | Report mAh and battery `%` consumed per 50 shots (`Natural` vs `Precision Adaptive` vs `Stock`) |
| **Thermal Rise (`Δ°C` & `ThermalState`)** | Battery temperature (`EXTRA_TEMPERATURE / 10.0`) and `PowerManager.getCurrentThermalStatus()` before and after 50-shot sequence | Verify whether the run remains in `NOMINAL` or triggers `MODERATE` -> `BASELINE_JPEG` fallback |
