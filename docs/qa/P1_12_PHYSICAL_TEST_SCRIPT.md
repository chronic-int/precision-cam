# Precision Cam — P1.12 Physical-Device Test Script (20–30 Minute Protocol)

**Document Status:** Approved P1.12 QA Protocol (Agent B — Antigravity)  
**Session Window:** ~17:00 Africa/Maputo (2026-10-20)  
**Target Build:** `com.precisioncam.app` (`0.1.10-p1-dev`, versionCode 4)  
**Integrated Baseline:** `integration/p0` at `f816d8bd8882da40a003a1a387883fffa99fbf71`  
**Execution Audience:** Product Owner / Test Lead  
**Target Duration:** 20–30 Minutes  

---

## 1. Safety, Privacy & Preparation Rules

> [!IMPORTANT]
> **Cardinal Rules for the Physical Test Session:**
> 1. **Zero Data Loss / No Uninstallation Required:** Do **not** uninstall existing apps or previous test APKs unless explicitly testing fresh-install migration. Precision Cam installs cleanly over prior builds (`versionCode 4 >= 3`).
> 2. **Zero Private Data Collection:** Do **not** capture or upload photographs containing faces, personal identity, sensitive documents, or location data. Use neutral test targets (bookshelf, textured desk, plant, color chart).
> 3. **Zero Automated Network Uploads:** The application contains zero telemetry SDKs and no internet permission. Diagnostic sharing is strictly offline-first via Android Sharesheet.
> 4. **No Force-Killing During Media Save:** Never swipe away the app while the circular saving spinner is active on the gallery thumbnail.

---

## 2. Test Execution Checklist (Step-by-Step)

```
+--------------------------------------------------------------------------------------------------+
| 20–30 MINUTE PHYSICAL DEVICE TEST TIMELINE                                                       |
+--------------------------------------------------------------------------------------------------+
| Phase | Duration | Scope                                        | Critical Checkpoint            |
+-------+----------+----------------------------------------------+--------------------------------+
| P-01  | 2 mins   | Installation & App Coexistence               | Clean update, no crash         |
| P-02  | 2 mins   | First Launch & Camera Permission             | Immediate prompt & grant       |
| P-03  | 3 mins   | Live Viewfinder Preview (Rear & Front)       | 4:3 FIT_CENTER, no crop/stretch|
| P-04  | 4 mins   | Single Capture & Gallery Publication         | 90ms frame pulse, squircle save|
| P-05  | 3 mins   | Rangefinder Tap-to-Focus & Contextual EV     | 4.5s reticle, vernier drag     |
| P-06  | 3 mins   | Pinch-to-Zoom & Camera Flip Axis             | Smooth zoom, 180° flip         |
| P-07  | 3 mins   | Resolution Verification & EXIF Integrity     | JPEG <= 12.9 MP, no recompress |
| P-08  | 3 mins   | Ergonomics, Dark Neutrality & Sunlight       | Thumb reach, achromatic frame  |
| P-09  | 3 mins   | Perceived Latency & Rapid Capture            | Zero blackout, queue stability |
| P-10  | 3 mins   | Technical Info Sheet & Voluntary Feedback    | Honest dimensions, clean JSON  |
+--------------------------------------------------------------------------------------------------+
```

---

### Step 1: Installation & Coexistence (2 mins)
- **Action:** Install the debug APK via ADB or local package installer (`adb install -r app-debug.apk`).
- **Expected Behavior:** Package upgrades cleanly without signature conflict or data wiping. App icon appears on home launcher.
- **Pass Criteria:** App installs and launches without crashing (`FATAL EXCEPTION` absent).
- **Evidence:** Terminal output `Success` or Android installer completion prompt.
- **Prohibited Action:** Do not wipe app storage or uninstall before testing update coexistence.

---

### Step 2: First Launch & Permission Flow (2 mins)
- **Action:** Launch Precision Cam. Observe permission handling.
- **Expected Behavior:** If permission not granted, `CameraRecovery` screen renders with clean Obsidian styling: *"Precision Cam needs camera access"*. Tapping "Grant camera access" prompts the standard Android OS dialog. Upon granting, the viewfinder transitions immediately to live preview.
- **Pass Criteria:** Permission grant activates camera stream within 1.5 seconds.
- **Evidence:** Visual observation of smooth transition from recovery card to active viewfinder.
- **Prohibited Action:** Do not grant external storage permissions (Precision Cam uses MediaStore and scoped storage).

---

### Step 3: Rear & Front Viewfinder Framing (3 mins)
- **Action:** Point the camera at a structured subject (e.g. rectangular picture frame). Inspect edge-to-edge preview. Switch to front camera.
- **Expected Behavior:**
  - Viewfinder maintains exact 4:3 aspect ratio (`FIT_CENTER`) with symmetrical black letterboxes on 20:9 displays.
  - Zero stretching, distortion, or edge cropping.
  - Front camera preview is mirrored naturally for selfie framing.
- **Pass Criteria:** Framing matches physical sensor field of view without cut-off borders.
- **Evidence:** Note visual alignment of horizontal and vertical framing edges.
- **Prohibited Action:** Do not attempt full-screen pinch stretch (full bleed is prohibited to preserve 1:1 composition).

---

### Step 4: Photo Capture & Gallery Publication (4 mins)
- **Action:** Tap the 76.dp shutter button.
- **Expected Behavior:**
  - Shutter core compresses smoothly on touch-down (`0.88f` scale).
  - Exposure completion emits an instantaneous `90ms` white inset frame border pulse.
  - **Zero viewfinder blackout:** Viewfinder never turns black.
  - Gallery thumbnail displays a rotating `CamColors.Sage` circular progress ring during background writing.
  - Newly decoded thumbnail scales into the squircle thumbnail (`48.dp`).
  - Tapping thumbnail opens the photo in Google Photos or default system gallery.
- **Pass Criteria:** Photo is saved to `DCIM/PrecisionCam` (or standard Camera folder) and renders crisply.
- **Evidence:** Thumbnail updates to newly taken photograph.
- **Prohibited Action:** Never force-kill the app while the circular saving spinner is active.

---

### Step 5: Focus & Exposure Interaction (3 mins)
- **Action:** Tap near the center of the viewfinder, then tap near an edge. Drag the vertical EV slider up and down.
- **Expected Behavior:**
  - Gold Rangefinder Reticle centers on tap point with animated edge contraction (`56.dp` -> `44.dp`).
  - Contextual vertical EV slider appears adjacent to the reticle.
  - Dragging up brightens the scene smoothly; dragging down darkens.
  - Inactivity timer (4.5s) **pauses while finger is touching the screen**, dismissing only 4.5s after release.
- **Pass Criteria:** Exposure updates smoothly on hardware without preview freezing or stuttering.
- **Evidence:** Reticle lock color changes (Gold -> Sage on success, Amber if unconfirmed).
- **Prohibited Action:** Do not rapidly tap 20 times per second (gesture coalescing handles normal taps safely).

---

### Step 6: Zoom & Camera Switching (3 mins)
- **Action:** Perform a two-finger pinch-to-zoom gesture on the viewfinder. Tap the camera flip button.
- **Expected Behavior:**
  - Pinch zoom smoothly scales preview digital zoom from `1.0×` upward without command flooding.
  - Floating zoom pill updates in real time (e.g. `1.8×`).
  - Camera switch icon performs a fluid 180° rotation on touch; viewfinder cross-fades cleanly to front camera.
- **Pass Criteria:** Zoom scales without camera driver crashes; camera switch completes in `< 1.2s`.
- **Evidence:** Zoom pill reflects current magnification.
- **Prohibited Action:** Do not force-twist fingers beyond screen boundaries.

---

### Step 7: Captured Resolution & EXIF Integrity (3 mins)
- **Action:** Open the captured photograph in the system gallery app. Tap "Details" / "Info".
- **Expected Behavior:**
  - Dimensions reflect the negotiated 4:3 resolution bounded by **12.9 MP** (e.g., `4032 × 3024` = 12.2 MP).
  - EXIF metadata contains valid Make, Model, Exposure Time, ISO, Focal Length, and DateTime.
  - No lossy recompression artifacts or reduced bitrates.
- **Pass Criteria:** Resolution is `<= 12,900,000` pixels; EXIF orientation matches physical orientation.
- **Evidence:** Note pixel dimensions (e.g. `4032 x 3024`) and file size in MB.
- **Prohibited Action:** Do not alter EXIF tags in external editors before inspection.

---

### Step 8: UI Comfort, Ergonomics & Sunlight Legibility (3 mins)
- **Action:** Hold the phone in one hand (portrait). Test thumb reach to shutter, gallery, and switch. If daylight permits, check screen readability under ambient sun.
- **Expected Behavior:**
  - Lower capture console sits comfortably within the natural thumb sweep arc.
  - Dark surround (`CamColors.Void` / `#050706`) does not bias visual color perception.
  - Reticle and EV indicators remain visible against bright highlights.
- **Pass Criteria:** All capture controls can be operated single-handed without shifting grip.
- **Evidence:** Qualitative ergonomic score (Comfortable / Acceptable / Strained).
- **Prohibited Action:** Do not test in direct rain or hazardous physical conditions.

---

### Step 9: Perceived Latency & Rapid Capture (3 mins)
- **Action:** Capture 3 consecutive photographs spaced 1.5 seconds apart.
- **Expected Behavior:**
  - Touch-to-shutter response is instantaneous.
  - Inset frame pulse fires reliably for each shot.
  - Background saving queues requests cleanly without dropped frames or ANRs.
- **Pass Criteria:** All 3 captures saved successfully to disk without camera lockup.
- **Evidence:** Count of published photos in gallery matches shutter taps.
- **Prohibited Action:** Do not spam shutter while device is displaying thermal cooling notice.

---

### Step 10: Technical Info & Voluntary Feedback (3 mins)
- **Action:** Open Quick Settings (`[v]`), tap "Technical information". Inspect fields. Tap "Voluntary feedback".
- **Expected Behavior:**
  - Technical sheet displays app version (`0.1.10-p1-dev`), preview dimensions, JPEG dimensions, and sensor array.
  - Voluntary feedback sheet displays formatted offline diagnostic JSON.
  - Capture measurements are unchecked by default (`opt-in`).
  - Tapping "Share report..." triggers standard Android Sharesheet.
- **Pass Criteria:** Zero network activity without user action; JSON report is strictly privacy-safe (no PII/GPS/photos).
- **Evidence:** Visual confirmation of diagnostic JSON structure.
- **Prohibited Action:** Do not enter personal sensitive notes in the free-form text box.
