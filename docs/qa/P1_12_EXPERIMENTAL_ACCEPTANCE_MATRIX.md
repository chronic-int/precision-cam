# Precision Cam — P1.12 Experimental Acceptance & Test Readiness Matrix

**Document Status:** Approved P1.12 Acceptance Matrix (Agent B — Antigravity)
**Date:** 2026-10-20
**Repository:** `chronic-int/precision-cam`
**Branch:** `p1/antigravity-camera-ux`
**Canonical Codex HEAD:** `32af956647cb620399713e288debe4ebea962498`
**Tested Source:** `437200c4e9f8ac8923cd3e3e3ff46e7d46030576`
**Integrated Baseline:** `integration/p0` at `f816d8bd8882da40a003a1a387883fffa99fbf71`

---

## 1. Verified Evidence Ledger by Environment

```
+--------------------------------------------------------------------------------------------------+
| VERIFIED EVIDENCE & ACCEPTANCE LEDGER (EXACT AUDIT NUMBERS)                                      |
+--------------------------------------------------------------------------------------------------+
| Component / Suite          | Executed Platform / Environment   | Status        | Exact Evidence Ref |
+----------------------------+-----------------------------------+---------------+--------------------+
| 1. JVM Contract Suite      | Local JVM (JDK 21) & CI Linux     | PASS (173/173)| P1_12_EXPERIMENTAL |
|                            | Pure state machine & policy tests | (0 failures)  | _SPRINT_REPORT.md  |
+----------------------------+-----------------------------------+---------------+--------------------+
| 2. APK Packaging & Rules   | Python 3 unittest suite (tools/)  | PASS (31/31)  | p112-ci-apk-       |
|                            | minSdk, versionCodes, payload     | (0 failures)  | independent-verif  |
+----------------------------+-----------------------------------+---------------+--------------------+
| 3. Normal Android Native   | Android API 29 WHPX Emulator      | PASS (13/13)  | p112-normal-api29  |
|    UI Suite (app:debug)    | com.precisioncam.app              |               | .json              |
+----------------------------+-----------------------------------+---------------+--------------------+
| 4. Camera Lab Native Suite | Android API 29 WHPX Emulator      | PASS (18/18)  | p112-android-      |
|    (app:lab)               | com.precisioncam.app.lab          |               | api29.json         |
+----------------------------+-----------------------------------+---------------+--------------------+
| 5. Android CPU Control Lab | Android API 28 & API 29 Emulators | PASS (5/5     | p112-android-      |
|    Suite (lab:neural)      | com.precisioncam.neurallab        | on each AVD)  | api28-storage-cpu  |
+----------------------------+-----------------------------------+---------------+--------------------+
| 6. Host CPU Reference      | Linux CI & Local Python Host      | PASS (10/10)  | p112-ci-host-cpu-  |
|    (Python control spike)  | identity: 8.64ms, blur: 8.73ms    | (Bench only)  | reference.json     |
+----------------------------+-----------------------------------+---------------+--------------------+
| 7. Camera Runtime (API 28) | Android API 28 WHPX Emulator      | OPEN / BLOCKED| CameraX binding    |
|                            | Storage/feedback fixtures PASS    |               | unverified         |
+----------------------------+-----------------------------------+---------------+--------------------+
| 8. Physical Hardware Tests | Physical Target Device            | NOT RUN       | Pending owner      |
|    (P-00 through P-10)     | Real sensors, optics, thermals    |               | execution          |
+----------------------------+-----------------------------------+---------------+--------------------+
| 9. Owner Visual Acceptance | Physical device inspection        | UNDER REVIEW  | Owner aesthetic    |
|    (Obsidian Aesthetics)   | Human ergonomic & aesthetic review|               | review pending     |
+--------------------------------------------------------------------------------------------------+
```

---

## 2. Experimental Features Status & Gating Truth

```
+--------------------------------------------------------------------------------------------------+
| EXPERIMENTAL FEATURES GATING & HONEST STATUS MATRIX                                              |
+--------------------------------------------------------------------------------------------------+
| Feature Domain             | Implementation Status in Source   | Public UI Presentation Gating   |
+----------------------------+-----------------------------------+---------------------------------+
| Standard Ordinary JPEG     | IMPLEMENTED & VERIFIED            | Active Public Mode:             |
| (Baseline Production)      | Bounded by 12.9 MP ceiling        | [ NATURAL · JPEG · <Actual MP> ]|
+----------------------------+-----------------------------------+---------------------------------+
| High-Resolution Capture    | NOT IMPLEMENTED (ADR HR-01)       | STRICTLY DISABLED in Settings.  |
| (Full-Sensor Remosaic)     | 34MB fixture is I/O stress test   | Disclosed as "NOT IMPLEMENTED / |
|                            | without photographic evidence     | UNVERIFIED". No 50MP/200MP HUD. |
+----------------------------+-----------------------------------+---------------------------------+
| Android CPU Neural Lab     | EXPERIMENTAL (LiteRT 2.3 CPU)     | ISOLATED LAB APP ONLY.          |
| (lab:neural)               | Authored CC0 analytic controls;   | Never shown in camera HUD.      |
|                            | NO trained enhancement; NO GPU/NPU| Gaussian blur FAILS texture gate|
+----------------------------+-----------------------------------+---------------------------------+
| Multi-Camera Optical Steps | PROHIBITED on unverified devices; | Single digital zoom pill only   |
| (.5 / 1x / 2x detents)     | requires multi-camera qual proof  | (e.g. [ 1.0x ]); detents locked |
+----------------------------+-----------------------------------+---------------------------------+
| AUTO Flash Mode            | PROHIBITED without driver proof;  | Binary toggle only:             |
|                            | CameraX auto-flash unverified     | FLASH_ON or FLASH_OFF           |
+--------------------------------------------------------------------------------------------------+
```

### 2.1 Critical Distinctions: Laboratory Controls vs. Image Enhancement
> [!CAUTION]
> **No Image Enhancement Claim:**
> The executed CPU laboratory (`com.precisioncam.neurallab`) proves genuine LiteRT 2.3 CPU execution of Conv2D operators on Android (API 28/29 x86_64).
> - **Identity Conv2D:** Replicates input tensors to verify runtime machinery. Zero enhancement.
> - **Gaussian Blur Conv2D:** Mathematically attenuates high-frequency spatial detail. In fact, it **reduces image sharpness and texture**, deliberately failing the texture gate.
> - **Mandatory Contract Rule:** Neither Antigravity nor Codex documentation or UI will ever claim that these control models improve photographic quality. They are strictly analytic benchmarks.

---

## 3. Physical Hardware Acceptance Checklist (All Tests NOT RUN)

All physical device checks are marked **`NOT RUN`** until real physical device test evidence is collected and reviewed:

```
+--------------------------------------------------------------------------------------------------+
| PHYSICAL TEST SESSION ACCEPTANCE CHECKLIST (FACTUAL STATUS)                                      |
+--------------------------------------------------------------------------------------------------+
| Step | Target Focus                  | Pass Criterion                       | Physical Status    |
+------+-------------------------------+--------------------------------------+--------------------+
| P-00 | Certificate Check             | Correct debug certificate verified   | NOT RUN            |
| P-01 | Camera Lab Installation       | Side-by-side install without wiping  | NOT RUN            |
| P-02 | Camera Lab Permission Grant   | Clean prompt, immediate live preview | NOT RUN            |
| P-03 | 4:3 FIT_CENTER Framing        | Zero crop/stretch, true letterboxing | NOT RUN            |
| P-04 | Natural Capture & Album Save  | 90ms frame pulse, PCLAB_ JPEG save   | NOT RUN            |
| P-05 | Tap-to-Focus & Vernier EV     | Reticle lock, 4.5s contact-pause EV  | NOT RUN            |
| P-06 | Pinch Zoom & Camera Flip      | Smooth zoom, 180° rotation           | NOT RUN            |
| P-07 | Settings & High-Res Gating    | High-Res toggle disabled; <= 12.9 MP | NOT RUN            |
| P-08 | CPU Control Lab Execution     | Identity PASS, Gaussian texture FAIL | NOT RUN            |
| P-09 | Normal App Coexistence        | Normal app & retained photos intact  | NOT RUN            |
| P-10 | Diagnostics & Privacy         | Offline JSON, opt-in metrics only    | NOT RUN            |
+--------------------------------------------------------------------------------------------------+
```

### 3.1 Strict Evidence Rules
1. Every step must be scored strictly as **`PASS`**, **`FAIL`**, or **`BLOCKED`** based on actual hardware observations.
2. Under no circumstances will a step be marked `PASS` if the test was skipped, inferred, or run on an emulator.
3. If device heating or driver crashes occur, they must be recorded in the test report with exact device model and Android OS version.
