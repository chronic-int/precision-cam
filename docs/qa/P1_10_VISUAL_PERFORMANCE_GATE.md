# Precision Cam — P1.10 Visual, Performance & Compatibility Gate

**Document Status:** Approved P1.10 QA & Performance Verification Protocol (Agent B — Antigravity)
**Version:** 1.1 — 2026-10-20 (Technical Alignment with Codex Reference `5386a88`)
**Aligned Evidence:** `docs/coordination/evidence/p19-emulator/` (`validation-local.json`, `validation-ci.json`), `docs/coordination/evidence/p110-p111/` (`android-api29-observations-final.json`, `validation-local-final.json`), `docs/coordination/P1_10_RESOLUTION_PERFORMANCE_REPORT.md`
**Owner:** Antigravity (UX, QA & Performance Design Lead)
**Technical Lead:** Codex

---

## 1. Frame-Budget Expectations & User-Visible Latency Taxonomy

A common pitfall in Android camera development is conflating **Compose UI rendering frame rate** with **Camera sensor preview frame rate**.

In Android CameraX, the camera preview stream is piped directly into a native `SurfaceView` or `TextureView` via hardware buffers, completely bypassing the Compose layout and drawing hierarchy. A Compose UI rendering at 120 Hz can accompany a camera preview stuttering at 15 fps due to sensor exposure bottlenecks; conversely, a heavy UI recomposition hiccup does not interrupt CameraX frame delivery. Furthermore, TextureView presentation interacts with the UI render pipeline, and sensor timestamps on emulators may be implausible; neither UI frame metrics nor Camera2 timestamps alone certify presentation FPS.

The following table defines the **target taxonomy and frame-budget expectations** (design targets, not measured achievements):

```
+--------------------------------------------------------------------------------------------------+
| FIVE DISTINCT LATENCY DOMAINS & FRAME BUDGET TARGETS (DESIGN TAXONOMY)                           |
+--------------------------------------------------------------------------------------------------+
| Latency Domain         | Definition & Measurement Point  | Budget Target   | Verification Method |
+------------------------+---------------------------------+-----------------+---------------------+
| 1. UI Touch Response   | Touch down event to shutter core| <= 16.6 ms      | Compose UI test /   |
|    Latency (Target)    | visual compression (1 frame@60Hz)| (target: <8ms)  | Macrobenchmark      |
+------------------------+---------------------------------+-----------------+---------------------+
| 2. Preview Frame       | Steady-state CameraX preview    | 30.0 fps steady | Surface buffer      |
|    Delivery (Target)   | frame delivery to PreviewView   | (33.3 ms/frame) | timestamp cadence   |
+------------------------+---------------------------------+-----------------+---------------------+
| 3. Sensor Acquisition  | Sensor exposure duration from   | <= 120 ms       | CameraCaptureResult |
|    Latency (Target)    | shutter dispatch to readout     | (bright daylight| EXIF exposure time  |
+------------------------+---------------------------------+-----------------+---------------------+
| 4. Image Processing    | Post-readout pipeline duration  | <= 150 ms       | Coroutine execution |
|    Duration (Target)   | (Ordinary Natural JPEG)         | (device bounded)| clock time          |
+------------------------+---------------------------------+-----------------+---------------------+
| 5. Media Publication   | Disk I/O & MediaStore insert to | <= 200 ms       | File completion /   |
|    Latency (Target)    | gallery thumbnail display       |                 | ContentResolver time|
+--------------------------------------------------------------------------------------------------+
```

### 1.1 Compose Overdraw & Recomposition Hygiene
To maintain responsive UI interaction during active preview:
1. **Strict Prohibition of Real-Time Blur Shaders:**
   - `Modifier.blur()` and multi-pass Gaussian blur shaders are **strictly prohibited** anywhere on the camera screen.
   - All glass panels must use pre-blended solid color alphas (`CamColors.Glass = Color(0xD9121614)`) with a `0.75.dp` hairline border.
2. **Recomposition Isolation:**
   - Shutter compression animation (`coreScale`) is isolated within the `Shutter()` composable using `Modifier.scale()` to avoid recomposing the entire capture deck or parent `CameraScreen`.
   - Viewfinder reticle animations (`edge`, `alpha`) are rendered directly inside `Canvas()` rather than triggering Compose layout recalculations.
3. **Validated Workload Budgets:**
   - Resource limits must be governed by measured budgets (`WorkloadBudget.assess()`), not arbitrary RAM or core-count heuristics.

---

## 2. Voluntary Feedback Journey & Diagnostic Reporting

### 2.1 The Android 6–9 Compatibility Reality
Precision Cam defines `minSdk = 23` (Android 6.0 Marshmallow) and `compileSdk = 37`.
- **Factual Status:** On API 28, the camera runtime remains **OPEN / BLOCKED** (unverified on hardware). Only storage and feedback fixture unit tests passed on API 28 emulators (`PhotoRepositoryTest`, `FeedbackReportTest`). Physical testing on Android 6.0–9.0 (API 23–28) has **NOT** been executed due to lack of physical legacy test devices.
- **Truthful Claim:** This status must **never** be represented as either "universal compatibility" or "unsupported legacy." It must be documented honestly as **`PHYSICAL COMPATIBILITY UNVERIFIED`**.

### 2.2 User-Facing Feedback Reporting Topics
To support voluntary user troubleshooting, the voluntary feedback panel plans guided triage across eight common user-facing topics:
1. "Camera fails to open" (Camera notice / binding state)
2. "Preview screen is black" (SurfaceView binding state)
3. "Photo is not saved" (Storage capacity / saving state)
4. "App becomes slow / laggy" (Thermal state / frame pacing)
5. "Unexpected device heating" (Thermal status / cooling lockout)
6. "Image is blurred / out of focus" (Focus mode / AF report)
7. "Flash or zoom unavailable" (Advertised capability support)
8. "Installation / update failure" (Package version / ABI)

### 2.3 Strict Privacy & Offline-First Guarantees
- **No Automatic Network Calls:** Precision Cam contains zero telemetry SDKs, zero crash-reporting daemons, and one network use since 0.7.0: `UpdateCheck` reads the newest version number from the project's site once a day, sends nothing about the owner or the phone, and can be switched off.
- **Complete User Inspection:** The user sees the full formatted diagnostic JSON report directly on screen before choosing to share it via Android Sharesheet.
- **Excluded PII:** Reports strictly exclude personal photos, device serial numbers, IMEI/MAC addresses, GPS coordinates, local file paths, unredacted EXIF headers, or system logcat dumps.
- **Opt-In Capture Metrics:** Capture measurements (dimensions, bytes, relative timing) are gated behind an unchecked checkbox (`include = false` by default).

---

## 3. Visual Acceptance Matrix: Reconciled Evidence vs. Hardware Reality

The following matrix reconciles automated test execution with real-world physical and owner acceptance truth:

```
+--------------------------------------------------------------------------------------------------+
| VISUAL & PERFORMANCE ACCEPTANCE MATRIX (FACTUAL RECONCILIATION)                                  |
+--------------------------------------------------------------------------------------------------+
| Test ID | Criterion Description          | Target Standard    | Emulator Status | Physical Status|
+---------+--------------------------------+--------------------+-----------------+----------------+
| VP-01   | Viewfinder Proportions (4:3)   | True FIT_CENTER    | PASS (API 29)   | NOT RUN        |
|         |                                |                    | BLOCKED (API 28)|                |
| VP-02   | Symmetrical Letterboxing       | No crop / stretch  | PASS (API 29)   | NOT RUN        |
| VP-03   | Shutter Mechanical Touch       | Scale 0.88f spring | PASS (API 29)   | NOT RUN        |
| VP-04   | Zero-Blackout Frame Pulse      | 90ms white border  | PASS (API 29)   | NOT RUN        |
| VP-05   | Gallery Squircle Thumbnail     | Real decoded JPEG  | PASS (API 29)   | NOT RUN        |
| VP-06   | Rangefinder Reticle Spring     | 56dp -> 44dp       | PASS (API 29)   | NOT RUN        |
| VP-07   | Contextual EV Drag Scrubber    | Verified step/range| PASS (API 29)   | NOT RUN        |
| VP-08   | Zoom Gesture Coalescing        | Pinch + Slider     | PASS (API 29)   | NOT RUN        |
| VP-09   | Touch Target Dimensions        | >= 48.dp all btns  | PASS (API 29)   | NOT RUN        |
| VP-10   | Contrast Ratio (Sunlight)      | Physical contrast  | NOT RUN (Synth  | NOT RUN        |
|         |                                | in bright sunlight | math only)      |                |
| VP-11   | Dynamic Font Scaling (200%)    | 200% font scale    | NOT RUN (Node   | NOT RUN        |
|         |                                | visual layout      | test at 100%)   |                |
| VP-12   | TalkBack Spoken Voice          | Real spoken audio  | NOT RUN (Node   | NOT RUN        |
|         |                                | announcement audit | sem only)       |                |
| VP-13   | Voluntary Privacy Feedback     | Clean JSON export  | PASS (API 28/29)| NOT RUN        |
| VP-14   | Owner Aesthetic Acceptance     | Visual acceptance  | UNDER REVIEW    | NOT RUN        |
+--------------------------------------------------------------------------------------------------+
```

### 3.1 Truth in Reporting Declarations
- **API 28 Camera Runtime:** Remains **`OPEN / BLOCKED`**. Only storage and feedback fixtures were executed on API 28.
- **Physical Sunlight Legibility (`VP-10`):** Marked **`NOT RUN`**. Synthetic mathematical ratios do not certify real-world screen legibility under sunlight.
- **Font Scaling at 200% (`VP-11`):** Marked **`NOT RUN`**. Native Android accessibility node checks were run at default font scale.
- **Spoken TalkBack Voice (`VP-12`):** Marked **`NOT RUN`**. Accessibility semantics nodes were verified in automated tests; real spoken audio announcements have not been audited on physical hardware.
- **Owner Aesthetic Review (`VP-14`):** Marked **`UNDER REVIEW`**. Passing automated Android UI tests confirms component presence and geometry, not human visual acceptance.
