# Precision Cam — P1 UX & QA Handoff to Codex (Agent B — Antigravity)

**Document status:** P1 UX & QA Final Handoff Package (Agent B — Antigravity)
**Version:** 1.0 — 2026-10-19
**Repository:** `chronic-int/precision-cam` (PRIVATE)
**Approved P0 Baseline (`main`):** `5030c2648eedda8e81121e0ebd9c9cfcb7878990`
**Working Branch:** `p1/antigravity-camera-ux`
**Technical Lead:** Codex (`p1/codex-camera-runtime`)
**Project Phase:** `P1 — Real Camera Foundation`

---

## 1. Branch, Baseline & Logical Commit Ledger

1. **Approved P0 Starting Baseline Verified:** `origin/main` and `origin/p1/antigravity-camera-ux` both resolved to the approved P0 commit `5030c2648eedda8e81121e0ebd9c9cfcb7878990` (*"Merge P0 Antigravity final UX/QA truth alignment into integration/p0"*).
2. **Isolated Worktree:** All work was performed inside `D:/precision-cam-p1-antigravity` on branch `p1/antigravity-camera-ux`.
3. **Strict Path Ownership:** Only files inside `docs/ux/`, `docs/modes/`, and `docs/qa/` were created or modified. Zero production Kotlin files, Gradle build scripts, CI workflows, Android manifests, `:core:contracts` classes, or Codex-owned architecture/coordination documents were modified.
4. **Logical Commits on `p1/antigravity-camera-ux`:**
   - **`5030c2648eedda8e81121e0ebd9c9cfcb7878990`** — Approved P0 starting point (`main`).
   - **`e658aa458144eb112d52e0156f739a403868c681`** — `docs(ux,modes): deliver P1 camera experience, visual design system, and state contracts` ([P1_CAMERA_EXPERIENCE.md](../ux/P1_CAMERA_EXPERIENCE.md), [P1_CAMERA_STATES_AND_INTERACTIONS.md](../ux/P1_CAMERA_STATES_AND_INTERACTIONS.md), [UX_FOUNDATION.md](../ux/UX_FOUNDATION.md), [DESIGN_SYSTEM.md](../ux/DESIGN_SYSTEM.md), [MODE_SPECIFICATIONS.md](../modes/MODE_SPECIFICATIONS.md)).
   - **`c6e0d91f85bc56b81423662c4a90a0263a359846`** — `docs(qa): deliver P1 real-camera acceptance matrix and device validation protocol` ([P1_ACCEPTANCE_MATRIX.md](P1_ACCEPTANCE_MATRIX.md), [P1_DEVICE_VALIDATION_PROTOCOL.md](P1_DEVICE_VALIDATION_PROTOCOL.md), [ACCEPTANCE_TESTS.md](ACCEPTANCE_TESTS.md), [DEVICE_TEST_MATRIX.md](DEVICE_TEST_MATRIX.md)).
   - **Final Handoff Commit (HEAD of `p1/antigravity-camera-ux`)** — `docs(qa): add P1_ANTIGRAVITY_HANDOFF.md with complete UX/QA handoff ledger` ([P1_ANTIGRAVITY_HANDOFF.md](P1_ANTIGRAVITY_HANDOFF.md)).

---

## 2. UI/UX & QA Specifications Delivered

| Deliverable File | Status | Scope & Contents |
| :--- | :---: | :--- |
| [docs/ux/P1_CAMERA_EXPERIENCE.md](../ux/P1_CAMERA_EXPERIENCE.md) | **NEW (`v1.0`)** | Complete P1 "Field-Grade Optical Instrument" camera UX and native Jetpack Compose visual design system: 5-state control taxonomy (`AVAILABLE`, `UNAVAILABLE`, `DISABLED`, `BUSY`, `RECOVERING`), 16 Compose `Color` tokens with WCAG contrast ratios, 8 `TextStyle` tokens with tabular numerals (`"tnum"`) and `200%` `fontScale` rules, 4-zone spatial grid and safe-area geometry, shutter 3-phase choreography (`EXPOSING` -> `ExposureCompleted` `90ms` border pulse -> `WRITING`), front/rear/external switch, `Feature.FLASH`, `ZoomCapability` vs `PhysicalLensRoute`, `FocusCapability` (`FIXED` vs `VARIABLE` with `supportsTapAf`/`supportsTapAe`) & `ExposureCompensation`, `PublishedMedia`/`RecoverableMedia` gallery slot & SAF export sheet, landscape/tablet/foldable/multi-window layouts, haptics, reduced-motion, and TalkBack specifications. |
| [docs/ux/P1_CAMERA_STATES_AND_INTERACTIONS.md](../ux/P1_CAMERA_STATES_AND_INTERACTIONS.md) | **NEW (`v1.0`)** | Deterministic state-to-screen mapping (`S-01`..`S-16`) and step-by-step interaction contracts for all **16 mandatory P1 user flows** aligned to [CameraState.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/CameraState.kt), [CaptureSession.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/CaptureSession.kt), [Capabilities.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Capabilities.kt), [Controls.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/device/Controls.kt), [PhotoPolicy.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/camera/PhotoPolicy.kt), [MediaOutcome.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/media/MediaOutcome.kt), and [WorkloadBudget.kt](../../../core/contracts/src/main/kotlin/com/precisioncam/core/performance/WorkloadBudget.kt), plus 5 P1 contract-to-runtime boundary notes (`PB-01`..`PB-05`) for Codex. |
| [docs/qa/P1_ACCEPTANCE_MATRIX.md](P1_ACCEPTANCE_MATRIX.md) | **NEW (`v1.0`)** | Reproducible P1 acceptance test matrix containing **36 runtime test cases (`P1-AT-*`)** across all **17 mandatory verification areas**, explicitly separating emulator plumbing evidence (`EMU-23`, `EMU-28`, `EMU-29`, `EMU-37`, `EMU-NOCAM`) from physical camera evidence (`PHY-C1`..`PHY-C6`), with all runtime statuses truthfully recorded as **`NOT RUN`**. |
| [docs/qa/P1_DEVICE_VALIDATION_PROTOCOL.md](P1_DEVICE_VALIDATION_PROTOCOL.md) | **NEW (`v1.0`)** | Operational lab handbook (`Phases A–G`) for executing P1 validation: read-only pre-run baseline (`QA-01`, `QA-02`, `T-14`), `PrecisionCamTelemetry` latency instrumentation (`10` cold launches, `30` warm resumes, `100` captures), Python JPEG/orientation/EXIF privacy verifier, `PENDING_MEDIASTORE` vs `APP_PRIVATE_DURABLE` + SAF tests, non-overlapping `dumpsys meminfo` + `FrameLease` checks (`QA-03`, `T-20`), isolated `try/finally` thermal fault injection, and `.verification/p1/<cohort-id>/` bundle structure. |
| [docs/ux/UX_FOUNDATION.md](../ux/UX_FOUNDATION.md), [docs/ux/DESIGN_SYSTEM.md](../ux/DESIGN_SYSTEM.md), [docs/modes/MODE_SPECIFICATIONS.md](../modes/MODE_SPECIFICATIONS.md), [docs/qa/ACCEPTANCE_TESTS.md](ACCEPTANCE_TESTS.md), [docs/qa/DEVICE_TEST_MATRIX.md](DEVICE_TEST_MATRIX.md) | **UPDATED (`v1.4`)** | Cross-linked to the P1 specifications while preserving all 13 camera modes in the product vision (`Photo` active in P1; `Video` in MVP; `RAW/DNG`, `Pro Photo`, `Portrait`, `Night` in the 1.0 proposal; 7 modes marked `OWNER DECISION REQUIRED`). For the P2 platform multi-mode specifications and implementation handoff, see [P2_ANTIGRAVITY_IMPLEMENTATION_HANDOFF.md](../coordination/P2_ANTIGRAVITY_IMPLEMENTATION_HANDOFF.md) and [P2_VISUAL_ACCEPTANCE_MATRIX.md](P2_VISUAL_ACCEPTANCE_MATRIX.md). |

---

## 3. Detailed State-to-Screen Mapping Summary

Full flow specifications reside in [P1_CAMERA_STATES_AND_INTERACTIONS.md](../ux/P1_CAMERA_STATES_AND_INTERACTIONS.md) §2–§3. Below is the executive summary connecting `:core:contracts` to the P1 UI:

| Flow # | User Journey | Primary `:core:contracts` State & Event Signature | User-Visible Screen & Control State |
| :---: | :--- | :--- | :--- |
| **1** | First launch without permission | `CameraEvent.Open(permissionGranted = false, gen0)` -> `PreviewLifecycle.AWAITING_PERMISSION`, `RecoveryState.PERMISSION_REQUIRED`, `PhotoDecision.Unavailable(CAMERA_PERMISSION)` | `CamScrimHeavy` + **Camera Permission Card** with `[ Grant Camera Access ]`; Shutter `DISABLED` (`#FF68736D`). |
| **2** | Permission refusal | Single denial (`shouldShowRequestPermissionRationale == true`); `CameraEvent.Retry` rejected while `!permissionGranted` | Rationale card explains offline local-only camera use; **never** auto-loops OS dialog on `onResume`; `[ Grant Camera Access ]` awaits user tap. |
| **3** | Permanent permission denial | `!permissionGranted && !shouldShowRequestPermissionRationale`; return from Settings dispatches `Open(true, state.generation)` | Card CTA switches to **`[ Open App Settings ]`**; granting in Settings and pressing Back starts preview automatically on `onResume`. |
| **4** | Camera discovery | `CameraEvent.Open(permissionGranted = true, gen)` -> `PreviewLifecycle.DISCOVERING` + `CameraEffect.INVALIDATE_CAPABILITIES`; `CapabilityProbe.inspect(gen)` | `CamSurfaceBase` 4:3 frame (`"Inspecting camera capabilities…"` if `> 200ms`); Shutter `DISABLED`. |
| **5** | Preview binding | `CameraEvent.ProbeCompleted(gen)` -> `PreviewLifecycle.BINDING`; binds `Preview + ImageCapture` (`baselineStillSession(OutputFormat.JPEG, gen)`) | Verified controls populate from `CameraCapabilities` / `ControlCapabilities`; Shutter remains `DISABLED` until first frame. |
| **6** | Successful first frame | `CameraEvent.PreviewStarted(gen)` (on `PreviewStreamState.STREAMING`) -> `PreviewLifecycle.ACTIVE`, `PhotoDecision.Available(BASELINE_JPEG, ...)` | Live 4:3 `PreviewView` active; Shutter `AVAILABLE` (`#FFF2F5F3`); verified Flash, Zoom/Lens, Tap AF/AE, EV, and Switch active. |
| **7** | Capture in progress | `Shutter(id)` (`EXPOSING`, `photo.busy = true`) -> `ExposureCompleted(id, false)` (`COMPLETE`) -> `SaveStarted(id)` (`WRITING`) | `EXPOSING`: Shutter disc `85%` `#FFB4D6BE`. `ExposureCompleted`: **`90ms` `1.5.dp` inset frame pulse**; live preview stays `ACTIVE`. `WRITING`: Gallery slot shows `2.dp` progress ring. |
| **8** | Published JPEG | `CameraEvent.MediaPublished(id, PublishedMedia(MediaUri("content://..."), PHOTO))` -> `CaptureOutcome.Published(media, AppliedProcessing(NATURAL))` | Shutter `AVAILABLE`; new thumbnail animates into Gallery slot (`180ms`) with `600ms` `CamAccentVerified` checkmark; TalkBack announces `"Photo saved to gallery"`. |
| **9** | Recoverable unpublished output | `CameraEvent.MediaRetained(id, RecoverableMedia(token, PHOTO, location, decodable))` -> `CaptureOutcome.Retained(media)` | **Never** claims gallery save. Amber archive badge on Gallery slot + persistent Zone 1 `[ ⚠️ {N} Retained Privately · Tap to Save ]` pill + SAF Export Sheet (`atRiskOnUninstall` / `atRiskOnCacheEviction` disclosed). |
| **10** | Storage failure | `CameraEvent.PhotoFailed(id, CameraError.STORAGE_FULL / SAVE_FAILED)` -> `CaptureOutcome.Failed(error)` | Red `CamAccentDanger` banner above Zone 3 (`"Storage Full — Photo could not be saved"`) + Save Recovery Sheet; orphan pending rows cleaned up. |
| **11** | Camera disconnect / error | `CameraEvent.CameraFailed(CAMERA_DISCONNECTED / CAMERA_BUSY / BIND_FAILED)` -> `PreviewLifecycle.ERROR`, `InvalidationReason.BIND_FAILED` | Error Recovery Card: shows **`[ Try Again ]`** (`CameraEvent.Retry`) when `RecoveryState.RETRY_AVAILABLE` (`retriesRemaining > 0`), or `[ Switch Camera ]` / `[ Reopen Camera ]` when `USER_ACTION_REQUIRED`. |
| **12** | Camera switch | Tapping `[ ↻ ]` advances `SessionGeneration(newCameraId, nonce, number + 1)` -> `Open(true, nextGen)` -> `DISCOVERING -> BINDING -> ACTIVE` | `150ms` frosted cross-dissolve; re-evaluates Flash, Focus (`FIXED` vs `VARIABLE`), EV, and Zoom independently for `newCameraId` without inheriting rear capabilities. |
| **13** | Application backgrounding | `CameraEvent.Backgrounded` -> `PreviewLifecycle.SUSPENDED`, `InvalidationReason.SURFACE_RECREATED`, `RELEASE_CAMERA` | Releases camera hardware immediately; cancels `EXPOSING` (`CameraError.CANCELLED`) if still acquiring, but **allows post-`ExposureCompleted` `WRITING` to finish in background**. |
| **14** | Thermal critical interruption | `CameraEvent.CriticalThermal` or `CameraFailed(THERMAL_LIMIT)` -> `PreviewLifecycle.SUSPENDED`, `RecoveryState.COOLING_DOWN`, `thermalBlocked = true` | Releases camera sensor immediately; displays **Thermal Safety Protection Panel**; rejects `Open` and `Retry` while `thermalBlocked == true` (`d1d6bb2`). |
| **15** | Recovery after thermal clearance | `CameraEvent.ThermalRecovered` (`thermalBlocked = false`, `retriesRemaining` preserved) + coordinator `Open(true, state.generation)` | Cooldown panel dismisses; coordinator automatically dispatches `Open` in foreground to restore `DISCOVERING -> BINDING -> ACTIVE`. |
| **16** | Devices lacking a supported camera | `cameraIdList.isEmpty()` or `baselineStillSession(JPEG, current) == null` -> `Unavailable(OUTPUT_NOT_VERIFIED)`, `PreviewLifecycle.ERROR` | Displays **No Compatible Camera Panel** with `[ Retry Detection ]`; Shutter and Switch disabled/hidden; zero crash or ANR. |

---

## 4. Accessibility Review Summary

| Accessibility Pillar | P1 Design Specification & Verification Gate |
| :--- | :--- |
| **Color Contrast & Non-Color Redundancy** | Primary ink `CamInkPrimary` (`#FFF2F5F3`) achieves **`17.8:1`** (AAA) on `CamSurfaceBase`; secondary ink `CamInkSecondary` (`#FFB5C0BA`) achieves **`10.4:1`** (AAA); floating HUD pills over `CamScrimTranslucent` (`#BF0B0D0C`) guarantee **`>= 4.5:1`** over pure white backgrounds. Every semantic state pairs color with distinct iconography, shape, text label, and TalkBack state. |
| **Touch Target Geometry** | Every interactive control enforces **`>= 48.dp x 48.dp`** hit targets (`76.dp` Shutter with `24.dp` clear perimeter margin, `56.dp` Gallery & Camera Switch, `48.dp` Top Bar & Zoom pills with `>= 8.dp` inter-target spacing). |
| **`200%` Font Scale (`fontScale = 2.0f`)** | Permission, Error, Retention Export, and Quick-Settings cards scale up to `2.0f` using vertical `Column` / `FlowRow` wrapping with zero text truncation (`P1-AT-A11Y-02`). Floating viewfinder HUD pills clamp at `1.35f` and expose a `24.sp` **Large Readout Banner** on tap/focus so the live viewfinder is never occluded. |
| **TalkBack & Switch Access** | Complete `contentDescription`, `stateDescription`, `LiveRegionMode.Polite` / `Assertive`, and `CustomAccessibilityAction` bindings specified ([P1_CAMERA_EXPERIENCE.md](../ux/P1_CAMERA_EXPERIENCE.md) §7.3). Every multi-finger or drag gesture (pinch-to-zoom, EV scrub) has single-tap button equivalents (`P1-AT-A11Y-03`). |
| **Reduced Motion** | When `Settings.Global.TRANSITION_ANIMATION_SCALE == 0f`, all scale/rotation animations execute in `0ms`, spinning arcs become static high-contrast pills, and the `90ms` border flash becomes a static color swap (`P1-AT-A11Y-03`). |

---

## 5. Dependencies on Codex P1 Implementation (`P1_IMPLEMENTATION_PLAN.md`)

| P1 Plan Task | Codex Implementation Deliverable | Antigravity UX/QA Specification Consumed |
| :---: | :--- | :--- |
| **Task 2** | Android device adapter (`CapabilityProbe.inspect`, `VerifiedControl`, `SessionVerification` with `EvidenceOrigin.DEVICE_OBSERVATION`) | [P1_CAMERA_EXPERIENCE.md](../ux/P1_CAMERA_EXPERIENCE.md) §2 & §5.3–§5.6; [P1_ACCEPTANCE_MATRIX.md](P1_ACCEPTANCE_MATRIX.md) `P1-AT-CAP-01..02`, `P1-AT-UNSUP-01..03` |
| **Task 3** | Permission/lifecycle coordinator executing serialized `CameraReducer` transitions & `CameraEffect`s | [P1_CAMERA_STATES_AND_INTERACTIONS.md](../ux/P1_CAMERA_STATES_AND_INTERACTIONS.md) Flows 1–3, 11–16; `P1-AT-PERM-01..03`, `P1-AT-LIFE-01..02` |
| **Task 4** | Real baseline viewfinder (`Preview + ImageCapture` JPEG, `PreviewStarted` on first rendered frame) | [P1_CAMERA_EXPERIENCE.md](../ux/P1_CAMERA_EXPERIENCE.md) §4 & §5.1; `P1-AT-READY-01..02` |
| **Task 5** | Capture (`ExposureCompleted` separate from save) & orientation (`0°/90°/180°/270°`, surface/fold/multi-window) | [P1_CAMERA_EXPERIENCE.md](../ux/P1_CAMERA_EXPERIENCE.md) §5.2 & §6; `P1-AT-SHUT-01..02`, `P1-AT-ROT-01..02`, `P1-AT-SURF-01..02` |
| **Task 6** | Media repository (`API 29+` `PENDING_MEDIASTORE`, `API 23–28` legacy/private retention + SAF, EXIF privacy) | [P1_CAMERA_EXPERIENCE.md](../ux/P1_CAMERA_EXPERIENCE.md) §5.7–§5.8; [P1_CAMERA_STATES_AND_INTERACTIONS.md](../ux/P1_CAMERA_STATES_AND_INTERACTIONS.md) Flows 8–10; `P1-AT-STORE-01..03`, `P1-AT-FAULT-01..02`, `P1-AT-PRIV-01..03` |
| **Task 7** | Minimal camera UI integration (`feature/camera-ui` / `:app` Compose integration after written assignment) | All Compose tokens, dimensions, state tables, and accessibility semantics in [P1_CAMERA_EXPERIENCE.md](../ux/P1_CAMERA_EXPERIENCE.md) & [P1_CAMERA_STATES_AND_INTERACTIONS.md](../ux/P1_CAMERA_STATES_AND_INTERACTIONS.md) |
| **Task 8–9** | Per-camera switch & physical cohort acceptance | [P1_ACCEPTANCE_MATRIX.md](P1_ACCEPTANCE_MATRIX.md) & [P1_DEVICE_VALIDATION_PROTOCOL.md](P1_DEVICE_VALIDATION_PROTOCOL.md) (`Phases A–G`) |

---

## 6. Technical Boundary Observations Detected (`PB-01`..`PB-05`)

No conflicts requiring breaking changes to `:core:contracts` were found. Five contract-to-runtime boundary items are documented in [P1_CAMERA_STATES_AND_INTERACTIONS.md](../ux/P1_CAMERA_STATES_AND_INTERACTIONS.md) §5 for Codex's P1 coordinator and adapter layer:
1. **`PB-01` (`Feature.FLASH` vs. Runtime `FlashMode`):** `Feature.FLASH` in `Capabilities.kt` is a coarse boolean capability; Codex's P1 camera UI state should expose a per-camera `FlashMode` (`OFF`, `AUTO`, `ON`, `TORCH`) gated on `camera.supports(Feature.FLASH, current)`.
2. **`PB-02` (`PhotoState.outcome` Overwrite vs. Persistent `PrivateMediaInventory`):** Because a subsequent `CameraEvent.Shutter(nextId)` replaces `state.photo` (`outcome = null`), the P1 Media Repository must expose an independent `StateFlow<PrivateMediaInventory>` so `unexportedPrivateMediaCount` and the Zone 1 amber export banner persist across subsequent shots and process restarts until SAF export completes.
3. **`PB-03` (`CameraEvent.ThermalRecovered` -> Foreground `Open` Follow-Up):** `ThermalRecovered` clears `thermalBlocked` while leaving `preview == PreviewLifecycle.SUSPENDED`; when in the foreground with `permissionGranted == true`, the P1 coordinator should immediately follow `ThermalRecovered` with `CameraEvent.Open(permissionGranted = true, generation = state.generation)` to resume the live preview.
4. **`PB-04` (Zero-Camera Device Sentinel & UI Distinction):** Because `SessionGeneration` requires a non-blank `cameraId` and `CameraError` has no dedicated `NO_CAMERAS_AVAILABLE` enum, the P1 coordinator should use a non-blank sentinel ID (e.g., `"no-camera"`) when `cameraIdList.isEmpty()` and expose `accessibleCameraIds.isEmpty()` in UI state so Flow 16 (`"No Compatible Camera Detected"`) is distinguished from transient `BIND_FAILED` (Flow 11).
5. **`PB-05` (Active Control Adjustment State Alongside Static `ControlCapabilities`):** Expose `ActiveControlState(zoomRatio, evIndex, focusTapNormalized, afAeLocked, flashMode)` alongside `CameraState` and `CameraCapabilities`, resetting transient focus/lock state whenever `SessionGeneration` changes.

---

## 7. Remaining Physical-Device Testing Obligations & Non-Certification Declaration

1. **Remaining Testing Obligations:**
   - All **36 P1 runtime acceptance test cases (`P1-AT-*`)** in [P1_ACCEPTANCE_MATRIX.md](P1_ACCEPTANCE_MATRIX.md) remain **`NOT RUN`** on this UX/QA specification branch.
   - Before P1 can be declared complete ([P1_IMPLEMENTATION_PLAN.md](../roadmap/P1_IMPLEMENTATION_PLAN.md) Task 9–10), Codex and QA must execute [P1_DEVICE_VALIDATION_PROTOCOL.md](P1_DEVICE_VALIDATION_PROTOCOL.md) across the mandatory emulator cohorts (`EMU-23`, `EMU-29`, `EMU-37`, `EMU-NOCAM`) and **at least 2 physical device cohorts** (`PHY-C1` or `PHY-C2` older/low-memory device + `PHY-C3` or `PHY-C4` modern multi-camera device) and attach measured `.verification/p1/<cohort-id>/` evidence bundles.
2. **Explicit Non-Certification Declaration:**
   > **DECLARATION:** Approval of these P1 UX and QA specifications, passing static Markdown/link validation, or passing the P0 pure-JVM contract unit suite **does NOT constitute operational camera certification**. Operational P1 certification can only be granted after Codex's real CameraX/Camera2 implementation is executed and verified on physical Android hardware with real sensor preview, real JPEG capture, verified orientation/storage behavior, and attached physical device evidence.

---

## 8. P1.8 Obsidian Optics Redesign Package for Codex

In response to the product owner's review rejecting the initial functional shell as antiquated and overly technical, Antigravity has delivered the complete **P1.8 Obsidian Optics Premium Redesign Package**:

| Specification Document | Purpose & Key Contents |
| :--- | :--- |
| [docs/ux/P1_PREMIUM_REDESIGN.md](../ux/P1_PREMIUM_REDESIGN.md) | **Obsidian Optics Architecture:** Executive summary of changes, teardown of rejected functional UI, color palette, surface tokens, component redesigns (Top Bar, Viewfinder, Zoom, Focus/Exposure, Capture Deck, Quick Settings), and 5-phase PR breakdown for Codex. |
| [docs/ux/P1_CAMERA_LAYOUT_SPECIFICATION.md](../ux/P1_CAMERA_LAYOUT_SPECIFICATION.md) | **Layout & Responsive Blueprints:** Viewfinder `FIT_CENTER` WYSIWYG framing contract, detailed wireframes for Portrait (Standard/Tall), Landscape (Left/Right), Tablet (Split Rail), and Foldable (Tabletop), exact Compose dimensions, touch targets (`>= 48.dp`), and Compose layout tree hierarchy. |
| [docs/ux/P1_INTERACTION_AND_MOTION_SPEC.md](../ux/P1_INTERACTION_AND_MOTION_SPEC.md) | **Microinteraction & Tactile Choreography:** Two-piece mechanical shutter physics (`scale 0.88f`), `90ms` inset frame pulse (zero blackout), Rangefinder Reticle springs (`56.dp -> 44.dp`), contextual EV micro-scrubber, pinch/radial dial zoom, thumbnail ingestion, haptic vocabulary (`HapticFeedbackConstants`), and reduced-motion enforcement. |
| [docs/qa/P1_VISUAL_ACCEPTANCE_CHECKLIST.md](P1_VISUAL_ACCEPTANCE_CHECKLIST.md) | **Visual & Ergonomic Acceptance Checklist:** 10 objective comparative criteria (`VC-01`..`VC-10`), touch target audit, sunlight/contrast verification (`18.2:1` AAA), performance gates (`<= 16ms` touch response, `30fps` sustained preview, zero blur shaders), implementation risk register, and Codex execution roadmap. |
| [docs/ux/P1_8_VISUAL_PREVIEW.svg](../ux/P1_8_VISUAL_PREVIEW.svg) | **High-Fidelity Visual Reference:** Side-by-side graphical comparison of the rejected functional shell versus the approved P1.8 Obsidian Optics interface. |

---

## 9. P1.10 Premium Experience Evolution Package for Codex

Building on Codex's successful Jetpack Compose implementation of Obsidian Optics on `p1/codex-camera-runtime` and subsequent technical alignment (`5386a88`), Antigravity has delivered the complete **P1.10 Premium Experience Evolution Package**:

| Specification Document | Purpose & Key Contents |
| :--- | :--- |
| [docs/ux/P1_10_PREMIUM_POLISH.md](../ux/P1_10_PREMIUM_POLISH.md) | **Implementation Audit & Polish:** File-by-file audit of Codex's Compose implementation (`CameraScreen.kt`, `CameraViewfinder.kt`, `CameraControls.kt`, `CameraSafetyPanels.kt`, `ObsidianTheme.kt`, `PhotoThumbnail.kt`), EV scrubber touch-pause alignment, bottom overlay cleanup, unified top telemetry capsule, and responsive layout guidelines. |
| [docs/ux/HIGH_RESOLUTION_CAMERA_UX.md](../ux/HIGH_RESOLUTION_CAMERA_UX.md) | **Photographic Resolution Truth:** Five-state resolution architecture separating actual saved JPEG resolution, selected resolution mode, normal vs high-res capabilities (12.9 MP ordinary ceiling per `JpegCapturePolicy.MAX_PIXELS`), unverified high-res state, and compatibility downsampling. Demystifies Quad Bayer binning vs marketing claims. |
| [docs/ux/ADAPTIVE_QUALITY_EXPERIENCE.md](../ux/ADAPTIVE_QUALITY_EXPERIENCE.md) | **Adaptive Quality Profiles UX:** Multi-stage capture UX for Natural, Precision Adaptive, and Maximum Quality; verified profile admission gating; estimated vs measured processing disclosure; honest fallback handling for thermal/memory limits (`PhotoDecision.fallbackReasons`, `GovernorFallback`); and durable private recovery flows. |
| [docs/qa/P1_10_VISUAL_PERFORMANCE_GATE.md](P1_10_VISUAL_PERFORMANCE_GATE.md) | **Visual & Performance Gate:** Five separated latency domains (UI, Preview, Acquisition, Processing, Publication); Compose overdraw hygiene; Android 6–9 unverified physical compatibility disclosure; 8 guided feedback triage categories; and reconciled acceptance matrix. |
| [docs/qa/P1_10_ANTIGRAVITY_HANDOFF.md](P1_10_ANTIGRAVITY_HANDOFF.md) | **Technical Handoff & Prioritized Roadmap:** Prioritized action items for Codex, factual correction ledger, accessible interaction checklist, and canonical evidence references. |

---

## 10. P1.12 Premium UX & Physical Device Test Readiness Package

Following the integration into `integration/p0` (`f816d8b`) and aligned with Codex's tested source (`437200c4e9f8ac8923cd3e3e3ff46e7d46030576`) and canonical HEAD (`32af956647cb620399713e288debe4ebea962498`), Antigravity has delivered the complete **P1.12 Premium UX & Device Test Readiness Package**:

| Specification Document | Purpose & Key Contents |
| :--- | :--- |
| [docs/ux/P1_12_VISUAL_POLISH_HANDOFF.md](../ux/P1_12_VISUAL_POLISH_HANDOFF.md) | **Three-App Architecture & Visual Polish:** Details the 3-app architecture (Normal `com.precisioncam.app`, Camera Lab `com.precisioncam.app.lab`, CPU Lab `com.precisioncam.neurallab`). Separates implemented runtime work from proposed visual polish (Obsidian Top Capsule, subdued mode label, 140ms thumbnail scale-in, vernier EV scrubber, separated alert hierarchy). Documents High-Res as NOT IMPLEMENTED and CPU neural controls as analytic benchmarks (zero image enhancement). |
| [docs/qa/P1_12_PHYSICAL_TEST_SCRIPT.md](P1_12_PHYSICAL_TEST_SCRIPT.md) | **20–30 Minute Physical Test Protocol:** Safe, non-destructive step-by-step checklist for the owner prioritizing Camera Lab and CPU Lab while strictly confirming that the normal installed app and its retained photos remain untouched. Includes certificate checks, permission, FIT_CENTER, PCLAB_ JPEG capture, 4.5s contact-pause EV, zoom, settings inspection, and CPU control runs. Prohibits app uninstallation and mismatched-certificate updates. |
| [docs/qa/P1_12_EXPERIMENTAL_ACCEPTANCE_MATRIX.md](P1_12_EXPERIMENTAL_ACCEPTANCE_MATRIX.md) | **Experimental Acceptance & Test Readiness Matrix:** Full evidence tracking across exact audit numbers (173 JVM, 31 Python APK, 13 Normal Android API 29, 18 Camera Lab API 29, 5 CPU Lab tests on each tested API 28/29 AVD). Marks all physical device checks as NOT RUN and owner aesthetic review as UNDER REVIEW. |
