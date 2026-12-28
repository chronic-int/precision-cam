# Precision Cam — P1.12 Physical-Device Test Script (20–30 Minute Protocol)

**Document Status:** Approved P1.12 QA Protocol (Agent B — Antigravity)
**Date:** 2026-10-20
**Canonical Codex HEAD:** `32af956647cb620399713e288debe4ebea962498`
**Tested Source:** `437200c4e9f8ac8923cd3e3e3ff46e7d46030576`
**Target Duration:** 20–30 Minutes
**Target Audience:** Product Owner / Test Lead

---

## 1. Safety, Privacy & Preparation Rules

> [!IMPORTANT]
> **Cardinal Rules for the Physical Test Session:**
> 1. **Zero Data Loss / Do NOT Uninstall Normal App:** Do **not** uninstall `com.precisioncam.app`. Camera Lab (`com.precisioncam.app.lab`) and CPU Lab (`com.precisioncam.neurallab`) use separate package identities and co-install peacefully alongside the normal app.
> 2. **Certificate Mismatch Protection:** Different build environments (CI vs local developer keystores) produce different debug certificates. If `adb install` reports `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, **stop and preserve data**. Never uninstall an existing application to force a mismatched-certificate update.
> 3. **API Level Boundaries:** Normal camera and Camera Lab run on Android 6.0+ (API 23+). The CPU Lab requires Android 7.0+ (API 24+) due to LiteRT 2.3 runtime requirements and cannot install on API 23.
> 4. **Zero Private Data Collection:** Do **not** capture or export photographs containing faces, personal identity, sensitive documents, or location data. Use neutral test targets (bookshelf, textured desk, plant, color chart).
> 5. **Zero Automated Network Uploads:** The application contains zero telemetry SDKs and no internet permission. Diagnostic sharing is strictly offline-first via Android Sharesheet.
> 6. **No Force-Killing During Media Save:** Never swipe away the app while the circular saving spinner is active on the gallery thumbnail.

---

## 2. Test Execution Checklist (Step-by-Step)

```
+--------------------------------------------------------------------------------------------------+
| 20–30 MINUTE PHYSICAL DEVICE TEST TIMELINE (LABORATORY PRIORITY)                                 |
+--------------------------------------------------------------------------------------------------+
| Phase | Duration | Scope                                        | Target Application             |
+-------+----------+----------------------------------------------+--------------------------------+
| P-00  | 2 mins   | Certificate Check & Coexistence Preparation  | ADB / Package Manager          |
| P-01  | 2 mins   | Camera Lab Installation (Safe Side-by-Side)  | com.precisioncam.app.lab       |
| P-02  | 2 mins   | Camera Lab Permission Grant                  | com.precisioncam.app.lab       |
| P-03  | 3 mins   | Live Viewfinder Preview (Rear & Front)       | com.precisioncam.app.lab       |
| P-04  | 3 mins   | Natural Capture & Independent Album Save     | com.precisioncam.app.lab       |
| P-05  | 3 mins   | Tap-to-Focus & Contextual EV Contact Hold    | com.precisioncam.app.lab       |
| P-06  | 2 mins   | Zoom Scaling & Camera Flip Axis              | com.precisioncam.app.lab       |
| P-07  | 3 mins   | Internal Settings & High-Res Gating Check    | com.precisioncam.app.lab       |
| P-08  | 4 mins   | CPU Control Lab Execution (API >= 24)        | com.precisioncam.neurallab     |
| P-09  | 3 mins   | Normal App Coexistence & Data Preservation   | com.precisioncam.app           |
| P-10  | 2 mins   | Technical Info & Privacy-Safe Feedback       | com.precisioncam.app.lab       |
+--------------------------------------------------------------------------------------------------+
```

---

### Step 0: Certificate Check & Coexistence Preparation (2 mins)
- **Action:** Check the debug certificate of the test APK against the installed app before pushing:
  ```sh
  # For local developer bundles:
  # Certificate SHA256: 80cbe446281e9e20c9b84c7881125994eefd49346888a08e8094940e65132d04
  # For CI build artifacts:
  # Certificate SHA256: 0fc0c53de3af1804e94cb36d3fc242e6ed1d82cb11fc0a7e18f531c7237325c2
  ```
- **Expected Behavior:** Verify target device serial via `adb devices`.
- **Pass Criteria:** Target device is recognized and unauthorized generic targets are avoided.
- **Prohibited Action:** Do not uninstall `com.precisioncam.app` or force-install with `-d` across certificate mismatches.

---

### Step 1: Camera Lab Installation (2 mins)
- **Action:** Install the isolated Camera Lab APK:
  ```sh
  adb install -r app/build/outputs/apk/lab/app-lab.apk
  # Target: com.precisioncam.app.lab, versionCode 5, 0.1.12-p1-lab-dev
  ```
- **Expected Behavior:** Camera Lab installs cleanly with its own launcher icon displaying `"Precision Cam Lab"`.
- **Pass Criteria:** Installation returns `Success`. Normal app launcher icon remains intact.
- **Evidence:** Terminal output `Success`.
- **Prohibited Action:** Do not overwrite the normal app package.

---

### Step 2: Camera Lab Permission Flow (2 mins)
- **Action:** Launch "Precision Cam Lab". Observe permission handling.
- **Expected Behavior:** `CameraRecovery` screen renders with lab indicator. Tapping "Grant camera access" prompts standard Android OS permission dialog. Upon granting, the viewfinder transitions immediately to live preview.
- **Pass Criteria:** Permission grant activates camera stream within 1.5 seconds.
- **Evidence:** Visual observation of live preview in Camera Lab.
- **Prohibited Action:** Do not grant external storage permissions (scoped storage is used).

---

### Step 3: Rear & Front Viewfinder Framing (3 mins)
- **Action:** Point at a neutral, structured test scene. Inspect edge-to-edge preview. Switch to front camera.
- **Expected Behavior:**
  - Viewfinder maintains exact 4:3 aspect ratio (`FIT_CENTER`) with symmetrical black letterboxes on 20:9 displays.
  - Zero stretching or edge distortion.
  - Front camera preview is mirrored naturally for selfie framing.
- **Pass Criteria:** Framing matches physical sensor field of view without cut-off borders.
- **Evidence:** Visual inspection of horizontal and vertical framing edges.
- **Prohibited Action:** Do not attempt full-screen pinch stretch.

---

### Step 4: Natural Capture & Independent Album Save (3 mins)
- **Action:** Tap the shutter button in Camera Lab.
- **Expected Behavior:**
  - Shutter core compresses smoothly on touch-down (`0.88f` scale).
  - Exposure completion emits an instantaneous `90ms` white inset frame border pulse (zero blackout).
  - Gallery thumbnail displays a rotating progress ring during background writing.
  - Captured photo is saved to `Pictures/Precision Cam Lab` album with `PCLAB_` filename prefix.
- **Pass Criteria:** Photo is saved to disk and thumbnail updates in Camera Lab without affecting normal app gallery.
- **Evidence:** File created in `Pictures/Precision Cam Lab/PCLAB_*.jpg`.
- **Prohibited Action:** Never force-kill the app while the circular saving spinner is active.

---

### Step 5: Focus & Contextual EV Contact Hold (3 mins)
- **Action:** Tap near the center of the viewfinder. Hold finger down on the contextual EV slider for 5 seconds, then drag up/down and release.
- **Expected Behavior:**
  - Gold Rangefinder Reticle centers on tap point with animated edge contraction (`56.dp` -> `44.dp`).
  - Contextual vertical EV slider appears adjacent to the reticle.
  - Inactivity timer **pauses while finger is touching the screen**, dismissing only 4.5s after release.
  - Dragging adjusts exposure smoothly via verified step/range.
- **Pass Criteria:** Exposure updates smoothly on hardware; slider does not disappear under a stationary finger.
- **Evidence:** Reticle lock color changes (Gold -> Sage on success).
- **Prohibited Action:** Do not tap rapidly in bursts.

---

### Step 6: Zoom Scaling & Camera Flip Axis (2 mins)
- **Action:** Perform a two-finger pinch-to-zoom gesture on the viewfinder. Tap the camera flip button.
- **Expected Behavior:**
  - Pinch zoom smoothly scales preview digital zoom from `1.0×` upward without command flooding.
  - Camera switch icon performs a fluid 180° rotation on touch; viewfinder cross-fades cleanly to front camera.
- **Pass Criteria:** Zoom scales without camera driver crashes; camera switch completes in `< 1.2s`.
- **Evidence:** Zoom pill reflects current magnification.

---

### Step 7: Internal Settings & High-Res Gating Check (3 mins)
- **Action:** Open Quick Settings (`[v]`). Enable "Local experiments" and "Bound-resolution telemetry".
- **Expected Behavior:**
  - Telemetry displays negotiated preview vs JPEG dimensions.
  - **High-Resolution Mode:** Clearly marked as **`NOT IMPLEMENTED / UNVERIFIED`** with the toggle disabled and blockers explained.
  - Negotiated JPEG resolution reflects physical stream bounds (<= 12.9 MP ceiling).
- **Pass Criteria:** High-Resolution toggle remains disabled; no fake 50MP/200MP claims.
- **Evidence:** Visual confirmation that High-Res toggle is disabled.
- **Prohibited Action:** Do not attempt to force-enable high-resolution mode.

---

### Step 8: CPU Control Lab Execution (API >= 24) (4 mins)
- **Action:** On devices with Android 7.0+ (API >= 24), install and launch the CPU Lab:
  ```sh
  adb install -r lab/neural/build/outputs/apk/debug/neural-debug.apk
  # Target: com.precisioncam.neurallab, versionCode 1, 0.1.12-cpu-lab-dev
  ```
- **Expected Behavior:**
  - App launches with controls initially disabled.
  - Explicitly toggle "Enable controls" and tap "Run Identity". Expect: Reference PASS, Change: 0.0.
  - Tap "Run Gaussian Blur". Expect: Reference PASS, Texture Gate: FAIL.
  - Rotate device / recreate activity: Session opt-in clears safely.
- **Pass Criteria:** Both analytic controls complete execution without crashing; Gaussian texture FAIL is documented honestly.
- **Evidence:** Log execution time in ms (e.g. ~8-15 ms).
- **Prohibited Action:** Do not claim that CPU controls enhance camera image quality.

---

### Step 9: Normal App Coexistence & Data Preservation (3 mins)
- **Action:** Close the experimental labs. Launch the original production camera app (`com.precisioncam.app`).
- **Expected Behavior:**
  - Normal camera opens cleanly without permission prompts or crashes.
  - All pre-existing photos and retained private media remain completely intact.
  - Live preview runs smoothly in standard Natural JPEG mode.
- **Pass Criteria:** Normal app is completely unaffected by Camera Lab and CPU Lab installations.
- **Evidence:** Visual confirmation of pre-existing normal app photos.
- **Prohibited Action:** Do not wipe app storage.

---

### Step 10: Technical Info & Voluntary Feedback (2 mins)
- **Action:** In Camera Lab, open "Technical information" and "Voluntary feedback".
- **Expected Behavior:**
  - Technical sheet displays app version (`0.1.12-p1-lab-dev`), preview dimensions, and JPEG dimensions.
  - Voluntary feedback sheet displays formatted offline diagnostic JSON.
  - Capture measurements are unchecked by default (`opt-in`).
- **Pass Criteria:** Zero network activity; diagnostic JSON is strictly privacy-safe (no PII/GPS/photos).
- **Evidence:** Visual confirmation of diagnostic JSON structure.
