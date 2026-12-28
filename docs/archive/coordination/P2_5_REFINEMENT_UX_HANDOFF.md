# Precision Cam — P2.5 Refinement UX Implementation Handoff to Codex

**Document Version:** 2.5.0  
**Status:** AUTHORITATIVE ENGINEERING HANDOFF  
**Lead Design Authority:** Antigravity (Product Design & UX Architecture)  
**Engineering Authority:** Codex (Android Compose & Camera Runtime)  
**Working Branch:** `p1/antigravity-camera-ux`  
**Target Source Baseline:** Tested Camera Source `6ae8b646eb2433575690654b5382a8bd0d09519e` / Stability Reference `44a1fb0933f19595557dd1b4b572f79c182cc361`  
**Governing Contracts:** `:core:contracts` (`CameraState.kt`, `AdvancedCameraCapabilities.kt`, `VideoQualityPolicy.kt`, `WorkloadBudget.kt`)

---

## 1. Executive Implementation Blueprint

This handoff provides direct, modular Jetpack Compose specifications to implement the **P2.5 UX Refinements** across Fluid Zoom, Dynamic Resolution, Computational Photography, and Viewfinder Ergonomics.

To ensure frictionless collaboration with Codex:
* Every proposed task is categorized by its exact engineering status:
  * **`Design Ready`**: Visual layout, state mapping, and ergonomics finalized.
  * **`Implementable with Current Runtime`**: Can be implemented immediately with existing `CameraUiState`, `CameraCoordinator`, and Compose primitives.
  * **`Requires New Runtime Contracts`**: Requires Codex to expose new controller methods, state flows, or hardware discovery hooks.
  * **`Experimental`**: Implemented only in isolated lab variants or test APKs.
  * **`Requires Physical Validation`**: Must be validated on physical device hardware.

```
       ┌─────────────────────────────────────────────────────────────┐
       │             CODEX IMPLEMENTATION WORKFLOW (P2.5)            │
       ├─────────────────────────────────────────────────────────────┤
       │ PHASE 1: CURRENT RUNTIME INTEGRATIONS (Zero New Contracts)  │
       │   • Task 1: Fluid Zoom Vernier & Pinch Scaling              │
       │   • Task 2: Viewfinder Focus Reticle with Integrated EV     │
       │   • Task 3: Dynamic Resolution Selection Sheet              │
       │   • Task 4: Reversible Capture Deck (Handedness Setting)    │
       ├─────────────────────────────────────────────────────────────┤
       │ PHASE 2: NEW CONTRACT & COMPUTATIONAL PIPELINES             │
       │   • Task 5: Multi-Stage Processing Status & Progress Deck   │
       │   • Task 6: Dual-Buffer Original vs. Enhanced Review        │
       │   • Task 7: Pro Photo Camera2 Manual Key Binding (Lab Path) │
       └─────────────────────────────────────────────────────────────┘
```

---

## 2. Prioritized Engineering Backlog

| Priority | Task ID | Target Component | File Location | Engineering Readiness Category |
|:---|:---|:---|:---|:---|
| **P0** | **TASK-01** | Fluid Zoom Vernier & Pinch Scaling | `ui/CameraScreen.kt` & `ui/CameraViewfinder.kt` | **Implementable with Current Runtime** |
| **P0** | **TASK-02** | Focus Reticle Integrated Vertical EV | `ui/CameraViewfinder.kt` | **Implementable with Current Runtime** |
| **P1** | **TASK-03** | Dynamic Resolution Selection Sheet | `ui/ObsidianChrome.kt` | **Implementable with Current Runtime** |
| **P1** | **TASK-04** | Reversible Capture Deck Setting | `ui/CameraScreen.kt` & `ui/ObsidianChrome.kt` | **Implementable with Current Runtime** |
| **P2** | **TASK-05** | Multi-Stage Processing Status Deck | `ui/CameraScreen.kt` & `ui/VideoGallery.kt` | **Requires New Runtime Contracts** |
| **P2** | **TASK-06** | Dual-Buffer Comparison Review View | `ui/CameraScreen.kt` (Media Review) | **Requires New Runtime Contracts** |
| **P3** | **TASK-07** | Pro Photo Manual Vernier Controls | `ui/CameraScreen.kt` | **Experimental (Camera2 Lab Foundation)** |

---

## 3. Detailed Component Specifications & Compose Blueprints

### Task 1: Fluid Zoom Vernier & Pinch Scaling (Mission A)

#### Engineering Category: `Implementable with Current Runtime`
#### Affected Files: `CameraViewfinder.kt`, `CameraScreen.kt`

#### Architectural Description
Replace the simple text button and basic slider with a multi-modal zoom system:
1. `CameraViewfinder` captures two-finger pinch gestures and updates `desiredZoom`.
2. The Zoom Hub exposes quick-step chips (`1.0× WIDE`, `2.0× CROP`).
3. Swiping the Hub expands the continuous **Horizontal Vernier Dial** with hairline tick marks, magnetic 1.0× detent, and rate-limited trailing-edge dispatch.

#### Compose Component Blueprint
```kotlin
@Composable internal fun FluidZoomVernier(
    model: CameraUiState,
    zoomBounds: ZoomBounds,
    onZoomChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val locale = LocalLocale.current.platformLocale
    val currentRatio = model.zoom
    val isMultiCamera = (model.capabilities?.controls?.physicalRoutes?.availableFor(model.camera.generation ?: return)?.size ?: 0) > 1
    
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Active Numeric Ratio Readout with Optical Truth Badge
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = String.format(locale, "%.1f×", currentRatio),
                style = CamTypography.Headline.copy(fontFamily = FontFamily.Monospace),
                color = CamColors.Gold
            )
            Spacer(Modifier.width(6.dp))
            Surface(
                color = if (isMultiCamera && abs(currentRatio - 1.0f) < 0.05f) CamColors.Sage.copy(alpha = 0.2f) else CamColors.Base,
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(1.dp, CamColors.Hairline)
            ) {
                Text(
                    text = when {
                        isMultiCamera && abs(currentRatio - 1.0f) < 0.05f -> "OPTICAL"
                        abs(currentRatio - 1.0f) < 0.05f -> "WIDE"
                        else -> "CROP"
                    },
                    style = CamTypography.BadgeMicro,
                    color = if (isMultiCamera && abs(currentRatio - 1.0f) < 0.05f) CamColors.Sage else CamColors.Secondary,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Precision Continuous Slider with Magnetic 1.0x Snap
        Slider(
            value = currentRatio.coerceIn(zoomBounds.minRatio.toFloat(), zoomBounds.maxRatio.toFloat()),
            onValueChange = { target ->
                // Magnetic detent within +/- 0.05x of 1.0x
                val adjusted = if (abs(target - 1.0f) < 0.05f) 1.0f else target
                onZoomChange(adjusted)
            },
            valueRange = zoomBounds.minRatio.toFloat()..zoomBounds.maxRatio.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = CamColors.Ink,
                activeTrackColor = CamColors.Gold,
                inactiveTrackColor = CamColors.Surface
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clearAndSetSemantics {
                    contentDescription = "Zoom level"
                    stateDescription = String.format(locale, "%.1f times", currentRatio)
                }
        )
    }
}
```

---

### Task 2: Viewfinder Integrated Focus Reticle & Vertical EV Vernier (Mission D)

#### Engineering Category: `Implementable with Current Runtime`
#### Affected File: `CameraViewfinder.kt`

#### Architectural Description
When the user taps to focus, render the 64×64 dp focus reticle at the touch coordinates $(x, y)$. Co-locate a sleek vertical exposure compensation slider immediately adjacent to the reticle on the right side. Dragging vertically updates EV smoothly without opening an overlay that covers the shutter deck.

#### Compose Component Blueprint
```kotlin
@Composable internal fun ViewfinderFocusReticle(
    reticlePos: Offset,
    evBounds: ExposureBounds?,
    currentEv: Int,
    onEvChange: (Int) -> Unit
) {
    Box(
        modifier = Modifier
            .offset { IntOffset(reticlePos.x.roundToInt() - 32, reticlePos.y.roundToInt() - 32) }
            .size(96.dp, 64.dp)
    ) {
        // Focus Brackets (64x64)
        Box(
            modifier = Modifier
                .size(64.dp)
                .border(1.5.dp, CamColors.Sage, RoundedCornerShape(4.dp))
        )

        // Integrated Vertical EV Vernier (Right of Reticle)
        if (evBounds != null && evBounds.maxIndex > evBounds.minIndex) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(24.dp)
                    .fillMaxHeight()
                    .padding(start = 8.dp)
            ) {
                // Vertical drag gesture handle
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Increase exposure",
                        tint = CamColors.Gold,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = if (currentEv > 0) "+$currentEv" else "$currentEv",
                        style = CamTypography.BadgeMicro,
                        color = CamColors.Gold
                    )
                    Icon(
                        imageVector = Icons.Default.Remove,
                        contentDescription = "Decrease exposure",
                        tint = CamColors.Gold,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
}
```

---

### Task 3: Dynamic Resolution Selection Sheet (Mission B)

#### Engineering Category: `Implementable with Current Runtime`
#### Affected File: `ObsidianChrome.kt` (in `UnifiedSettingsSheet`)

#### Architectural Description
Populate available resolution tiers dynamically from `model.resolutionInventory`. Provide transparent capture tradeoff cards disclosing shutter processing latency, file size estimates, and multi-frame constraints.

#### Compose Component Blueprint
```kotlin
@Composable internal fun ResolutionSelectionSection(
    inventory: JpegResolutionInventory?,
    currentDimensions: PhotoDimensions?,
    onSelectDimensions: (PhotoDimensions) -> Unit
) {
    if (inventory == null) return

    Text(
        text = "STILL RESOLUTION",
        style = CamTypography.TitleMedium,
        color = CamColors.Sage,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Standard Binned JPEG Tier (Recommended)
        ResolutionCard(
            title = "Standard Binned JPEG",
            dimensions = "${inventory.standard.width} × ${inventory.standard.height} (${String.format(Locale.ROOT, "%.1f", inventory.standard.pixels / 1_000_000.0)} MP)",
            description = "Instant shutter (ZSL enabled) · Full auto HDR · ~2.4 MB file size",
            selected = currentDimensions == inventory.standard,
            onClick = { onSelectDimensions(inventory.standard) }
        )

        // Native High-Resolution Tier (When advertised & qualified)
        inventory.maximum?.takeIf { it.pixels > inventory.standard.pixels }?.let { highRes ->
            ResolutionCard(
                title = "Native High Resolution (Unbinned)",
                dimensions = "${highRes.width} × ${highRes.height} (${String.format(Locale.ROOT, "%.1f", highRes.pixels / 1_000_000.0)} MP)",
                description = "Full sensor remosaic · ~1.5s capture delay · Multi-frame HDR disabled · ~18 MB",
                selected = currentDimensions == highRes,
                onClick = { onSelectDimensions(highRes) }
            )
        }

        // Stream Constraint Notice (Educational)
        Text(
            text = "Camera pipeline enforces a 12.9 MP exploration ceiling for third-party applications on this firmware.",
            style = CamTypography.BodySmall,
            color = CamColors.Secondary.copy(alpha = 0.7f),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
        )
    }
}
```

---

### Task 4: Reversible Capture Deck Setting (Mission D)

#### Engineering Category: `Implementable with Current Runtime`
#### Affected Files: `CameraScreen.kt`, `ObsidianChrome.kt`

#### Architectural Description
Allow left-handed photographers to swap the positions of the Gallery Thumbnail and the Camera Switcher in `UnifiedSettingsSheet`.

#### Component Anatomy
```kotlin
// In CameraScreen.kt capture deck row:
Row(
    modifier = Modifier.fillMaxWidth().height(112.dp).padding(horizontal = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
) {
    if (isLeftHanded) {
        CameraSwitchButton(...)
        ShutterButton(...)
        DecoupledMediaDeck(...)
    } else {
        DecoupledMediaDeck(...)
        ShutterButton(...)
        CameraSwitchButton(...)
    }
}
```

---

### Task 5: Multi-Stage Processing Status Deck (Mission C)

#### Engineering Category: `Requires New Runtime Contracts`
#### Runtime Dependency: Needs `CameraUiState.processingStage` flow from `PhotoWorkers`.

#### Architectural Description
Provides restrained, truthful user feedback during computational image processing. Shows indeterminate spinner on thumbnail slot, saves unprocessed original atomically before enhancement, and displays non-destructive fallback if processing fails.

---

### Task 6: Dual-Buffer Original vs. Enhanced Review View (Mission C)

#### Engineering Category: `Requires New Runtime Contracts`
#### Runtime Dependency: Needs `RetainedPhoto.originalUri` preserved alongside `enhancedUri`.

#### Architectural Description
When reviewing a computationally enhanced photo (e.g. portrait bokeh or perspective-rectified document), provides a vertical split slider allowing the user to scrub left/right to compare the natural original against the computational result, with options to `Keep Enhanced`, `Keep Both`, or `Revert to Original`.

---

## 4. Engineering Risks & Performance Boundaries

1. **Jank-Free Zoom Dispatch:** Ensure `setZoomRatio()` calls are debounced using `LaunchedEffect(desiredZoom)` to avoid overwhelming the Camera2 capture session request queue.
2. **Worker Concurrency Safety:** As established in P2.4-A, video and photo thumbnail extraction must run strictly on an isolated `MediaWorkers.thumbnail` worker with $\le 32\text{ MB}$ memory budget, completely isolated from `VideoWorkers.storage`.
3. **No Decorative Preview Post-Processing:** Never insert GPU shader passes or blur filters over the live viewfinder that reduce preview frame rate below 30 fps.
