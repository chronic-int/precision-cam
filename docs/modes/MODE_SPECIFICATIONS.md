# Precision Cam — Camera Mode Specifications & Capability Contracts

**Document status:** P0 Supporting Deliverable (Prompt B — Antigravity)
**Version:** 1.0 — 2026-10-19
**Owner:** Antigravity (UX & Compatibility Lead)
**Aligned contracts:** `docs/product/PRODUCT_REQUIREMENTS.md`, `docs/architecture/CAPABILITY_CONTRACT.md`, `docs/architecture/PRECISION_ENGINE_CONTRACT.md`, `docs/architecture/QUALITY_GATES.md`

---

## 1. Release Scoping & Latency Taxonomy

### 1.1 Scoped Release Tiers (Synchronized with `PRODUCT_REQUIREMENTS.md`)
No mode is presented as working until its underlying adapter, session verification, and processing pipeline exist and pass acceptance tests.

| Release Tier | Included Modes | Gate Rule |
| :--- | :--- | :--- |
| **P1 / MVP** | **Photo** (P1 baseline + MVP controls), **Video** (MVP SDR recording) | Mandatory daily-driver foundation. Must work offline on first launch with zero custom neural dependency |
| **1.0 Target Candidates** | **Pro Photo**, **RAW/DNG**, **Portrait**, **Night** | Shipped in 1.0 **only** on devices/lenses where required `CameraCapabilities` and extensions/pipelines are `Support.VERIFIED` |
| **Post-1.0 / Later / Research** | **Pro Video**, **Panorama**, **Time-lapse**, **Slow Motion**, **Macro**, **High Resolution**, **Document** | Excluded from P1/MVP and gated behind standalone pipeline validation. Never shown as mock buttons in release builds |

### 1.2 Processing Latency Categories

| Category | Shutter-to-Capture (p95) | Capture-to-Published (p95) | Viewfinder Blocking | Applicable Modes |
| :--- | :--- | :--- | :--- | :--- |
| **Tier L0 — Instant Baseline** | `<= 500 ms` (warm) | `<= 1.5 s` | `0 ms` (Non-blocking save) | Photo (`Natural`), Pro Photo (JPEG), Macro (JPEG), Document (single frame) |
| **Tier L1 — Interactive Burst / RAW** | `<= 500 ms` first frame | `<= 2.5 s` | `0 ms` after exposure burst (`<= 300 ms` acquisition) | Photo (`Precision Adaptive`), RAW/DNG, Portrait, High Resolution |
| **Tier L2 — Heavy Multi-Frame** | `<= 1.5 s` exposure window | `<= 4.5 s` | `0 ms` after exposure countdown completes | Photo (`Maximum Quality`), Night, Panorama stitching |
| **Tier RT — Real-Time Stream** | Frame deadline `< 33.3 ms` (30 fps) / `< 16.6 ms` (60 fps) | Finalize `<= 1.0 s` on Stop | Continuous encoder surface; zero photo-engine blocking | Video, Pro Video, Slow Motion, Time-lapse |

---

## Mode 1: Photo (`P1 / MVP`)

### 1. User Goal and Entry/Exit Path
- **Release Stage:** `P1` (baseline preview + capture) / `MVP` (full everyday controls).
- **User Goal:** Capture dependable, natural, well-exposed still photographs quickly with one hand in any everyday situation.
- **Entry Path:** Default mode on app launch (`Intent.ACTION_MAIN`, `MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA`) and center slot in Zone 3 Mode Strip.
- **Exit Path:** Swipe/tap to another verified mode in Zone 3, tap Gallery thumbnail (after `Saved`), or system Back/Home (`PREVIEWING -> SUSPENDED`).

### 2. Controls and Expected Interactions
- **Primary Deck:** Shutter (`76.dp`), Gallery thumbnail (`56.dp`), Front/Rear/External camera switch (`56.dp`, shown if `>1` accessible camera).
- **Viewfinder Controls:** Tap for AF/AE metering + vertical EV compensation slider (`-2.0` to `+2.0 EV`); long-press (`500 ms`) for `AF/AE LOCKED`; verified optical lens pills (`0.6x`, `1.0x`, `2.0x`) + pinch-to-zoom.
- **Top Bar:** Flash (`Off`/`Auto`/`On`/`Torch` if `Feature.FLASH == VERIFIED`), Processing Profile (`Natural` / `Precision Adaptive` / `Maximum Quality`), Aspect Ratio (`4:3` sensor-native default, `16:9` crop), Timer (`Off`/`3s`/`10s`), Settings.

### 3. Required Camera Features and Optional Hardware Accelerations
- **Mandatory:** `android.permission.CAMERA`, at least one accessible camera ID with `SessionCombination(PRIVATE_PREVIEW, JPEG)` marked `Support.VERIFIED` via CameraX `Preview + ImageCapture`.
- **Optional Per-Camera Features:** `Feature.FLASH`, `CONTROL_AE_COMPENSATION_RANGE`, `CONTROL_AF_AVAILABLE_MODES`, logical multi-camera zoom ratio range (`CONTROL_ZOOM_RATIO_RANGE`), `SessionCombination(PRIVATE_PREVIEW, YUV_420_888)` for future multi-frame profiles.
- **Optional Acceleration:** Hardware ISP JPEG encoder (default); GPU/CPU bounded worker for future `MULTI_FRAME` profile when qualified.

### 4. Behavior on Supported, Limited, and Unsupported Devices
- **Supported (`FULL` / `LEVEL_3` with verified YUV & burst budget):** Full AF/AE, lens switching, flash, and selectable `Natural` / `Precision Adaptive` / `Maximum Quality` profiles.
- **Limited (`LEGACY` / `LIMITED` or API 23–28 with `ThermalState.UNKNOWN`):** Binds `PhotoPipeline.BASELINE_JPEG` (`Natural`). If user selects `Precision Adaptive` or `Maximum Quality`, `PhotoPolicy.select()` returns `BASELINE_JPEG` with `FallbackReason` (`ENGINE_NOT_VALIDATED`, `YUV_SESSION_NOT_VERIFIED`, or `BUDGET_LIMIT`) and displays the truthful `ADP -> NAT` badge. Fixed-focus sensors omit the AF hunting ring and show `AE Point` only.
- **Unsupported (No accessible camera or baseline bind fails):** Transitions to `CameraState.ERROR` with actionable explanation (`"No usable camera stream could be opened"` + `Retry`).

### 5. Lifecycle, Background, Permissions, and Failure Cases
- **Permission Denied/Revoked:** Transitions immediately to `AWAITING_PERMISSION` with rationale or `[ Open App Settings ]`; clears cached capability state.
- **Backgrounding:** If in `PREVIEWING`, releases camera (`SUSPENDED`). If in `CAPTURING` (before frames acquired), cancels cleanly and closes leases. If in `SAVING`, completes atomic `MediaStore` write on bounded IO worker.
- **Storage Failure:** Preserves app-private temp file and presents SAF export / retry sheet; never emits `CaptureOutcome.Saved`.

### 6. Quality/Usability Acceptance Criteria and Future Enhancements
- **Acceptance Criteria:** `>= 99%` valid published JPEGs across `>= 1,000` shutters; warm preview start `p95 <= 1.0 s`; warm shutter latency `p95 <= 500 ms`; exact `0/90/180/270` EXIF orientation; zero memory growth across 100 captures.
- **Future Enhancements (1.0+):** Zero-shutter-lag (ZSL) ring buffer for `Precision Adaptive`, live histogram overlay option, Ultra HDR (gain-map JPEG) when verified on API 34+.

### 7. Dependencies on Precision Engine and Expected Latency Category
- **`Natural` Profile:** Zero dependency on `PrecisionEngine` (`PhotoPipeline.BASELINE_JPEG`); **Tier L0 (`<= 500 ms` shutter, `<= 1.5 s` save)**.
- **`Precision Adaptive` / `Maximum Quality` (1.0+ when engine implemented):** Requires qualified `PrecisionEngine.process()` (alignment -> motion rejection -> fusion -> denoise -> tone mapping) with verified `YUV_420_888` session and `WorkloadBudget.permitsBurst() == true`; **Tier L1 (`<= 2.5 s`) / Tier L2 (`<= 4.5 s`)**.

---

## Mode 2: Video (`MVP after P1`)

### 1. User Goal and Entry/Exit Path
- **Release Stage:** `MVP` (immediately following P1 still foundation).
- **User Goal:** Record smooth, uninterrupted SDR video with reliable audio sync and predictable framing.
- **Entry Path:** Tap/swipe to `VIDEO` in Zone 3 Mode Strip or launch via `MediaStore.ACTION_VIDEO_CAPTURE`.
- **Exit Path:** Tap `Stop` (`RECORDING -> FINALIZING -> PREVIEWING`), then switch mode or exit app. Mode switching is **locked during `RECORDING`**.

### 2. Controls and Expected Interactions
- **Idle (`PREVIEWING`):** Resolution/FPS selector pill (`1080p · 30` preferred default, `720p · 30` fallback, `1080p · 60` or `4K · 30` only when verified in `videoProfiles`), Audio toggle (`Mic On` / `Muted`), Torch toggle (if `Feature.FLASH == VERIFIED`), Verified lens pills, Red record shutter.
- **Active (`RECORDING`):** Record button morphs into red Stop square **only after** Recorder `Start` event fires. Top bar displays `● REC 00:00` timer and audio state. Smooth in-session zoom and tap AF/AE remain active; **camera flip, cross-session lens rebind, mode strip, and still capture are locked (`ADR 0005`)**.

### 3. Required Camera Features and Optional Hardware Accelerations
- **Mandatory:** `android.permission.CAMERA`, verified CameraX `Preview + VideoCapture<Recorder>` session combination matching a `VideoProfile` (`width`, `height`, `framesPerSecond`, `mimeType`, `dynamicRange = SDR`, `evidence.support == VERIFIED`), and hardware/platform `MediaCodec` encoder.
- **Optional:** `android.permission.RECORD_AUDIO` (for audio track), `Feature.STABILIZATION` (verified video stabilization without unannounced FOV/FPS breakage).

### 4. Behavior on Supported, Limited, and Unsupported Devices
- **Supported:** Records `1080p @ 30fps` SDR (or user-selected verified profile) with hardware H.264/HEVC encoding and AAC audio.
- **Limited (Device cannot bind `1080p/30` or lacks stabilization):** Automatically selects highest verified lower `VideoProfile` (e.g., `720p · 30`) and **visibly displays `720p · 30` in Zone 1** so the user is never misled about resolution.
- **Unsupported (No verified `Preview + VideoCapture` combination):** Video mode displays explicit unavailability card (`"Video recording combination could not be verified on this camera"`).

### 5. Lifecycle, Background, Permissions, and Failure Cases
- **Microphone Permission Denied:** Prompts in context before recording. User can choose `[ Record Silent Video ]` (`RecordingSession.start(audioEnabled = false)` with persistent `🔇 Muted` badge) or open Settings. Never alters audio track mid-recording.
- **Backgrounding / Screen Lock / Permission Revoke / `ThermalState.CRITICAL`:** Immediately invokes `RecordingSession.stop()`, transitions through `FINALIZING`, flushes and closes muxer, and publishes the valid clip (`RecordingResult.Saved` or `Failed` with `recoverableContentUri`) before releasing surfaces.
- **Thermal `MODERATE` / `SEVERE`:** Drops any optional `ImageAnalysis` first; never rebinds resolution mid-file (`SYSTEM_ARCHITECTURE.md` Line 94).

### 6. Quality/Usability Acceptance Criteria and Future Enhancements
- **Acceptance Criteria:** 10-minute continuous `1080p/30` SDR recording with `0` crashes/ANRs, `<= 1%` dropped frames, and `<= 100 ms` absolute A/V sync drift (`QUALITY_GATES.md` Line 18).
- **Future Enhancements (Post-1.0):** Pause/resume recording, external USB/Bluetooth microphone selection, 10-bit HLG/HDR10 recording on API 33+ verified sensors.

### 7. Dependencies on Precision Engine and Expected Latency Category
- **Precision Engine Dependency:** **None (`ADR 0005`).** Video bypasses `PrecisionEngine` completely and feeds hardware encoder surfaces directly on a dedicated executor.
- **Latency Category:** **Tier RT (`< 33.3 ms` frame delivery @ 30 fps; finalize `<= 1.0 s`)**.

---

## Mode 3: Portrait (`1.0 Candidate`)

### 1. User Goal and Entry/Exit Path
- **Release Stage:** `1.0 Candidate`.
- **User Goal:** Capture flattering human or pet portraits with natural optical-style background separation and accurate skin tones.
- **Entry Path:** Select `PORTRAIT` from Zone 3 (if promoted) or `More` drawer.
- **Exit Path:** Switch to `PHOTO` or another mode.

### 2. Controls and Expected Interactions
- **Controls:** Shutter, Front/Rear switch, Optical focal-length selector (defaults to `1x` or verified `2x`/`3x` portrait lens if exposed), Blur strength / Aperture simulation slider (only if supported by the active extension or validated segmentation pipeline), Face/Eye AF indicator box, Natural skin-tone preservation lock (no plastic skin smoothing).

### 3. Required Camera Features and Optional Hardware Accelerations
- **Mandatory (Path A — OEM Extension):** `Feature.PORTRAIT_EXTENSION == Support.VERIFIED` via CameraX `ExtensionsManager.isExtensionAvailable(ExtensionMode.BOKEH)` and successful extension session bind.
- **Mandatory (Path B — Native Precision Engine, if Path A absent):** Verified `YUV_420_888` session + qualified `NeuralRuntime` depth/segmentation model (`RuntimeQualification.correctnessPassed == true` within latency/memory budget).
- **Optional Acceleration:** Dual-pixel / stereo depth stream (`CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_DEPTH_OUTPUT`), GPU/NPU delegate via LiteRT `CompiledModel`.

### 4. Behavior on Supported, Limited, and Unsupported Devices
- **Supported:** Renders natural background defocus while keeping eyelashes, hair strands, glasses, and skin texture sharp and authentic. Displays source badge (`Bokeh · Optical/Extension` or `Bokeh · Precision Depth`).
- **Limited (Warm thermal `MODERATE`/`SEVERE` or memory budget exceeded during Path B):** Disables multi-frame/neural depth and explicitly prompts: *"Portrait blur unavailable while device is warm — Switch to standard Photo?"*
- **Unsupported (`PORTRAIT_EXTENSION == UNSUPPORTED` and no qualified segmentation runtime):** Mode is disabled in `More` with explanation (`"Portrait depth processing is not supported on this device"`). Never applies a fake radial vignette blur.

### 5. Lifecycle, Background, Permissions, and Failure Cases
- **Extension Session Latency/Cancel:** CameraX Extensions can have high session-initialization latency or fail on rapid lens switches; coordinator serializes bind and disables extension on bind error (`CAPABILITY_CONTRACT.md` Line 51), offering a 1-tap fallback to `Photo`.
- **No Subject Detected:** Captures clean standard photo without corrupting background regions, notifying `"No subject depth detected — saved standard photo"`.

### 6. Quality/Usability Acceptance Criteria and Future Enhancements
- **Acceptance Criteria:** Zero plastic skin-smoothing or facial geometry distortion; accurate skin-tone reproduction across Fitzpatrick scales I–VI; clean edge mattes around hair/eyewear in controlled `IMAGE_QUALITY_PROTOCOL.md` tests.
- **Future Enhancements:** Post-capture depth map (`Dynamic Depth` / gain map) editing.

### 7. Dependencies on Precision Engine and Expected Latency Category
- **Precision Engine Dependency:** Path A uses verified CameraX `ExtensionMode.BOKEH` (with explicit source disclosure per `PRECISION_ENGINE_CONTRACT.md` Line 97); Path B uses `PrecisionEngine` segmentation + shallow-DOF stage + `NeuralRuntime`.
- **Latency Category:** **Tier L1 (`<= 2.5 s` capture-to-published)**.

---

## Mode 4: Pro Photo (`1.0 Candidate`)

### 1. User Goal and Entry/Exit Path
- **Release Stage:** `1.0 Candidate`.
- **User Goal:** Exercise granular, truthful manual control over exposure time, ISO sensitivity, manual focus distance, white balance, and metering without hidden auto-overrides.
- **Entry Path:** Tap `PRO` in Zone 3 Mode Strip.
- **Exit Path:** Tap `PHOTO` or another mode; manual settings can optionally be persisted across sessions via a `"Keep Pro settings"` preference.

### 2. Controls and Expected Interactions
- **Pro Control Arc / Rail (Above Zone 3):**
  - **`M / S / ISO` Exposure Dials:** Shutter Speed (`SENSOR_INFO_EXPOSURE_TIME_RANGE`, e.g., `1/8000s` to `30s`, or `Auto`), ISO (`SENSOR_INFO_SENSITIVITY_RANGE`, e.g., `ISO 50` to `ISO 6400`, or `Auto`), EV Compensation (`-3.0` to `+3.0 EV` when either ISO or Shutter is `Auto`; displays real-time metered EV delta when both are manual).
  - **`WB` White Balance:** Presets + Kelvin slider (`2300K–10000K` when `CONTROL_AWB_MODE_OFF` / color correction gains are verified) or `Auto`.
  - **`MF / AF` Focus Slider:** Linear diopter scrub (`0.0` infinity to `LENS_INFO_MINIMUM_FOCUS_DISTANCE`) with toggleable `Auto` button.
- **Format Toggle in Zone 1:** `[ JPEG ]` / `[ RAW (DNG) ]` / `[ RAW + JPEG ]` (each shown **only** when the corresponding `Feature.RAW` and exact 2-stream or 3-stream session is `Support.VERIFIED`).
- **Reset Pill:** 1-tap `[ Reset All to Auto ]` pill whenever any parameter is manually locked.

### 3. Required Camera Features and Optional Hardware Accelerations
- **Mandatory:** At least one of `Feature.MANUAL_EXPOSURE == Support.VERIFIED` (`REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR`) or `Feature.MANUAL_FOCUS == Support.VERIFIED` or exposed AE/AWB lock & compensation controls on the selected camera ID.
- **Per-Control Gating Rule (`PRODUCT_REQUIREMENTS.md` Line 39):** Omit or disable individual unsupported manual dials rather than faking them. For example, if a front or ultra-wide camera supports manual ISO/Shutter (`MANUAL_SENSOR`) but is fixed-focus (`minFocusDistance == 0`), the `MF` dial reads `Fixed Focus` (disabled) while `ISO` and `Shutter` work normally.

### 4. Behavior on Supported, Limited, and Unsupported Devices
- **Supported (`FULL` / `LEVEL_3`):** All verified manual sliders active; live preview reflects manual exposure/WB changes via `Camera2Interop` capture request keys; capture result verifies applied ISO/exposure time.
- **Limited (`LIMITED` device exposing only EV compensation, AE/AWB lock, and AF):** Only verified controls are interactive; unsupported `Shutter`/`ISO` dials show `"Hardware locked to Auto on this lens"`.
- **Unsupported (`LEGACY` device with zero manual request keys):** Pro Photo displays a clear banner (`"This camera does not expose manual sensor controls"`) and offers `[ Return to Photo ]`.

### 5. Lifecycle, Background, Permissions, and Failure Cases
- **Lens Switch Mid-Pro:** Switching from `1x` (which supports `ISO 50–6400`, `1/8000s–30s`, `MF`) to `0.6x` (which supports `ISO 100–3200`, `1/4000s–1s`, `Fixed Focus`) immediately clamps parameter ranges to the new lens's `CameraCharacteristics` and resets unsupported manual focus to `Auto/Fixed`.
- **Long Exposure (`> 0.5s`) Interruption:** Displays a countdown ring during `CAPTURING` with a `[ Cancel ]` button; backgrounding cancels capture and closes leases safely.

### 6. Quality/Usability Acceptance Criteria and Future Enhancements
- **Acceptance Criteria:** Captured EXIF/CaptureResult `ExposureTime` and `ISOSpeedRatings` match user-requested dial values within hardware step tolerance on 20/20 test shots; dials meet `>= 48.dp` touch target height and TalkBack slider semantics (`RangeInfo`).
- **Future Enhancements:** Live luminance/RGB histogram, zebra highlight clipping warning, focus peaking overlay (requires verified 3-stream `Preview + Capture + YUV Analysis` session).

### 7. Dependencies on Precision Engine and Expected Latency Category
- **Precision Engine Dependency:** Default Pro Photo uses `PhotoPipeline.BASELINE_JPEG` or `BASELINE_RAW` so manual exposure and noise characteristics remain 100% faithful to the photographer's chosen shutter/ISO.
- **Latency Category:** **Tier L0 (`<= 500 ms` + chosen shutter duration; `<= 1.5 s` save)** for JPEG; **Tier L1 (`<= 2.5 s` save)** for RAW/DNG.

---

## Mode 5: Pro Video (`Post-1.0 / Later`)

### 1. User Goal and Entry/Exit Path
- **Release Stage:** `Post-1.0 / Later` (requires proven recording isolation + live manual request survival).
- **User Goal:** Record video with locked manual shutter angle/speed (e.g., 180° shutter rule `1/60s` at `30fps`), manual ISO, locked white balance, and manual focus pulls without auto-exposure pumping.
- **Entry Path:** Select `PRO VIDEO` from `More` drawer (or toggle `Video` inside `Pro` mode once implemented).
- **Exit Path:** Stop recording (`FINALIZING -> PREVIEWING`), then switch mode.

### 2. Controls and Expected Interactions
- **Controls:** Manual Shutter Speed (constrained to `<= 1 / FPS`, e.g., `1/30s` to `1/8000s` at `30fps`), Manual ISO, Kelvin WB lock, Smooth Manual Focus pull slider, Resolution/FPS/Bitrate selector, Audio input metering bar (`dBFS`) with clipping indicator.
- **During Recording:** Unlike lens/session rebinds (which are locked), **in-session `CaptureRequest` parameter updates** (`SENSOR_EXPOSURE_TIME`, `SENSOR_SENSITIVITY`, `LENS_FOCUS_DISTANCE`) must apply smoothly per frame without dropping encoder frames or resetting timestamps.

### 3. Required Camera Features and Optional Hardware Accelerations
- **Mandatory:** Verified `VideoProfile` + `Feature.MANUAL_EXPOSURE == VERIFIED` + verified survival of manual `Camera2Interop` capture request parameters across an active `Recorder` session without frame rate collapse (`PRODUCT_REQUIREMENTS.md` Line 40).
- **Optional:** `Feature.MANUAL_FOCUS`, flat/neutral tone curve (`TONEMAP_MODE_CONTRAST_CURVE` / `GAMMA_VALUE`), external microphone routing.

### 4. Behavior on Supported, Limited, and Unsupported Devices
- **Supported:** Full manual exposure, WB, and focus pulls during recording with stable frame timestamps.
- **Limited (Device overrides manual exposure when video stabilization or 60fps is enabled):** Explicitly warns the user and offers a choice between `[ Manual Exposure ]` and `[ Auto Video ]` (`PRODUCT_REQUIREMENTS.md` Line 40).
- **Unsupported:** Hidden in P1/MVP; disabled on cameras without `MANUAL_SENSOR`.

### 5. Lifecycle, Background, Permissions, and Failure Cases
- Same strict recording isolation and finalization rules as `Video` (`ADR 0005`). If a manual shutter speed slower than `1 / FPS` was set in Pro Photo before entering Pro Video, it is automatically clamped to `1 / FPS` with a toast notice (`"Shutter clamped to 1/30s for 30 fps video"`).

### 6. Quality/Usability Acceptance Criteria and Future Enhancements
- **Acceptance Criteria:** Manual ISO/Shutter lock exhibits `0` unintended AE drift across lighting changes in a 5-minute clip; frame drop rate `<= 1%`; timestamps monotonically increasing.
- **Future Enhancements:** 10-bit Log profile / LUT preview assist (non-destructive preview LUT), waveform monitor.

### 7. Dependencies on Precision Engine and Expected Latency Category
- **Precision Engine Dependency:** **None (`ADR 0005`).** Direct hardware encoder path.
- **Latency Category:** **Tier RT (`< 33.3 ms` @ 30 fps / `< 16.6 ms` @ 60 fps)**.

---

## Mode 6: Night (`1.0 Candidate`)

### 1. User Goal and Entry/Exit Path
- **Release Stage:** `1.0 Candidate`.
- **User Goal:** Capture clean, balanced low-light photos with preserved shadow detail and controlled highlights without a tripod, while retaining a realistic nighttime atmosphere (not turning midnight into artificial noon).
- **Entry Path:** Select `NIGHT` from Zone 3 or `More` drawer (or tap the non-intrusive `"Night mode available"` suggestion pill when scene lux is low and Night is verified).
- **Exit Path:** Tap `PHOTO` or another mode; during exposure countdown, tapping shutter (`[ Stop ]`) cancels or finishes early cleanly.

### 2. Controls and Expected Interactions
- **Controls:** Exposure duration indicator (`Auto (1.5s)` / `Max (4.0s)`), Stability crosshair (helps user hold phone steady during burst capture), Lens selector (verified lenses only), Flash **forced Off**.
- **Feedback:** During `CAPTURING`, displays a high-contrast circular countdown timer (`Hold steady · 1.2s`) and fires a completion haptic/border pulse the instant the last sensor frame is captured so the user knows they can lower the phone while `SAVING` finishes in the background.

### 3. Required Camera Features and Optional Hardware Accelerations
- **Mandatory (Path A — OEM Extension):** `Feature.NIGHT_EXTENSION == Support.VERIFIED` via CameraX `ExtensionMode.NIGHT`.
- **Mandatory (Path B — Native Precision Engine):** Verified `YUV_420_888` (or `RAW_SENSOR`) burst session + qualified `PrecisionEngine` multi-frame alignment, motion rejection, burst fusion, and spatial/temporal denoise recipe + `WorkloadBudget.permitsBurst() == true`.
- **Optional Acceleration:** Optical Image Stabilization (`Feature.STABILIZATION`), hardware gyro timestamps for homography/alignment, GPU/NPU denoise stage.

### 4. Behavior on Supported, Limited, and Unsupported Devices
- **Supported:** Captures multi-frame burst or verified OEM Night extension; outputs low-noise JPEG with natural dark sky rendering.
- **Limited (Thermal `MODERATE`/`SEVERE` or insufficient RAM budget for burst):** Refuses unverified heavy burst (`PhotoPolicy.select() -> FallbackReason.BUDGET_LIMIT`) and explicitly offers **`[ Capture Baseline Photo ]`** (`PRODUCT_REQUIREMENTS.md` Line 41) rather than running an unvalidated slow capture.
- **Unsupported:** Mode is unavailable with explanation; never simulates "Night Mode" by simply applying a digital gamma curve lift to a single noisy JPEG.

### 5. Lifecycle, Background, Permissions, and Failure Cases
- **Excessive Hand Shake / Subject Motion:** `PrecisionEngine` motion rejection falls back to the sharpest anchor frame (`ProcessingOutcome.UseOriginal` or reduced frame merge) rather than producing ghosted double edges (`PRECISION_ENGINE_CONTRACT.md` Line 96).
- **Early Cancellation / Backgrounding:** Closes all acquired `FrameLease` buffers immediately without memory leaks.

### 6. Quality/Usability Acceptance Criteria and Future Enhancements
- **Acceptance Criteria:** Measurable SNR improvement over `Natural` single-frame baseline in `< 10 lux` test scenes without ghosting or hallucinated textures; memory peak strictly within `WorkloadBudget.processingMemoryBytes`.
- **Future Enhancements:** Tripod detection (automatic extended integration when gyro variance approaches zero).

### 7. Dependencies on Precision Engine and Expected Latency Category
- **Precision Engine Dependency:** High (Path B requires full multi-frame alignment + motion rejection + fusion + denoise stage graph; Path A uses verified CameraX `NIGHT` extension).
- **Latency Category:** **Tier L2 (`<= 1.5 s`–`4.0 s` capture window; `<= 4.5 s` post-capture background publish)**.

---

## Mode 7: Panorama (`Post-1.0 / Later`)

### 1. User Goal and Entry/Exit Path
- **Release Stage:** `Post-1.0 / Later`.
- **User Goal:** Capture wide-field scenic vistas (`120°–270°`) by smoothly panning the phone across a horizontal or vertical arc.
- **Entry Path:** Select `PANORAMA` from `More` drawer (once implemented and verified).
- **Exit Path:** Tap `Stop` to finish and stitch current sweep, or switch mode.

### 2. Controls and Expected Interactions
- **Controls:** Sweep direction toggle (Left-to-Right default, Right-to-Left, Vertical), live horizontal alignment guide rail with pitch/roll drift arrows (`"Keep arrow on the line"` / `"Slow down"`), Shutter to start sweep, Stop button to complete early.

### 3. Required Camera Features and Optional Hardware Accelerations
- **Mandatory:** Verified continuous `YUV_420_888` stream + AE/AWB lock (`CONTROL_AE_LOCK`, `CONTROL_AWB_LOCK` so sky brightness doesn't band across frames) + hardware gyroscope/rotation vector sensor for pose tracking + validated cylindrical/spherical stitching & seam-blending pipeline (`PRODUCT_REQUIREMENTS.md` Line 42).

### 4. Behavior on Supported, Limited, and Unsupported Devices
- **Supported:** Locks exposure/WB on first frame, guides sweep, stitches aligned keyframes, crops to clean rectangular bounds, and publishes high-resolution panorama.
- **Limited / Unsupported:** Unavailable on devices lacking AE lock, continuous YUV streaming, or sufficient memory allowance for stitching buffers. **Never crops a single 16:9 frame into a thin strip and calls it a Panorama (`PRODUCT_REQUIREMENTS.md` Line 42).**

### 5. Lifecycle, Background, Permissions, and Failure Cases
- **Fast Pan / Excessive Tilt Drift:** Stops sweep early, stitches the valid captured arc if `>= 2` keyframes succeeded, or discards cleanly with `"Pan was too fast — try moving smoothly"`.
- **Backgrounding Mid-Sweep:** Cancels sweep and releases all intermediate tile buffers.

### 6. Quality/Usability Acceptance Criteria and Future Enhancements
- **Acceptance Criteria:** Zero visible vertical exposure seams or broken horizon lines on tripod-mounted pan sweep; bounded memory footprint via incremental strip blending.
- **Future Enhancements:** Moving-object seam avoidance.

### 7. Dependencies on Precision Engine and Expected Latency Category
- **Precision Engine Dependency:** Dedicated Panorama cylindrical projection, keyframe registration, and multiband seam-blending pipeline under `WorkloadBudget`.
- **Latency Category:** **Tier L2 (`<= 4.5 s` post-sweep stitch and publish)**.

---

## Mode 8: Time-Lapse (`Post-1.0 / Later`)

### 1. User Goal and Entry/Exit Path
- **Release Stage:** `Post-1.0 / Later`.
- **User Goal:** Record condensed hyper-lapse/time-lapse videos of slow processes (clouds, sunset, traffic) over minutes or hours with smooth exposure transitions and minimal storage/thermal footprint.
- **Entry Path:** Select `TIME-LAPSE` from `More` drawer.
- **Exit Path:** Tap `Stop` to finalize encoded MP4 video.

### 2. Controls and Expected Interactions
- **Controls:** Capture Interval pill (`0.5s`, `1s`, `2s`, `5s`, `10s`), Output Resolution (`1080p · 30fps`), AE smoothing / lock toggle, Dual timer readout (`Elapsed real time 10:00 -> Clip duration 00:20`), Battery/Storage headroom indicator.

### 3. Required Camera Features and Optional Hardware Accelerations
- **Mandatory:** Verified interval frame capture + hardware `MediaCodec` video encoder configured with synthesized presentation timestamps (`PTS = frameIndex * (1_000_000 / 30)` microseconds) + audio track disabled (`PRODUCT_REQUIREMENTS.md` Line 43).

### 4. Behavior on Supported, Limited, and Unsupported Devices
- **Supported:** Captures frames at exact monotonic intervals, encodes directly into an MP4 container (avoiding thousands of loose JPEG files on disk), and dims the OLED preview overlay after 30 seconds of untouch inactivity (`"Tap to wake viewfinder"`) to save battery and prevent heat buildup.
- **Limited / Unsupported:** Disabled if encoder surface timestamp pacing is not verified.

### 5. Lifecycle, Background, Permissions, and Failure Cases
- **Interrupted Session Recoverability (`PRODUCT_REQUIREMENTS.md` Line 43):** Periodic muxer sync ensures that if battery drops below `5%`, storage fills up, thermal reaches `CRITICAL`, or the user backgrounds the app, the time-lapse immediately finalizes and saves a valid, playable video of all frames captured up to that moment.

### 6. Quality/Usability Acceptance Criteria and Future Enhancements
- **Acceptance Criteria:** 30-minute time-lapse (`1s` interval -> `60s` 30fps output) plays back at exact `30.0 fps` with zero corrupt frames, zero audio track, and no exposure flicker.
- **Future Enhancements:** Manual shutter speed / motion-blur trail option.

### 7. Dependencies on Precision Engine and Expected Latency Category
- **Precision Engine Dependency:** None (interval video encoder pipeline).
- **Latency Category:** **Tier RT (periodic interval encode; finalize `<= 1.0 s`)**.

---

## Mode 9: Slow Motion (`Post-1.0 / Later`)

### 1. User Goal and Entry/Exit Path
- **Release Stage:** `Post-1.0 / Later`.
- **User Goal:** Capture genuine high-frame-rate video (`120 fps` or `240 fps`) for smooth slow-motion playback of fast action.
- **Entry Path:** Select `SLOW MOTION` from `More` drawer.
- **Exit Path:** Tap `Stop` (`FINALIZING -> PREVIEWING`).

### 2. Controls and Expected Interactions
- **Controls:** Verified High-Speed Profile selector (`1080p · 120fps`, `720p · 240fps` — only pairs actually exposed by the sensor), Torch toggle (flicker-free warning in indoor AC lighting), Record/Stop shutter.

### 3. Required Camera Features and Optional Hardware Accelerations
- **Mandatory (`PRODUCT_REQUIREMENTS.md` Line 44 & `CAPABILITY_CONTRACT.md` Line 49):**
  - `Feature.HIGH_SPEED == Support.VERIFIED` (`CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_CONSTRAINED_HIGH_SPEED_VIDEO`).
  - Non-empty `StreamConfigurationMap.getHighSpeedVideoSizes()` and `getHighSpeedVideoFpsRangesFor(size)`.
  - Verified `CameraConstrainedHighSpeedCaptureSession` + `MediaCodec` encoder profile capable of sustaining the target FPS or time-stretched `30fps` playback container metadata.

### 4. Behavior on Supported, Limited, and Unsupported Devices
- **Supported:** Records genuine high-speed sensor frames and writes an MP4 with verified playback rate metadata.
- **Limited / Unsupported:** Many budget/mid-range devices and secondary/front lenses do not support `CONSTRAINED_HIGH_SPEED_VIDEO`. On those cameras, Slow Motion is **strictly unavailable** with a clear hardware explanation. Never duplicate `30fps` frames or run optical-flow frame interpolation and label it hardware `120fps` Slow Motion.

### 5. Lifecycle, Background, Permissions, and Failure Cases
- High-speed sessions require fixed FPS ranges (`[120, 120]` or `[240, 240]`), shorter maximum exposure times (`<= 8.3 ms` at `120fps`), and high thermal/encoder bandwidth. At `ThermalState.SEVERE` or `CRITICAL`, safely finalizes clip and warns the user.

### 6. Quality/Usability Acceptance Criteria and Future Enhancements
- **Acceptance Criteria:** MediaExtractor / frame-timestamp inspection proves distinct sensor frames at `120 fps` / `240 fps` (`~8.33 ms` / `~4.16 ms` capture delta) with zero duplicate-frame padding.
- **Future Enhancements:** In-app speed-ramp trim selector (normal speed -> slow motion -> normal speed).

### 7. Dependencies on Precision Engine and Expected Latency Category
- **Precision Engine Dependency:** None (direct constrained high-speed session to hardware encoder).
- **Latency Category:** **Tier RT (`< 8.33 ms` @ 120 fps / `< 4.16 ms` @ 240 fps)**.

---

## Mode 10: Macro (`Post-1.0 / Later`)

### 1. User Goal and Entry/Exit Path
- **Release Stage:** `Post-1.0 / Later`.
- **User Goal:** Capture sharp close-up photographs of small subjects (`2 cm–8 cm` working distance) using either a dedicated macro/autofocus ultra-wide lens or verified close-focus primary optics.
- **Entry Path:** Select `MACRO` from `More` drawer (or optional manual toggle pill when close subject is detected; never jarring unannounced lens jumps without a lock option).
- **Exit Path:** Switch to `PHOTO` or tap `[ Macro Off ]`.

### 2. Controls and Expected Interactions
- **Controls:** Focus distance indicator (`Optimal distance: 3–5 cm`), Manual focus fine-tune slider + Focus Peaking toggle (when verified), Torch fill-light toggle (helpful when phone shadows the subject), Shutter.

### 3. Required Camera Features and Optional Hardware Accelerations
- **Mandatory (`PRODUCT_REQUIREMENTS.md` Line 45):** An accessible camera/physical lens with verified close-focus capability (`LENS_INFO_MINIMUM_FOCUS_DISTANCE >= 12.5 diopters`, i.e., `<= 8 cm` minimum focus distance, OR a dedicated macro physical lens with verified close focus).

### 4. Behavior on Supported, Limited, and Unsupported Devices
- **Supported (Autofocus ultra-wide with macro capability or dedicated macro lens):** Binds the verified close-focus physical/logical route and displays the exact optical source (`Macro · Ultra-Wide AF` or `Macro · 2MP Macro Lens` with honest resolution badge).
- **Limited (Main sensor focuses to ~10 cm only; no macro lens):** **Truthful Labeling Rule (`PRODUCT_REQUIREMENTS.md` Line 45):** If the device only supports a `2x` digital crop of the main sensor for close framing, it must be labeled **`Close-Up Digital Crop (2x)`**, never marketed as an optical Macro mode.
- **Unsupported (Fixed-focus infinity sensor):** Mode is disabled with explanation.

### 5. Lifecycle, Background, Permissions, and Failure Cases
- Standard still capture lifecycle (`CAPTURING -> SAVING -> PREVIEWING`). Prevents auto-lens-hunting loops when subject hovers near the minimum focus boundary by applying distance hysteresis.

### 6. Quality/Usability Acceptance Criteria and Future Enhancements
- **Acceptance Criteria:** Resolves fine chart detail at declared minimum focus distance (`e.g., 4 cm`) without focus hunting oscillation.
- **Future Enhancements:** Focus bracketing / focus stacking burst via `PrecisionEngine`.

### 7. Dependencies on Precision Engine and Expected Latency Category
- **Precision Engine Dependency:** Single-frame uses `BASELINE_JPEG` (**Tier L0**); optional multi-frame denoise/sharpening uses `PrecisionEngine` (**Tier L1**).

---

## Mode 11: High Resolution (`Post-1.0 / Later`)

### 1. User Goal and Entry/Exit Path
- **Release Stage:** `Post-1.0 / Later`.
- **User Goal:** Capture full unbinned sensor resolution (e.g., `48 MP`, `50 MP`, `64 MP`, `108 MP`, `200 MP`) in bright lighting when maximum spatial resolving power is desired over pixel-binned dynamic range.
- **Entry Path:** Select `HIGH RES` from `More` drawer.
- **Exit Path:** Switch back to standard pixel-binned `PHOTO` mode.

### 2. Controls and Expected Interactions
- **Controls:** Exact Megapixel badge derived from verified `StreamSpec(JPEG, width, height)` (e.g., `50.3 MP · 8192×6144`), Good-lighting recommendation banner (warns if ISO `> 800` that standard binned `12.5 MP` Photo provides better low-light noise performance), Shutter, Timer (`3s` recommended for tripod sharpness).

### 3. Required Camera Features and Optional Hardware Accelerations
- **Mandatory (`PRODUCT_REQUIREMENTS.md` Line 46 & `CAPABILITY_CONTRACT.md` Line 53):**
  - Exposed unbinned high-resolution JPEG/YUV output size in `StreamConfigurationMap` or API 31+ `CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP_MAXIMUM_RESOLUTION` with `REQUEST_AVAILABLE_CAPABILITIES_ULTRA_HIGH_RESOLUTION_SENSOR`.
  - Verified session bind with `SENSOR_PIXEL_MODE_MAXIMUM_RESOLUTION` (where required) and sufficient `WorkloadBudget.processingMemoryBytes` for full-sensor allocation (`e.g., 50 MP YUV = ~75 MB per single frame`).

### 4. Behavior on Supported, Limited, and Unsupported Devices
- **Supported:** Binds verified full-resolution stream and saves authentic native-resolution JPEG.
- **Limited / Unsupported (OEM locks `MAXIMUM_RESOLUTION` to private system apps — very common on Android — or device only exposes standard `12 MP` stream):** Mode is **strictly unavailable** with explanation (`"Full unbinned sensor resolution is not exposed to third-party apps on this device"`). **Never upscale/interpolate a `12 MP` frame to `48 MP` and claim High Resolution (`PRODUCT_REQUIREMENTS.md` Line 46).**

### 5. Lifecycle, Background, Permissions, and Failure Cases
- High-resolution HAL capture has significantly higher shutter lag (`500 ms–1500 ms`) and memory pressure; duplicate shutters are strictly blocked until `SAVING` completes, and `ThermalState.MODERATE`/`SEVERE` or low RAM cleanly disables the mode in favor of standard `Photo`.

### 6. Quality/Usability Acceptance Criteria and Future Enhancements
- **Acceptance Criteria:** Output dimensions match exact advertised unbinned sensor dimensions; slanted-edge MTF50 in `>= 1000 lux` daylight exceeds standard `12 MP` binned output without artificial ringing.
- **Future Enhancements:** Multi-frame super-resolution from RAW bursts (research only, gated on anti-hallucination verification).

### 7. Dependencies on Precision Engine and Expected Latency Category
- **Precision Engine Dependency:** Uses hardware/ISP `BASELINE_JPEG` at `MAXIMUM_RESOLUTION` (memory budget checked via `WorkloadBudget`).
- **Latency Category:** **Tier L1 / L2 (`<= 1.5 s` shutter; `<= 3.5 s` save)**.

---

## Mode 12: RAW / DNG (`1.0 Candidate`)

### 1. User Goal and Entry/Exit Path
- **Release Stage:** `1.0 Candidate` (accessible both as a dedicated `RAW` mode and as an output toggle inside `Pro Photo`).
- **User Goal:** Capture uncompressed or losslessly packed sensor-native Bayer linear data (`RAW_SENSOR`) packaged into a standard, calibrated Adobe DNG file (`StillOutput.RAW_DNG`) for archival editing in darkroom software.
- **Entry Path:** Select `RAW / DNG` mode or enable `[ RAW ]` / `[ RAW + JPEG ]` in `Pro Photo`.
- **Exit Path:** Switch to `PHOTO` or disable `[ RAW ]` toggle.

### 2. Controls and Expected Interactions
- **Controls:** Output selector (`RAW Only (.dng)` vs `RAW + JPEG` when 3-stream `Preview + RAW + JPEG` is independently verified), Exposure/ISO/WB controls (when `MANUAL_SENSOR` is also verified), Storage space estimator pill (e.g., `~24 MB/shot · 410 shots remaining`), Shutter.

### 3. Required Camera Features and Optional Hardware Accelerations
- **Mandatory (`PRODUCT_REQUIREMENTS.md` Line 47, `CAPABILITY_CONTRACT.md` Line 44, `PRECISION_ENGINE_CONTRACT.md` Line 37):**
  - `Feature.RAW == Support.VERIFIED` (`CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW`).
  - `SessionCombination(PRIVATE_PREVIEW, RAW_SENSOR)` (or `PRIVATE_PREVIEW + RAW_SENSOR + JPEG`) marked `Support.VERIFIED`.
  - Complete static & dynamic DNG metadata envelope (`TotalCaptureResult` matched by sensor timestamp, `SENSOR_INFO_COLOR_FILTER_ARRANGEMENT`, `SENSOR_BLACK_LEVEL_PATTERN`, `SENSOR_INFO_WHITE_LEVEL`, `SENSOR_CALIBRATION_TRANSFORM1/2`, `SENSOR_COLOR_TRANSFORM1/2`, `SENSOR_FORWARD_MATRIX1/2`, `SENSOR_INFO_ACTIVE_ARRAY_SIZE`, and `STATISTICS_LENS_SHADING_CORRECTION_Map`) validated with `android.hardware.camera2.DngCreator` or equivalent DNG writer.

### 4. Behavior on Supported, Limited, and Unsupported Devices
- **Supported (`FULL` / `LEVEL_3` with verified `RAW_SENSOR` session):** Captures sensor-native `RAW_SENSOR` buffer + matching `TotalCaptureResult`, writes a valid `.dng` via atomic `MediaStore` `IS_PENDING` transaction (`image/x-adobe-dng`), and reports `CaptureOutcome.Saved`.
- **Limited (Device supports `Preview + RAW` 2-stream, but fails `Preview + RAW + JPEG` 3-stream):** Offers `RAW Only (.dng)` and explains why simultaneous `RAW + JPEG` is unavailable on this lens.
- **Unsupported (`Feature.RAW != VERIFIED` or session unverified, common on front cameras and some auxiliary lenses):** `PhotoPolicy.select()` returns `PhotoDecision.Unavailable(UnavailableReason.OUTPUT_NOT_VERIFIED)`. **Never silently substitutes or renames a JPEG when RAW was requested (`PhotoPolicy.kt` Line 54 & `PhotoPolicyTest.kt` Line 105).**

### 5. Lifecycle, Background, Permissions, and Failure Cases
- **Timestamp / Metadata Mismatch:** If `Image(RAW_SENSOR)` arrives without a matching `TotalCaptureResult` (or vice versa), closes the `FrameLease` immediately and returns `CaptureOutcome.Failed(CameraError.CAPTURE_FAILED)` rather than writing a corrupt DNG with fake color matrices.
- **Storage Full:** DNG files are large (`18–45 MB`). Pre-checks free storage before shutter and handles write failure via the temporary file / SAF export flow.

### 6. Quality/Usability Acceptance Criteria and Future Enhancements
- **Acceptance Criteria:** `20/20` captured `.dng` files per verified lens pass Adobe `dng_validate` / LibRaw / RawTherapee decoding with valid CFA pattern, black/white levels, orientation, and color matrices (`QUALITY_GATES.md` Line 21).
- **Future Enhancements (Post-1.0 Research):** Computational Linear DNG (multi-frame aligned/merged Bayer RAW before demosaicing).

### 7. Dependencies on Precision Engine and Expected Latency Category
- **Precision Engine Dependency:** `PhotoPipeline.BASELINE_RAW` bypasses lossy RGB tone-mapping and preserves truthful sensor-native `PixelFormat.RAW_SENSOR` (`ColorEncoding.SENSOR_NATIVE`).
- **Latency Category:** **Tier L1 (`<= 500 ms` shutter; `<= 2.5 s` DNG write & publish)**.

---

## Mode 13: Document (`Post-1.0 / Research Optional`)

### 1. User Goal and Entry/Exit Path
- **Release Stage:** `Post-1.0 / Later Optional` (`PRODUCT_REQUIREMENTS.md` Line 48).
- **User Goal:** Capture legible, distortion-corrected scans of physical documents, receipts, whiteboards, and pages with honest optical text fidelity and interactive corner review.
- **Entry Path:** Select `DOCUMENT` from `More` drawer.
- **Exit Path:** Confirm/discard in post-capture corner review sheet, or switch to `PHOTO`.

### 2. Controls and Expected Interactions
- **Live Capture:** Quadrilateral document boundary overlay (detected via lightweight `ImageAnalysis` edge/contour detector), Torch toggle (with glare warning), Auto/Manual shutter.
- **Mandatory Post-Capture Review Sheet (`PRODUCT_REQUIREMENTS.md` Line 48):**
  - Displays detected 4-corner handles with magnified loupe for manual corner adjustment before homography warp.
  - Filter selector: `Original Color Photo`, `Perspective Corrected (Natural)`, `High-Contrast Legibility (Adaptive Threshold)`.
  - `[ Save Original + Scan ]` or `[ Save Scan ]`.

### 3. Required Camera Features and Optional Hardware Accelerations
- **Mandatory:** Verified `Preview + JPEG` session + variable autofocus (`minFocusDistance >= 4.0 diopters` so text at `25 cm` is in optical focus) + bounded homography perspective warp & illumination normalization stage.

### 4. Behavior on Supported, Limited, and Unsupported Devices
- **Supported:** Detects page corners, captures highest verified JPEG resolution, lets user verify corners, applies perspective homography warp and optional local illumination flattening.
- **Limited (Fixed-focus infinity camera that cannot focus at reading distance):** Warns user (`"This lens is fixed-focus and may not focus sharply on close text"`).
- **Strict Anti-Hallucination Rule (`PRODUCT_REQUIREMENTS.md` Line 48 & `PRECISION_ENGINE_CONTRACT.md` Line 93):** Document mode **never** uses generative AI / LLM character synthesis or super-resolution that invents or replaces illegible characters, signatures, or numbers. Illegible text stays optically truthful so legal/financial/medical scans are never falsified.

### 5. Lifecycle, Background, Permissions, and Failure Cases
- If no quadrilateral boundary is detected, captures full uncropped frame and defaults corner handles to the full image bounds in the review screen so the user never loses a shot.

### 6. Quality/Usability Acceptance Criteria and Future Enhancements
- **Acceptance Criteria:** Zero fabricated or altered characters on ISO 12233 / USAF-1951 and fine-print typography targets; geometric perspective error `< 1.5%` on `30°` angled A4 page.
- **Future Enhancements:** Multi-page PDF local assembly (100% offline, zero cloud OCR dependency).

### 7. Dependencies on Precision Engine and Expected Latency Category
- **Precision Engine Dependency:** Uses homography perspective transform and non-generative illumination normalization stage.
- **Latency Category:** **Tier L0 / L1 (`<= 500 ms` capture; `<= 1.5 s` perspective warp after user corner confirmation)**.
