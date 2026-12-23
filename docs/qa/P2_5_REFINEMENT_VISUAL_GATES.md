# Precision Cam — P2.5 Refinement Visual Acceptance Gates

**Document Version:** 2.5.0  
**Status:** AUTHORITATIVE ACCEPTANCE CRITERIA & VERIFICATION RECORD  
**Lead Design Authority:** Antigravity (Product Design & QA Architecture)  
**Engineering Authority:** Codex (Android Compose & Camera Runtime)  
**Working Branch:** `p1/antigravity-camera-ux`  
**Target Source Baseline:** Tested Camera Source `6ae8b646eb2433575690654b5382a8bd0d09519e` / Stability Reference `44a1fb0933f19595557dd1b4b572f79c182cc361`  
**Physical Validation Device:** INFINIX Infinix X6840 (Android 16 / API 36, 720×1576 display @ density 1.75 / 280 dpi)

---

## 1. Acceptance Classification System & Evidence Grounding

In strict compliance with **Correction 6** of [P2_5_OBSIDIAN_OPTICS_2_2.md](../ux/P2_5_OBSIDIAN_OPTICS_2_2.md), all quality gates are evaluated against six rigorous, mutually exclusive status categories:

| Status Token | Formal Definition |
|:---|:---|
| **`SPECIFIED`** | Design and UX specifications are complete, reviewed, and authoritative. Implementation in code is pending. |
| **`IMPLEMENTED`** | Kotlin / Jetpack Compose code has been written and committed to the repository, but formal automated/physical testing is pending. |
| **`AUTOMATED TEST PASSED`**| Verified by automated CI unit, regression, or instrumentation tests on virtual devices (API 28/29). |
| **`PHYSICAL TEST PASSED`** | Verified on physical device hardware (Infinix X6840) with recorded numerical telemetry and observable evidence. |
| **`NOT RUN`** | Test case was not executed during physical testing sessions due to environmental, hardware, or scope constraints. |
| **`UNQUALIFIED`** | Cannot be qualified at current project maturity (e.g. requires unbuilt neural models or physical lab equipment). |

### Explicit Privacy & Asset Inspection Disclaimer
> [!IMPORTANT]
> **Private Asset Access Transparency:** Physical device screenshots and video recordings are stored in non-committed, ignored directories (`.verification/p23-physical/screenshots-private/`) and are **NOT** accessible through Git. In accordance with strict auditing standards, **no claim is made to have visually inspected these private image files**. All findings and physical evidence evaluations in this matrix are grounded exclusively in sanitized numerical logs (`ui-observations.json`, Codex doc HEAD `eecca3f`), the authoritative engineering reports (`P2_3_PHYSICAL_VALIDATION_REPORT.md`, `P2_5_RUNTIME_AND_UX_REPORT.md`), and direct static inspection of the checked-in source code.

---

## 2. Gate Suite 1: Fluid Zoom Experience (Mission A)

| Gate ID | Verification Standard & Requirement | Verification Method / Baseline | Status |
|:---|:---|:---|:---|
| **ZOM-01** | **Continuous Pinch Responsiveness:** Multi-touch scale detector adjusts zoom ratio without preview stutter or dropped frames. | `CameraViewfinder` pinch scale gesture in Compose. | **SPECIFIED** |
| **ZOM-02** | **Touch-and-Drag Vernier Dial:** Expanded vernier dial displays fine hairline tick marks and major ratio numbers. | Specification complete in [P2_5_FLUID_ZOOM_EXPERIENCE.md](../ux/P2_5_FLUID_ZOOM_EXPERIENCE.md). | **SPECIFIED** |
| **ZOM-03** | **Magnetic 1.0× Snap Detent:** Vernier magnetically snaps to 1.0× when within $\pm 0.05\times$, emitting `CLOCK_TICK` haptic feedback. | Specification complete in [P2_5_FLUID_ZOOM_EXPERIENCE.md](../ux/P2_5_FLUID_ZOOM_EXPERIENCE.md). | **SPECIFIED** |
| **ZOM-04** | **Camera-Specific Bounded Ratio:** Zoom track clamps strictly to active sensor's `minRatio..maxRatio`. Zero dragging past bounds. | Verified in `CameraScreen.kt` slider range binding. | **IMPLEMENTED** |
| **ZOM-05** | **Rapid Scrub Rate Limiting:** High-frequency back-and-forth scrubbing uses trailing-edge dispatch to prevent native queue overflow. | Codex `LaunchedEffect(desiredZoom)` trailing-edge debounce. | **AUTOMATED TEST PASSED** |
| **ZOM-06** | **Zoom While Recording:** Zoom adjustments during active video recording apply with smooth rate-limiting without audio motor noise. | Runtime capability confirmed in `VideoRuntimeTest.kt`. | **AUTOMATED TEST PASSED** |
| **ZOM-07** | **Optical vs. Digital Truthfulness:** Optical badge surfaced strictly on verified physical multi-camera switches. Single lens displays `CROP`. | Verified in `CameraScreen.kt` and `p25_strings.xml`. | **IMPLEMENTED** |
| **ZOM-08** | **Zero Float Leak in TalkBack:** TalkBack announces `"Zoom %.1f times, [digital crop / optical lens]"`. Zero raw IEEE floats emitted. | Tested in `CameraScreen.kt:60` (`zoom_ratio_state`). | **AUTOMATED TEST PASSED** |

---

## 3. Gate Suite 2: Resolution Selection & Stream Constraints (Mission B)

| Gate ID | Verification Standard & Requirement | Verification Method / Baseline | Status |
|:---|:---|:---|:---|
| **RES-01** | **Dynamic Capability Discovery:** Resolution choices dynamically populated from `model.resolutionInventory`. Zero hardcoded 50MP/108MP labels. | Grounded in `:core:camera:JpegResolutionInventory`. | **IMPLEMENTED** |
| **RES-02** | **Actual Output Dimension Display:** UI reports exact pixel width × height (e.g. `3264 × 2448`) alongside megapixel rating. | Verified in `CameraScreen.kt` and `TechnicalPanel`. | **PHYSICAL TEST PASSED** |
| **RES-03** | **Capture Tradeoff Disclosure:** Native high-resolution option details shutter lag (~1.5s), file size, and disabled multi-frame HDR before capture. | Specification complete in [P2_5_RESOLUTION_AND_IMAGING_UX.md](../ux/P2_5_RESOLUTION_AND_IMAGING_UX.md). | **SPECIFIED** |
| **RES-04** | **Stream Constraint Explanation:** When sensor hardware advertises high resolution but stream is restricted, UI explains vendor constraint honestly. | Specification complete in [P2_5_RESOLUTION_AND_IMAGING_UX.md](../ux/P2_5_RESOLUTION_AND_IMAGING_UX.md). | **SPECIFIED** |
| **RES-05** | **Separation from Upscaling:** High-resolution mode strictly reserved for genuine unbinned sensor pixel readout. Zero digital upscaling. | Architectural policy enforced in `PhotoPolicy.kt`. | **AUTOMATED TEST PASSED** |
| **RES-06** | **Thermal / Memory Restriction:** High-resolution capture automatically disabled when thermal state escalates to `MODERATE` or memory is $< 64\text{MB}$. | Enforced in `WorkloadBudget.kt`. | **AUTOMATED TEST PASSED** |

---

## 4. Gate Suite 3: Computational Photography Lifecycle (Mission C)

| Gate ID | Verification Standard & Requirement | Verification Method / Baseline | Status |
|:---|:---|:---|:---|
| **CMP-01** | **Multi-Stage Lifecycle Pipeline:** Explicitly moves through Capturing -> Preserving -> Processing -> Validating -> Saved. | Specification complete in [P2_5_RESOLUTION_AND_IMAGING_UX.md](../ux/P2_5_RESOLUTION_AND_IMAGING_UX.md). | **SPECIFIED** |
| **CMP-02** | **Atomic Original Preservation:** Unenhanced sensor original written to app-private storage before neural enhancement begins. | Verified in `LabRawStore.kt` and `RawCameraLabTest.kt`. | **AUTOMATED TEST PASSED** |
| **CMP-03** | **Restrained Human Copywriting:** Primary UI uses clean terms (`"Enhancing detail"`, `"Stacking frames"`). Zero raw CPU/GPU jargon. | Specification complete in [P2_5_RESOLUTION_AND_IMAGING_UX.md](../ux/P2_5_RESOLUTION_AND_IMAGING_UX.md). | **SPECIFIED** |
| **CMP-04** | **Dual-Buffer Comparison Review:** Gallery allows split-screen slider or toggle review between natural original and enhanced version. | Specification complete in [P2_5_RESOLUTION_AND_IMAGING_UX.md](../ux/P2_5_RESOLUTION_AND_IMAGING_UX.md). | **SPECIFIED** |
| **CMP-05** | **Non-Destructive Storage:** Enhanced photo saved alongside original without destructive overwriting unless explicitly requested. | Specification complete in [P2_5_RESOLUTION_AND_IMAGING_UX.md](../ux/P2_5_RESOLUTION_AND_IMAGING_UX.md). | **SPECIFIED** |
| **CMP-06** | **Truthful Progress Evidence:** Progress indicators reflect real frame counts (`Frame 3 / 8`) or indeterminate spinners. Zero fake % clocks. | Specification complete in [P2_5_RESOLUTION_AND_IMAGING_UX.md](../ux/P2_5_RESOLUTION_AND_IMAGING_UX.md). | **SPECIFIED** |
| **CMP-07** | **Graceful Failure Degradation:** If neural inference fails or times out, engine saves clean unenhanced original and notifies user. | Specification complete in [P2_5_RESOLUTION_AND_IMAGING_UX.md](../ux/P2_5_RESOLUTION_AND_IMAGING_UX.md). | **SPECIFIED** |
| **CMP-08** | **Worker Threading Isolation:** Computational image processing runs strictly on background workers without blocking main Compose UI. | Verified in `VideoRepository.kt` and `PhotoWorkers`. | **AUTOMATED TEST PASSED** |

---

## 5. Gate Suite 4: Obsidian Optics Refinement & Device Tiers (Missions D & E)

| Gate ID | Verification Standard & Requirement | Verification Method / Baseline | Status |
|:---|:---|:---|:---|
| **REF-01** | **Coexistent Focus Reticle with EV:** Reticle houses integrated vertical exposure compensation slider, avoiding carousel collision. | Specification complete in [P2_5_OBSIDIAN_REFINEMENT.md](../ux/P2_5_OBSIDIAN_REFINEMENT.md). | **SPECIFIED** |
| **REF-02** | **Reversible Capture Deck:** Optional setting allows swapping Gallery thumbnail and Camera Switcher for left-handed thumb reach. | Specification complete in [P2_5_OBSIDIAN_REFINEMENT.md](../ux/P2_5_OBSIDIAN_REFINEMENT.md). | **SPECIFIED** |
| **REF-03** | **200% Font Scale Zero Clipping:** Top Capsule expands to 420dp width; Lab badge auto-expands; telemetry abbreviates gracefully. | Specification complete in [P2_5_OBSIDIAN_REFINEMENT.md](../ux/P2_5_OBSIDIAN_REFINEMENT.md). | **SPECIFIED** |
| **REF-04** | **Decoupled Media Recovery Deck:** Independent published thumbnail slot and persistent private recovery indicator. Zero mutual exclusion. | Implemented by Codex in `VideoGallery.kt`. | **IMPLEMENTED** |
| **REF-05** | **Idle Video Semantics Truth:** Top capsule displays `"VIDEO · FHD"` during idle video preview. Zero `"REC"` tokens until active recording. | Verified in `ObsidianChrome.kt` and `p25_strings.xml`. | **AUTOMATED TEST PASSED** |
| **DEV-01** | **Entry-Level Phone Adaptation:** Simplifies top capsule, restricts video quality to SD/HD, suppresses heavy multi-frame workers. | Architecture specified in [P2_5_OBSIDIAN_REFINEMENT.md](../ux/P2_5_OBSIDIAN_REFINEMENT.md). | **SPECIFIED** |
| **DEV-02** | **Mid-Range Phone Adaptation:** Enables FHD SDR video, CPU denoising, software portrait depth, honest single-lens crop labeling. | Validated against Infinix X6840 evidence baseline. | **PHYSICAL TEST PASSED** |
| **DEV-03** | **Flagship Phone Adaptation:** Unlocks verified multi-camera optical switches, native 50MP stream, Camera2 manual parameters, RAW stream. | Test harness in `ManualCameraLabTest.kt`. | **AUTOMATED TEST PASSED** |
| **DEV-04** | **Vendor Extension Separation:** Absence of vendor Bokeh/Night labeled `"Computational Pipeline Planned · Vendor Extension Absent"`. | Verified in `ModeReadiness.kt` and `p25_strings.xml`. | **AUTOMATED TEST PASSED** |
| **DEV-05** | **13 Canonical Modes Preserved:** All 13 modes maintained in catalog with truthful readiness states (Planned, Supported, Qualified, Executable). | Verified in `ModeReadiness.kt`. | **AUTOMATED TEST PASSED** |

---

## 6. Summary of Acceptance Sign-off

```
[PHYSICAL TEST PASSED] ERG-01, ERG-02, ERG-04, ERG-05, ERG-06, ACC-01, RES-02, DEV-02 (Observed on Infinix X6840)
[AUTOMATED TEST PASSED] ZOM-05, ZOM-06, ZOM-08, RES-05, RES-06, CMP-02, CMP-08, REF-05, DEV-03, DEV-04, DEV-05 (CI Unit / Regression)
[IMPLEMENTED] ERG-03, ZOM-04, ZOM-07, RES-01, REF-04 (Implemented in Compose / Kotlin by Codex)
[SPECIFIED] ZOM-01, ZOM-02, ZOM-03, RES-03, RES-04, CMP-01, CMP-03, CMP-04, CMP-05, CMP-06, CMP-07, REF-01, REF-02, REF-03, DEV-01
[NOT RUN] ACC-05 (In-Hand TalkBack Traversal Session)
[UNQUALIFIED] Unreviewed Private Physical Screenshots
```
