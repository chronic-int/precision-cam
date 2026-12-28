# Precision Cam — P1.8 Camera Layout & Responsive Specification

**Document Status:** Approved Technical Blueprint — Implementation Ready (Agent B — Antigravity)  
**Version:** 1.8 — 2026-10-20  
**Target Milestone:** P1.8 Premium Camera Experience  
**Author:** Antigravity (Senior Product & UX Design Architect)  
**Technical Lead:** Codex (`p1/codex-camera-runtime`)  
**Repository:** `chronic-int/precision-cam`  
**Working Branch:** `p1/antigravity-camera-ux`  

---

## 1. Spatial Geometry & Viewfinder Framing Contract

### 1.1 The Optical Framing Dilemma: FIT_CENTER vs. FILL_CENTER
A critical flaw in generic camera apps is the compromise between screen coverage and photographic truth:
- **Sensor Native Geometry:** High-resolution mobile camera sensors produce images in a native **4:3 aspect ratio** (e.g. 4032×3024 or 8192×6144).
- **Modern Display Geometry:** Modern Android handsets feature tall displays ranging from **19.5:9 to 21:9** (e.g. 1080×2400 or 1440×3120).

```
+---------------------------------------------------------------------------------+
|                       FIT_CENTER vs. FILL_CENTER PROJECTION                     |
|                                                                                 |
|   1. FIT_CENTER (True Optical Projection — WYSIWYG):                            |
|      +---------------------+                                                    |
|      | Top Letterbox (HUD) |                                                    |
|      |---------------------|                                                    |
|      |                     |  <-- 100% of sensor frame is visible.              |
|      |    4:3 SENSOR       |  <-- Zero pixels cropped off.                      |
|      |    VIEWFINDER       |  <-- Exact match with saved JPEG.                  |
|      |                     |                                                    |
|      |---------------------|                                                    |
|      | Bottom Deck (Deck)  |                                                    |
|      +---------------------+                                                    |
|                                                                                 |
|   2. FILL_CENTER (False Bleed Distortion):                                      |
|      + - - - - - - - - - - +  <-- 25% to 30% of sensor height is chopped off!   |
|      |  CROPPED OUT SENSOR |                                                    |
|      |=====================|                                                    |
|      |                     |                                                    |
|      |     FULL SCREEN     |  <-- User composes for full screen.                |
|      |     PREVIEW         |  <-- Saved JPEG has unexpected extra content       |
|      |                     |      or loses resolution if cropped.               |
|      |=====================|                                                    |
|      |  CROPPED OUT SENSOR |                                                    |
|      + - - - - - - - - - - +  <-- VIOLATES HARDWARE TRUTH!                      |
+---------------------------------------------------------------------------------+
```

### 1.2 The Precision Cam WYSIWYG Contract
Precision Cam enforces the **What You See Is What You Get (WYSIWYG)** optical contract:
1. **Default Mode: `FIT_CENTER`:**
   - The native 4:3 viewfinder fits edge-to-edge horizontally.
   - The vertical height of the 4:3 frame is given by:
     $$\text{Viewfinder Height} = \text{Screen Width} \times \frac{4}{3}$$
   - The remaining screen area at the top and bottom forms natural, uncompromised obsidian letterboxes housing the Top Instrument Bar and Primary Capture Deck.
   - **Zero wasted space:** The letterboxes are not dead space; they position controls away from the photographic subject, preventing fingers from obstructing framing.
2. **Alternative Framing Modes (16:9 and 1:1 Framing Guides):**
   - When the user selects 16:9 or 1:1 framing in Quick Settings, **the preview does not stretch or destructively crop**.
   - Instead, the 4:3 sensor stream remains visible with precision semi-transparent **obsidian crop masks (`CamGlassScrimHeavy`)** and crop tick marks overlaying the inactive sensor zones.
   - The captured JPEG is saved either as native 4:3 with standardized EXIF crop coordinates or cropped to the exact framing guide, preserving 100% composition predictability.

---

## 2. Master Viewport Wireframes

### 2.1 Standard & Tall Portrait Handset (19.5:9 / 20:9)

```text
+-------------------------------------------------------------------+  0.dp
|  09:41                                              [Battery/WiFi]|  System Status Inset
+-------------------------------------------------------------------+  StatusBar Height
|  [ ⚡ Auto ]              [ ⌄ ]                       [ +0.7 EV ] |  ZONE 1: TOP HUD (44.dp)
+-------------------------------------------------------------------+  StatusBar + 44.dp
| ┌───────────────────────────────────────────────────────────────┐ |
| │ 4:3 OPTICAL VIEWFINDER (Edge-to-Edge Width, FIT_CENTER)       │ |  ZONE 2: VIEWFINDER
| │                                                               │ |  Hairline Frame: 0.75.dp
| │                                                               │ |
| │                       ┌──────────────┐                        │ |
| │                       │    ( + )     │ ☀️ [+0.7]              │ |
| │                       └──────────────┘   │                    │ |
| │                     Tap AF/AE Reticle    ●                    │ |
| │                                          │                    │ |
| │                                       EV Scrub                │ |
| │                                                               │ |
| │                                                               │ |
| │                           [ 1× ]                              │ |  Zoom Pill (32.dp)
| └───────────────────────────────────────────────────────────────┘ |  Docked 16.dp above deck
+-------------------------------------------------------------------+
|                            P H O T O                              |  ZONE 3: MODE HORIZON (28.dp)
+-------------------------------------------------------------------+
|                                                                   |  ZONE 4: CAPTURE DECK (88.dp)
|       ┌───────────┐           ┌───────────┐       ┌───────────┐   |
|       │  [THUMB]  │           │   (( ))   │       │   [ ↻ ]   │   |
|       └───────────┘           └───────────┘       └───────────┘   |
|       Recent Media               Shutter           Lens Switch    |
|      (48.dp Squircle)        (76.dp Console)      (48.dp Circle)  |
|                                                                   |
+-------------------------------------------------------------------+
|  [System Gesture / Navigation Inset]                              |  NavBar Height
+-------------------------------------------------------------------+  Total Screen Height
```

### 2.2 Compact Portrait Handset (16:9 Display, e.g. Entry Tier / Legacy)
On compact 16:9 displays, the vertical space outside the 4:3 viewfinder is reduced. The layout automatically adapts by **floating** the Top Bar and Mode Horizon over the preview with discreet micro-glass scrims (`CamGlassPill`):

```text
+-------------------------------------------------------------------+
| [ ⚡ Auto ]                  [ ⌄ ]                    [ +0.7 EV ] |  Floats on CamGlassPill
+ - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - +
|                                                                   |
|                   4:3 OPTICAL VIEWFINDER                          |
|                                                                   |
|                           [ 1× ]                                  |
| - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - |
|                          P H O T O                                |  Floats on CamGlassPill
+-------------------------------------------------------------------+
|    [THUMB] (44.dp)        (( SHUTTER )) (70.dp)       [↻] (44.dp) |  Compact Deck (74.dp)
+-------------------------------------------------------------------+
```

### 2.3 Landscape Handset (Right-Handed Grip, 90° / 270° Rotation)
When rotated to landscape, the primary controls smoothly dock into an ergonomic **Right-Handed Camera Grip Rail**, mimicking dedicated rangefinder ergonomics:

```text
+-------------------------------------------------------------------------------+
| [Cutout] |                                                |       |  [ ↻ ]    |
| [⚡Auto]  |                                                |       | Lens Flip |
|          |                                                |       | (48.dp)   |
|          |                                                |       |           |
| [ ⌄ ]    |             4:3 OPTICAL VIEWFINDER             | P H O | ((######))|
|          |                  (FIT_CENTER)                  | T O   | ((######))|
|          |                                                |       |  SHUTTER  |
| [+0.7 EV]|                                                |       | (76.dp)   |
|          |                                                |       |           |
|          |                  [ 1× ]                        |       |  [THUMB]  |
|          |                                                |       | (48.dp)   |
+-------------------------------------------------------------------------------+
  Left HUD                    Center Stage                   Inner   Right Grip
  (44.dp)                                                    Rail    (96.dp)
```

- **Cutout Safe Zone:** The Left HUD offsets past camera punch-holes using `WindowInsets.displayCutout`.
- **Grip Rail:** Shutter, Gallery Thumbnail, and Lens Switch are comfortably aligned under the right thumb.
- **Rotation Physics:** Controls counter-rotate smoothly in-place (`150ms`, `FastOutSlowInEasing`) without restarting the camera activity or rebinding CameraX preview.

### 2.4 Tablet & Foldable Expanded Layouts (`sw >= 600.dp`)

#### A. Expanded Tablet (Two-Handed Split Rail, `sw >= 840.dp`)
```text
+-------------------------------------------------------------------------------+
| LEFT THUMB RAIL (76.dp)   |       CENTER VIEWFINDER STAGE       | RIGHT THUMB |
|                           |                                     | RAIL (96.dp)|
|  [ ⚡ Auto ]              |                                     |   [ ↻ ]     |
|  [ ⌄ Settings ]           |                                     |             |
|  [ ⏱ 3s ]                 |       4:3 SENSOR PROJECTION         |   P H O T O |
|                           |            (FIT_CENTER)             |             |
|  [ + EV ]                 |                                     | ((#######)) |
|  [ - EV ]                 |                                     | ((#######)) |
|                           |                                     |   SHUTTER   |
|  [ 1× ] [ 2× ]            |                                     |             |
|  (Optical Pills)          |                                     |   [THUMB]   |
+-------------------------------------------------------------------------------+
```

#### B. Foldable Tabletop Mode (`FoldingFeature.HALF_OPENED`, Horizontal Hinge)
```text
+-------------------------------------------------------------------+
|                                                                   |
|                 UPPER DISPLAY (Above Hinge):                      |
|                  100% UNOBSTRUCTED VIEWFINDER                     |
|                                                                   |
|==================== [ HINGE CREASE BUFFER: 16.dp ] ===============|
|                                                                   |
|                 LOWER DISPLAY (Below Hinge):                      |
|                  TACTILE INSTRUMENT CONSOLE                       |
|                                                                   |
|    [ ⚡ Auto ]               [ ⌄ Settings ]           [ +0.7 EV ] |
|                                                                   |
|                         (0.6×)   [ 1× ]   (3×)                    |
|                                P H O T O                          |
|                                                                   |
|       [THUMB]                (( SHUTTER ))                [ ↻ ]   |
+-------------------------------------------------------------------+
```

---

## 3. Component Dimensions & Spacing Tokens

| Component | Visual Geometry (`dp`) | Touch Target (`dp`) | Padding & Margins | Elevation & Stroke |
| :--- | :--- | :--- | :--- | :--- |
| **Top Instrument Bar** | `Height = 44.dp`, Full Width | Minimum `48.dp x 48.dp` per icon | Horizontal `16.dp`, Top `WindowInsets.statusBars` | Background: `CamObsidianVoid` or `CamGlassPill` |
| **Top Status Capsule** | Height `30.dp`, Dynamic Width | Width auto + `12.dp` pad | Centered or left/right slots | `1.dp` `CamHairlineActive`, `RoundedCornerShape(15.dp)` |
| **Viewfinder Frame** | `Width = fillMaxWidth()`, `Height = Width * 4/3` | Direct Touch Canvas | Margin: `0.dp` (Edge-to-Edge) | `0.75.dp` `CamHairlineSubtle`, Corner Ticks: `4.dp x 1.dp` |
| **Rangefinder Reticle** | `44.dp x 44.dp` | Direct Viewfinder Tap | Clamped `>= 24.dp` inside frame | Stroke: `1.5.dp` `CamHairlineFocus` + `1.dp` Shadow Keyline |
| **EV Micro-Scrubber** | Width `28.dp`, Height `72.dp` | `48.dp x 96.dp` Drag Zone | `12.dp` right of Reticle | Track: `1.5.dp` `CamHairlineActive`, Knob: `12.dp` Circle |
| **Optical Zoom Pill** | Height `32.dp`, Width `32.dp` (or `44.dp`) | `48.dp x 48.dp` component | Docked `16.dp` above Mode Horizon | Background: `CamGlassPill`, Border: `1.dp` `CamHairlineActive` |
| **Mode Horizon** | Height `28.dp`, Full Width | Non-interactive indicator | Vertical `4.dp` padding | Typographic tracking `+1.4.sp`, Active dot `4.dp` |
| **Primary Shutter** | Outer: `76.dp`, Inner: `60.dp` | `76.dp x 76.dp` Circle | Margins: `>= 20.dp` horizontal | Outer: `3.5.dp` stroke `CamInkPrimary`, Inner: Solid |
| **Gallery Slot** | `48.dp x 48.dp` Squircle | `56.dp x 56.dp` Component | Centered in left deck third | `1.dp` `CamHairlineSubtle`, `RoundedCornerShape(12.dp)` |
| **Camera Switch** | `48.dp x 48.dp` Circle | `56.dp x 56.dp` Component | Centered in right deck third | Background: `CamObsidianContainer`, `1.dp` `CamHairlineSubtle` |
| **Capture Deck Container** | Height `88.dp` + Nav Inset | Full Width | Bottom `WindowInsets.navigationBars` | Background: `CamObsidianVoid` |

---

## 4. Jetpack Compose Layout Tree Hierarchy

The Compose implementation must be structured cleanly into a single high-performance composable tree, minimizing recompositions and avoiding expensive sub-composition passes:

```kotlin
// Compose Hierarchy Blueprint
@Composable
fun ObsidianCameraScreen(
    state: CameraUiState,
    onEvent: (CameraUiEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CamObsidianVoid)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
    ) {
        // LAYER 1: Core Viewfinder & Touch Stage
        ViewfinderStage(
            previewView = state.previewView,
            aspectRatio = AspectRatio.RATIO_4_3,
            modifier = Modifier.align(Alignment.Center)
        )

        // LAYER 2: Contextual Viewfinder Overlays (Reticle & EV Scrub)
        if (state.focusState.isReticleVisible) {
            RangefinderReticle(
                position = state.focusState.normalizedTapPosition,
                isLocked = state.focusState.isAfAeLocked,
                evCompensationValue = state.activeEvBias,
                onEvScrub = { delta -> onEvent(CameraUiEvent.AdjustEv(delta)) },
                modifier = Modifier.fillMaxSize()
            )
        }

        // LAYER 3: Framing Grid & Crop Masks
        if (state.gridMode != GridMode.NONE) {
            FramingGridOverlay(
                gridMode = state.gridMode,
                isLevel = state.deviceOrientation.isLevel,
                modifier = Modifier.fillMaxSize()
            )
        }

        // LAYER 4: Top Instrument HUD
        TopInstrumentBar(
            flashState = state.flashState,
            evOffset = state.activeEvBias,
            unexportedCount = state.unexportedMediaCount,
            onToggleFlash = { onEvent(CameraUiEvent.CycleFlash) },
            onResetEv = { onEvent(CameraUiEvent.ResetEv) },
            onOpenQuickSettings = { onEvent(CameraUiEvent.ToggleQuickSettings) },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
        )

        // LAYER 5: Optical Zoom Controls
        OpticalZoomSelector(
            currentZoom = state.zoomRatio,
            supportedLenses = state.verifiedLensRoutes,
            onZoomSelected = { ratio -> onEvent(CameraUiEvent.SetZoom(ratio)) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 120.dp) // Sits comfortably above deck
        )

        // LAYER 6: Bottom Capture Deck & Mode Horizon
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(CamObsidianVoid)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            ModeHorizonBar(activeMode = CameraMode.PHOTO)
            CaptureDeck(
                lastThumbnail = state.latestThumbnailBitmap,
                isCapturing = state.isExposureInFlight,
                isSaving = state.isSaveInFlight,
                onShutterClick = { onEvent(CameraUiEvent.TriggerShutter) },
                onGalleryClick = { onEvent(CameraUiEvent.OpenGallery) },
                onSwitchCamera = { onEvent(CameraUiEvent.SwitchCamera) }
            )
        }

        // LAYER 7: Sliding Quick Settings Tray (When Active)
        AnimatedVisibility(
            visible = state.isQuickSettingsOpen,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            QuickSettingsTray(
                state = state,
                onDismiss = { onEvent(CameraUiEvent.CloseQuickSettings) },
                onAction = onEvent
            )
        }
    }
}
```

---

## 5. Responsive Breakpoints & Posture Transitions

| Device Class | Breakpoint Criteria | Top HUD Treatment | Viewfinder Allocation | Capture Deck Treatment |
| :--- | :--- | :--- | :--- | :--- |
| **Compact Handset** | `WindowHeightSizeClass.Compact` or 16:9 Aspect | `36.dp` Floating Micro-Pill | `FIT_CENTER` with minimal letterbox | Compact `72.dp` Deck; Shutter `68.dp` |
| **Standard Handset** | `WindowWidthSizeClass.Compact`, `WindowHeightSizeClass.Medium` | `44.dp` Solid Letterbox Bar | 4:3 `FIT_CENTER` perfectly centered | Standard `88.dp` Console Deck; Shutter `76.dp` |
| **Tall Handset (20:9+)** | `AspectRatio >= 2.0` | `48.dp` Solid Letterbox Bar | 4:3 `FIT_CENTER` with ample top/bottom margin | Spacious `96.dp` Console Deck; Shutter `76.dp` |
| **Landscape Handset** | `Orientation == LANDSCAPE` | Left Vertical Rail (`44.dp`) | Center 4:3 Stage | Right Grip Vertical Rail (`96.dp`) |
| **Foldable Tabletop** | `FoldingFeature.HALF_OPENED` (Horizontal) | Bottom Screen Top Row | Upper Half 100% Unobstructed | Lower Half Ergonomic Console Deck |
| **Expanded Tablet** | `WindowWidthSizeClass.Expanded` (`sw >= 840.dp`) | Left Rail (`76.dp`) | Center Floating 4:3 Stage | Right Rail (`96.dp`) Two-Handed Console |
