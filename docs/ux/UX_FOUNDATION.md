# Precision Cam — UX Foundation & Screen/State Architecture

**Document status:** P0 Supporting Deliverable — Final Review Revision (Prompt B — Antigravity)
**Version:** 1.1 — 2026-10-19
**Owner:** Antigravity (UX & Compatibility Lead)
**Aligned contracts:** `docs/product/PRODUCT_REQUIREMENTS.md`, `docs/product/EXPERIENCE_REQUIREMENTS.md`, `docs/architecture/SYSTEM_ARCHITECTURE.md`, `docs/architecture/CAPABILITY_CONTRACT.md`, `core/contracts`

---

## 1. Experience Philosophy & Core UX Promises

Precision Cam is designed as a **dependable, daily-driver optical instrument** first and an adaptive computational camera second:
1. **Viewfinder First, Chrome Last:** The live preview occupies the primary visual stage with zero obstructive stickers, social overlays, or marketing badges.
2. **One-Handed Thumb Ergonomics:** Over 90% of recurring capture interactions (shutter, mode switch, lens switch, camera flip, gallery check, EV scrub, and swipe-down Quick Settings) sit within the natural lower thumb arc in portrait and the grip-hand rail in landscape/tablet layouts.
3. **Strict Truthfulness in Every Control (`QA-05`):**
   - A control is visible and interactive **only** when its capability is `Support.VERIFIED` on the currently bound `cameraId` (never inferred from `HardwareLevel`) and its implementation exists in the current build.
   - Exposure completion (`CAPTURING`), background processing/writing (`SAVING`), and confirmed publication (`CaptureOutcome.Saved(contentUri)`) have distinct, non-misleading visual and accessible states.
   - When an advanced profile (`Precision Adaptive` or `Maximum Quality`) falls back to the single-frame `BASELINE_JPEG` route, the UI explicitly discloses the fallback (`FallbackReason`) rather than showing a placebo badge.

> [!NOTE]
> **P0 Specification Status:** All wireframes, state transitions, and layout adaptations in this document are **P0 design contracts for P1/MVP/1.0 implementation** and have not yet been executed or validated on physical devices (`NOT RUN` in P0).

---

## 2. Master Screen & State Map (`CameraState` to UI Mapping)

The UI is a deterministic projection of the immutable coordinator state (`CameraState`, `CameraCapabilities`, `PhotoDecision`, `RecordingState`, and `WorkloadBudget`).

```mermaid
stateDiagram-v2
    [*] --> CLOSED
    CLOSED --> AWAITING_PERMISSION : App Foreground (CAMERA missing)
    CLOSED --> DISCOVERING : App Foreground (CAMERA granted)
    AWAITING_PERMISSION --> DISCOVERING : Permission Granted
    AWAITING_PERMISSION --> AWAITING_PERMISSION : Denied (Show Rationale / Settings Button)
    DISCOVERING --> BINDING : Accessible Camera IDs Probed
    DISCOVERING --> ERROR : Empty cameraIdList / Hardware Absent
    BINDING --> PREVIEWING : Session Bound + First Frame Received
    BINDING --> ERROR : Baseline Bind Failed After Fallback
    PREVIEWING --> CAPTURING : Shutter Tap Accepted
    CAPTURING --> SAVING : Sensor Exposure Complete / Frames Acquired
    SAVING --> PREVIEWING : MediaStore IS_PENDING Cleared (Saved URI)
    SAVING --> ERROR : Write / Storage Full Failure (Recoverable Temp Held)
    PREVIEWING --> RECORDING : Video Record Start Event Confirmed
    RECORDING --> FINALIZING : Stop Tap / Background / Critical Thermal
    FINALIZING --> PREVIEWING : Muxing Complete (Foreground)
    FINALIZING --> SUSPENDED : Muxing Complete (Background)
    PREVIEWING --> SUSPENDED : App Backgrounded
    SUSPENDED --> DISCOVERING : App Foregrounded (Re-verify Grants & Capabilities)
```

### Complete State-to-Screen Matrix

| `CameraState` | Viewfinder Stage (Zone 2) | Top Bar (Zone 1) | Mode & Lens Bars (Zone 3) | Capture Deck (Zone 4) |
| :--- | :--- | :--- | :--- | :--- |
| `AWAITING_PERMISSION` | Calm dark card (`CamScrimHeavy`): explains offline local-only camera need; single CTA (`Grant Camera Access` or `Open App Settings` if permanently denied) | Settings icon active (for privacy/about inspection) | Visible as read-only context or dimmed; no mode switching prompts permission loops | Shutter disabled (`#68736D`); Gallery picker button remains usable via system photo picker if desired |
| `DISCOVERING` | Neutral dark surface with hairline border + subtle `"Inspecting camera capabilities…"` caption (if >200 ms) | Skeleton/disabled | Disabled until probe returns | Shutter disabled |
| `BINDING` | Cross-dissolve frosted blur over previous frame (on switch) or dark frame (cold start) | Populated from probed `CameraCapabilities` | Selected mode highlighted; lens pills populated from `VERIFIED` routes | Shutter disabled until **first preview frame** is rendered |
| `PREVIEWING` | Live `PreviewView` surface with active AF/AE tap target, swipe-down Quick Settings, and optional grid/level | Flash (if `VERIFIED`), Profile pill (`NAT`/`ADP`/`MAX`), Quick Settings | Active (`120 ms` debounced scrub); switching lens or mode triggers serialized rebind | Shutter enabled (`#F2F5F3`); Gallery and Camera Switch enabled |
| `CAPTURING` | Live preview + `90ms` border pulse on exposure end; night/long exposure shows countdown ring | Locked during exposure | Locked during exposure | Shutter scales to 85% (`#B4D6BE`); duplicate taps rejected |
| `SAVING` | **Live preview continues uninterrupted** (user can reframe/focus next shot) | Active | Locked in P1 single-in-flight mode | Shutter shows saving busy ring in P1; Gallery slot shows circular progress until `Saved(contentUri)` |
| `RECORDING` | Live preview + top-center `REC 00:14` pill + audio level/mute indicator | Locked; displays active `1080p · 30 fps` + `Mic On` / `Muted` badge | **Locked** (`ADR 0005`): lens, mode, and still shutter rebinds are declined to protect recording | Center button morphs to red Stop square; Gallery & Camera Flip hidden/locked with tooltip on tap |
| `FINALIZING` | Live or last frame with `"Saving video…"` status pill | Locked | Locked | Stop button shows finalizing spinner |
| `SUSPENDED` | Surface released; neutral dark cover prevents stale freeze-frame display in app switcher | Hidden | Hidden | Disabled |
| `ERROR` | Structured Error Recovery Card (see Section 6) | Settings accessible | Camera Switch accessible if error is per-lens (`BIND_FAILED`) | Shutter disabled; Recovery CTA shown in card |

---

## 3. Wireframes & Layout Specifications (Milestone-Aligned)

### 3.1 Portrait Layout — P1 / MVP Daily Photo Mode (No Unimplemented 1.0 Buttons)

In P1 (Photo only) and MVP (Photo + SDR Video), only implemented and verified controls appear:

```text
+-------------------------------------------------------------------+
|  09:41                                              [Battery/WiFi]| <-- System Status Bar (Inset)
+-------------------------------------------------------------------+
|  [⚡ Auto]            [ Profile: NAT ]            [ 3s Off ] [ ⚙️ ] | <-- Zone 1: Top Bar (56.dp)
+-------------------------------------------------------------------+
| . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . |
| .                                                               . |
| .   (Swipe down anywhere in VF to drop Zone 1 Quick Settings    . |
| .    tray down to thumb-arc level above Zone 3)                 . |
| .                         +---------+                           . |
| .                         |  ( + )  |   [+0.7 EV]               . | <-- Zone 2: 4:3 Viewfinder
| .                         +---------+       |                   . |     Tap AF/AE Reticle +
| .                                           *                   . |     Vertical EV Slider
| .                                           |                   . |
| .                                                               . |
| .                  ( 0.6x )  [ 1.0x ]  ( 2.0x )                 . | <-- Verified Lens Pills
| . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . |
+-------------------------------------------------------------------+
|                      VIDEO          [  PHOTO  ]                   | <-- Zone 3: MVP Mode Strip
+-------------------------------------------------------------------+     (P1 shows [ PHOTO ] only)
|                                                                   |
|       +--------+            ((#######))            +--------+     |
|       | [Thumb]|           ((#########))           |  [ ↻ ] |     | <-- Zone 4: Capture Deck
|       +--------+            ((#######))            +--------+     |     (112.dp + nav bar inset)
|     Recent Media              Shutter             Switch Camera   |
+-------------------------------------------------------------------+
```

### 3.2 Portrait Layout — 1.0 Candidate Mode Expansion (`Pro`, `RAW`, `Portrait`, `Night`)

In 1.0 builds, when `Feature.RAW`, `Feature.MANUAL_EXPOSURE`, `PORTRAIT_EXTENSION`, or `NIGHT` are implemented and `Support.VERIFIED` on the active `cameraId`:

```text
+-------------------------------------------------------------------+
|  [⚡ Off]       [ Profile: ADP · Multi ]         [RAW/DNG]  [ ⚙️ ] | <-- Zone 1: RAW pill shown only
+-------------------------------------------------------------------+     when Feature.RAW == VERIFIED
| . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . |
| .                                                               . |
| .                    4:3 LIVE VIEWFINDER STAGE                  . |
| .                                                               . |
| .                  ( 0.6x )  [ 1.0x ]  ( 3.0x )                 . |
| . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . . |
|  [SHUTTER: 1/125s]   [ISO: 200]   [EV: 0.0]   [WB: 5200K]  [AF]  | <-- Pro Control Arc (in Pro Mode)
+-------------------------------------------------------------------+
|      VIDEO       PHOTO      [  PRO  ]     NIGHT      MORE ▾       | <-- Zone 3: 1.0 Mode Strip
+-------------------------------------------------------------------+
```

### 3.3 Portrait Layout — Active Video Recording (`RECORDING`)

```text
+-------------------------------------------------------------------+
|  [ ● REC  01:18 ]        [1080p · 30]           [ 🎙️ Audio On ]  | <-- Zone 1: Tally & Spec Strip
+-------------------------------------------------------------------+
|                                                                   |
|   (Full 16:9 Viewfinder Stage inside Cutout-Safe Bounds)          |
|                                                                   |
|   - Photo fusion and neural engines are strictly disconnected     |
|   - Tap-to-focus / smooth digital zoom (within current session)   |
|     remain available if supported without session rebind          |
|   - Cross-camera lens rebind and mode switching are locked        |
|                                                                   |
|                     [ 1.0x —————●————— 3.0x ]                     | <-- Smooth in-session zoom
+-------------------------------------------------------------------+
|                          [ VIDEO LOCKED ]                         | <-- Mode switching locked
+-------------------------------------------------------------------+
|                                                                   |
|                              (( [■] ))                            | <-- Stop Recording Button
|                                                                   |     (No still-rebind button)
+-------------------------------------------------------------------+
```

### 3.4 Landscape, Foldable Tabletop & Tablet Adaptive Layouts

1. **Landscape Handset (`90°` or `270°` rotation):**
   - Both left and right rails apply `WindowInsets.displayCutout` padding.
   - Capture Deck (Zone 4) docks to the right grip rail; Mode Strip (Zone 3) docks immediately inside it.

```text
+-------------------------------------------------------------------------------+
| [Cutout] |                                                |        |  [ ↻ ]   |
|  [⚡ Auto]|                                                | VIDEO  |          |
|          |                                                |        |          |
|  [NAT]   |             4:3 or 16:9 LIVE VIEWFINDER        |[PHOTO] | ((####)) |
|          |                                                |        | ((####)) |
|  [1.0x]  |                                                |  PRO   |          |
|          |                                                |        |  [Thumb] |
|  [ ⚙️ ]   |                                                |  MORE  |          |
+-------------------------------------------------------------------------------+
```

2. **Foldable Tabletop Posture (`FoldingFeature.State == HALF_OPENED`, Horizontal Hinge):**
   - Upper screen half (`Above Hinge`): Unobstructed 4:3 / 16:9 live viewfinder + subtle framing grid.
   - Lower flat screen half (`Below Hinge`): Full thumb-friendly instrument deck containing Zone 1 toggles, Lens/Pro sliders, Mode selector, and Primary Capture Deck.

```text
+-------------------------------------------------------------------+
|                                                                   |
|                 UPPER HALF: UNOBSTRUCTED VIEWFINDER               |
|                      (Zero controls over subject)                 |
|                                                                   |
|==================== [ HINGE CREASE SAFE ZONE ] ===================|
|  [⚡ Auto]    [Profile: NAT]    (0.6x) [1.0x] (2x)        [ ⚙️ ]   |
|                    VIDEO        [ PHOTO ]                         |
|      [Thumb]                 (( SHUTTER ))               [ ↻ ]    |
+-------------------------------------------------------------------+
```

3. **Expanded Tablet (`WindowWidthSizeClass.Expanded`, `sw >= 840.dp`):**
   - Uses a **Split Two-Handed Instrument Rail**: Left rail holds Flash, Profile, and Lens/Zoom buttons for the left thumb; Right rail holds Mode selector, Shutter, Camera Switch, and Gallery slot for the right thumb.

---

## 4. Detailed Control & Interaction Flows

### 4.1 Camera & Physical Lens Switching (`QA-05`)
1. **Front / Rear Camera Toggle (`[ ↻ ]`):**
   - Queries `List<CameraCapabilities>` for accessible cameras with `Facing.BACK`, `Facing.FRONT`, and `Facing.EXTERNAL`.
   - **Single-Camera Devices:** If only one facing exists (e.g., front-only tablet or rear-only device), the `[ ↻ ]` button is **hidden** (not shown as a broken button).
   - **External USB/UVC Cameras (`Facing.EXTERNAL`):** If an external camera is detected alongside front/rear, tapping `[ ↻ ]` cycles `Back -> Front -> External` and displays a brief badge (`External Camera`).
   - **Per-Camera Independence (`QA-05`):** Switching from `Back` to `Front` invalidates all bound session evidence (`bindingGeneration++`) and recomputes available flash, RAW, focus, and lens controls strictly from the front `CameraCapabilities` report, regardless of reported `HardwareLevel`.
2. **Optical vs. Digital Zoom & Physical Lenses:**
   - **Verified Physical Lenses:** Only lenses backed by verified logical zoom crossover points or openable physical camera IDs in `CameraCapabilities` appear as discrete optical pills (e.g., `0.6x`, `1.0x`, `3.0x`).
   - **Single-Lens Devices (`physicalCameraIds.isEmpty()`):** Display a single `1.0x` pill. Tapping `1.0x` or pinching opens the continuous digital zoom arc (`1.0x` to `maxDigitalZoom`, capped at a practical limit such as `4.0x` or hardware max, clearly labeled `Digital Crop` above `1.0x`). Never invent a fake `0.6x` or `2x Optical` button on a single-lens camera.

### 4.2 Focus & Exposure (AF/AE) Interaction
1. **Variable-Focus Cameras (`Feature.MANUAL_FOCUS == VERIFIED` or AF modes available with `minFocusDistance > 0`):**
   - **Single Tap on Viewfinder:** Places the `CamFocusActive` reticle at `(x, y)`, triggers CameraX `FocusMeteringAction` (AF + AE + AWB weighted to tap coordinates), and reveals a vertical EV scrub slider (`-2.0 EV` to `+2.0 EV` in hardware `AE_COMPENSATION_STEP` increments, when exposed) beside the reticle.
   - **Long Press (`500ms`) on Viewfinder:** Engages **AF/AE Lock**, plays a `LONG_PRESS` haptic, changes the reticle header to a locked padlock pill (`AF/AE LOCKED`), and holds focus/exposure across shots until the user taps elsewhere or taps `Unlock`.
   - **Reset:** After `4 seconds` of inactivity (when not locked), the reticle fades to `30%` opacity; tapping the `[+0.7 EV]` badge in Zone 1 immediately resets exposure compensation to `0.0 EV`.
2. **Fixed-Focus Cameras (`minFocusDistance == 0.0f`, common on front and ultra-wide lenses):**
   - Single tap triggers **AE/AWB metering point only** and displays a circular `AE Metering` ring + EV slider without pretending to rack optical focus or showing a false "Focus failed" state.

### 4.3 Flash, Mode Navigation & Three-State Gating (`Objective 3`, `QA-05`)
- **Flash Control:**
  - Hidden when `Feature.FLASH` is `UNSUPPORTED` or `UNKNOWN` on the active `cameraId`.
  - When `VERIFIED`, cycles through `Off` -> `Auto` -> `On` -> `Torch (Fill)`.
  - In modes incompatible with flash (e.g., `Night` multi-frame, `Panorama`, `Time-lapse`), the Flash icon displays a slash with a tooltip on tap (`"Flash unavailable in Night mode"`).
- **Smooth Mode Navigation (`120 ms` Debounced Scrubbing) & Three-State Gating:**
  - Scrubbing across Zone 3 updates the visual mode pill and haptic detent immediately, waiting `120 ms` before issuing a session rebind (`DESIGN_SYSTEM.md` §6.1).
  - **1. Unimplemented Modes (`Stage Gate`):** Modes scheduled for later milestones (`Pro`, `RAW`, `Portrait`, `Night` in P1/MVP; `Panorama`, `Slow Motion`, `Time-lapse`, `Macro`, `High Resolution`, `Document` before Post-1.0) **never appear as active capture buttons** in Zone 3.
  - **2. Hardware / Session Unavailable Modes (`Capability Gate`, `QA-05`):** When an implemented mode is `Support.UNSUPPORTED` or `UNKNOWN` on the active `cameraId`, it is disabled in `More` with its exact hardware reason (`UnavailableReason.OUTPUT_NOT_VERIFIED`).
  - **3. Temporarily Disabled / Degraded Modes (`Runtime Budget Gate`):** When thermal, memory, or active recording temporarily restricts a mode or profile, the UI shows an explicit amber runtime badge (`ADP -> NAT` or `Locked during recording`).

---

## 5. Processing Profile UX: Natural / Precision Adaptive / Maximum Quality

Precision Cam replaces opaque "AI Scene Boost" toggles with a transparent three-tier **Processing Profile** selector (`PhotoProfile` in `core/contracts/camera/PhotoPolicy.kt`):

| Profile | User Intent | Expected Pipeline When Qualified | Truthful Behavior When Fallback Occurs (`FallbackReason != null`) |
| :--- | :--- | :--- | :--- |
| **Natural (`NATURAL`)** | Fast, zero-lag, single-frame capture with authentic sensor rendering and minimal intervention | `PhotoPipeline.BASELINE_JPEG` (`1 frame`) | Always runs `BASELINE_JPEG` if camera session is verified; zero fallback ambiguity |
| **Precision Adaptive (`PRECISION_ADAPTIVE`)** | Balanced everyday computational photography: uses multi-frame fusion/denoise only when lighting, motion, thermal, and memory budgets allow | `PhotoPipeline.MULTI_FRAME` (when engine is validated, `YUV_420_888` session is verified, and `WorkloadBudget.permitsBurst()` is true) | Automatically drops to `BASELINE_JPEG` and updates top-bar pill to **`ADP -> NAT`** with tap-to-inspect reason |
| **Maximum Quality (`MAXIMUM_QUALITY`)** | Prioritizes highest multi-frame stack depth and tone fidelity within safe device memory and thermal limits; user accepts longer background processing time | `PhotoPipeline.MULTI_FRAME` (highest qualified recipe within `WorkloadBudget`) | **Never overrides `CRITICAL` thermal, recording lock, or missing verification (`CAPABILITY_CONTRACT.md` Line 76).** Displays **`MAX -> NAT`** badge whenever downgraded |

### Truthful Fallback Disclosure Map (`FallbackReason`)
When `PhotoDecision.Available.fallback` is non-null, tapping the profile pill in Zone 1 shows a plain-language card:
- **`ENGINE_NOT_VALIDATED`:** *"Capturing via Natural baseline. Multi-frame Precision Engine is not active on this build/device."* (In P1/MVP before the multi-frame engine ships, the profile selector defaults to `Natural` and labels `Precision Adaptive` / `Maximum Quality` as `Baseline only in MVP build` so users never experience a placebo toggle.)
- **`YUV_SESSION_NOT_VERIFIED`:** *"Capturing via Natural baseline. This lens does not support the required multi-frame YUV stream combination."*
- **`BUDGET_LIMIT`:** *"Capturing via Natural baseline to keep your camera responsive (device warm, thermal status unknown, or memory reserved)."*

---

## 6. Edge Cases, Permissions & Error Recovery Flows

Every failure state in `SYSTEM_ARCHITECTURE.md` (Lines 107–115) and `CaptureSession.kt` (`CameraError`) maps to an actionable, non-dead-end UX flow:

### 6.1 Camera & Microphone Permissions
1. **Camera Permission (`android.permission.CAMERA`):**
   - **Never requested at P0 foundation launch.** In P1+, requested when entering the camera capture screen.
   - **Denied Once (`shouldShowRequestPermissionRationale == true`):** Zone 2 displays a calm explanation: *"Precision Cam needs camera access to show the viewfinder and take photos. All processing happens locally on your phone."* Button: `[ Grant Camera Access ]`.
   - **Permanently Denied ("Don't ask again"):** We never loop permission prompts. Zone 2 displays: *"Camera access is turned off in Android Settings."* Primary CTA: `[ Open App Settings ]` (launches `ACTION_APPLICATION_DETAILS_SETTINGS`). Upon return (`onResume`), `DISCOVERING` runs automatically if granted.
2. **Microphone Permission (`android.permission.RECORD_AUDIO`):**
   - **Never requested during initial app launch or in Photo mode (`PRODUCT_REQUIREMENTS.md` Line 67).**
   - Requested **in context** when the user first switches to `Video` mode or taps `Record` with audio enabled.
   - **If Microphone is Denied:** Photo mode works normally with zero warnings. In Video mode, a persistent top banner states: *"Microphone access denied."* When the user taps Record (or in the banner), they are given two explicit choices:
     - `[ Record Silent Video (No Audio) ]` — sets `audioEnabled = false` with explicit acknowledgement (`RecordingSession.start(audioEnabled = false)`) and shows a clear `[ 🔇 Muted ]` pill during recording.
     - `[ Audio Settings ]` — opens system permission settings.

### 6.2 Hardware Absence, Busy Camera & Session Bind Errors
- **No Camera Hardware (`cameraIdList.isEmpty()`):** Displays `"No accessible camera detected on this device"` with a `[ Retry Detection ]` button and access to Settings / Diagnostic summary.
- **`CameraError.CAMERA_BUSY` / Disconnected:** Coordinator performs **one automatic debounced retry (`350ms`)** when foregrounded. If still busy, displays: *"Camera is currently in use by another app or system service."* CTA: `[ Try Again ]`.
- **`CameraError.BIND_FAILED` / `UnavailableReason.OUTPUT_NOT_VERIFIED`:** Coordinator automatically attempts one simpler baseline (`Preview + standard JPEG`). If that also fails on a secondary lens, offers `[ Switch to Primary Camera ]`.

### 6.3 Thermal Throttling (`ThermalState`)
- **`UNKNOWN` (API 23–28):** Runs `Natural` baseline smoothly; disables speculative heavy bursts without alarming the user.
- **`MODERATE` / `SEVERE`:** Displays a quiet amber status pill in Zone 1 (`🌡️ Warm · Baseline active`), automatically dropping optional `ImageAnalysis` and multi-frame bursts to prevent overheating.
- **`CRITICAL` (`UnavailableReason.CRITICAL_THERMAL` / `CameraError.THERMAL_LIMIT`):**
  - If recording video: immediately transitions to `FINALIZING`, saves the valid video clip up to that point, and releases camera/encoder surfaces.
  - Displays full viewfinder protection state: *"Device temperature is critical. Camera resources are paused to protect your phone. Any active video was saved."* Automatically resumes `DISCOVERING` only after sustained safe thermal readings (hysteresis).

### 6.4 Storage Full & Save Failure Recovery (`STORAGE_FULL` / `SAVE_FAILED`)
- **Strict Anti-Data-Loss Flow (`SYSTEM_ARCHITECTURE.md` Line 112 & 129):**
  - If `MediaStore` publication fails (e.g., shared storage full, or API 23–28 `WRITE_EXTERNAL_STORAGE` denied), the Media Repository holds the captured bytes in an **owned app-private temporary file** (when internal quota permits).
  - The UI **never** shows the "Photo saved" checkmark. Instead, a high-priority recovery sheet appears:
    - **Headline:** *"Could not save to device gallery (Storage full or permission restricted)."*
    - **Primary CTA:** `[ Save to Another Location… ]` (launches Storage Access Framework `ACTION_CREATE_DOCUMENT` so the user can save to an SD card, USB drive, or chosen folder).
    - **Secondary CTA:** `[ Retry Gallery Save ]` (after freeing space).
    - **Persistent Unexported Warning (API 23–28 fallback):** If the user dismisses the sheet while app-private temp captures remain unexported, a persistent banner remains at the top of the screen: *"1 photo stored temporarily in app cache — Export before uninstalling."*

### 6.5 Background Interruptions & Process Death
- **Backgrounding During Preview (`PREVIEWING -> SUSPENDED`):** Releases camera streams immediately; clears preview surface to neutral dark so recent-apps switcher does not display a deceptive "live" viewfinder.
- **Backgrounding During `CAPTURING` / `SAVING`:** If sensor frames are already acquired (`SAVING`), the bounded media worker finishes writing and clears `IS_PENDING`. If still waiting for sensor exposure (`CAPTURING`), cancels cleanly, closes all `FrameLease` instances, and deletes any incomplete owned `IS_PENDING` row.
- **Backgrounding During `RECORDING`:** Immediately stops and finalizes the recording (`FINALIZING -> SUSPENDED`), publishing the valid video clip and notifying the user on next return (`"Video recording was saved when you left the app"`).
- **Process Death Reconciliation:** On next cold start, a background maintenance check prunes orphaned app-private scratch buffers and reconciles any owned stale `IS_PENDING` MediaStore rows without auto-starting the camera or recorder.

---

## 7. Privacy, Offline Operation, Metadata & Original-vs-Processed Comparison

### 7.1 Local-First Privacy UX
- **Zero Cloud / Zero Account Onboarding:** First launch goes straight to the camera (or single camera permission card in P1) with **zero sign-in walls, analytics consent popups, or network calls**. Works identically in Airplane Mode.
- **Privacy Assurance Badge:** On the first-time permission card and at the top of Settings, a clear statement reads: *"100% On-Device · No internet permission, no cloud uploads, no telemetry."*

### 7.2 Metadata & Orientation Transparency
- **Location / GPS Tagging:** **Off by default** (and no location permission exists in P0/P1). When introduced as an optional setting in a later milestone, it requires an explicit user toggle and runtime permission grant, with a live `📍` indicator in Zone 1 whenever active so users never accidentally share home coordinates.
- **Front Camera Mirroring Separation (`PRODUCT_REQUIREMENTS.md` Line 73):**
  - The live front-camera viewfinder is always mirrored horizontally (like a physical mirror) for natural framing.
  - In Settings (`Save mirrored selfies`), **Off by default** saves the true un-flipped orientation (so text on clothing reads correctly), while **On** saves the image as seen in the mirror.
- **Orientation Integrity:** EXIF orientation (`0°`, `90°`, `180°`, `270°`) is written once and verified against sensor and display rotation so photos never open sideways in third-party galleries.
- **Redacted Diagnostic Export:** In `Settings -> Device Capability Report`, users can inspect the exact `CameraCapabilities` JSON probed on their device and optionally export/share it via Android Share Sheet. Before sharing, the UI previews the exact text to prove it contains **no serial numbers, IMEIs, account names, location, or image data**.

### 7.3 Original-vs-Processed Comparison UX (1.0+ Precision Engine)
When multi-frame or RAW+JPEG modes are active in 1.0+:
- **Dual-Output Clarity:** When capturing `RAW + JPEG` or when `Save Unenhanced Reference Frame` is enabled in Settings (with explicit storage usage disclosure, e.g., `"+3–5 MB per photo"`), both files are clearly labeled in metadata (`_RAW.dng`, `_NAT.jpg`, `_ADP.jpg`).
- **Press-and-Hold Reference Inspection:** In the in-app post-capture review screen (1.0 target), pressing and holding on an enhanced photo temporarily displays the unenhanced anchor frame (`Original Reference`) with a clear top badge, allowing enthusiasts to verify that Precision Cam preserved real detail without AI hallucination.
