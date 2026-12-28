# Precision Cam — UX Foundation & Screen/State Architecture

**Document status:** P0/P1 UX Architecture Baseline — Evolved in P1 Specifications (Agent B — Antigravity)
**Version:** 1.4 — 2026-10-19 (Approved P0 Baseline `5030c2648eedda8e81121e0ebd9c9cfcb7878990`)
**Owner:** Antigravity (UX, QA & Website Lead)
**Aligned contracts:** [P2_PRODUCT_DESIGN_VISION.md](P2_PRODUCT_DESIGN_VISION.md), [P2_OBSIDIAN_OPTICS_2_DESIGN_SYSTEM.md](P2_OBSIDIAN_OPTICS_2_DESIGN_SYSTEM.md), [P2_MULTI_MODE_NAVIGATION.md](P2_MULTI_MODE_NAVIGATION.md), [P2_MODE_BY_MODE_EXPERIENCE.md](P2_MODE_BY_MODE_EXPERIENCE.md), [P2_VIDEO_PORTRAIT_PRO_UX.md](P2_VIDEO_PORTRAIT_PRO_UX.md), [P2_RESPONSIVE_LAYOUTS.md](P2_RESPONSIVE_LAYOUTS.md), [P2_VISUAL_DESIGN_REVIEW.md](P2_VISUAL_DESIGN_REVIEW.md), [P1_12_VISUAL_POLISH_HANDOFF.md](P1_12_VISUAL_POLISH_HANDOFF.md), [P1_10_PREMIUM_POLISH.md](P1_10_PREMIUM_POLISH.md), [HIGH_RESOLUTION_CAMERA_UX.md](HIGH_RESOLUTION_CAMERA_UX.md), [ADAPTIVE_QUALITY_EXPERIENCE.md](ADAPTIVE_QUALITY_EXPERIENCE.md), [P1_PREMIUM_REDESIGN.md](P1_PREMIUM_REDESIGN.md), [P1_CAMERA_LAYOUT_SPECIFICATION.md](P1_CAMERA_LAYOUT_SPECIFICATION.md), [P1_INTERACTION_AND_MOTION_SPEC.md](P1_INTERACTION_AND_MOTION_SPEC.md), [P1_CAMERA_EXPERIENCE.md](P1_CAMERA_EXPERIENCE.md), [P1_CAMERA_STATES_AND_INTERACTIONS.md](P1_CAMERA_STATES_AND_INTERACTIONS.md), [PRODUCT_REQUIREMENTS.md](../product/PRODUCT_REQUIREMENTS.md), [EXPERIENCE_REQUIREMENTS.md](../product/EXPERIENCE_REQUIREMENTS.md), [SYSTEM_ARCHITECTURE.md](../architecture/SYSTEM_ARCHITECTURE.md), [CAPABILITY_CONTRACT.md](../architecture/CAPABILITY_CONTRACT.md), [MEDIA_AND_PRIVACY_CONTRACT.md](../architecture/MEDIA_AND_PRIVACY_CONTRACT.md), [MASTER_PRODUCT_ROADMAP.md](../roadmap/MASTER_PRODUCT_ROADMAP.md), `docs/coordination/P0_TECHNICAL_TRUTH_LEDGER.md`, `:core:contracts` (`v0.2`)

---

## 1. Experience Philosophy & Core UX Promises

Precision Cam is designed as a **dependable, daily-driver optical instrument** first and an adaptive computational camera second:
1. **Viewfinder First, Chrome Last:** The live preview occupies the primary visual stage with zero obstructive stickers, social overlays, or marketing badges.
2. **One-Handed Thumb Ergonomics:** Over 90% of recurring capture interactions (shutter, mode switch, lens switch, camera flip, gallery check, EV scrub, and swipe-down Quick Settings) sit within the natural lower thumb arc in portrait and the grip-hand rail in landscape/tablet layouts.
3. **Strict Truthfulness in Every Control (`QA-05`):**
   - A control is visible and interactive **only** when its capability or descriptor (`VerifiedControl<T>.availableFor(currentGeneration)`) is `Support.VERIFIED` with `EvidenceOrigin.DEVICE_OBSERVATION` on the currently bound `SessionGeneration` (never inferred from `HardwareLevel`) and its implementation exists in the current build.
   - Sensor exposure (`ExposureState.EXPOSING` -> `CameraEvent.ExposureCompleted`), optional processing (`ProcessingState.RUNNING`), background writing (`MediaSavingState.WRITING`), private retention (`CaptureOutcome.Retained(RecoverableMedia)`), and confirmed gallery publication (`CaptureOutcome.Published(PublishedMedia, AppliedProcessing)`) have distinct, non-misleading visual and accessible states.
   - When an advanced profile (`Precision Adaptive` or `Maximum Quality`) falls back to `PhotoPipeline.BASELINE_JPEG` (`plannedProfile = PhotoProfile.NATURAL`) or bypasses processing for RAW (`FallbackReason.RAW_BYPASSES_PROCESSING`), the UI explicitly discloses the active `PhotoDecision.Available.fallbackReasons` set rather than showing a placebo badge.

> [!NOTE]
> **P0/P1 Specification Status:** This document establishes the multi-milestone UX architecture (P1 through Public 1.0). For the dedicated, implementation-ready **P1.12 Visual Polish & Device Test Readiness**, see [P1_12_VISUAL_POLISH_HANDOFF.md](P1_12_VISUAL_POLISH_HANDOFF.md), [P1_12_PHYSICAL_TEST_SCRIPT.md](../qa/P1_12_PHYSICAL_TEST_SCRIPT.md), and [P1_12_EXPERIMENTAL_ACCEPTANCE_MATRIX.md](../qa/P1_12_EXPERIMENTAL_ACCEPTANCE_MATRIX.md). For the foundational P1.8 Obsidian Optics Redesign, see [P1_PREMIUM_REDESIGN.md](P1_PREMIUM_REDESIGN.md), [P1_CAMERA_LAYOUT_SPECIFICATION.md](P1_CAMERA_LAYOUT_SPECIFICATION.md), [P1_INTERACTION_AND_MOTION_SPEC.md](P1_INTERACTION_AND_MOTION_SPEC.md), and [P1_VISUAL_ACCEPTANCE_CHECKLIST.md](../qa/P1_VISUAL_ACCEPTANCE_CHECKLIST.md). Physical-device execution remains `NOT RUN` until owner execution.

---

## 2. Master Screen & State Map (`CameraState` & `CameraReducer` Mapping)

In Contract v0.2 ([CameraState.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/CameraState.kt)), camera state is modeled orthogonally by `CameraReducer.reduce(state: CameraState, event: CameraEvent)` so live viewfinder continuity (`preview: PreviewLifecycle`) is never conflated with in-flight photo capture (`photo: PhotoState`), video recording (`video: VideoState`), or recovery (`recovery: RecoveryState`).

- **Generation Lifecycle (`T-09`):** `CameraEvent.Open(permissionGranted, generation)` validates `previous.processNonce == event.generation.processNonce`, `event.generation.number >= previous.number`, and `(previous.cameraId == event.generation.cameraId || event.generation.number > previous.number)` (mismatch returns `CameraTransition.Rejected("Event is stale or invalid for the current operation")`); `Open` does **not** increment `SessionGeneration`. Generation advancement (`state.generation.invalidate(reason)`) occurs when an interruption (`Backgrounded`, `PermissionRevoked`, `CriticalThermal`, `CameraFailed`) emits `CameraEffect.INVALIDATE_CAPABILITIES`, and the coordinator supplies that updated `SessionGeneration` on the next `Open`.
- **Lease Closure Boundary (`T-10`):** `CameraReducer` is a pure state machine that emits `CameraEffect`s (`RELEASE_CAMERA`, `CANCEL_EXPOSURE`, `CANCEL_OPTIONAL_PROCESSING`, `FINALIZE_VIDEO`); deterministic `FrameLease.close()` execution is a P1+ adapter/processing-worker obligation.

```mermaid
stateDiagram-v2
    [*] --> CLOSED
    CLOSED --> AWAITING_PERMISSION : Open(permissionGranted=false, matchingGeneration)
    CLOSED --> DISCOVERING : Open(permissionGranted=true, matchingGeneration)
    AWAITING_PERMISSION --> DISCOVERING : Open(permissionGranted=true, matchingGeneration)
    DISCOVERING --> BINDING : ProbeCompleted(matchingGeneration)
    DISCOVERING --> ERROR : CameraFailed(BIND_FAILED / CAMERA_DISCONNECTED) [invalidates generation]
    BINDING --> ACTIVE : PreviewStarted(matchingGeneration)
    BINDING --> ERROR : CameraFailed(error) [invalidates generation]
    ACTIVE --> SUSPENDED : Backgrounded [invalidates generation; Photo saving continues; Video finalizes first]
    ACTIVE --> AWAITING_PERMISSION : PermissionRevoked / CameraFailed(PERMISSION_REVOKED) [invalidates generation]
    ACTIVE --> SUSPENDED : CriticalThermal / CameraFailed(THERMAL_LIMIT) -> RecoveryState.COOLING_DOWN
    SUSPENDED --> DISCOVERING : Open(permissionGranted=true, matchingGeneration) [when !thermalBlocked]
    ERROR --> DISCOVERING : Retry [when retriesRemaining > 0 and !thermalBlocked]
```

### 2.1 Orthogonal Photo & Video Sub-State Progression While `preview == PreviewLifecycle.ACTIVE`

- **Photo Sub-State (`PhotoState`):**
  1. `Shutter(id)` -> `exposure = EXPOSING` (`photo.busy == true`; viewfinder remains `ACTIVE`).
  2. `ExposureCompleted(id, processingRequired)` -> `exposure = COMPLETE`, `processing = RUNNING` (if enhanced) or `COMPLETE` (if baseline). Viewfinder border pulses (`90 ms`); user may now lower the phone.
  3. `ProcessingCompleted(id, applied)` -> `processing = COMPLETE`, `applied = AppliedProcessing(...)`.
  4. `SaveStarted(id)` -> `saving = WRITING` (`preview` remains `ACTIVE`).
  5. Terminal outcomes:
     - `MediaPublished(id, PublishedMedia)` -> `saving = PUBLISHED`, `outcome = CaptureOutcome.Published(media, applied)`.
     - `MediaRetained(id, RecoverableMedia)` -> `saving = RECOVERABLE`, `outcome = CaptureOutcome.Retained(media)` (held in private storage; **never** celebrated as a gallery save).
     - `PhotoFailed(id, CameraError)` -> `saving = FAILED`, `outcome = CaptureOutcome.Failed(error)`.
- **Video Sub-State (`VideoState`):**
  1. `VideoStartRequested(id)` -> `phase = RecordingState.STARTING` (`video.busy == true`).
  2. `VideoStarted(id)` -> `phase = RecordingState.RECORDING`.
  3. `VideoStopRequested` (or interruption: `Backgrounded`, `PermissionRevoked`, `CriticalThermal`, `CameraFailed`) -> `phase = RecordingState.FINALIZING` with `CameraEffect.FINALIZE_VIDEO` (if interrupted, `releaseAfterFinalization = true` defers `RELEASE_CAMERA` until finalization completes).
  4. `VideoFinalized(id, RecordingResult)` -> `phase = FINALIZED` (on `RecordingResult.Published`) or `FAILED` (on `RecordingResult.Failed(error, output)`), emitting `CameraEffect.RELEASE_CAMERA` if `releaseAfterFinalization` was set.

### 2.2 Complete State-to-Screen Matrix

| `CameraState` Combination | Viewfinder Stage (Zone 2) | Top Bar (Zone 1) | Mode & Lens Bars (Zone 3) | Capture Deck (Zone 4) |
| :--- | :--- | :--- | :--- | :--- |
| `preview == AWAITING_PERMISSION` (`recovery == PERMISSION_REQUIRED`) | Calm dark card (`CamScrimHeavy`): explains offline local-only camera need; single CTA (`Grant Camera Access` or `Open App Settings` if permanently denied) | Settings icon active (for privacy/about inspection) | Visible as read-only context or dimmed; no mode switching prompts permission loops | Shutter disabled (`#68736D`); Gallery button usable via system photo picker if desired |
| `preview == DISCOVERING` | Neutral dark surface with hairline border + subtle `"Inspecting camera capabilities…"` caption (if >200 ms) | Skeleton/disabled | Disabled until `ProbeCompleted(generation)` | Shutter disabled |
| `preview == BINDING` | Cross-dissolve frosted blur over previous frame (on switch) or dark frame (cold start) | Populated from probed `CameraCapabilities` for current `SessionGeneration` | Selected mode highlighted; lens pills populated from `VerifiedControl<PhysicalLensRoute>` | Shutter disabled until `PreviewStarted(generation)` |
| `preview == ACTIVE` (`!photo.busy && !video.busy`) | Live `PreviewView` surface with active AF/AE tap target, swipe-down Quick Settings, and optional grid/level | Flash (if `VERIFIED`), Profile pill (`NAT`/`ADP`/`MAX`), Quick Settings | Active (`120 ms` debounced scrub); switching lens or mode invalidates `SessionGeneration` | Shutter enabled (`#F2F5F3`); Gallery and Camera Switch enabled |
| `preview == ACTIVE` & `photo.exposure == EXPOSING` | Live preview + countdown ring on long exposures | Locked during sensor acquisition | Locked during sensor acquisition | Shutter scales to 85% (`#B4D6BE`); duplicate `Shutter` events rejected |
| `preview == ACTIVE` & `photo.processing == RUNNING` or `photo.saving == WRITING` | **Live preview continues uninterrupted** (`PreviewLifecycle.ACTIVE`) after `ExposureCompleted` `90 ms` border pulse | Active | Locked in P1 serialized single-in-flight mode (`photo.busy == true`) | Shutter shows subtle saving ring in P1; Gallery slot shows circular progress until `MediaPublished` |
| `preview == ACTIVE` & `video.phase == STARTING` | Live preview; tally indicator preparing (`Starting…`) | Locked | Locked (`video.busy == true`) | Shutter shows starting pulse; does not show `REC` timer until `VideoStarted` |
| `preview == ACTIVE` & `video.phase == RECORDING` | Live preview + top-center `REC 00:14` pill + audio level/mute indicator | Locked; displays active `1080p · 30 fps` + `Mic On` / `Muted` badge | **Locked** (`ADR 0005` / `UnavailableReason.RECORDING_ACTIVE`): lens, mode, and still capture rebinds are declined | Center button morphs to red Stop square; Gallery & Camera Flip locked with tooltip on tap |
| `video.phase == FINALIZING` | Live or last frame with `"Finalizing video…"` status pill (`releaseAfterFinalization` guarded) | Locked | Locked | Stop button shows finalizing spinner |
| `preview == SUSPENDED` (`recovery == COOLING_DOWN` / `thermalBlocked == true`) | Full Thermal Protection Card: *"Device temperature is critical. Camera paused to protect your phone."* | Settings accessible | Disabled until `ThermalRecovered` | Disabled |
| `preview == SUSPENDED` (Backgrounded) | Surface released (`RELEASE_CAMERA`); neutral dark cover prevents stale freeze-frame in app switcher | Hidden | Hidden | Disabled |
| `preview == ERROR` (`RETRY_AVAILABLE` or `USER_ACTION_REQUIRED`) | Structured Error Recovery Card (see Section 6) | Settings accessible | Camera Switch accessible if error is per-lens (`BIND_FAILED`) | Shutter disabled; `[ Try Again ]` shown when `retriesRemaining > 0` |

---

## 3. Wireframes & Layout Specifications (Milestone-Aligned)

### 3.1 Portrait Layout — P1 / MVP Daily Photo Mode (No Unimplemented 1.0 Buttons)

In P1 (Photo only) and MVP (Photo + SDR Video), only implemented and `Support.VERIFIED` controls for the current `SessionGeneration` appear:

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

### 3.2 Portrait Layout — 1.0 Candidate Mode Expansion (`Pro Photo`, `RAW/DNG`, `Portrait`, `Night`)

In 1.0 builds, when `Feature.RAW`, `Feature.MANUAL_EXPOSURE`, `ExtensionMode.PORTRAIT`, or `ExtensionMode.NIGHT` / multi-frame recipes are implemented and `Support.VERIFIED` for the current `SessionGeneration`:

```text
+-------------------------------------------------------------------+
|  [⚡ Off]       [ Profile: ADP · Multi ]         [RAW/DNG]  [ ⚙️ ] | <-- Zone 1: RAW pill shown only
+-------------------------------------------------------------------+     when supports(RAW, current)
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

### 3.3 Portrait Layout — Active Video Recording (`VideoState.phase == RecordingState.RECORDING`)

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
   - Queries accessible `CameraCapabilities` for `Facing.BACK`, `Facing.FRONT`, and `Facing.EXTERNAL`.
   - **Single-Camera Devices:** If only one facing exists (e.g., front-only tablet or rear-only device), the `[ ↻ ]` button is **hidden** (not shown as a broken button).
   - **External USB/UVC Cameras (`Facing.EXTERNAL`):** If an external camera is detected alongside front/rear, tapping `[ ↻ ]` cycles `Back -> Front -> External` and displays a brief badge (`External Camera`).
   - **Per-Camera Independence & Generation Invalidation (`QA-05`):** Switching from `Back` to `Front` advances `SessionGeneration` (`invalidate(InvalidationReason.CAMERA_SWITCH)`) and recomputes available flash, RAW, focus, EV, and lens controls strictly from the new camera's `CameraCapabilities` and `ControlCapabilities`, regardless of reported `HardwareLevel`.
2. **Optical vs. Digital Zoom & Physical Lenses ([Controls.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Controls.kt)):**
   - **Verified Physical Lens Routes:** Only lenses backed by `ControlCapabilities.physicalRoutes` (`VerifiedControl<PhysicalLensRoute>.availableFor(currentGeneration)`) appear as discrete optical focal-length pills (e.g., `0.6x`, `1.0x`, `3.0x`). Logical `ZoomCapability(minRatio, maxRatio)` bounds alone never invent optical lens pills (`CAPABILITY_CONTRACT.md`).
   - **Single-Lens Devices (`physicalRoutes.isEmpty()`):** Display a single `1.0x` pill. Tapping `1.0x` or pinching opens the continuous zoom arc within `ZoomCapability(minRatio, maxRatio)`, clearly labeled `Digital Crop` above `1.0x`. Never invent a fake `0.6x` or `2x Optical` button on a single-lens camera.

### 4.2 Focus & Exposure (AF/AE) Interaction ([Controls.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Controls.kt))
1. **Variable-Focus Cameras (`FocusCapability.type == FocusType.VARIABLE` and `supportsTapAf == true`, verified via `controls.focus?.availableFor(currentGeneration)`):**
   - **Single Tap on Viewfinder:** Places the `CamFocusActive` reticle at `(x, y)`, triggers CameraX `FocusMeteringAction` (AF + AE + AWB weighted to tap coordinates when `supportsTapAf` / `supportsTapAe` are verified), and reveals a vertical EV scrub slider when `controls.exposureCompensation?.availableFor(currentGeneration)` is non-null (`ExposureCompensation(minIndex, maxIndex, step: EvStep)`, converting index to EV via `evAt(index)` without hardcoding `±2.0 EV` or `1/3 EV` steps).
   - **Long Press (`500ms`) on Viewfinder:** Engages **AF/AE Lock**, plays a `LONG_PRESS` haptic, changes the reticle header to a locked padlock pill (`AF/AE LOCKED`), and holds focus/exposure across shots until the user taps elsewhere or taps `Unlock`.
   - **Reset:** After `4 seconds` of inactivity (when not locked), the reticle fades to `30%` opacity; tapping the `[+0.7 EV]` badge in Zone 1 immediately resets exposure compensation to index `0` (`0.0 EV`).
2. **Fixed-Focus Cameras (`FocusCapability.type == FocusType.FIXED`, `supportsTapAf == false`):**
   - **Contract Scope Note (`T-21`, `T-22`):** `FocusCapability(val type: FocusType, val minimumFocusDistanceDiopters: Double?, val supportsTapAf: Boolean, val supportsTapAe: Boolean)` in [Controls.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Controls.kt) includes both `supportsTapAf: Boolean` and `supportsTapAe: Boolean` as coarse capability descriptors (`minimumFocusDistanceDiopters` must be positive when `type == VARIABLE`). On fixed-focus cameras (`supportsTapAf == false`), the UI never pretends to rack optical focus or show a false "Focus failed" state. If `supportsTapAe == true`, tap-to-AE point exposure metering may be offered when implemented in the P1+ camera adapter; manual EV index adjustment remains available whenever `controls.exposureCompensation?.availableFor(currentGeneration)` is verified. Note per `T-22` that `FocusCapability` does not model AF/AE metering region coordinates or guarantee optical focus quality at a specific distance.

### 4.3 Flash, Mode Navigation & Three-State Gating (`Objective 3`, `QA-05`)
- **Flash Control (`T-21`):**
   - Hidden when `!camera.supports(Feature.FLASH, currentGeneration)`.
   - `Feature.FLASH` in `:core:contracts` is a coarse boolean capability; specific flash operating modes (`Off` -> `Auto` -> `On` -> `Torch`) are a **proposed P1+ control extension** in the camera adapter/UI layer.
   - In modes incompatible with flash (e.g., `Night` multi-frame, `Panorama`, `Time-lapse`), the Flash icon displays a slash with a tooltip on tap (`"Flash unavailable in Night mode"`).
- **Smooth Mode Navigation (`120 ms` Debounced Scrubbing) & Three-State Gating:**
   - Scrubbing across Zone 3 updates the visual mode pill and haptic detent immediately, waiting `120 ms` before issuing a session rebind ([DESIGN_SYSTEM.md](DESIGN_SYSTEM.md) §6.1).
   - **1. Unimplemented Modes (`Stage Gate`, `T-21`):** Modes not yet implemented in the current milestone (`Portrait`, `Pro Photo`, `Night`, `RAW/DNG` in P1/MVP; and modes with public 1.0 scheduling marked `OWNER DECISION REQUIRED`: `Pro Video`, `Panorama`, `Time-lapse`, `Slow Motion`, `Macro`, `High Resolution`, `Document`) **never appear as active capture buttons** in Zone 3. Note that `FallbackReason.PIPELINE_NOT_IMPLEMENTED` in `PhotoPolicy.select(...)` specifically denotes an unimplemented `RecipeRegistration` candidate for `PRECISION_ADAPTIVE` or `MAXIMUM_QUALITY`, whereas unimplemented camera modes are gated by the UI mode-availability / future mode-selector contract.
   - **2. Hardware / Session Unavailable Modes (`Capability Gate`, `QA-05`):** When an implemented mode lacks `Support.VERIFIED` for its required `Feature` or `SessionConfiguration` (`camera.sessionFor(requested, current)`) on the current `SessionGeneration`, it is disabled in `More` with its exact hardware reason (`UnavailableReason.OUTPUT_NOT_VERIFIED`).
   - **3. Temporarily Disabled / Degraded Modes (`Runtime Budget Gate`):** When thermal, memory, or active recording temporarily restricts a mode or profile, the UI shows an explicit runtime badge (`ADP -> NAT` or `Locked during recording`).

---

## 5. Processing Profile UX: Natural / Precision Adaptive / Maximum Quality

Precision Cam replaces opaque "AI Scene Boost" toggles with a transparent separation between **`StillOutput`** (`JPEG` vs. `RAW_DNG`) and **`PhotoProfile`** (`NATURAL`, `PRECISION_ADAPTIVE`, `MAXIMUM_QUALITY`) evaluated by `PhotoPolicy.select(camera, current, permissionGranted, output, profile, budget, recipes, runtime)` ([RecipeQualification.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/processing/RecipeQualification.kt) and [PhotoPolicy.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/PhotoPolicy.kt)):

| Profile | User Intent | Expected Pipeline When Qualified | Truthful Behavior When Fallback Occurs (`fallbackReasons.isNotEmpty()`) |
| :--- | :--- | :--- | :--- |
| **Natural (`NATURAL`)** | Authentic single-frame capture via the camera's verified 2-output OEM/Camera2 JPEG route (`PhotoPipeline.BASELINE_JPEG`) without custom app post-processing (**not** unprocessed sensor RAW and **not** a zero-shutter-lag guarantee — `T-19`) | `PhotoPipeline.BASELINE_JPEG` for `StillOutput.JPEG` (`plannedProfile = NATURAL`, `recipe = null`, `fallbackReasons = emptySet()`); `PhotoPipeline.BASELINE_RAW` for `StillOutput.RAW_DNG` (`fallbackReasons = emptySet()`) | Always runs baseline with `fallbackReasons = emptySet()` when the 2-output session is verified (`NATURAL` bypasses multi-frame recipe and thermal assessment under `NOMINAL`, `LIGHT`, `MODERATE`, `UNKNOWN`, and `SEVERE`) |
| **Precision Adaptive (`PRECISION_ADAPTIVE`)** | Balanced everyday computational photography: uses multi-frame fusion/denoise only when an implemented, device-qualified recipe fits current memory, frame, time, and thermal allowances (`prefers lower p95Millis`) | `PhotoPipeline.MULTI_FRAME` (`plannedProfile = PRECISION_ADAPTIVE`, `recipe = RecipeSpec`, `fallbackReasons = emptySet()`) | Automatically plans `BASELINE_JPEG` (`plannedProfile = NATURAL`) and updates top-bar pill to **`ADP -> NAT`** with tap-to-inspect `fallbackReasons` (or `BASELINE_RAW` with `RAW_BYPASSES_PROCESSING` when `StillOutput.RAW_DNG` is selected) |
| **Maximum Quality (`MAXIMUM_QUALITY`)** | Prioritizes highest qualified `qualityRank` recipe within safe device memory, time, and thermal allowances; **cannot reuse an identical `PRECISION_ADAPTIVE` execution (`sameExecutionAs`)** | `PhotoPipeline.MULTI_FRAME` (`plannedProfile = MAXIMUM_QUALITY`, `recipe = RecipeSpec`, `fallbackReasons = emptySet()`) | **Never overrides `CRITICAL` thermal, recording lock, or missing verification ([CAPABILITY_CONTRACT.md](../architecture/CAPABILITY_CONTRACT.md)).** Displays **`MAX -> NAT`** badge whenever downgraded (or `RAW_BYPASSES_PROCESSING` when paired with `StillOutput.RAW_DNG`) |

> [!IMPORTANT]
> **Plan vs. Execution & Conditional Evaluation Order (`T-05`, `T-07`, `T-08`):**
> - `PhotoDecision.Available` represents a **capture plan**, not a claim that multi-frame or neural processing has already executed. Actual capture completion records `AppliedProcessing(profile, recipeId, recipeVersion)` inside `CaptureOutcome.Published` only after `PrecisionEngine` execution succeeds.
> - **Conditional Evaluation Order in `PhotoPolicy.select(...)`:**
>   1. Availability gates run first (`CAMERA_PERMISSION`, `CRITICAL_THERMAL`, `RECORDING_ACTIVE`, `STALE_GENERATION`, `OUTPUT_NOT_VERIFIED`) and return `PhotoDecision.Unavailable(reason)`.
>   2. `StillOutput.RAW_DNG` returns `PhotoPipeline.BASELINE_RAW` (`fallbackReasons = emptySet()` for `NATURAL`, or `setOf(RAW_BYPASSES_PROCESSING)` for `PRECISION_ADAPTIVE` / `MAXIMUM_QUALITY`).
>   3. `StillOutput.JPEG` with `PhotoProfile.NATURAL` returns `PhotoPipeline.BASELINE_JPEG` with `fallbackReasons = emptySet()` immediately (no recipe or thermal fallback).
>   4. For `StillOutput.JPEG` with `PRECISION_ADAPTIVE` or `MAXIMUM_QUALITY`, if no `RecipeRegistration` matches the requested profile (e.g., `recipes = emptyList()` in P0), `PhotoPolicy.select(...)` returns `setOf(FallbackReason.PROFILE_NOT_QUALIFIED)` **before** `WorkloadBudget.assess(...)` is invoked.
>   5. Candidate filtering checks `status == ImplementationStatus.IMPLEMENTED` (`PIPELINE_NOT_IMPLEMENTED`), `EvidenceOrigin.DEVICE_OBSERVATION` (`SYNTHETIC_QUALIFICATION`), `matchesRuntime(runtime)` (`ENGINE_UNAVAILABLE`, `RUNTIME_UNAVAILABLE`, `QUALIFICATION_MISMATCH`), `MAXIMUM_QUALITY` distinctness (`PROFILE_RECIPE_IDENTICAL`), and `camera.sessionFor(spec.inputSession, current)` (`YUV_SESSION_NOT_VERIFIED`) before calling `budget.assess(spec.cost, qualification.measuredThermalStates)`.
>   6. In `WorkloadBudget.assess(cost, measuredThermalStates)`, `ThermalState.NOMINAL`, `LIGHT`, and `MODERATE` **each** require explicit presence in `RecipeQualification.measuredThermalStates` (`NOMINAL` is not automatic; any missing state yields `FallbackReason.THERMAL_UNQUALIFIED`).

### Truthful Fallback Disclosure Map (`FallbackReason` — All 15 Values in Contract v0.2)
When `PhotoDecision.Available.fallbackReasons` is non-empty, tapping the profile pill in Zone 1 shows a plain-language explanation mapped directly to each `FallbackReason`:
- **`PROFILE_NOT_QUALIFIED` / `PIPELINE_NOT_IMPLEMENTED` / `ENGINE_UNAVAILABLE`:** *"Capturing via Natural baseline. Multi-frame Precision Engine is not active or qualified on this build/camera."* (In P1/MVP before multi-frame recipes ship, `Natural` is default and `Precision Adaptive` / `Maximum Quality` clearly display `Baseline only in current build`.)
- **`SYNTHETIC_QUALIFICATION` / `QUALIFICATION_MISMATCH` / `RUNTIME_UNAVAILABLE`:** *"Capturing via Natural baseline. Recipe qualification or runtime/model version does not match current camera/driver state."*
- **`PROFILE_RECIPE_IDENTICAL`:** *"Capturing via Natural baseline. Maximum Quality requires a distinct qualified recipe from Precision Adaptive."*
- **`YUV_SESSION_NOT_VERIFIED`:** *"Capturing via Natural baseline. This camera has not verified the required Preview + YUV multi-frame stream combination."*
- **`MEMORY_LIMIT` / `TIME_LIMIT` / `FRAME_LIMIT`:** *"Capturing via Natural baseline to stay within safe memory, frame-count, or latency budgets."*
- **`THERMAL_UNKNOWN`:** *"Capturing via Natural baseline (OS thermal telemetry is unavailable on this Android version)."* (**Rule:** Never label `THERMAL_UNKNOWN` as `"Device warm"`.)
- **`THERMAL_UNQUALIFIED`:** *"Capturing via Natural baseline (this multi-frame recipe is not qualified for the current thermal state)."*
- **`THERMAL_THROTTLED`:** *"Capturing via Natural baseline while device thermal status is Severe."*
- **`RAW_BYPASSES_PROCESSING`:** *"Capturing unmerged sensor RAW/DNG; multi-frame profile processing is bypassed for linear DNG output."*

---

## 6. Edge Cases, Permissions & Error Recovery Flows

Every failure state in [SYSTEM_ARCHITECTURE.md](../architecture/SYSTEM_ARCHITECTURE.md), [CameraState.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/CameraState.kt), and [CaptureSession.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/CaptureSession.kt) (`CameraError`) maps to an actionable, non-dead-end UX flow:

### 6.1 Camera & Microphone Permissions
1. **Camera Permission (`android.permission.CAMERA`):**
   - **Never requested at P0 foundation launch.** In P1+, requested when entering the camera capture screen.
   - **Denied Once (`shouldShowRequestPermissionRationale == true`):** `CameraReducer` transitions to `PreviewLifecycle.AWAITING_PERMISSION` (`RecoveryState.PERMISSION_REQUIRED`). Zone 2 displays: *"Precision Cam needs camera access to show the viewfinder and take photos. All processing happens locally on your phone."* Button: `[ Grant Camera Access ]`.
   - **Permanently Denied ("Don't ask again"):** We never loop permission prompts. Zone 2 displays: *"Camera access is turned off in Android Settings."* Primary CTA: `[ Open App Settings ]` (`ACTION_APPLICATION_DETAILS_SETTINGS`). Notice that in Contract v0.2 (`fc7afc8`), even if an adapter surfaces `CameraEvent.CameraFailed(CameraError.PERMISSION_REVOKED)`, `CameraReducer` routes through `PermissionRevoked` and rejects `CameraEvent.Retry` until a fresh `Open(permissionGranted = true, matchingGeneration)` occurs.
2. **Microphone Permission (`android.permission.RECORD_AUDIO`):**
   - **Never requested during initial app launch or in Photo mode ([PRODUCT_REQUIREMENTS.md](../product/PRODUCT_REQUIREMENTS.md)).**
   - Requested **in context** when the user first switches to `Video` mode or taps `Record` with audio enabled.
   - **If Microphone is Denied (`RecordingError.AUDIO_PERMISSION_DENIED`):** Photo mode works normally with zero warnings. In Video mode, a persistent top banner states: *"Microphone access denied."* When the user taps Record, they are given two explicit choices:
     - `[ Record Silent Video (No Audio) ]` — calls `RecordingSession.start(audioEnabled = false)` and shows a clear `[ 🔇 Muted ]` pill during recording (`RecordingResult.Published(media, hasAudio = false)`).
     - `[ Audio Settings ]` — opens system permission settings.

### 6.2 Hardware Absence, Busy Camera & Session Bind Errors
- **No Camera Hardware (`cameraIdList.isEmpty()`):** Displays `"No accessible camera detected on this device"` with a `[ Retry Detection ]` button and access to Settings / Diagnostic summary.
- **`CameraError.CAMERA_BUSY` / `CAMERA_DISCONNECTED`:** `CameraReducer` sets `RecoveryState.RETRY_AVAILABLE` while `retriesRemaining > 0` (1 bounded automatic retry). If the retry also fails (`retriesRemaining == 0`), `RecoveryState.USER_ACTION_REQUIRED` displays: *"Camera is currently in use by another app or system service."* CTA: `[ Try Again ]`.
- **`CameraError.BIND_FAILED` / `UnavailableReason.OUTPUT_NOT_VERIFIED`:** Coordinator automatically attempts one simpler baseline (`baselineStillSession(OutputFormat.JPEG, current)`). If that also fails on a secondary lens, offers `[ Switch to Primary Camera ]`.

### 6.3 Thermal Governance (`ThermalState` in Contract v0.2)
- **`UNKNOWN` (e.g., API 23–28 where `PowerManager` thermal status is absent, or untrusted thermal telemetry on any OS):** When evaluating a qualified multi-frame recipe, `WorkloadBudget.assess(...)` returns `FallbackReason.THERMAL_UNKNOWN` (`ADP -> NAT` / `MAX -> NAT`); `NATURAL` JPEG/RAW runs directly without fallback. Never displays a false `"Device warm"` warning.
- **`NOMINAL` / `LIGHT` / `MODERATE`:**
  - If the selected multi-frame recipe is device-qualified with the current state (`NOMINAL`, `LIGHT`, or `MODERATE`) explicitly present in `RecipeQualification.measuredThermalStates` and fits the current `WorkloadBudget`, it runs normally.
  - If unqualified for the current thermal state (`FallbackReason.THERMAL_UNQUALIFIED`), falls back to `BASELINE_JPEG` (`ADP -> NAT`).
- **`SEVERE`:** Forces single-frame `BASELINE_JPEG` (`FallbackReason.THERMAL_THROTTLED`) whenever a qualified multi-frame recipe is evaluated, drops optional `ImageAnalysis`, and displays a quiet amber status pill in Zone 1 (`🌡️ Warm · Baseline active`).
- **`CRITICAL` (`UnavailableReason.CRITICAL_THERMAL` / `CameraEvent.CriticalThermal` / `CameraError.THERMAL_LIMIT`):**
  - `PhotoPolicy.select(...)` returns `PhotoDecision.Unavailable(UnavailableReason.CRITICAL_THERMAL)` (pure selector; does not invoke `CameraReducer`).
  - Separately, when the coordinator dispatches `CameraEvent.CriticalThermal` or `CameraEvent.CameraFailed(THERMAL_LIMIT)`, `CameraReducer` sets `thermalBlocked = true`, `recovery = RecoveryState.COOLING_DOWN`, cancels any in-progress exposure/optional processing (`CANCEL_EXPOSURE`, `CANCEL_OPTIONAL_PROCESSING`), and if video is busy, transitions to `RecordingState.FINALIZING` (`FINALIZE_VIDEO` with `releaseAfterFinalization = true`) before releasing camera surfaces (`RELEASE_CAMERA`).
  - **Preservation Across Subsequent Camera Failure (`d1d6bb2`):** Even if `CameraEvent.CameraFailed(error)` arrives while `thermalBlocked == true` (for example, during video finalization), `CameraReducer` preserves `RecoveryState.COOLING_DOWN` and rejects `CameraEvent.Retry` and `CameraEvent.Open` until `CameraEvent.ThermalRecovered` is emitted. Upon `ThermalRecovered`, if `preview == PreviewLifecycle.ERROR`, `recovery` transitions to `RETRY_AVAILABLE` (when `retriesRemaining > 0`) or `USER_ACTION_REQUIRED` (when `retriesRemaining == 0`) without replenishing exhausted retries.

### 6.4 Storage Full, Private Retention & Save Failure Recovery (`CaptureOutcome.Retained` vs `Failed`)
- **Strict Separation of Published vs. Retained Media ([MEDIA_AND_PRIVACY_CONTRACT.md](../architecture/MEDIA_AND_PRIVACY_CONTRACT.md) & [MediaOutcome.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/media/MediaOutcome.kt)):**
  - When shared `MediaStore` publication is unavailable (e.g., API 23–28 `WRITE_EXTERNAL_STORAGE` denied, or recoverable write fallback), the repository stores the validated image in durable app-private storage (`RetentionLocation.APP_PRIVATE_DURABLE`) and emits `CameraEvent.MediaRetained(id, RecoverableMedia(token, PHOTO, APP_PRIVATE_DURABLE, decodable = true))` -> `CaptureOutcome.Retained(media)`.
  - **`CaptureOutcome.Retained` is NEVER celebrated as a gallery save.** Instead, the UI shows a recovery sheet:
    - **Headline:** *"Saved to private app storage (not yet in your device gallery)."*
    - **Primary CTA:** `[ Export to Device Storage… ]` (launches SAF `ACTION_CREATE_DOCUMENT`).
    - **Persistent Unexported Warning (`PrivateMediaInventory.unexportedPrivateMediaCount > 0`):** Until exported, a persistent accessible banner remains visible in Zone 1: *"N photo(s) in private app storage (deleted if app is uninstalled) — [ Export ]."*
  - When neither shared publication nor private retention can succeed (`CameraError.STORAGE_FULL` / `SAVE_FAILED`), `CameraEvent.PhotoFailed` -> `CaptureOutcome.Failed(error)` presents an explicit error banner with `[ Free Space & Retry ]`.

### 6.5 Background Interruptions & Process Death
- **Backgrounding During Preview (`CameraEvent.Backgrounded`):** Transitions `PreviewLifecycle.ACTIVE -> SUSPENDED`, updates `state.generation` via `invalidate(InvalidationReason.SURFACE_RECREATED)`, emits `CameraEffect.INVALIDATE_CAPABILITIES` and `RELEASE_CAMERA`, and clears the preview surface to neutral dark.
- **Backgrounding During Photo Capture (`T-11`):** If `photo.exposure == EXPOSING`, `CameraReducer` emits `CANCEL_EXPOSURE` and marks `PhotoState` failed (`CameraError.CANCELLED`). Once `ExposureCompleted` has already occurred (`processing == RUNNING` or `saving == WRITING`), background processing/saving continues independently of viewfinder suspension (`cameraOwnedLeaseCount == 0` after `RELEASE_CAMERA`, while `processingWorkerLeaseCount` returns to `0` when the background processing worker completes).
- **Backgrounding During Video Recording (`video.busy == true`):** Transitions `VideoState.phase -> FINALIZING` (`interruption = RecordingError.LIFECYCLE_INTERRUPTED`, `releaseAfterFinalization = true`), finalizes the valid video clip (`MediaOutput.Published` or `Recoverable`), and only then emits `RELEASE_CAMERA`.
- **Process Death Reconciliation:** Because `SessionGeneration` includes a per-process `processNonce`, any persisted generation is automatically stale after process restart. On cold start, a background maintenance check reconciles the durable private media journal (`PrivateMediaInventory`) and cleans up any owned stale `PENDING_MEDIASTORE` rows without auto-starting the camera or recorder.

---

## 7. Privacy, Offline Operation, Metadata & Original-vs-Processed Comparison

### 7.1 Local-First Privacy UX
- **Zero Cloud / Zero Account Onboarding:** First launch goes straight to the camera (or single camera permission card in P1) with **zero sign-in walls, analytics consent popups, or network calls**. Works identically in Airplane Mode.
- **Privacy Assurance Badge:** On the first-time permission card and at the top of Settings, a clear statement reads: *"100% On-Device · No cloud uploads, no telemetry."*

### 7.2 Ordinary Photographs vs. Diagnostic Exports ([MEDIA_AND_PRIVACY_CONTRACT.md](../architecture/MEDIA_AND_PRIVACY_CONTRACT.md))
- **Ordinary Photographs Preserve Useful EXIF/DNG Metadata:**
  - Normal user captures preserve exposure time, ISO, aperture, focal length, white balance, capture timestamp, color profile, dimensions, orientation, and DNG calibration tags (`ColorMatrix1/2`, `BlackLevel`, `WhiteLevel`, `LensShadingMap`).
  - Orientation is normalized once without repeated lossy JPEG re-encoding, and **ordinary captures never perform blanket `MakerNote` deletion**.
  - **Location / GPS Tagging:** **Off by default** (no location permission exists in P0/P1). When location is off, any GPS tags present in encoder output are removed before publication, and known serial/owner identifier tags are suppressed through tested parsing.
- **Front Camera Mirroring Separation ([PRODUCT_REQUIREMENTS.md](../product/PRODUCT_REQUIREMENTS.md)):**
  - The live front-camera viewfinder is always mirrored horizontally for natural framing.
  - In Settings (`Save mirrored selfies`), **Off by default** saves the true un-flipped orientation (so text reads left-to-right), while **On** saves the image as seen in the mirror.
- **Proposed Redacted v0.2 Diagnostic Export Envelope (`T-13`, `T-14`):**
  - In `Settings -> Device Capability Report` (proposed for P1+ implementation; not implemented in P0 code), diagnostic exports use a structured, allowlisted `schemaVersion: "0.2"` JSON envelope containing coarse device/software class, camera alias, exact stream parameters, typed failure/fallback reasons, durations/counts, and thermal category.
  - Diagnostic exports **strictly exclude** EXIF blobs, `MakerNote`, `ImageDescription`, GPS, serial/owner identifiers, `processNonce`, raw build fingerprints (`ro.build.fingerprint` is never collected or requested), raw camera IDs, personal paths, and image bytes. An exported JSON report is diagnostic data only and is **never accepted as a live `EvidenceOrigin.DEVICE_OBSERVATION` verification proof** (remembering that `EvidenceOrigin` in `:core:contracts` has only two values: `SYNTHETIC` and `DEVICE_OBSERVATION`).

### 7.3 Original-vs-Processed Comparison UX (1.0+ Precision Engine)
When multi-frame or RAW+JPEG modes are active in 1.0+:
- **Dual-Output Clarity (`T-06`):** Note that `PhotoPolicy.select(...)` in Contract v0.2 evaluates 2-output baseline sessions (`StillOutput.JPEG` or `StillOutput.RAW_DNG`). Simultaneous 3-stream `RAW + JPEG` (`PREVIEW + JPEG + RAW_SENSOR`) requires a dedicated 1.0 selector contract verifying the 3-stream `SessionConfiguration`. When active in 1.0+, or when `Save Unenhanced Reference Frame` is enabled in Settings (with explicit storage usage disclosure), both files are clearly labeled in metadata (`_RAW.dng`, `_NAT.jpg`, `_ADP.jpg`).
- **Press-and-Hold Reference Inspection:** In the in-app post-capture review screen (1.0 target), pressing and holding on an enhanced photo temporarily displays the unenhanced anchor frame (`Original Reference`) alongside `AppliedProcessing(profile, recipeId, recipeVersion)`.
