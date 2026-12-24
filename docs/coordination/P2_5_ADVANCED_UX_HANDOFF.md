# Precision Cam — P2.5 Advanced UX Implementation Handoff to Codex

**Document Version:** 2.5.0  
**Status:** AUTHORITATIVE ENGINEERING HANDOFF  
**Lead Design Authority:** Antigravity (Product Design & UX Architecture)  
**Engineering Authority:** Codex (Android Compose & Camera Runtime)  
**Working Branch:** `p1/antigravity-camera-ux`  
**Target Source Baseline:** Tested Camera Source `6ae8b646eb2433575690654b5382a8bd0d09519e` / Stability Reference `f2e40a73cfd6b67719420b5716a83e7b921fa142`  
**Governing Contracts:** `:core:contracts` (`AdvancedCameraCapabilities.kt`, `CameraState.kt`, `Controls.kt`, `VideoQualityPolicy.kt`)

---

## 1. Executive Implementation Strategy

This handoff provides direct, modular Jetpack Compose specifications to implement **Obsidian Optics 2.2** and integrate the corrections established in P2.5.

Codex owns all Kotlin source code, Camera2/CameraX session management, and runtime worker threading. Antigravity provides the authoritative component blueprints, layout rules, state machines, and accessibility semantics below.

```
       ┌─────────────────────────────────────────────────────────────┐
       │             CODEX IMPLEMENTATION WORKFLOW (P2.5)            │
       ├─────────────────────────────────────────────────────────────┤
       │ PHASE 1: UI LOGIC & COPYWRITING (Zero Runtime Dependencies) │
       │   • Task 1: Top Capsule Font Scaling & Idle Semantics       │
       │   • Task 2: Mode Card 5-State Engine (Vendor Separation)    │
       │   • Task 3: Quality Provenance Translation Dictionary       │
       │   • Task 4: Zoom Formatting & Optical Truthfulness          │
       │   • Task 5: Technical Panel Provenance Partition            │
       ├─────────────────────────────────────────────────────────────┤
       │ PHASE 2: RUNTIME-INTEGRATED DECK & RECOVERY ARCHITECTURE    │
       │   • Task 6: Decoupled Media & Private Recovery Deck         │
       │   • Task 7: Pro Photo Capability-Driven Parameter Binding   │
       └─────────────────────────────────────────────────────────────┘
```

---

## 2. Prioritized Engineering Backlog

| Priority | Task ID | Target Component | File Location | Complexity | Runtime Dependency |
|:---|:---|:---|:---|:---|:---|
| **P0** | **TASK-01** | Top Capsule Idle Semantics & Scaling | `ui/ObsidianChrome.kt` | Low | None (uses existing `CameraUiState`) |
| **P0** | **TASK-02** | Mode Card State Engine (Vendor Sep) | `ui/ObsidianChrome.kt` | Low | None (uses existing `ExtensionInventory`) |
| **P0** | **TASK-03** | Quality Provenance Translation | `ui/ObsidianChrome.kt` | Low | None (uses `QualitySelectionReason`) |
| **P0** | **TASK-04** | Zoom Formatting & Optical Truth | `ui/CameraScreen.kt` | Low | None (Semantics formatting) |
| **P0** | **TASK-05** | Technical Panel Provenance Split | `ui/CameraScreen.kt` | Low-Med | None (Structural partition in dialog) |
| **P1** | **TASK-06** | Decoupled Media & Recovery Deck | `ui/VideoControls.kt` | Med | Isolated async thumbnail worker |
| **P2** | **TASK-07** | Pro Photo Parameter Vernier Binding | `ui/CameraScreen.kt` | High | Camera2 manual request keys |

---

## 3. Detailed Component Specifications & Compose Blueprints

### Task 1: Top Instrument Capsule Idle Semantics & Scaling (Correction 3 & UX-02)

#### Affected File
`app/src/main/kotlin/com/precisioncam/app/ui/ObsidianChrome.kt` (Lines 37–58)

#### Current Defect & Requirement
1. In P2.4, the telemetry string at 200% font scale permitted `"REC · $q"` during idle video preview. **Correction 3** mandates that the token **`REC`** is strictly reserved for an active recording session (`RecordingState.RECORDING`). When idling, it must display `"VIDEO · $q"`.
2. Expand capsule width up to `420.dp` in portrait and `480.dp` in landscape, with an auto-expanding badge pill for `"P2.3 LAB"`.

#### Architectural Component Blueprint
```kotlin
// In ObsidianChrome.kt
@Composable internal fun TopInstrumentCapsule(
    model: CameraUiState, interactive: Boolean, flash: Boolean,
    toggleFlash: () -> Unit, settings: () -> Unit
) {
    // If active recording or starting/finalizing, delegate strictly to VideoRecordingHud
    if (model.camera.mode == CameraMode.VIDEO && model.camera.video.busy) {
        VideoRecordingHud(model)
        return
    }

    val fontScale = LocalDensity.current.fontScale
    val isLargeFont = fontScale >= 1.3f
    val active = model.camera.preview == PreviewLifecycle.ACTIVE

    // Correction 3: Zero "REC" tokens on idle preview
    val telemetry = when {
        !active -> model.camera.preview.name.replace('_', ' ')
        model.camera.mode == CameraMode.VIDEO -> {
            val q = model.recording.selectedQuality ?: "SDR"
            if (isLargeFont) "VIDEO · $q" else "VIDEO · $q SDR"
        }
        else -> model.photoDimensions?.let {
            val mp = it.pixels / 1_000_000.0
            if (isLargeFont) String.format(Locale.ROOT, "NATURAL · %.1f MP", mp)
            else String.format(Locale.ROOT, "NATURAL · JPEG · %.1f MP", mp)
        } ?: "NATURAL"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.Center
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .heightIn(min = CamMetrics.TouchTarget)
                .background(CamColors.Glass, RoundedCornerShape(CamMetrics.CapsuleRadius))
                .border(1.dp, CamColors.Hairline, RoundedCornerShape(CamMetrics.CapsuleRadius))
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Action / Experimental Build Badge
            if (flash) {
                CamIconButton(
                    stringResource(if (model.flashOn) R.string.flash_on else R.string.flash_off),
                    if (model.flashOn) CameraGlyph.FLASH else CameraGlyph.FLASH_OFF,
                    enabled = interactive,
                    color = if (model.flashOn) CamColors.Gold else CamColors.Ink,
                    action = toggleFlash
                )
            } else {
                Box(
                    modifier = Modifier
                        .wrapContentWidth()
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (BuildConfig.EXPERIMENTAL_BUILD) stringResource(R.string.lab_build_label) else "DEV",
                        color = CamColors.Amber,
                        style = CamTelemetry.copy(fontSize = if (isLargeFont) 11.sp else 10.sp),
                        maxLines = 1
                    )
                }
            }

            // Center Telemetry
            Column(
                modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = telemetry,
                    style = CamTelemetry.copy(fontSize = if (isLargeFont) 10.sp else 11.sp),
                    color = CamColors.Ink,
                    maxLines = 1,
                    modifier = Modifier.semantics {
                        contentDescription = if (active && model.camera.mode == CameraMode.PHOTO) "Bound JPEG $telemetry" else telemetry
                    }
                )
                if (flash && BuildConfig.EXPERIMENTAL_BUILD && !isLargeFont) {
                    Text(
                        stringResource(R.string.lab_build_label),
                        color = CamColors.Amber,
                        style = CamTelemetry.copy(fontSize = 8.sp),
                        maxLines = 1
                    )
                }
            }

            // Right Action: Quick Settings Chevron
            CamIconButton(
                stringResource(R.string.quick_settings),
                CameraGlyph.CHEVRON,
                enabled = !model.camera.video.busy && !model.captureInFlight,
                action = settings
            )
        }
    }
}
```

---

### Task 2: Mode Card State Engine with Vendor Separation (Correction 1 & UX-01)

#### Affected File
`app/src/main/kotlin/com/precisioncam/app/ui/ObsidianChrome.kt` (Lines 220–245)

#### Current Defect & Requirement
1. Replace misleading `"Session required"` with dynamic states.
2. In accordance with **Correction 1**, do not label the sensor as unsupported when an optional vendor extension is absent. Label it: `"Computational Pipeline Planned · Vendor Extension Absent"`.

#### Architectural Component Blueprint
```kotlin
private enum class ModeCardState {
    CURRENTLY_ACTIVE,
    READY_TO_SWITCH,
    TEMPORARILY_BLOCKED,
    COMPUTATIONAL_PLANNED,
    ROADMAP_SPECIFICATION
}

private fun resolveModeCardState(mode: CameraMode, model: CameraUiState, enabled: Boolean): ModeCardState {
    val isCurrentMode = model.camera.mode == mode && model.camera.preview == PreviewLifecycle.ACTIVE
    val isExecutable = mode in setOf(CameraMode.PHOTO, CameraMode.VIDEO)

    return when {
        isCurrentMode -> ModeCardState.CURRENTLY_ACTIVE
        isExecutable && enabled -> ModeCardState.READY_TO_SWITCH
        isExecutable && !enabled -> ModeCardState.TEMPORARILY_BLOCKED
        mode in setOf(CameraMode.PORTRAIT, CameraMode.NIGHT, CameraMode.DOCUMENT) -> {
            ModeCardState.COMPUTATIONAL_PLANNED
        }
        else -> ModeCardState.ROADMAP_SPECIFICATION
    }
}
```

Inside `ModeLibrarySheet`:
```kotlin
val cardState = resolveModeCardState(mode, model, enabled)
val isSelectable = cardState == ModeCardState.READY_TO_SWITCH || cardState == ModeCardState.CURRENTLY_ACTIVE

Card(
    onClick = {
        if (cardState == ModeCardState.READY_TO_SWITCH) { select(mode); dismiss() }
        else if (cardState == ModeCardState.CURRENTLY_ACTIVE) { dismiss() }
        else { explanation = mode }
    },
    shape = RoundedCornerShape(CamMetrics.CardRadius),
    colors = CardDefaults.cardColors(
        containerColor = if (isSelectable) CamColors.Surface else CamColors.DisabledSurface
    ),
    modifier = Modifier
        .weight(1f)
        .height(104.dp)
        .border(
            width = if (cardState == ModeCardState.CURRENTLY_ACTIVE) 1.5.dp else 1.dp,
            color = when (cardState) {
                ModeCardState.CURRENTLY_ACTIVE -> CamColors.Sage
                ModeCardState.READY_TO_SWITCH -> CamColors.Hairline
                else -> CamColors.Base
            },
            shape = RoundedCornerShape(CamMetrics.CardRadius)
        )
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = modeTitle(mode),
                style = MaterialTheme.typography.titleMedium,
                color = if (isSelectable) CamColors.Ink else CamColors.Secondary
            )
            if (cardState == ModeCardState.CURRENTLY_ACTIVE) {
                Box(Modifier.size(8.dp).background(CamColors.Sage, CircleShape))
            }
        }

        Text(
            text = when (cardState) {
                ModeCardState.CURRENTLY_ACTIVE -> "CURRENTLY ACTIVE"
                ModeCardState.READY_TO_SWITCH -> "READY · TAP TO SWITCH"
                ModeCardState.TEMPORARILY_BLOCKED -> "LOCKED DURING CAPTURE"
                ModeCardState.COMPUTATIONAL_PLANNED -> "COMPUTATIONAL PIPELINE"
                ModeCardState.ROADMAP_SPECIFICATION -> "PLANNED IN ROADMAP"
            },
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = when (cardState) {
                ModeCardState.CURRENTLY_ACTIVE -> CamColors.Sage
                ModeCardState.READY_TO_SWITCH -> CamColors.Ink
                ModeCardState.TEMPORARILY_BLOCKED -> CamColors.Amber
                else -> CamColors.Secondary
            }
        )
    }
}
```

---

### Task 3: Quality Selection Provenance Dictionary (Correction 5 & UX-03)

#### Affected File
`app/src/main/kotlin/com/precisioncam/app/ui/ObsidianChrome.kt` (Line 301)

#### Current Defect & Requirement
Map `QualitySelectionReason` without fabricating user selection provenance.

#### Architectural Translation Function
```kotlin
private fun formatQualityProvenance(reason: QualitySelectionReason?, hasUserSelectedInSession: Boolean): String {
    return when (reason) {
        QualitySelectionReason.BALANCED_CANDIDATE ->
            "Automatic Selection · Balanced for device memory and sensor headroom."
        QualitySelectionReason.RESOURCE_FALLBACK ->
            "Resource-Optimized Profile · Adjusted for thermal and memory headroom."
        QualitySelectionReason.EXPLICIT -> {
            if (hasUserSelectedInSession) "User Selected Quality · Active for this session."
            else "Retained Configuration · Restored from saved settings."
        }
        QualitySelectionReason.REQUEST_UNAVAILABLE ->
            "Quality Fallback Active · Requested profile is unsupported by this sensor."
        QualitySelectionReason.NO_SAFE_CANDIDATE ->
            "Recording Blocked · No advertised profile meets safety admission criteria."
        null -> "Discovering camera recording profile..."
    }
}
```

---

### Task 4: Zoom Formatting & Optical Truthfulness (Correction 2 & UX-04)

#### Affected File
`app/src/main/kotlin/com/precisioncam/app/ui/CameraScreen.kt` (Lines 131–146)

#### Current Defect & Requirement
Eliminate all `<= 1.05x` optical heuristics. Ground optical lens labels in verified multi-camera physical routes. On single-camera devices, honestly label any zoom above base as `"CROP"`. Format TalkBack semantics cleanly.

#### Architectural Component Blueprint
```kotlin
// Determine verified physical optical lens route vs digital crop
val hasVerifiedOpticalSwitch = model.capabilities?.logical == true &&
    (current?.let { model.capabilities?.controls?.physicalRoutes?.availableFor(it) }?.size ?: 0) > 1

val isBaseFocalLength = abs(model.zoom - 1.0f) < 0.05f
val opticalStatusDescription = when {
    hasVerifiedOpticalSwitch && isBaseFocalLength -> "standard wide optical lens"
    hasVerifiedOpticalSwitch && !isBaseFocalLength -> "telephoto optical lens"
    isBaseFocalLength -> "standard wide lens"
    else -> "digital sensor crop"
}

val spokenZoom = String.format(locale, "Zoom %.1f times, %s. Tap to adjust.", model.zoom, opticalStatusDescription)

if (zoom != null && zoom.maxRatio > zoom.minRatio) {
    TextButton(
        onClick = { zoomOpen = !zoomOpen; evOpen = false },
        enabled = controlInput,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clearAndSetSemantics {
                contentDescription = spokenZoom
                role = Role.Button
            }
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = String.format(locale, "%.1f×", model.zoom),
                style = CamTelemetry,
                color = CamColors.Gold
            )
            if (!isBaseFocalLength && !hasVerifiedOpticalSwitch) {
                Text(
                    text = "CROP",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold),
                    color = CamColors.Secondary
                )
            }
        }
    }
}
```

---

### Task 5: Technical Panel Provenance Partition (UX-06)

#### Affected File
`app/src/main/kotlin/com/precisioncam/app/ui/CameraScreen.kt` (Lines 205–240)

#### Architectural Component Blueprint
Split `TechnicalPanel` into two unambiguous sections:
1. **Section 1: Live Session Binding** (Active camera facing, mode, resolution ceiling, thermal state).
2. **Section 2: Last Capture Provenance (Historical Record)** with callout banner:
   `"Historical record from previous capture. Does not reflect current session parameters if camera or mode was switched."` and explicit origin: `CAPTURED WITH: FRONT CAMERA`.

---

### Task 6: Decoupled Media & Private Recovery Deck (Correction 7 & UX-05)

#### Affected File
`app/src/main/kotlin/com/precisioncam/app/ui/VideoControls.kt` (Lines 34–37)

#### Architectural Requirement
1. Decouple published media review from private unfinalized recovery.
2. The gallery slot displays the last successfully saved photo or video.
3. An independent persistent recovery badge appears whenever unfinalized recordings exist, allowing immediate recovery access even if a new video was published.
4. **Worker Protection:** Video thumbnail decoding must run on a background worker (`MediaWorkers.thumbnail`) and never block or contend with `VideoWorkers.storage`.

#### Architectural Component Blueprint
```kotlin
@Composable internal fun DecoupledMediaDeck(
    model: CameraUiState,
    reviewPublished: () -> Unit,
    openRetainedRecovery: () -> Unit
) {
    val phase = model.camera.video.phase
    val isFinalizing = phase == RecordingState.FINALIZING || model.recording.storageBusy
    val lastUri = model.recording.lastPublished ?: model.lastPublished
    val hasRetained = model.recording.retained.isNotEmpty() || model.retained.isNotEmpty()

    Row(verticalAlignment = Alignment.CenterVertically) {
        // Independent Published Thumbnail Slot (48x48)
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(CamColors.Surface)
                .border(1.dp, CamColors.Hairline, RoundedCornerShape(12.dp))
                .clickable(
                    enabled = !isFinalizing && !model.camera.video.busy && lastUri != null,
                    role = Role.Button,
                    onClick = reviewPublished
                )
                .clearAndSetSemantics {
                    contentDescription = when {
                        isFinalizing -> "Finalizing media, not yet saved to gallery. Please wait."
                        lastUri != null -> "Review last published media in gallery"
                        else -> "No media in gallery"
                    }
                    role = Role.Button
                    if (isFinalizing || lastUri == null) disabled()
                },
            contentAlignment = Alignment.Center
        ) {
            when {
                isFinalizing -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                        color = CamColors.Amber
                    )
                }
                lastUri != null -> {
                    // Render published media thumbnail with play badge overlay
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = CamColors.Ink,
                        modifier = Modifier.size(20.dp)
                    )
                }
                else -> {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = null,
                        tint = CamColors.Secondary.copy(alpha = 0.38f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Independent Private Recovery Badge (Appears whenever retained items exist)
        if (hasRetained) {
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .height(32.dp)
                    .wrapContentWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CamColors.Amber.copy(alpha = 0.2f))
                    .border(1.dp, CamColors.Amber, RoundedCornerShape(16.dp))
                    .clickable(
                        enabled = !model.recording.storageBusy,
                        role = Role.Button,
                        onClick = openRetainedRecovery
                    )
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "[!] RECOVER",
                    style = CamTypography.BadgeMicro,
                    color = CamColors.Amber
                )
            }
        }
    }
}
```

---

## 4. Performance, Concurrency & Worker Isolation

Codex's P2.4-A profiling (`f2e40a7`) established that the 3.5s physical finalize-to-storage delay included queue contention and provider commit latency. 

To prevent UI thread jank or storage worker starvation:
1. **Thumbnail Decoding Thread:** Thumbnail extraction for published videos must be dispatched to an isolated, low-priority single-thread executor (`MediaWorkers.thumbnail`), completely separate from `VideoWorkers.storage`.
2. **Zero Synchronous File IO:** No image or video file header may be inspected on the main Compose thread.
3. **Bounded Memory:** Bitmap thumbnails decoded for the gallery slot must be downsampled to maximum $96 \times 96$ pixels at `Bitmap.Config.ARGB_8888` (or `RGB_565`), consuming $\le 36\text{ KiB}$ of RAM.
