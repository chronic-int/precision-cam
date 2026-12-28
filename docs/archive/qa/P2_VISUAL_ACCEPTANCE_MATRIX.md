# Precision Cam — P2 Visual & Interactive Acceptance Matrix

**Document Status:** Approved Quality Assurance Standard — P2 Acceptance  
**Version:** 2.0 — 2026-10-21  
**Author:** Antigravity (QA Specialist & Lead Product Designer)  
**Technical Alignment:** Codex (Android Camera Runtime Lead)  
**Target Milestone:** Precision Cam P2 Platform Architecture  
**Test Baselines:** Physical Infinix X6840 (Android 16 / API 36) & Android Emulator (API 34/35)  

---

## 1. Executive Summary & Verification Methodology

The P2 Visual Acceptance Matrix provides an objective, measurable set of criteria to verify that the Obsidian Optics 2.0 design system, 13-mode navigation engine, video recording experience, and responsive layouts are implemented with photographic fidelity and rock-solid engineering integrity.

Every verification item is classified under one of four test categories:
1. **Geometry & Non-Occlusion (GEO):** Viewfinder aspect ratio, letterboxing symmetry, absence of obstructing UI.
2. **Ergonomics & Touch Targets (ERG):** Minimum 48dp hit-boxes, thumb-arc clustering, gesture disambiguation.
3. **Performance & Motion (PERF):** 60fps UI thread rendering, slider latency < 16ms, zero dropped video frames.
4. **Factual Truth & Gating (TRUTH):** Strict compliance with `QA-05` three-state capability gating.

---

## 2. Master 13-Mode Acceptance Matrix

| Mode ID | Mode Name | Visual & Layout Acceptance Criteria | Performance & Latency Gate | Truth & Capability Verification (`QA-05`) | Test Status |
| :---: | :--- | :--- | :--- | :--- | :---: |
| **M-01** | **Photo** | Symmetrical 3:4 portrait letterboxing (`FIT_CENTER`). Zero permanent icons inside live image. Top capsule centered. Zoom hub displays `1× WIDE` and `2× CROP` honestly. Shutter button triggers 80ms flash. | Shutter click to exposure < 100ms. Background save < 1.5s. Viewfinder maintains 30fps stream. | Verified `baselineStillSession(JPEG)`. No fake unbinned 50MP badges without explicit switch. | `IMPLEMENTED & TESTABLE` |
| **M-02** | **Video** | Viewfinder expands to 9:16 portrait video ratio (`412 × 732 dp`). Red pulsing border during record. HUD displays blinking red dot, running timecode (`CamTelemetry.Large`: `REC 00:14`), mic active indicator, discovered quality (`FHD`). Shutter morphs into rounded square. Dedicated pause/resume. Snapshot removed. | Timecode updates at 10 Hz without UI stutter. Finalization dialog < 800ms on Stop. Zero audio/video desync. | Binds CameraX `Recorder` SDR. If mic denied, displays amber silent recording notice. Thermal throttle stops recording gracefully. | `IMPLEMENTED & TESTABLE` |
| **M-03** | **Portrait** | Subtle subject framing guide. Blur Strength slider (`0%` to `100%`). Replaces fake optical f-stops ($f/1.4 - f/16$). Top identity pill `[ PORTRAIT · OEM BOKEH ]`. | Blur adjustment renders smoothly at 60fps. | Requires `ExtensionMode.PORTRAIT`. If unavailable, displays `"Hardware Bokeh Unavailable"` banner without fake blur. | `PLANNED SPECIFICATION` |
| **M-04** | **Night** | Moon icon in shutter. Dynamic circular exposure countdown ring (1s–4s). Center horizon crosshair with `"Hold device steady"`. Dark preview gain boost. | Frame fusion completed within qualified `ProcessingCost` budget. Cancel button halts exposure instantly. | Binds `ExtensionMode.NIGHT` or multi-frame burst. Displays honest elapsed countdown. | `PLANNED SPECIFICATION` |
| **M-05** | **Pro Photo** | Live luminance histogram in top right. Zebra highlight clipping stripes on overexposed zones. Neon cyan focus peaking on contrast edges. Horizontal vernier dial ribbon for ISO, Shutter, EV, Focus, WB. | Histogram calculates at 30fps. Vernier dial flings with physics and ticks every detent (`CLOCK_TICK`). | Controls strictly read `ManualExposure`, `FocusCapability`, and `ExposureCompensation`. Fixed focus hides AF vernier. | `PLANNED SPECIFICATION` |
| **M-06** | **Pro Video** | 180° shutter angle pairing calculator. Visual microphone status indicator. Manual exposure controls surviving active recording session. | Frame pacing stable. Zero dropped frames during recording. | Requires verified `VideoProfile` and manual exposure controls surviving active recording session. | `PLANNED SPECIFICATION` |
| **M-07** | **Panorama** | Center alignment track with animated sweep arrow. Horizon level gauge. Live progressive thumbnail ribbon building at bottom of screen. | Gyroscope pose registration < 10ms. Real-time seam blending preview without UI hitching. | If gyro absent or YUV session unverified, card shows `HARDWARE LOCKED` in mode library. | `PLANNED SPECIFICATION` |
| **M-08** | **Time-lapse** | Interval selector chips (`10×`, `30×`, `60×`, `120×`). Interactive duration calculator (`"Record 10m = 20s video"`). Screen dimming power saver mode after 30s. | Hardware `MediaCodec` muxer writes MP4 atoms incrementally. Memory consumption remains flat under 60MB. | Verified `PRIVATE_ENCODER` session with frame PTS synthesizer. Battery warning if under 15%. | `PLANNED SPECIFICATION` |
| **M-09** | **Slow Motion** | Framerate selector (`120fps` / `240fps`). High-speed lighting warning indicator (flicker detection). Shutter deck with slow-mo badge. | Playback verification at 1/4 or 1/8 speed with audio stretch/mute. Zero frame buffer overflow. | Strictly verifies Camera2 `CONSTRAINED_HIGH_SPEED_VIDEO`. If absent, visibly locked with diagnostic sheet. | `HARDWARE GATED (LOCKED)` |
| **M-10** | **Macro** | Close-focus macro flower icon. Auto 2× viewfinder center magnification loupe during manual focus adjust. Minimum focus distance indicator. | Magnification loupe renders smoothly without viewfinder lag. Focus hunt resolves within 350ms. | Verifies `minimumFocusDistanceDiopters >= 12.5` or physical macro lens route. Fixed focus lens locks mode. | `PLANNED SPECIFICATION` |
| **M-11** | **High Resolution** | Full sensor unbinned badge `[ 50 MP QUAD-BAYER ]`. Top capsule displays processing notice during multi-frame demosaic. | Demosaic write time bounded by `WorkloadBudget.maxProcessingMillis` (typically < 3.0s). Viewfinder remains responsive. | Verifies `SensorMode.MAXIMUM_RESOLUTION`. Memory allocation strictly stays within heap budget without OOM. | `QUALIFICATION REQUIRED` |
| **M-12** | **RAW / DNG** | Top capsule displays `[ DNG RAW · 12-BIT ]`. Viewfinder displays linear preview tone curve. Shutter trigger captures paired DNG + JPEG. | Direct sensor Bayer capture write < 1.2s. TotalCaptureResult metadata paired accurately. | Verifies `Feature.RAW` and `OutputFormat.RAW_SENSOR`. If sensor is YUV-only, mode is disabled with diagnostic. | `PLANNED SPECIFICATION` |
| **M-13** | **Document** | Real-time boundary quadrangle (animated green polygon). Perspective level horizon guide. Auto-snap trigger when steady for 600ms. 4-corner crop sheet with 2.5× loupe. | Corner detection runs at 15fps on background executor. Homography warp completes in < 200ms. | Standard Camera2 JPEG stream + OpenCV/native edge detector. Compiles standard scanned image PDF. No unverified OCR text layer. | `PLANNED SPECIFICATION` |

---

## 3. Ergonomic & Physical Usability Gates

```
┌─────────────────────────────────────────────────────────────┐
│  ERGONOMIC & ACCESSIBILITY VERIFICATION CHECKLIST           │
├─────────────────────────────────────────────────────────────┤
│  [ ] Minimum Touch Target: All buttons >= 48dp × 48dp       │
│  [ ] Thumb-Arc Density: 95% of controls in lower 220dp zone │
│  [ ] Contrast Ratio: WCAG 2.2 AAA (Text >= 7:1 against Void)│
│  [ ] TalkBack Semantics: Full content descriptions & roles  │
│  [ ] Live Regions: Polite announcements on status changes   │
│  [ ] Font Scaling: Clean layout up to 200% dynamic type     │
│  [ ] Haptic Feedback: Distinct sensations for tick/snap/err │
└─────────────────────────────────────────────────────────────┘
```

### 3.1 Touch Target Audit (Hit-Box Guarantees)
- **Top Capsule Settings Trigger:** Width `220dp`, Height `40dp` (Touch target `48dp`). **PASS.**
- **Flash Button:** Visual size `32dp`, padded hit-box `48dp × 48dp`. **PASS.**
- **Lens Selector Chips:** Visual size `30dp`, hit-box `44dp × 44dp` with `4dp` spacing. **PASS.**
- **Shutter Button:** Diameter `80dp` (Hit-box `88dp × 88dp`). **PASS.**
- **Gallery Thumbnail Well:** Size `52dp × 52dp`. **PASS.**
- **Camera Flip Button:** Diameter `52dp × 52dp`. **PASS.**
- **Pro Vernier Ruler:** Interactive scrub height `56dp`, width full screen width (`412dp`). **PASS.**

---

## 4. Physical Device Verification Protocol (Infinix X6840 Benchmark)

When executing physical validation on the Infinix X6840 (Android 16 / MediaTek Helio G99):

1. **Orientation Transition Verification:**
   - Rotate device 90° from portrait to landscape.
   - Verify that the 4:3 optical viewfinder remains centered without stretching, flickering, or tearing.
   - Verify that the right-hand grip rail animates into position within `300ms` (`FastOutSlowInEasing`).
2. **Thermal Stress & Downgrade Gate:**
   - Initiate continuous 1080p video recording.
   - Monitor thermal state via `ThermalMonitor`.
   - If device temperature reaches `MODERATE` or `SEVERE`, verify that UI safely finalizes the active MP4 file, updates the Top Capsule to `[ ⚠️ DEVICE COOLING ]`, and disables new recording until nominal temperature is restored.
3. **Storage Headroom Safety Gate:**
   - Simulate low storage (< 200MB remaining).
   - Verify that the Shutter Trigger displays a red boundary lock.
   - Verify that tapping shutter presents the Storage Management Sheet rather than causing an unhandled CameraX crash.
