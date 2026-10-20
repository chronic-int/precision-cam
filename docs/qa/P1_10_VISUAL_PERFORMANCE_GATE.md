# Precision Cam — P1.10 Visual, Performance & Compatibility Gate

**Document Status:** Approved P1.10 QA & Performance Verification Protocol (Agent B — Antigravity)  
**Version:** 1.0 — 2026-10-20  
**Aligned Evidence:** `.verification/evidence/p19-emulator/` (`validation-local.json`, `validation-ci.json`), `docs/coordination/P1_PREMIUM_REDESIGN_REPORT.md`  
**Owner:** Antigravity (UX, QA & Performance Design Lead)  
**Technical Lead:** Codex  

---

## 1. Frame-Budget Expectations & User-Visible Latency Model

A common pitfall in Android camera development is conflating **Compose UI rendering frame rate** with **Camera sensor preview frame rate**. 

In Android CameraX, the camera preview stream is piped directly into a native `SurfaceView` or `TextureView` via hardware buffers, completely bypassing the Compose layout and drawing hierarchy. A Compose UI rendering at a silky 120 Hz can accompany a camera preview stuttering at 15 fps due to sensor exposure bottlenecks; conversely, a heavy UI recomposition hiccup does not interrupt CameraX frame delivery.

To establish precise, verifiable performance standards, Precision Cam enforces strict separation across **five distinct latency domains**:

```
+--------------------------------------------------------------------------------------------------+
| FIVE DISTINCT LATENCY DOMAINS & BUDGET TARGETS                                                   |
+--------------------------------------------------------------------------------------------------+
| Latency Domain         | Definition & Measurement Point  | Budget Target   | Verification Method |
+------------------------+---------------------------------+-----------------+---------------------+
| 1. UI Touch Response   | Touch down event to shutter core| <= 16.6 ms      | Compose UI test /   |
|    Latency             | visual compression (1 frame@60Hz)| (target: <8ms)  | Macrobenchmark      |
+------------------------+---------------------------------+-----------------+---------------------+
| 2. Preview Frame       | Steady-state CameraX preview    | 30.0 fps steady | SurfaceView buffer  |
|    Delivery            | frame delivery to PreviewView   | (33.3 ms/frame) | timestamp cadence   |
+------------------------+---------------------------------+-----------------+---------------------+
| 3. Sensor Acquisition  | Sensor exposure duration from   | <= 120 ms       | CameraCaptureResult |
|    Latency             | shutter dispatch to readout     | (bright daylight| EXIF exposure time  |
|                        |                                 | target: <33ms)  |                     |
+------------------------+---------------------------------+-----------------+---------------------+
| 4. Image Processing    | Post-readout pipeline duration  | <= 150 ms       | Coroutine execution |
|    Duration            | (JPEG compression / fusion)     | (Natural JPEG)  | clock time          |
+------------------------+---------------------------------+-----------------+---------------------+
| 5. Media Publication   | Disk I/O & MediaStore insert to | <= 200 ms       | File completion /   |
|    Latency             | gallery thumbnail display       |                 | ContentResolver time|
+--------------------------------------------------------------------------------------------------+
```

### 1.1 Compose Overdraw & Recomposition Hygiene
To ensure that slow devices maintain `<= 16.6 ms` UI responsiveness during active preview:
1. **Strict Prohibition of Real-Time Blur Shaders:**
   - `Modifier.blur()` and multi-pass Gaussian blur shaders are **strictly prohibited** anywhere on the camera screen.
   - All glass panels must use pre-blended solid color alphas (`CamColors.Glass = Color(0xD9121614)`) with a `0.75.dp` hairline border.
2. **Recomposition Isolation:**
   - Shutter compression animation (`coreScale`) must be isolated within the `Shutter()` composable using `Modifier.scale()` to avoid recomposing the entire capture deck or parent `CameraScreen`.
   - Viewfinder reticle animations (`edge`, `alpha`) must be rendered directly inside `Canvas()` rather than triggering Compose layout recalculations.
3. **Graceful Degradation on Low-Spec Hardware:**
   - If device RAM is `< 3 GB` or CPU cores `<= 4`, animation durations are automatically reduced (spring stiffness increased), and the Rule of Thirds grid skips canvas anti-aliasing passes without altering any layout geometry.

---

## 2. Voluntary Feedback Journey & Diagnostic Reporting

### 2.1 The Android 6–9 Compatibility Reality
Precision Cam defines `minSdk = 23` (Android 6.0 Marshmallow) and `compileSdk = 37`. 
- **Factual Status:** While pure JVM contract tests (134 tests) and emulator suites pass on API 28/29, **physical hardware testing on Android 6.0 through 9.0 (API 23–28) has NOT been executed due to lack of available legacy physical test devices.**
- **Truthful Claim:** This status must **never** be represented as either "universal compatibility" or "unsupported legacy." It must be documented honestly as **`PHYSICAL COMPATIBILITY UNVERIFIED`**.

### 2.2 Eight Concrete Diagnostic Failure Categories
To support users on unverified legacy hardware, the voluntary feedback panel provides guided triage across eight failure scenarios:

```
+--------------------------------------------------------------------------------------------------+
| GUIDED FEEDBACK REPORTING CATEGORIES                                                             |
+--------------------------------------------------------------------------------------------------+
| Category Code       | User-Facing Symptom           | Diagnostic Payload Collected               |
+---------------------+-------------------------------+--------------------------------------------+
| ERR_CAM_OPEN        | "Camera fails to open"        | CameraNotice, CameraState.lifecycle, error |
| ERR_PREVIEW_BLACK   | "Preview screen is black"     | SurfaceView binding state, previewDimens   |
| ERR_PHOTO_NOT_SAVED | "Photo is not saved"          | Storage free space, MediaSavingState       |
| ERR_APP_SLOW        | "App becomes slow / laggy"    | ThermalState, memory class, frame drops    |
| ERR_DEVICE_HEATING  | "Unexpected device heating"   | ThermalStatus, thermalBlocked flag, uptime |
| ERR_IMAGE_BLURRED   | "Image is blurred / out of focus" | FocusMode, AF state, minFocusDistance  |
| ERR_HARDWARE_UNAVAIL| "Flash or zoom unavailable"   | ZoomRange, FlashSupport on current gen     |
| ERR_INSTALL_UPDATE  | "Installation/update failure" | Package version, ABI architecture, minSdk  |
+--------------------------------------------------------------------------------------------------+
```

### 2.3 Strict Privacy & Offline-First Guarantees
- **No Automatic Network Calls:** Precision Cam contains zero telemetry SDKs, zero crash-reporting daemons, and zero internet permissions (`android.permission.INTERNET` is absent from `AndroidManifest.xml`).
- **Complete User Inspection:** The user sees the full formatted diagnostic JSON report directly on screen before choosing to share it.
- **Excluded PII:** Reports strictly exclude personal photos, device serial numbers, IMEI/MAC addresses, GPS coordinates, local file paths, unredacted EXIF headers, or system logcat dumps.
- **Opt-In Capture Metrics:** Capture measurements (resolution, ISO, exposure time) are gated behind an unchecked checkbox (`include = false` by default).

---

## 3. Visual Acceptance Matrix: Emulator Truth vs. Physical Hardware

To ensure absolute rigor, the acceptance matrix clearly distinguishes between **verified emulator pass results** and **outstanding physical/owner validations**:

```
+--------------------------------------------------------------------------------------------------+
| VISUAL & PERFORMANCE ACCEPTANCE MATRIX                                                           |
+--------------------------------------------------------------------------------------------------+
| Test ID | Criterion Description          | Target Standard    | Emulator Status | Physical Status|
+---------+--------------------------------+--------------------+-----------------+----------------+
| VP-01   | Viewfinder Proportions (4:3)   | True FIT_CENTER    | PASS (API 28/29)| NOT RUN        |
| VP-02   | Symmetrical Letterboxing       | No crop / stretch  | PASS (API 29)   | NOT RUN        |
| VP-03   | Shutter Mechanical Touch       | Scale 0.88f spring | PASS (API 29)   | NOT RUN        |
| VP-04   | Zero-Blackout Frame Pulse      | 90ms white border  | PASS (API 29)   | NOT RUN        |
| VP-05   | Gallery Squircle Thumbnail     | Real decoded JPEG  | PASS (API 29)   | NOT RUN        |
| VP-06   | Rangefinder Reticle Spring     | 56dp -> 44dp       | PASS (API 29)   | NOT RUN        |
| VP-07   | Contextual EV Drag Scrubber    | -2.0 to +2.0 EV    | PASS (API 29)   | NOT RUN        |
| VP-08   | Zoom Gesture Coalescing        | Pinch + Slider     | PASS (API 29)   | NOT RUN        |
| VP-09   | Touch Target Dimensions        | >= 48.dp all btns  | PASS (API 29)   | NOT RUN        |
| VP-10   | Contrast Ratio (Sunlight)      | >= 4.5:1 (glass)   | PASS (Synthetic)| NOT RUN        |
| VP-11   | Dynamic Font Scaling (200%)    | Zero layout crash  | PASS (API 29)   | NOT RUN        |
| VP-12   | TalkBack Accessibility Voice   | Correct semantics  | PASS (API 29)   | NOT RUN        |
| VP-13   | Voluntary Privacy Feedback     | Clean JSON export  | PASS (API 28/29)| NOT RUN        |
| VP-14   | Owner Aesthetic Acceptance     | Visual acceptance  | UNDER REVIEW    | NOT RUN        |
+--------------------------------------------------------------------------------------------------+
```

### 3.1 Status Declarations
- **Emulator Verification:** Automated test execution on `emulator-5580` (API 29) and `emulator-5582` (API 28) confirms zero UI regressions, correct touch bounds, functional EV scaling, and valid JSON report generation.
- **Physical Device Execution:** Marked **`NOT RUN / UNVERIFIED`**. Operational performance, physical tactile feel, camera sensor noise, and multi-lens camera switching must be validated on physical hardware prior to public release.
- **Owner Visual Review:** Marked **`UNDER REVIEW`**. Final aesthetic sign-off rests with the product owner.
