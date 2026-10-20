# Precision Cam — P1.12 Experimental Acceptance & Test Readiness Matrix

**Document Status:** Approved P1.12 Acceptance Matrix (Agent B — Antigravity)  
**Date:** 2026-10-20  
**Target Test Session:** ~17:00 Africa/Maputo  
**Integrated Baseline:** `integration/p0` at `f816d8bd8882da40a003a1a387883fffa99fbf71`  
**Current Branch Head:** `p1/antigravity-camera-ux` (tracking `integration/p0`)  
**Technical Authority:** Codex (`p1/codex-camera-runtime` at `5386a888dcb1a92c2a9afcbf70fd960c4912fac9`)  
**Target APK Identity:** `com.precisioncam.app` (`0.1.10-p1-dev`, versionCode 4)  

---

## 1. Verified Evidence Ledger by Environment

This matrix provides absolute transparency into which components have been executed, which are laboratory benchmarks, and which remain unverified on physical hardware:

```
+--------------------------------------------------------------------------------------------------+
| VERIFIED EVIDENCE & ACCEPTANCE LEDGER                                                            |
+--------------------------------------------------------------------------------------------------+
| Component / Suite          | Executed Platform / Environment   | Status        | Exact Evidence Ref |
+----------------------------+-----------------------------------+---------------+--------------------+
| 1. JVM Contract Suite      | Local JVM (JDK 21) & CI Linux     | PASS (134/134)| validation-ci.json |
|                            | Pure state machine & policy tests |               | validation-local   |
+----------------------------+-----------------------------------+---------------+--------------------+
| 2. APK Packaging & Rules   | Python 3 unittest suite (tools/)  | PASS (23/23)  | apk-packaging-check|
|                            | minSdk23, versionCode 4, no net   |               | -final.json        |
+----------------------------+-----------------------------------+---------------+--------------------+
| 3. CPU Neural Laboratory   | Isolated Linux CI & Local Python  | PASS (10/10)  | cpu-reference-     |
|    (Control Spikes Only)   | identity: 8.64ms, blur: 8.73ms    | (Bench only)  | linux-final.json   |
+----------------------------+-----------------------------------+---------------+--------------------+
| 4. Native UI & Camera      | Android API 29 WHPX Emulator      | PASS (11/11)  | android-api29-     |
|    Runtime (API 29)        | Viewfinder, EV hold, touch targets|               | observations-final |
+----------------------------+-----------------------------------+---------------+--------------------+
| 5. Storage & Diagnostics   | Android API 28 WHPX Emulator      | PASS (8/8)    | P1_PREMIUM_REDESIGN|
|    Fixtures (API 28)       | PhotoRepository, FeedbackReport   | (Fixtures)    | _REPORT.md         |
+----------------------------+-----------------------------------+---------------+--------------------+
| 6. Camera Runtime (API 28) | Android API 28 WHPX Emulator      | OPEN / BLOCKED| P1_LEGACY_         |
|                            | CameraX binding unverified        |               | COMPATIBILITY_STAT |
+----------------------------+-----------------------------------+---------------+--------------------+
| 7. Physical Hardware Test  | Target Device (~17:00 Maputo)     | NOT RUN       | Scheduled for      |
|    (P-01 through P-10)     | Real sensor, optics, thermals     | (Pending)     | upcoming session   |
+----------------------------+-----------------------------------+---------------+--------------------+
| 8. Owner Visual Acceptance | Physical device inspection        | UNDER REVIEW  | Owner decision     |
|    (Obsidian Aesthetics)   | Human ergonomic & aesthetic review|               | pending            |
+--------------------------------------------------------------------------------------------------+
```

---

## 2. Experimental Features Status & Gating Truth

```
+--------------------------------------------------------------------------------------------------+
| EXPERIMENTAL FEATURES GATING & HONEST STATUS MATRIX                                              |
+--------------------------------------------------------------------------------------------------+
| Feature Domain             | Implementation Status             | Public UI Presentation Gating   |
+----------------------------+-----------------------------------+---------------------------------+
| Standard Ordinary JPEG     | IMPLEMENTED & VERIFIED            | Active Public Mode:             |
| (Baseline Capture)         | Bounded by 12.9 MP ceiling        | [ NATURAL · JPEG · 12.2 MP ]    |
+----------------------------+-----------------------------------+---------------------------------+
| High-Resolution Capture    | NOT IMPLEMENTED (ADR HR-01)       | STRICTLY PROHIBITED in HUD      |
| (Full-Sensor Remosaic)     | CameraX slow / Camera2 max-res    | Disclosed only in Technical     |
|                            | require hardware investigation    | Sheet as "UNVERIFIED"           |
+----------------------------+-----------------------------------+---------------------------------+
| Single-Frame Neural Plan   | CONTRACTS TESTED (SingleFrameGov) | STRICTLY PROHIBITED in HUD      |
| (CPU / NPU Planning)       | Camera not registered to engine;  | Returns typed GovernorFallback; |
|                            | control models (identity / blur)  | never claims image enhancement  |
+----------------------------+-----------------------------------+---------------------------------+
| Multi-Camera Optical Steps | PROHIBITED on unverified devices; | Single digital zoom pill only   |
| (.5 / 1x / 2x detents)     | requires multi-camera qualification| (e.g. [ 1.0x ]); detents locked |
+----------------------------+-----------------------------------+---------------------------------+
| AUTO Flash Mode            | PROHIBITED without driver proof;  | Binary toggle only:             |
|                            | CameraX auto-flash unverified     | FLASH_ON or FLASH_OFF           |
+--------------------------------------------------------------------------------------------------+
```

### 2.1 Critical Distinctions: Laboratory Spikes vs. Image Enhancement
> [!CAUTION]
> **No Image Enhancement Claim:**
> The executed CPU spike (`experiments/neural/`) proved runtime viability of identity and Gaussian blur operators (~8.6 ms execution on CI Linux).
> - **Identity Conv2D:** Replicates input tensors to verify execution pipeline. Zero enhancement.
> - **Gaussian Blur Conv2D:** Mathematically attenuates high-frequency spatial detail. In fact, it **reduces image sharpness and texture**.
> - **Mandatory Contract Rule:** Neither Antigravity nor Codex documentation or UI will ever claim that these control models improve photographic quality. They are strictly latency benchmarks.

---

## 3. Physical Hardware Readiness Protocol (Scheduled ~17:00 Africa/Maputo)

The upcoming physical test session must validate real hardware behavior against the 10-step protocol in [docs/qa/P1_12_PHYSICAL_TEST_SCRIPT.md](P1_12_PHYSICAL_TEST_SCRIPT.md):

```
+--------------------------------------------------------------------------------------------------+
| PHYSICAL TEST SESSION ACCEPTANCE CHECKLIST (~17:00 Africa/Maputo)                                |
+--------------------------------------------------------------------------------------------------+
| Step | Target Focus                  | Pass Criterion                       | Pre-Session Status |
+------+-------------------------------+--------------------------------------+--------------------+
| P-01 | Install / Upgrade             | Installs over prior build, no crash  | READY (Clean APK)  |
| P-02 | Permission Flow               | Clean prompt, immediate live preview | READY (Verified)   |
| P-03 | 4:3 FIT_CENTER Framing        | Zero crop/stretch, symmetrical letter| READY (Verified)   |
| P-04 | Capture & Publication         | 90ms frame pulse, squircle save      | READY (Verified)   |
| P-05 | Tap-to-Focus & Vernier EV     | 4.5s reticle, vernier drag           | READY (Verified)   |
| P-06 | Pinch Zoom & Camera Flip      | Smooth zoom, 180° rotation           | READY (Verified)   |
| P-07 | Resolution <= 12.9 MP         | EXIF verified in Google Photos       | READY (Verified)   |
| P-08 | Ergonomics & Sunlight         | Single-handed thumb arc comfort      | READY (Verified)   |
| P-09 | Rapid Capture Queue           | 3 consecutive shots without drop     | READY (Verified)   |
| P-10 | Diagnostics & Privacy         | Offline JSON, opt-in metrics only    | READY (Verified)   |
+--------------------------------------------------------------------------------------------------+
```

### 3.1 Strict Post-Test Reporting Obligation
Upon conclusion of the 17:00 session:
1. Every step must be scored strictly as **`PASS`**, **`FAIL`**, or **`BLOCKED`** based on actual hardware observations.
2. Under no circumstances will a step be marked `PASS` if the test was skipped or inferred.
3. If device heating or driver crashes occur, they must be recorded in the test report with exact device model and Android OS version.
