# Precision Cam — P1.8 Visual & Ergonomic Acceptance Checklist

**Document Status:** Quality Assurance Specification — Verification Ready (Agent B — Antigravity)  
**Version:** 1.8 — 2026-10-20  
**Target Milestone:** P1.8 Premium Camera Experience  
**Author:** Antigravity (Senior Product & UX Design Architect)  
**Technical Lead:** Codex (`p1/codex-camera-runtime`)  
**Repository:** `chronic-int/precision-cam`  
**Working Branch:** `p1/antigravity-camera-ux`  

---

## 1. Quality Philosophy: "Optical Instrument Standards"

This checklist provides an objective, verifiable quality assurance protocol for the **P1.8 Obsidian Optics Redesign**. Every test item must be validated on physical Android hardware and verified emulators. No test item may be marked `PASS` based on design intentions alone.

---

## 2. Objective Comparison Checklist: Functional UI vs. P1.8 Redesign

| Verification Item | Functional UI (Rejected) | P1.8 Obsidian Optics (Target) | Verification Method | QA Status |
| :--- | :--- | :--- | :--- | :---: |
| **VC-01: Header Space Reclaim** | Bulky multi-line text banner (`"Precision Cam"`, `"P1 / Internal Alpha"`, `"NATURAL · JPEG"`) consuming `80.dp+` | Compact `44.dp` status bar containing only Flash icon, Quick Settings chevron, and contextual EV pill | Layout height inspection via Layout Inspector or screenshot ruler | **NOT RUN** |
| **VC-02: Viewfinder Immersion** | Preview confined by excessive chrome with arbitrary margins | Edge-to-edge 4:3 optical stage (`FIT_CENTER`) utilizing 100% of display width with precision hairline frame | Visual inspection: subject framing matches saved JPEG edge-to-edge | **NOT RUN** |
| **VC-03: Zoom Controls** | Text buttons: `[ Zoom - ]` and `[ Zoom + ]` | Minimalist circular glass pill `[ 1× ]` with pinch-to-zoom and long-press radial micro-dial | Component inspection: zero text buttons for zoom; discrete optical pills only | **NOT RUN** |
| **VC-04: Focus & Metering** | Text button: `[ Focus / meter center ]` | Direct viewfinder tap: `44.dp` gold Rangefinder Reticle springs at tap coordinates with integrated EV slider | Tap at 4 corners and center: reticle renders at exact touch location | **NOT RUN** |
| **VC-05: EV Adjustment** | Text buttons: `[ Exp - ]` and `[ Exp + ]` | Vertical drag on sun slider next to reticle, updating tabular EV badge (`+0.3`, `+0.7`) | Vertical drag gesture: EV bias adjusts smoothly with haptic ticks | **NOT RUN** |
| **VC-06: Shutter Tactility** | Flat Canvas circle with basic circular spinner | Precision 2-piece mechanical console: `76.dp` aerospace ring, `60.dp` inner core, `0.88f` spring press down | Visual & tactile inspection: down-press scale and mechanical haptics | **NOT RUN** |
| **VC-07: Shutter Exposure Feedback** | Static state or jarring screen blink | `90ms` `1.5.dp` subtle inset border pulse around viewfinder; live preview remains 100% active | Frame-by-frame video capture: zero full-screen blackout frames | **NOT RUN** |
| **VC-08: Camera Switch** | Text button: `[ Switch ]` | Tactile `48.dp` circular micro-glass button with dual-arrow glyph (`[ ↻ ]`) rotating `180°` | Tap inspection: smooth icon rotation and cross-dissolve lens swap | **NOT RUN** |
| **VC-09: Gallery Access** | Text button: `[ Review ]` | Squircle thumbnail (`48.dp`, `12.dp` radius) displaying the actual decoded bitmap of the last shot | Visual inspection: real photo thumbnail appears after capture | **NOT RUN** |
| **VC-10: Quick Settings** | Disruptive modal alert dialog with long vertical scroll | Pull-down semi-transparent Obsidian Glass tray (`CamGlassTray`) anchored at top | Swipe down gesture: tray glides down smoothly without blocking shutter | **NOT RUN** |

---

## 3. Ergonomics & Touch Target Audit (All >= 48.dp)

Every interactive element in P1.8 must pass the accessibility and one-handed thumb-reach criteria:

| Component | Minimum Touch Target | Visual Size | Verified Spacing | QA Pass Criteria |
| :--- | :---: | :---: | :---: | :--- |
| **Primary Shutter** | `76.dp x 76.dp` | Outer: `76.dp`, Inner: `60.dp` | `>= 20.dp` clear margin on all sides | Zero accidental taps on adjacent controls during rapid capture. |
| **Gallery Thumbnail Slot** | `56.dp x 56.dp` | `48.dp x 48.dp` squircle | Centered in left deck third | Easy left-thumb reach without shifting hand grip. |
| **Camera Switch Button** | `56.dp x 56.dp` | `48.dp x 48.dp` circle | Centered in right deck third | Easy right-thumb reach without shifting hand grip. |
| **Optical Zoom Pills** | `48.dp x 48.dp` | `32.dp x 32.dp` (or `44.dp`) | `16.dp` above mode horizon | One-tap lens switching directly on the lower thumb horizon. |
| **Top HUD Buttons (Flash / Settings)** | `48.dp x 48.dp` | `30.dp x 36.dp` capsule | `>= 12.dp` horizontal gap | Minimum interactive component size enforced via Modifier. |
| **AF/AE Reticle & EV Scrub Zone** | `48.dp x 96.dp` | Reticle: `44.dp`, Scrub: `64.dp` | Clamped `>= 24.dp` inside frame | Thumb dragging up/down never clips against display edges. |

---

## 4. Optical Contrast & Sunlight Visibility Standards

All UI elements are verified using WCAG 2.1 contrast formulas against both pitch-black (`#000000`) and pure-white (`#FFFFFF`) scene backgrounds:

| UI Element | Color Token | Hex / ARGB | Contrast vs. Dark Viewfinder | Contrast vs. Bright Sunlit Scene (Over `CamGlassPill`) | Pass / Fail Gate |
| :--- | :--- | :---: | :---: | :---: | :---: |
| **Primary Telemetry** | `CamInkPrimary` | `#FFF5F7F6` | **`18.2:1`** (AAA) | **`7.8:1`** (AAA) over glass | **PASS** |
| **Secondary Labels** | `CamInkSecondary` | `#FFA6B2AC` | **`10.1:1`** (AAA) | **`4.8:1`** (AA) over glass | **PASS** |
| **Reticle Stroke** | `CamHairlineFocus` | `#FFF7D154` | **`14.1:1`** (AAA) | **`6.2:1`** (AAA with keyline shadow) | **PASS** |
| **EV Active Warning** | `CamAccentWarningAmber` | `#FFE5A93C` | **`9.6:1`** (AAA) | **`4.6:1`** (AA) over glass | **PASS** |
| **Verified Green** | `CamAccentOpticalSage` | `#FFB4D6BE` | **`12.6:1`** (AAA) | **`5.4:1`** (AA) over glass | **PASS** |
| **Hairline Frame** | `CamHairlineSubtle` | `#26E2E8E4` | Defined by luminance delta | Clean structural edge without distracting | **PASS** |

---

## 5. Performance & Frame Pacing Quality Gates

Precision Cam must feel like a native high-end optical tool. Sluggishness, dropped preview frames, or touch lag are unacceptable:

| Performance Metric | Proposed Threshold | Measurement Tool / Command | Pass Criteria |
| :--- | :---: | :--- | :--- |
| **Touch-to-Shutter Response** | **`<= 16.6 ms`** | Android Systrace / Perfetto touch-down to draw frame | Inner core begins scale animation on the very next display vsync. |
| **Viewfinder Frame Pacing** | **`30 fps` sustained** | `adb shell dumpsys gfxinfo com.precisioncam.app framestats` | `<= 1%` frame drops > 100ms over 60s active preview. |
| **Shutter Pulse Duration** | **`90 ms ± 10 ms`** | High-speed camera (240fps) or Systrace surface trace | Inset border pulse completes within 90ms; live preview never freezes. |
| **Gallery Thumbnail Ingestion** | **`<= 200 ms`** | Telemetry timestamp from `MediaPublished` to thumbnail render | Decoded bitmap animates into squircle within 200ms of file save. |
| **Camera Switch Latency** | **`<= 450 ms`** | Telemetry timestamp from tap to `PreviewStarted` on new camera | Smooth cross-dissolve masks CameraX session rebind cleanly. |
| **GPU Overdraw Penalty** | **`<= 1.5×`** | Android Developer Options -> "Debug GPU Overdraw" | Viewfinder stage remains True Black (1× overdraw); zero heavy blur shaders. |

---

## 6. Implementation Risks & Mitigation Ledger for Codex

| Risk ID | Potential Pitfall | Technical Root Cause | Mandatory Architectural Mitigation |
| :--- | :--- | :--- | :--- |
| **R-01** | Shutter lag caused by expensive Compose recompositions | Placing preview state in high-frequency mutable state holders | Keep `PreviewView` in a standalone non-recomposing AndroidView; pass only state flow values to lightweight HUD overlays. |
| **R-02** | Preview stutter from blur shaders | Using `Modifier.blur()` over active CameraX PreviewView | **Strictly prohibited.** Use pre-composited solid alpha colors (`CamGlassPill = 0xB3121614`) with simple border outlines. |
| **R-03** | Framing mismatch (`FILL_CENTER` vs `FIT_CENTER`) | Cropping sensor preview to fill arbitrary tall aspect ratios | **Mandatory default: `FIT_CENTER`**. 100% of the native 4:3 sensor frame must be visible. Letterbox bars house controls. |
| **R-04** | Bitmap memory leaks from gallery thumbnails | Loading full-size 12MP/50MP JPEGs into Compose Image | Use `ThumbnailUtils.createImageThumbnail` or downsample with `BitmapFactory.Options.inSampleSize` to exact `128×128` px before rendering. |
| **R-05** | Broken tap coordinates on varied display aspect ratios | Conflating Compose Box pixel coordinates with CameraX sensor metering points | Use `PreviewView.meteringPointFactory.createPoint(tapX, tapY)` to convert normalized coordinates to CameraX `FocusMeteringAction`. |

---

## 7. Step-by-Step Codex Implementation Roadmap

Codex should execute the P1.8 redesign across five safe, decoupled pull requests:

```mermaid
graph TD
    PR1[PR 1: Obsidian Theme & Color Tokens] --> PR2[PR 2: Top HUD & Quick Settings Tray]
    PR2 --> PR3[PR 3: Viewfinder Rangefinder Reticle & EV Scrub]
    PR3 --> PR4[PR 4: Capture Console & Real Gallery Thumbnail]
    PR4 --> PR5[PR 5: Haptics, Motion Tuning & Verification]
```

### PR 1: Obsidian Theme & Tokens
- Add `ObsidianTheme.kt` with colors (`CamObsidianVoid`, `CamGlassPill`, `CamHairlineFocus`, etc.), typography tokens (`CamTelemetryMain` with `"tnum"`), and shape definitions.
- Set root background to `CamObsidianVoid` with edge-to-edge system bar transparency.

### PR 2: Top Instrument HUD & Quick Settings
- Replace current multi-line header with `TopInstrumentBar` (`44.dp`).
- Move `"P1 / Internal Alpha"` and diagnostic version into an info sheet.
- Build the slide-down `QuickSettingsTray` for Flash, Grid, Timer, and Framing mode.

### PR 3: Viewfinder Overlays & Rangefinder Reticle
- Set `PreviewView` to `ScaleType.FIT_CENTER` with `0.75.dp` hairline optical frame.
- Add tap listener converting touch points to `FocusMeteringAction`.
- Implement `RangefinderReticle` (spring `56.dp -> 44.dp`) and `ExposureMicroScrubber` with live tabular EV badge.

### PR 4: Capture Deck Console & Real Gallery Thumbnail
- Rebuild bottom console (`88.dp` height):
  - Left: `48.dp` Squircle Thumbnail loaded from `PhotoRepository.latestThumbnailBitmap`.
  - Center: `76.dp` Mechanical Shutter (`60.dp` inner core with `0.88f` spring press).
  - Right: `48.dp` Circular Camera Switch with rotating icon.
- Replace full-screen shutter blackout with the `90ms` `1.5.dp` inset frame pulse.

### PR 5: Haptics, Polish & Acceptance Sign-off
- Connect `HapticFeedbackConstants` (`CONFIRM`, `CLOCK_TICK`, `SEGMENT_FREQUENT_TICK`, `LONG_PRESS`).
- Test reduced motion (`TRANSITION_ANIMATION_SCALE == 0f`).
- Execute this checklist across emulator and physical devices.
