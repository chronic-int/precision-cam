# Precision Cam — P1.10 Technical & Design Handoff for Codex

**Document Status:** Approved P1.10 Technical Handoff (Agent B — Antigravity)  
**Date:** 2026-10-20  
**Repository:** `chronic-int/precision-cam`  
**Working Branch:** `p1/antigravity-camera-ux`  
**Technical Lead Branch:** `p1/codex-camera-runtime`  
**Delivered Specifications:**
- [docs/ux/P1_10_PREMIUM_POLISH.md](../ux/P1_10_PREMIUM_POLISH.md)
- [docs/ux/HIGH_RESOLUTION_CAMERA_UX.md](../ux/HIGH_RESOLUTION_CAMERA_UX.md)
- [docs/ux/ADAPTIVE_QUALITY_EXPERIENCE.md](../ux/ADAPTIVE_QUALITY_EXPERIENCE.md)
- [docs/qa/P1_10_VISUAL_PERFORMANCE_GATE.md](P1_10_VISUAL_PERFORMANCE_GATE.md)
- [docs/qa/P1_10_ANTIGRAVITY_HANDOFF.md](P1_10_ANTIGRAVITY_HANDOFF.md)

---

## 1. Executive Summary & Acknowledgement

Antigravity formally commends Codex for the exemplary implementation of the **Obsidian Optics** redesign in `p1/codex-camera-runtime` (`e33f123d1c651594b347edcc2b7d3d23e16fb5a9`). The migration to a true `FIT_CENTER` 4:3 viewfinder, tactile two-piece mechanical shutter, safe off-thread thumbnail decoding, and comprehensive safety panels represents extraordinary technical execution while maintaining absolute contract integrity.

This P1.10 handoff provides the next evolutionary phase of design specifications: resolving remaining UI frictions, introducing truthful high-resolution models, architecting future adaptive processing profiles, defining strict performance latency gates, and hardening accessibility and compatibility diagnostics.

---

## 2. Prioritized Implementation Guidance for Codex

To guide Codex's next development sprint without risking regressions, the recommended refinements are categorized into three distinct priority tiers:

```
+--------------------------------------------------------------------------------------------------+
| PRIORITIZED IMPLEMENTATION ROADMAP FOR CODEX                                                     |
+--------------------------------------------------------------------------------------------------+
| Priority | Target Area            | Key Action                               | File Affected     |
+----------+------------------------+------------------------------------------+-------------------+
| P0 (High)| EV Scrubber & Reticle  | Extend reticle auto-dismiss to 4.5s;     | CameraViewfinder  |
|          | Polish                 | eliminate redundant bottom EV slider     | CameraScreen      |
| P0 (High)| Bottom Overlay Cleanup | Consolidate status toasts & zoom pill to | CameraScreen      |
|          |                        | prevent HUD overcrowding                 |                   |
| P1 (Med) | Top Telemetry Capsule  | Group format/profile into central pill:  | CameraScreen      |
|          |                        | [ NATURAL · JPEG · 12MP ]                | ObsidianTheme     |
| P1 (Med) | Mode Label Subdual     | Subdue static "PHOTO" label in deck to   | CameraControls    |
|          |                        | eliminate visual heaviness               |                   |
| P2 (Low) | Resolution Metadata    | Dissect preview vs JPEG vs sensor array  | CameraScreen      |
|          | Truth in About Sheet   | in TechnicalPanel per High-Res spec      | (TechnicalPanel)  |
| P2 (Low) | Diagnostic Triage      | Add 8 guided issue categories to the     | CameraSafetyPanels|
|          | Expansion              | voluntary feedback sheet                 | FeedbackReport    |
+--------------------------------------------------------------------------------------------------+
```

---

## 3. Detailed Guidance by Functional Area

### 3.1 EV Interaction & Rangefinder Reticle Consolidation
- **Problem in Baseline:** Users currently encounter three competing EV controls: (1) vertical scrubber next to focus reticle, (2) EV text button in the top status bar, and (3) floating EV slider drawer above the capture deck.
- **Guidance:**
  1. Remove the floating EV slider drawer from `CameraScreen.kt`.
  2. Keep the contextual vertical scrubber in `CameraViewfinder.kt` as the primary interaction.
  3. Increase auto-dismiss delay from `3_000ms` to `4_500ms`, and pause the timer while the user's touch is active.
  4. Retain the top bar EV indicator purely as a readout that resets EV to `0.0` when tapped.

### 3.2 HUD Clutter & Bottom Overlay Hierarchy
- **Problem in Baseline:** In `CameraScreen.kt`, multiple overlay elements (`CaptureOutcome.Failed`, `cameraNotice`, floating Zoom pill, and Zoom slider) compete for vertical space immediately above the capture deck, occasionally obscuring composition.
- **Guidance:**
  1. Move non-urgent transient notices (e.g. `"Focused"`, `"Ready"`) into the top telemetry capsule or as a small subtle chip at the top.
  2. Reserve the space immediately above the capture deck exclusively for the Zoom pill.
  3. Keep urgent alerts (e.g. `CaptureOutcome.Failed`, storage full) prominent with high-contrast amber/alert styling.

### 3.3 Truthful Resolution Indicators (`HIGH_RESOLUTION_CAMERA_UX.md`)
- **Guidance:**
  1. Ensure the top telemetry capsule reflects the real binned JPEG resolution (e.g. `12 MP` or `12.2 MP`), never raw sensor marketing claims (e.g. 50 MP).
  2. In `TechnicalPanel`, explicitly disclose:
     - Preview dimensions (e.g. `1440 × 1080`).
     - Negotiated JPEG dimensions (e.g. `4032 × 3024`).
     - Sensor active array size and binning state.
     - Ultra-High-Resolution capability: `UNSUPPORTED / UNVERIFIED`.

### 3.4 Photographic Profiles & Adaptive Processing Preparation (`ADAPTIVE_QUALITY_EXPERIENCE.md`)
- **Guidance:**
  1. Maintain `NATURAL` as the sole active and selectable profile for P1.
  2. Do not introduce placebo clickable toggles for `Precision Adaptive` or `Maximum Quality`.
  3. When future recipe infrastructure is merged, ensure pre-capture estimated latency and post-capture measured latency are logged and displayed honestly.

---

## 4. Accessible Interaction States & Semantics Checklist

Ensure all interactive components strictly adhere to accessibility semantics:

- [x] **Touch Target Bounds:** Every button, icon, and toggle must measure at least `48.dp × 48.dp`.
- [x] **Role Attributes:** Explicitly declare `role = Role.Button`, `role = Role.Switch`, or `role = Role.Checkbox` on clickable containers.
- [x] **TalkBack Live Regions:** Ensure capture failure, storage full, and thermal cooling alerts use `liveRegion = LiveRegionMode.Polite` or `Assertive`.
- [x] **Progress Semantics:** The EV drag scrubber and Zoom slider must expose `progressBarRangeInfo` with current, min, and max values so screen reader users can inspect and increment values programmatically.
- [x] **High-Contrast Text:** All text on translucent glass must maintain at least `4.5:1` contrast against light camera scenes and `18:1` against dark letterboxes.

---

## 5. Remaining Validation Gaps & Path to Public 1.0

The following items are explicitly recorded as outstanding before Precision Cam can be released publicly:

1. **Physical Device Hardware Execution:**
   - Operational camera validation on physical hardware across modern multi-camera devices (Pixel, Galaxy, Xiaomi) remains **`NOT RUN`**.
   - Physical tactile feel, optical lens switching latency, and thermal behavior under continuous shooting require physical hardware testing.
2. **Legacy Android 6.0–9.0 (API 23–28) Physical Testing:**
   - Remains **`UNVERIFIED ON PHYSICAL HARDWARE`**. Testing has only occurred on WHPX virtual emulators.
3. **Owner Visual Acceptance:**
   - The Obsidian Optics interface is currently **`UNDER REVIEW`** by the product owner.
4. **All 13 Camera Modes Preserved:**
   - All 13 modes remain intact on the product roadmap; P1 remains strictly scoped to baseline photo capture.
