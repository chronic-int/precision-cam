# Precision Cam — P2 Product Design Vision & Experience Architecture

**Document Status:** Approved Architecture & Product Vision — P2 Multi-Mode Platform  
**Version:** 2.0 — 2026-10-21  
**Author:** Antigravity (Lead Product Designer & UX Architect)  
**Technical Alignment:** Codex (Android Camera Runtime Lead)  
**Baseline Repository:** `chronic-int/precision-cam`  
**Integrated SHA:** `cd289e99a07afb5b1033da25ce60b588ec0e98a4`  
**Target Delivery:** Precision Cam P2 Platform Architecture  

---

## 1. Executive Summary & Product Ambition

Precision Cam is transitioning from an initial experimental camera runtime (P0/P1) into a world-class, professional-grade Android camera platform (P2). 

Our design mission is to establish an experience that rivals and exceeds the visual sophistication, physical fluidity, and composition fidelity of market benchmarks—specifically **Pixel Camera**, **Apple Camera**, **Samsung Camera**, and specialized cinema tools like **Blackmagic Camera**—while forging an unmistakable and honest photographic identity: **Obsidian Optics 2.0**.

Where mainstream camera applications frequently insult the photographer with fake beauty filters, deceptive AI sky replacements, uncalibrated saturation boosts, and uninformative badges, Precision Cam is engineered as an **uncompromising optical instrument**. Every pixel rendered on screen corresponds to verified sensor state; every control is mathematically grounded; every mode transition respects the physical thermal and memory limits of the host device.

```mermaid
graph TD
    subgraph "Mainstream Consumer Cameras"
        M1["Aggressive Image Smoothing"]
        M2["Deceptive AI Scene Inpainting"]
        M3["Fake 4K/60fps Claims on Budget ISPs"]
        M4["Cluttered, Ad-hoc Floating UI Overlays"]
    end

    subgraph "Obsidian Optics 2.0 (Precision Cam P2)"
        P1["True Optical Composition (FIT_CENTER)"]
        P2["Radical Technical Truthfulness (QA-05)"]
        P3["Strict Capability Gating (No Fake Modes)"]
        P4["Tactile Instrument Hierarchy & Ergonomics"]
    end

    M1 -.->|Rejected by Design| P1
    M2 -.->|Rejected by Design| P2
    M3 -.->|Rejected by Design| P3
    M4 -.->|Rejected by Design| P4
```

---

## 2. Physical Reality & Empirical UI Audit (Infinix X6840 Baseline)

The physical validation session conducted on the **Infinix X6840 running Android 16 (API 36)** in P1.12 provided invaluable empirical ground truth. It exposed fundamental ergonomic and visual limitations in the initial P1 Compose implementation:

### 2.1 Critical Findings from Physical Device Testing
1. **Static UI Clutter & Fragmented Telemetry:**
   - The top screen area presented loose text buttons, an isolated flash glyph, an awkward `"LAB"` status text, and redundant EV text buttons that broke visual harmony.
   - The user had no unified place to glance for capture status (resolution, aspect ratio, color profile, storage headroom).
2. **Viewfinder Occlusion & Framing Distortion:**
   - In 4:3 sensor-native capture (`3264 × 2448` ~7.99 MP on the Infinix sensor), the live viewfinder was sandwiched between arbitrary floating glass panels.
   - Zoom pills and exposure indicators floated directly over the focal center of the composition, fighting against the subject being photographed.
3. **Imprecise Touch Sliders:**
   - Standard Material 3 sliders for zoom ratio and EV compensation lacked physical damping, detents, and visual feedback. Adjusting EV by a subtle `+0.3 EV` was difficult while walking or operating one-handed.
4. **Absence of Unified Multi-Mode Navigation:**
   - The interface was locked to a static `"PHOTO"` state. Switching modes did not exist as a primary physical metaphor.
5. **Lack of Truthful Boundary Feedback:**
   - When features like High-Resolution capture (e.g. 50 MP discovery) or Neural blur controls were explored, the UI either gave minimal guidance or risked confusing benchmark control models with photographic filters.

---

## 3. The Five Core Pillars of Obsidian Optics 2.0

Obsidian Optics 2.0 completely restructures the camera architecture around five non-negotiable design pillars:

```mermaid
flowchart LR
    Pillar1["1. The Sacred Viewfinder<br/>(Zero-Occlusion 4:3 Stage)"]
    Pillar2["2. Instrument Capsule<br/>(Unified Top Telemetry)"]
    Pillar3["3. Command & Capture Deck<br/>(Ergonomic Thumb Arc)"]
    Pillar4["4. Tactile Vernier Controls<br/>(Rotary Dial Metaphor)"]
    Pillar5["5. Radical Technical Truth<br/>(Three-State Gating)"]

    Pillar1 --- Pillar2
    Pillar1 --- Pillar3
    Pillar3 --- Pillar4
    Pillar2 --- Pillar5
```

### Pillar 1: The Sacred Viewfinder
- **Aspect Ratio Integrity:** The camera preview is rendered in strict `FIT_CENTER` mode with mathematically symmetrical letterboxing matte bars (`#040605` Obsidian Void). Sensor 4:3 orientation in a vertical phone hold is displayed as **3:4** (`width : height = 3 : 4`); requested 16:9 video in vertical phone hold is displayed as **9:16** (`width : height = 9 : 16`). No dynamic sensor crop is hidden from the user, while recognizing that `FIT_CENTER` avoids UI distortion but optical framing must be verified against saved media due to OEM EIS/distortion differences.
- **Clear Optical Stage:** The live preview rectangle is treated as a clean optical plane. No permanent buttons, telemetry pills, or banners may intersect the interior active composition rectangle. Overlays inside the viewfinder are strictly transient (AF/AE target reticle, document boundary quads, level gauge).

### Pillar 2: Unified Instrument Capsule (Top Zone)
- Rather than a constellation of scattered buttons, all secondary settings and session telemetry are unified into a floating **Obsidian Instrument Capsule** anchored to the top letterbox bar.
- Displays live capture parameters: `[NATURAL · JPEG · 8.0 MP]` for photo, or `[FHD · SDR · AUDIO]` for video.
- A single tap or downward swipe expands the capsule into the **Quick Settings Tactical Sheet** (Aspect Ratio, Timer, Flash, Grid, Horizon Level).

### Pillar 3: Ergonomic Command & Capture Deck (Bottom Zone)
- Over 95% of frequent capture actions are concentrated within the lower **Thumb-Arc Zone** (bottom 220 dp of the device screen).
- Anchored by the **Primary Mode Carousel** (`PHOTO`, `VIDEO`, `MODES` active in P2.2; full 13-mode catalog in sheet), the physical **Kinetic Shutter Trigger**, the **Honest Zoom Selector** (`1× WIDE` optical base, digital zoom badged honestly), and the **Media Review Portal**.

### Pillar 4: Tactile Pro Vernier Controls
- Horizontal rolling vernier ribbons replace standard linear sliders for manual parameters (ISO, Shutter Speed, Focus Distance, EV Bias, White Balance).
- Features simulated inertia, haptic micro-ticks (`CLOCK_TICK`) corresponding to standard photographic stops (1/3 EV steps, 1/3 stop ISO increments), and instantaneous numerical readouts.

### Pillar 5: Radical Technical Truthfulness
- Built upon Precision Cam’s strict capability contract (`QA-05`):
  1. **Unimplemented Functionality (Stage Gate):** Features not yet built into the current build are excluded from primary carousels or explicitly marked `"Planned in Milestone P2+"` in the catalog.
  2. **Hardware Unavailable (Capability Gate):** Features verified absent on the current sensor/lens are grayed out with direct diagnostic explanations (e.g., `"Front sensor lacks variable focus hardware"`).
  3. **Temporarily Degraded (Runtime Budget Gate):** Features disabled due to thermal pressure or battery state display real-time degradation badges (e.g., `"4K recording locked: device thermal state MODERATE"`).

---

## 4. Architectural Layout Evaluation: Concept A vs Concept B

To ensure the highest level of rigor, two fundamentally distinct architectural layouts were developed and evaluated before finalizing the Obsidian Optics 2.0 specification:

| Evaluation Dimension | Concept A: Monolithic Precision HUD | Concept B: Obsidian Optics 2.0 (Dual-Stage Framing) | Selected Direction |
| :--- | :--- | :--- | :--- |
| **Visual Metaphor** | Integrated aerospace HUD; thin neon hairpins directly across the live viewfinder; floating telemetry badges. | High-end German rangefinder / medium-format camera; clean matte isolation bars; decoupled instrument deck. | **Concept B** |
| **Composition Clarity** | **Poor.** Constant telemetry overlays (ISO, histogram, battery, timecode) clutter the center of interest in complex scenes. | **Exceptional.** Preview is 100% sacred and unoccluded. Matte bars house all persistent controls. | **Concept B** |
| **One-Handed Ergonomics** | **Moderate.** Mode switching and settings require long reaches to top and side corners. | **Superior.** 95% of touch targets are clustered in the lower thumb-arc deck (within 68mm from bottom bezel). | **Concept B** |
| **Touch Precision** | **Fragile.** Gestures across the viewfinder trigger unintended EV or zoom adjustments during pinch-to-frame. | **Robust.** Viewfinder touch is dedicated strictly to AF/AE point selection; zoom and EV dials live in dedicated touch tracks. | **Concept B** |
| **Low-Light Glare** | **Distracting.** Glowing HUD elements cause eye fatigue and reduce human pupillary adaptation in night shoots. | **Minimal.** Obsidian dark palette (`#0A0D0B`) with muted sage (`#B4D6BE`) and amber (`#E5A93C`) accents preserves dark adaptation. | **Concept B** |
| **Thermal / Battery Load** | **High.** Continuous transparent blur shaders (`BlurMaskFilter`, real-time backdrop blur) consume GPU fill-rate. | **Minimal.** Solid matte containers with subtle hairline borders; zero unnecessary GPU shader passes. | **Concept B** |

> [!IMPORTANT]
> **Design Decision:** Concept B (**Dual-Stage Ergonomic Framing**) is definitively selected as the canonical design system for Obsidian Optics 2.0. Concept A's monolithic HUD is rejected for everyday capture due to visual clutter and touch ambiguity, though specialized elements of Concept A (such as false color, zebras, and histogram overlays) are selectively adapted into Pro Photo and Pro Video modes within the viewfinder stage.

---

## 5. Master 13-Mode Architecture Overview

Precision Cam P2 structures the complete universe of 13 canonical camera modes into a cohesive two-tier navigation hierarchy:

```
┌──────────────────────────────────────────────────────────────────┐
│                   TOP INSTRUMENT CAPSULE                         │
│             [ Flash Auto ]  [ NATURAL · 8.0MP ]  [ Settings ]    │
├──────────────────────────────────────────────────────────────────┤
│                                                                  │
│                                                                  │
│                    SACRED VIEWFINDER STAGE                       │
│                    (Sensor Native 4:3 / 16:9)                    │
│                      Zero Persistent Chrome                      │
│                                                                  │
│                                                                  │
├──────────────────────────────────────────────────────────────────┤
│                      LENS SELECTOR HUB                           │
│                      [ .6 ]  ( 1× )  [ 2 ]                       │
├──────────────────────────────────────────────────────────────────┤
│                    PRIMARY MODE CAROUSEL                         │
│           PRO  ·  PORTRAIT  ·  [ PHOTO ]  ·  VIDEO  ·  NIGHT     │
├──────────────────────────────────────────────────────────────────┤
│                     LOWER CAPTURE DECK                           │
│         [ Gallery ]         (( SHUTTER ))         [ Flip ]       │
└──────────────────────────────────────────────────────────────────┘
```

### 5.1 Primary Carousel (5 Core Everyday Modes + "More")
1. **PRO** (Manual Photo Controls)
2. **PORTRAIT** (OEM Depth / Synthetic Bokeh Isolation)
3. **PHOTO** (Flagship Everyday Natural Photography — Default Anchor)
4. **VIDEO** (High-Definition Video Recording)
5. **NIGHT** (Low-Light Multi-Exposure Fusion)
6. **MORE** (Opens the Tactical Secondary Mode Library)

### 5.2 Tactical Secondary Mode Library (8 Specialized Modes)
Accessed by swiping the carousel to `"MORE"` or tapping the `"MORE"` label:
7. **PRO VIDEO** (Manual Video Shutter, ISO, Audio Monitoring)
8. **PANORAMA** (Assisted Gyro-Guided Cylindrical Seam Stitching)
9. **TIME-LAPSE** (Configurable Interval Frame Sequencing)
10. **SLOW MOTION** (High-Frame-Rate 120/240fps Sensor Capture)
11. **MACRO** (Close-Focus Minimum Distance Optimization)
12. **HIGH RESOLUTION** (Full Sensor Quad-Bayer Unbinned Capture)
13. **RAW / DNG** (Direct Sensor Bayer Buffer & Adobe DNG Packaging)
14. **DOCUMENT** (Real-Time Boundary Quad Detection & Rectification)

---

## 6. Implementation Principles for Engineering (Codex Alignment)

1. **Jetpack Compose Native:** All UI surfaces, animations, gestures, and tactile interactions are implemented in pure Jetpack Compose using hardware-accelerated draw passes and stable state hoisting.
2. **Zero Fake Capabilities:** No mode button shall ever be interactive if the underlying CameraX/Camera2 session cannot be verified on the host device.
3. **Decoupled State Machine:** UI components observe `CameraUiState` via unidirectional data flow (UDF). No UI component directly invokes camera hardware APIs without passing through `CameraCoordinator` and `CameraReducer`.
4. **Resilient Media Pipeline:** Capture triggering initiates optimistic UI feedback (shutter snap, thumb pulse) while media writes proceed asynchronously in private staging storage before public gallery commitment.
