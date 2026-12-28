# Precision Cam — Multi-Mode Navigation & Mode Library Architecture

**Document Status:** Approved Architecture & Specification — P2 Navigation Engine  
**Version:** 2.0 — 2026-10-21  
**Author:** Antigravity (Lead Product Designer & UX Architect)  
**Technical Alignment:** Codex (Android Camera Runtime Lead)  
**Target Milestone:** Precision Cam P2 Platform Architecture  
**Governing Contract:** `core/contracts/src/main/kotlin/com/precisioncam/core/camera/CameraState.kt`  

---

## 1. Executive Summary & Cognitive Ergonomics

A camera application supporting thirteen distinct capture workflows faces a fundamental design challenge: **how to provide immediate access to everyday photography while keeping advanced, specialized tools accessible without cluttering the screen**.

If all 13 modes were placed in a continuous horizontal scroll strip:
- The user would be forced to swipe through up to 8 off-screen options just to reach `Document` or `Time-lapse`.
- Flinging through a 13-item list leads to frequent mis-selection, slow mode switching, and missed photographic moments.
- Crucial screen space would be consumed by text labels.

Obsidian Optics 2.0 resolves this through a **Two-Tier Navigation Architecture**:
1. **Tier 1: The Primary Mode Carousel:** High-velocity everyday modes (`[ PHOTO ]`, `VIDEO`, and `MODES` active in P2.2; expandable to full 5-slot carousel as modes qualify).
2. **Tier 2: The Tactical Mode Catalog ("Modes" Sheet):** An organized, two-column tactical grid presenting the remaining specialized photographic instruments (`Portrait`, `Night`, `Pro Photo`, `Pro Video`, `Panorama`, `Time-lapse`, `Slow Motion`, `Macro`, `High Resolution`, `RAW / DNG`, `Document`) with truthful status badges (`ACTIVE ROUTE`, `PLANNED P2.3+`, or `HARDWARE LOCKED`).

```mermaid
flowchart TD
    subgraph "Tier 1: Primary Lower Carousel (P2.2 Active)"
        direction LR
        M1["[ PHOTO ] (Active)"] <--> M2["VIDEO (Active)"] <--> M3["MODES (Catalog Portal)"]
    end

    subgraph "Tier 2: Tactical Mode Catalog (Modal Sheet)"
        direction TB
        subgraph "Cinema & Motion"
            S1["Pro Video · Planned P2.4"]
            S2["Time-lapse · Planned P2.4"]
            S3["Slow Motion · Hardware Locked"]
        end
        subgraph "Computational & Precision"
            S4["Portrait · Planned P2.3"]
            S5["Night · Planned P2.3"]
            S6["Pro Photo · Planned P2.4"]
            S7["Macro · Planned P2.4"]
            S8["High Resolution · Qual Req"]
            S9["RAW / DNG · Planned P2.4"]
            S10["Document · Planned P2.4"]
            S11["Panorama · Planned P2.4"]
        end
    end

    M3 ==>|Tap or Fling Right| Tier2
    Tier2 -.->|One-Tap Selection| M1
```

---

## 2. Canonical Master 13-Mode Taxonomy

Every mode in Precision Cam represents a distinct optical or computational workflow governed by `:core:contracts`:

| Index | Canonical Mode | Tier Slot | Primary User Goal | Required Stream Configuration |
| :---: | :--- | :---: | :--- | :--- |
| **01** | **Photo** | Tier 1 (Center) | Instant, dependable everyday photography | `PRIVATE_PREVIEW` + `JPEG` |
| **02** | **Video** | Tier 1 | High-definition video recording with clean audio | `PRIVATE_PREVIEW` + `PRIVATE_ENCODER` |
| **03** | **Portrait** | Tier 1 | Optical subject isolation with depth-of-field blur | `PRIVATE_PREVIEW` + `YUV_420_888` / Bokeh Extension |
| **04** | **Night** | Tier 1 | Low-noise, hand-held computational low-light capture | Multi-frame burst fusion / Night Extension |
| **05** | **Pro Photo** | Tier 1 | Absolute manual control over ISO, Shutter, Focus, EV | `PRIVATE_PREVIEW` + Manual CaptureRequest controls |
| **06** | **Pro Video** | Tier 2 | Cinema-grade manual video capture with audio VU meters | `PRIVATE_PREVIEW` + `ENCODER` + Manual controls |
| **07** | **Panorama** | Tier 2 | High-resolution wide-angle panoramic sweep | Continuous YUV stream + Gyro IMU registration |
| **08** | **Time-lapse** | Tier 2 | Compressing long temporal events into fluid video | Scheduled frame interval capture + Hardware muxer |
| **09** | **Slow Motion** | Tier 2 | High-speed action analysis at 120fps or 240fps | High-speed constrained session (`highSpeed = true`) |
| **10** | **Macro** | Tier 2 | Extreme close-up photography of minute textures | Optical macro route or minimum focus diopters |
| **11** | **High Resolution** | Tier 2 | Maximum sensor fidelity (unbinned 48MP/50MP/108MP) | `SensorMode.MAXIMUM_RESOLUTION` session |
| **12** | **RAW / DNG** | Tier 2 | Pure uncompressed Bayer sensor capture for grading | `StreamRole.STILL` `RAW_SENSOR` + DNG packaging |
| **13** | **Document** | Tier 2 | Precision document scanning, edge-snapping, flattening | Variable focus preview + Homography rectification |

---

## 3. Tier 1: Primary Mode Carousel Interaction Model

The primary mode carousel is located directly above the physical shutter deck. It is designed for frictionless one-handed thumb navigation.

### 3.1 Carousel Layout & Geometry
- **Height:** `44dp`.
- **Anchor Point:** Positioned `18dp` above the shutter outer ring.
- **Item Centers:** Spaced `28dp` apart.
- **Active Item Indicator:** The active mode title is highlighted in `CamColors.Sage` (`#B4D6BE`), bold weight, with a `3dp` circular amber pip (`SagePip`) positioned 4dp below the label.
- **Inactive Items:** Rendered in `CamColors.Secondary` (`#9EAAA3`) with 65% opacity.

```
       PRO     PORTRAIT     [ PHOTO ]     VIDEO     NIGHT     MORE
                               •
```

### 3.2 Gesture & Switching Mechanics
1. **Direct Touch:** Tapping any visible adjacent mode immediately animates the carousel horizontally to center that mode.
2. **Horizontal Thumb Swipe:** Dragging horizontally across the carousel or the lower deck initiates interactive fluid tracking with spring-backed physics.
3. **Carousel Snap:** Releasing the drag snaps the nearest mode to the center mark within `180ms` (`FastOutSlowInEasing`).
4. **Haptic Confirmation:** As the active mode passes the center threshold, a crisp `HapticFeedbackConstants.CONTEXT_CLICK` is dispatched.

---

## 4. Tier 2: The Tactical Mode Library ("More" Sheet)

When the photographer needs a specialized instrument, tapping or scrolling to `"MORE"` smoothly slides up the **Tactical Mode Library**.

```
┌─────────────────────────────────────────────────────────────┐
│ ───                TACTICAL MODE LIBRARY                ─── │
│                                                             │
│   ┌───────────────────────┐   ┌─────────────────────────┐   │
│   │ [🎥] PRO VIDEO        │   │ [🌄] PANORAMA           │   │
│   │ Manual cinema controls│   │ Gyro-assisted wide sweep│   │
│   └───────────────────────┘   └─────────────────────────┘   │
│   ┌───────────────────────┐   ┌─────────────────────────┐   │
│   │ [⏱️] TIME-LAPSE       │   │ [⚡] SLOW MOTION        │   │
│   │ Interval frame capture│   │ 120fps / 240fps capture │   │
│   └───────────────────────┘   └─────────────────────────┘   │
│   ┌───────────────────────┐   ┌─────────────────────────┐   │
│   │ [🔍] MACRO            │   │ [💎] HIGH RESOLUTION    │   │
│   │ Extreme close focus   │   │ Unbinned sensor capture │   │
│   └───────────────────────┘   └─────────────────────────┘   │
│   ┌───────────────────────┐   ┌─────────────────────────┐   │
│   │ [🎞️] RAW / DNG        │   │ [📄] DOCUMENT           │   │
│   │ Sensor Bayer matrix   │   │ Auto edge quad scan     │   │
│   └───────────────────────┘   └─────────────────────────┘   │
│                                                             │
│  [ Pin to Carousel ]                       [ Close Library ]│
└─────────────────────────────────────────────────────────────┘
```

### 4.1 Card Anatomy & Presentation
Each mode in the Tactical Library is rendered as an obsidian card:
- **Dimensions:** Width `calc((100% - 16dp) / 2)`, Height `84dp`.
- **Background:** `CamColors.Surface` (`#181E1A`) with `1dp` border of `CamColors.Hairline`.
- **Icon:** Custom vector glyph (`24dp`) in `CamColors.Sage`.
- **Title:** Mode name in `Typography.titleMedium` (`15sp`, SemiBold, `CamColors.Ink`).
- **Subtitle:** One-line descriptor in `Typography.bodySmall` (`11sp`, `CamColors.Secondary`).
- **Status Indicator:**
  - *Ready / Verified:* Unbadged, fully interactive card.
  - *Hardware Unavailable:* Muted card with small `Hardware Lock` glyph (`CamColors.Muted`).
  - *Stage Gate (Unimplemented):* Small pill badge: `[ PLANNED P2+ ]` in `CamColors.Muted`.

### 4.2 One-Tap Selection & Carousel Promotion
- Tapping any verified mode card immediately closes the library sheet with a smooth downward slide (`220ms`), updates the active mode, and binds the corresponding camera session.
- **Carousel Customization (Power User Feature):** Long-pressing a card in the library enables the "Pin to Carousel" mode, allowing the user to swap out one of the default carousel modes (e.g. replacing `Night` with `Document` or `RAW`).

---

## 5. Mode Transitions & Session Rebinding Architecture

Camera mode switches must balance visual fluidity with the strict realities of the Android Camera2/CameraX runtime. Switching from `Photo` (JPEG stream) to `Video` (MediaCodec surface) or `High Resolution` (unbinned Bayer stream) requires re-configuring the camera capture session.

### 5.1 The Mode Transition State Machine

```mermaid
sequenceDiagram
    autonumber
    actor User
    participant Carousel as Mode Carousel UI
    participant Coordinator as CameraCoordinator
    participant Reducer as CameraReducer
    participant CameraX as Camera2 / CameraX Runtime

    User->>Carousel: Swipe to "VIDEO"
    Carousel->>Coordinator: dispatch(SwitchMode(Mode.VIDEO))
    Coordinator->>Reducer: reduce(CameraEvent.ModeChanged(VIDEO))
    Reducer-->>Coordinator: emit(CameraEffect.REBIND_SESSION(VideoProfile))
    
    rect rgb(20, 26, 22)
        Note over Coordinator,Carousel: Visual Stage Freeze & Crossfade
        Carousel->>Carousel: Freeze last preview frame with subtle 10% dark tint
        Carousel->>Carousel: Shutter trigger morphs from White Circle to Red Circle
        Carousel->>Carousel: Top Capsule updates to [ FHD · 30fps · H.264 ]
    end

    Coordinator->>CameraX: unbind() -> bindToLifecycle(VideoCapture)
    CameraX-->>Coordinator: onSessionConfigured()
    Coordinator->>Reducer: reduce(CameraEvent.PreviewStarted(newGeneration))
    Reducer-->>Carousel: UI Transition Complete (Defrost & Fade In)
```

### 5.2 Viewfinder Visual Continuity During Rebind
To eliminate ugly black flashes or viewfinder tearing during camera session recreation:
1. **Last-Frame Freeze:** The viewfinder renders a high-speed texture capture of the last active frame with a subtle `10%` dark wash.
2. **Instrument Cross-Fade:** Over `180ms`, mode-specific telemetry, lens pills, and shutter graphics smoothly animate to their target layout.
3. **Hardware Defrost:** The instant the new `CameraCaptureSession` emits its first preview frame, the frozen texture dissolves in `100ms`, revealing the live stream.

---

## 6. The Three-State Gating Contract (`QA-05` Aligned)

Precision Cam strictly enforces factual truth in its navigation. Under no circumstance may a mode simulate capabilities or pretend to work when hardware or runtime prerequisites are missing:

```
┌─────────────────────────────────────────────────────────────────┐
│                   THREE-STATE GATING CONTRACT                   │
├─────────────────────────────────────────────────────────────────┤
│ 1. UNIMPLEMENTED (Stage Gate)                                   │
│    • Feature software is not yet compiled into this build.      │
│    • Status: Badge [ PLANNED P2+ ].                             │
│    • Tap action: Opens Roadmap & Development Status Dialog.     │
├─────────────────────────────────────────────────────────────────┤
│ 2. HARDWARE UNAVAILABLE (Capability Gate)                       │
│    • Software exists, but host camera sensor lacks hardware.    │
│    • Status: Muted container with lock glyph.                   │
│    • Tap action: Opens "Why is this unavailable?" Sheet.        │
├─────────────────────────────────────────────────────────────────┤
│ 3. TEMPORARILY DEGRADED (Runtime Budget Gate)                   │
│    • Hardware & software exist, but thermal/battery throttled.  │
│    • Status: Amber warning pill [ ⚠️ THERMAL THROTTLE ].         │
│    • Tap action: Opens Thermal Recovery Diagnostic Sheet.       │
└─────────────────────────────────────────────────────────────────┘
```

### 6.1 The "Why is this Unavailable?" Diagnostic Sheet Pattern
When a photographer taps an inactive or disabled mode (such as `Slow Motion` on a sensor that lacks high-speed 120fps buffers, or `Macro` on a fixed-focus lens), the application presents an informative, respectful diagnostic sheet:

```
┌─────────────────────────────────────────────────────────────┐
│ ───            HARDWARE CAPABILITY DIAGNOSTIC           ─── │
│                                                             │
│  MODE: SLOW MOTION (HIGH SPEED 120/240 FPS)                 │
│                                                             │
│  Status: Hardware Unavailable on Active Sensor              │
│                                                             │
│  Technical Cause:                                           │
│  The rear sensor (Camera ID 0) reports Camera2 capability   │
│  REQUEST_AVAILABLE_CAPABILITIES_CONSTRAINED_HIGH_SPEED_     │
│  VIDEO = FALSE.                                             │
│                                                             │
│  The hardware ISP cannot sustain 120 frames per second      │
│  without dropped frames and hardware thermal shutdown.      │
│                                                             │
│  Recommended Alternatives:                                  │
│  • Use standard Video Mode (1080p at 30 fps)                │
│  • Check external camera or secondary optical sensor        │
│                                                             │
│  [ View Full Camera2 Hardware Capabilities ]    [ Dismiss ] │
└─────────────────────────────────────────────────────────────┘
```

This diagnostic transparency builds profound user trust. The user never wonders whether the application is broken or buggy—they are given verifiable, engineering-grade truth.
