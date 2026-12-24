# Precision Cam — P1.12 Premium Visual Polish & Experimental UX Handoff

**Document Status:** Approved P1.12 Design Handoff (Agent B — Antigravity)
**Date:** 2026-10-20
**Repository:** `chronic-int/precision-cam`
**Branch:** `p1/antigravity-camera-ux`
**Canonical Codex HEAD:** `32af956647cb620399713e288debe4ebea962498`
**Tested Source:** `437200c4e9f8ac8923cd3e3e3ff46e7d46030576`
**Integrated Baseline:** `integration/p0` at `f816d8bd8882da40a003a1a387883fffa99fbf71`
**Target Modules:** `app/src/main/kotlin/com/precisioncam/app/ui/`, `app/src/lab/`
**Owner:** Antigravity (Product Design & QA Lead)
**Technical Lead:** Codex

---

## 1. Executive Summary & Three-App Architecture

Precision Cam's P1.12 sprint establishes a strictly isolated **three-application architecture** to enable rapid experimental validation without destabilizing the verified production baseline:

```
+--------------------------------------------------------------------------------------------------+
| P1.12 THREE-APPLICATION EXPERIMENTAL ARCHITECTURE                                                |
+--------------------------------------------------------------------------------------------------+
| Application Variant        | Package Identifier           | Version & Code       | MinSdk        |
+----------------------------+------------------------------+----------------------+---------------+
| 1. Normal Production Camera| com.precisioncam.app         | 0.1.12-p1-dev (5)    | API 23        |
| 2. Camera Laboratory       | com.precisioncam.app.lab     | 0.1.12-p1-lab-dev (5)| API 23        |
| 3. Android CPU Neural Lab  | com.precisioncam.neurallab   | 0.1.12-cpu-lab-dev(1)| API 24        |
+--------------------------------------------------------------------------------------------------+
```

### Safety & Isolation Guarantees:
1. **Zero Normal-App Data Ingress:** Camera Lab operates under its own isolated package namespace (`com.precisioncam.app.lab`), writes `PCLAB_` filenames to `Pictures/Precision Cam Lab`, and uses its own FileProvider authority (`com.precisioncam.app.lab.retained`). It **never** reads or migrates retained photographs from the normal app.
2. **Explicit Prohibition on Uninstallation:** Testers and owners must **never uninstall the normal app** to test experimental variants. All three applications can be co-installed side-by-side on devices running API 24+. (Note: Devices on API 23 can run Normal and Camera Lab, but cannot install the API 24 CPU Lab).
3. **Certificate Mismatch Protection:** Ephemeral CI debug certificates differ from local developer keystores. If an installation reports `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, testers must **stop and preserve data**, rather than uninstalling to force an update.

---

## 2. Status of Implemented Work vs. Proposed Visual Polish

To ensure absolute engineering clarity, Antigravity explicitly distinguishes between **runtime-verified foundation work implemented by Codex** and **proposed visual polish specifications**:

```
+--------------------------------------------------------------------------------------------------+
| IMPLEMENTED RUNTIME WORK vs. PROPOSED VISUAL POLISH                                              |
+--------------------------------------------------------------------------------------------------+
| Feature Area           | Implementation Status in Source (437200c)    | Proposed Visual Polish   |
+------------------------+----------------------------------------------+--------------------------+
| Contextual EV Scrubber | IMPLEMENTED: 4.5s contact-pause timer; single| Proposed vernier optical |
|                        | accessible node semantics (ff2c609, 5386a88) | gauge tick-mark styling  |
+------------------------+----------------------------------------------+--------------------------+
| Top Bar & Telemetry    | IMPLEMENTED: Non-urgent notices moved to top;| Proposed integrated      |
|                        | bound-resolution telemetry in Lab (2c10142)  | "Obsidian Capsule" pill  |
+------------------------+----------------------------------------------+--------------------------+
| Shutter & Capture Deck | IMPLEMENTED: 76dp two-piece mechanical press;| Proposed subdued mode    |
|                        | 180° camera flip; static "PHOTO" mode label  | label typography (11.sp) |
+------------------------+----------------------------------------------+--------------------------+
| Gallery Thumbnail      | IMPLEMENTED: IO-thread decoding <= 256px;    | Proposed 140ms scale-in  |
|                        | circular saving ring; amber "!" retained mark| publication transition   |
+------------------------+----------------------------------------------+--------------------------+
| Notification Deck      | IMPLEMENTED: Top transient chips; persistent | Proposed layout split to |
|                        | bottom alerts for storage/capture failure    | eliminate all overlap    |
+--------------------------------------------------------------------------------------------------+
```

---

## 3. Five Concrete Compose-Ready Visual Polish Specifications

These five visual improvements represent the design targets for the next implementation increment. They do not alter CameraX runtime logic or capture dispatch:

### Improvement 1: Unified Top Telemetry Capsule ("The Obsidian Capsule")
**Target File:** `app/src/main/kotlin/com/precisioncam/app/ui/CameraScreen.kt`
- **Design Intent:** Replace loose top icons with a centered, rounded glass capsule (`CamColors.Glass`) displaying active verified runtime state: `[ NATURAL · JPEG · <Actual MP> ]`.
- **Truth Rule:** The megapixel label must reflect **actual negotiated JPEG dimensions** from `CaptureMeasurements.photoDimensions` (e.g. `12.2 MP`), **never** an invented fallback ceiling of 12.9 MP when dimensions are unknown. If dimensions are null, display format only: `[ NATURAL · JPEG ]`.
- **Compose Guidance:** A 34.dp rounded container (`RoundedCornerShape(17.dp)`) with `0.75.dp` hairline border, flanked symmetrically by a 48.dp Flash button (left) and Quick Settings chevron / Archive indicator (right).

### Improvement 2: Subdued Mode Label Typography
**Target File:** `app/src/main/kotlin/com/precisioncam/app/ui/CameraControls.kt`
- **Design Intent:** Subdue the heavy bold green `"PHOTO"` text above the shutter into quiet, elegant typography (`11.sp`, `CamColors.Secondary.copy(alpha = 0.7f)`, `letterSpacing = 2.sp`).
- **Compose Guidance:** Positioned within the lower 104.dp letterbox deck, preserving visual dominance for the 4:3 viewfinder.

### Improvement 3: Gallery Thumbnail Publication Choreography
**Target File:** `app/src/main/kotlin/com/precisioncam/app/ui/CameraControls.kt`
- **Design Intent:** Replace abrupt thumbnail pop with a smooth `140ms` spring scale transition (`0.92f` -> `1.0f`) using `animateFloatAsState`.
- **Compose Guidance:** Animate scale upon receiving non-null thumbnail bitmap from `PhotoThumbnail.load()`, maintaining `1.5.dp` `CamColors.Sage` progress indicator during `MediaSavingState.WRITING`.

### Improvement 4: Precision Vernier EV Scrubber
**Target File:** `app/src/main/kotlin/com/precisioncam/app/ui/CameraViewfinder.kt`
- **Design Intent:** Refine the contextual EV slider into a compact vernier scale (`44.dp × 104.dp`) with subtle tick marks indicating verified rational steps from `ExposureCompensation`.
- **Compose Guidance:** Retain Codex's implemented 4.5s contact-pause timer and single-node accessible semantics (`clearAndSetSemantics`).

### Improvement 5: Separated Notification Deck
**Target File:** `app/src/main/kotlin/com/precisioncam/app/ui/CameraScreen.kt`
- **Design Intent:** Strictly separate transient feedback from critical system alerts:
  - Non-urgent notices (`"Focused"`, `"Ready"`) dock below the top capsule (`Alignment.TopCenter`).
  - Critical errors (`CaptureOutcome.Failed`, storage full, thermal lockout) remain anchored above the capture deck (`Alignment.BottomCenter`).

---

## 4. Experimental Features UX & Truth in Labeling

```
+--------------------------------------------------------------------------------------------------+
| EXPERIMENTAL FEATURES UX CONTRACTS & GATING                                                      |
+--------------------------------------------------------------------------------------------------+
| Feature Area           | Implementation Reality in Source (437200c)   | Permitted UI Representation      |
+------------------------+----------------------------------------------+----------------------------------+
| Standard Ordinary JPEG | IMPLEMENTED: CameraX 4:3 JPEG up to 12.9 MP  | Active Default Badge:            |
| (Production Baseline)  | ceiling (JpegCapturePolicy.MAX_PIXELS)       | [ NATURAL · JPEG · 12.2 MP ]     |
+------------------------+----------------------------------------------+----------------------------------+
| High-Resolution Capture| NOT IMPLEMENTED: CameraX slow / Camera2 UHR  | DISABLED ACTION in Settings.     |
| (ADR HR-01)            | not qualified; 34MB fixture is I/O test only | Marked "NOT IMPLEMENTED /        |
|                        | without photographic high-res evidence       | UNVERIFIED". No 50MP/200MP HUD.  |
+------------------------+----------------------------------------------+----------------------------------+
| Android CPU Neural Lab | EXPERIMENTAL: Genuine LiteRT 2.3 CPU control | ISOLATED LAB APP ONLY.           |
| (lab:neural)           | inference (identity ~8.6ms, blur ~8.7ms).    | Never shown in camera HUD.       |
|                        | NO trained denoiser; NO GPU/NPU; NO camera   | Explicitly marked "Analytic      |
|                        | capture integration; blur FAILS texture gate | Controls: No Image Enhancement"  |
+------------------------+----------------------------------------------+----------------------------------+
| Thermal Throttling     | IMPLEMENTED: SEVERE throttles experiments;   | Ephemeral warning pill; capture  |
|                        | CRITICAL blocks capture entirely             | blocked if CRITICAL              |
+--------------------------------------------------------------------------------------------------+
```

### Critical Truth Declarations:
1. **High-Resolution Investigation:** High-resolution capture is **NOT IMPLEMENTED**. In Camera Lab settings, the high-resolution toggle must remain **disabled** with clear diagnostic text explaining that physical sensor remosaic adapters are unverified. The 34 MB file-first transfer fixture tested in CI is a memory/IO stress test, **not** photographic high-resolution evidence.
2. **Android Neural Controls:** The CPU laboratory (`com.precisioncam.neurallab`) proves genuine LiteRT 2.3 CPU execution of Conv2D operators on Android. However, these are **authored analytic controls (identity and Gaussian blur)**, **NOT** trained photographic enhancements. Gaussian blur deliberately attenuates high frequencies and fails the texture gate. The UI will **never** claim neural enhancement, AI de-noising, or super-resolution based on these controls.
3. **No Unconditional Timing or Hardware Guarantees:** UI specifications must not promise universal shutter-to-exposure latencies, guaranteed EXIF fields across all vendor drivers, or automatic profile recovery without passing active generation gates.
