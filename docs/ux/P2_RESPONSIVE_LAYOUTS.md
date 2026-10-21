# Precision Cam — Responsive Layouts, Orientations & Foldable Architecture

**Document Status:** Approved Architecture & Specification — Responsive Platform  
**Version:** 2.0 — 2026-10-21  
**Author:** Antigravity (Lead Product Designer & UX Architect)  
**Technical Alignment:** Codex (Android Camera Runtime Lead)  
**Target Milestone:** Precision Cam P2 Platform Architecture  
**Android Support:** Jetpack WindowManager, Adaptive Compose, FoldingFeature  

---

## 1. Executive Summary & Responsive Philosophy

Smartphones and tablets present an immense diversity of physical form factors, from compact single-hand phones to tall candy-bar screens (20:9), wide-aspect foldables, and desktop-class tablets.

A professional camera application must never treat landscape or large-screen modes as an afterthought. Obsidian Optics 2.0 establishes a responsive layout system governed by three rules:
1. **Sensor Framing Integrity:** The camera preview is never cropped or distorted to fill an arbitrary screen geometry. The sensor's native aspect ratio (4:3, 16:9, 1:1) is preserved with symmetrical letterboxing.
2. **True Ergonomic Grip Rails:** Controls automatically migrate to the natural thumb resting zones of the photographer's hands regardless of orientation.
3. **Hardware Posture Awareness:** Devices with folding hinges dynamically split the interface into an upper optical viewing plane and a lower tactile deck.

```mermaid
graph TD
    DeviceType{"Device Form Factor & Posture"}
    DeviceType -->|Portrait Mobile| Port["Portrait Ergonomic Deck<br/>(Lower Thumb Arc)"]
    DeviceType -->|Landscape Grip| Land["Landscape Right-Hand Rail<br/>(Camera Grip Metaphor)"]
    DeviceType -->|Foldable Half-Open| Flex["Tabletop Flex Mode<br/>(Top Viewfinder / Bottom Control Console)"]
    DeviceType -->|Tablet >600dp| Tab["Dual-Rail Split Console<br/>(Bimanual Left/Right Ergonomics)"]
```

---

## 2. Standard Portrait Mobile Layout (9:19.5 / 9:20)

The standard mobile portrait layout is optimized for swift, secure, one-handed shooting while walking or holding other objects.

```
┌─────────────────────────────────────────────────────────────┐
│ ─── 44dp Status Bar Padding ─────────────────────────────── │
│                                                             │
│             [ FLASH ]   [ TOP CAPSULE ]   [ SETTINGS ]      │
│                                                             │
├─────────────────────────────────────────────────────────────┤
│                                                             │
│                                                             │
│                 SACRED VIEWFINDER (4:3)                     │
│                 Symmetrical Letterboxing                    │
│                 Zero Persistent Buttons                     │
│                                                             │
│                                                             │
├─────────────────────────────────────────────────────────────┤
│                     LENS SELECTOR HUB                       │
│                     [ .6 ]  ( 1× )  [ 2 ]                   │
├─────────────────────────────────────────────────────────────┤
│                    PRIMARY MODE CAROUSEL                    │
│           PRO  ·  PORTRAIT  ·  [ PHOTO ]  ·  VIDEO  ·  NIGHT│
├─────────────────────────────────────────────────────────────┤
│                                                             │
│         [ Gallery ]         (( SHUTTER ))         [ Flip ]  │
│                                                             │
│ ─── 24dp Navigation Bar Safe Area ───────────────────────── │
└─────────────────────────────────────────────────────────────┘
```

### 2.1 Portrait Ergonomic Allocation
- **Top Zone (Height ~80dp):** Houses the Top Instrument Capsule and status indicators. Requires deliberate reach, preventing accidental triggers.
- **Center Stage (Height ~480dp):** Viewfinder centered with exact 4:3 aspect ratio (`FIT_CENTER`).
- **Lower Command Deck (Height ~220dp):** Clustered within the natural 68mm thumb-arc radius:
  - Lens Selector Hub (`16dp` above carousel).
  - Mode Carousel (`18dp` above shutter).
  - Shutter Trigger Deck (Shutter centered, Review portal left, Camera switch right).

---

## 3. Landscape Right-Hand Grip Layout

In landscape orientation, two-handed grip is standard. Precision Cam reconfigures the UI to mirror the ergonomics of a DSLR/mirrorless camera grip:

```
┌─────────────────────────────────────────────────────────────┬─────────────┐
│ [ TOP CAPSULE ]                                             │             │
│ [ NATURAL · 8.0MP ]                                         │  [ 0.6× ]   │
│                                                             │  ( 1.0× )   │
│                                                             │  [ 2.0× ]   │
│                                                             │  Lens Hub   │
│                  SACRED VIEWFINDER                          ├─────────────┤
│                 (Centrally Positioned)                      │             │
│                                                             │    (( 📷 )) │
│                                                             │   SHUTTER   │
│                                                             │             │
│                                                             ├─────────────┤
│                                                             │  [ MODE ]   │
│                                                             │  [ REVIEW ] │
└─────────────────────────────────────────────────────────────┴─────────────┘
```

### 3.1 Landscape Right-Hand Rail
- **Right Thumb Rail (Width 96dp):**
  - Shutter Button is vertically centered under the right thumb.
  - Lens Switcher is positioned just above the shutter for instant optical switching.
  - Mode Carousel collapses into a vertical thumb-selector or compact rotating mode dial.
  - Gallery Review portal sits below the shutter.
- **Top Bar (Rotated Telemetry):**
  - Telemetry icons (flash, battery, settings, capsule text) rotate 90° in place within `300ms` without rotating the viewfinder surface.
- **Physical Volume Key Mapping:**
  - `Volume Down` = Shutter Release (Half-press feel / single capture).
  - `Volume Up` = Burst Sequence or Video Start/Stop.

---

## 4. Foldable Tabletop Mode (Flex / Half-Opened Hinge)

When a foldable device (e.g. Galaxy Z Fold, Pixel Fold) is bent between 80° and 115° and placed on a flat surface:

```
┌─────────────────────────────────────────────────────────────┐
│                                                             │
│                   UPPER SCREEN (90° ANGLE)                  │
│                   Uncompromised Optical Viewfinder          │
│                   Zero Buttons / Full Clean Preview         │
│                   Live Histogram in Corner                  │
│                                                             │
├═════════════════════════════════════════════════════════════┤
│ ─── FOLDING HINGE BOUNDARY (FoldingFeature) ─────────────── │
├═════════════════════════════════════════════════════════════┤
│                                                             │
│                 LOWER SCREEN (FLAT ON TABLE)                │
│                 Complete Tactile Control Console            │
│                                                             │
│      [ ISO 100 ]   [ 1/250s ]   [ EV 0.0 ]   [ 5500K ]      │
│     ───────●─────────────────────────────────────────       │
│                  Horizontal Vernier Dial                    │
│                                                             │
│          PRO  ·  PORTRAIT  ·  [ PHOTO ]  ·  VIDEO           │
│                                                             │
│         [ Gallery ]         (( SHUTTER ))         [ Flip ]  │
└─────────────────────────────────────────────────────────────┘
```

### 4.1 Tabletop Architecture
- **Upper Panel (The Studio Monitor):** Displays the live camera preview with zero chrome. Because the lower half acts as a built-in tripod, the camera is physically stabilized.
- **Lower Panel (The Control Deck):** Displays full manual vernier dials, mode selector, exposure adjustments, and large shutter release. Ideal for low-light Night photography, long-exposure light trails, and self-timer group shots.

---

## 5. Tablet & Large-Screen Split-Rail Layout (600dp+ Sw)

On tablets (iPad, Galaxy Tab, Pixel Tablet), holding the device with two hands in the center is physically uncomfortable. Controls are split into two ergonomic thumb rails:

```
┌──────────────┬──────────────────────────────────────────────┬──────────────┐
│  LEFT RAIL   │                                              │  RIGHT RAIL  │
│  (Left Thumb)│                                              │ (Right Thumb)│
├──────────────┤                                              ├──────────────┤
│ [ Flash ]    │                                              │ [ 2.0× ]     │
│ [ Timer ]    │             CENTER VIEWFINDER                │ ( 1.0× )     │
│ [ Grid ]     │             True Optical Stage               │ [ 0.6× ]     │
│ [ Settings ] │                                              │ Lens Hub     │
│              │                                              ├──────────────┤
│ [ HISTOGRAM ]│                                              │   (( 📷 ))   │
│  ▇▅▃▂        │                                              │   SHUTTER    │
│              │                                              ├──────────────┤
│ [ Audio VU ] │                                              │ [ MODE ]     │
│  -12 dB ▇▇▇  │                                              │ [ GALLERY ]  │
└──────────────┴──────────────────────────────────────────────┴──────────────┘
```

### 5.1 Split Ergonomics
- **Left Thumb Rail:** Controls settings, telemetry, flash, timers, and diagnostic graphs (full-sized RGB histogram and audio VU meters).
- **Right Thumb Rail:** Controls lens selection, the primary shutter trigger, mode changes, and manual vernier parameter adjustments.

---

## 6. Dynamic Font & Display Scaling (Up to 200%)

Accessibility standards require that applications remain fully functional at **200% system font scaling**.

### 6.1 Collision Prevention Strategy
- **Mode Strip Adaptation:** If font scaling causes mode labels to exceed available horizontal width, the horizontal carousel automatically transitions into an accordion-style modal strip or a two-line wrapping layout with horizontal scroll containers.
- **Top Capsule Elasticity:** The top capsule expands its height from `40dp` to `52dp` to prevent text truncation, adjusting internal padding dynamically.
- **Touch Target Guarantees:** Expanding font sizes never decreases touch target hit-boxes below the mandatory `48dp × 48dp` threshold.
