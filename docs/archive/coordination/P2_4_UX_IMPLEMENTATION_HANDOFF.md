# Precision Cam — P2.4 UX Implementation Handoff to Codex

**Document Version:** 2.4.0  
**Status:** AUTHORITATIVE ENGINEERING HANDOFF  
**Lead Design Authority:** Antigravity (Product Design & UX Architecture)  
**Engineering Authority:** Codex (Android Compose & Camera Runtime)  
**Working Branch:** `p1/antigravity-camera-ux`  
**Target Source Baseline:** Tested Camera Source `6ae8b646eb2433575690654b5382a8bd0d09519e` / Codex Doc HEAD `eecca3f8e69072e18dba2a84ec8096c0e142e1f5`  
**Design Reference HEAD:** `ffb64e6f1eae4d339e3c2b519fe83b0b2a24c8a1`

---

## 1. Executive Implementation Blueprint

This handoff provides direct, modular Jetpack Compose specifications to implement the **P2.4 Obsidian Optics Evolution** and remediate defects **UX-01 through UX-06**. 

Codex has full authority over Kotlin implementation and camera runtime code. Antigravity provides the authoritative component blueprints, state mappings, copywriting dictionaries, and layout constraints below to ensure immediate, zero-ambiguity integration.

```
       ┌─────────────────────────────────────────────────────────────┐
       │             CODEX IMPLEMENTATION WORKFLOW                   │
       ├─────────────────────────────────────────────────────────────┤
       │ PHASE 1: PURE UI & COPYWRITING (Zero Runtime Dependencies)  │
       │   • Task 1: Mode Card 5-State Engine (ObsidianChrome.kt)    │
       │   • Task 2: Top Capsule 200% Font Scaling (ObsidianChrome) │
       │   • Task 3: Quality Reason Human Copy (ObsidianChrome.kt)   │
       │   • Task 4: Zoom Semantics Formatting (CameraScreen.kt)     │
       │   • Task 5: Technical Panel Two-Section Split (CameraScreen)│
       ├─────────────────────────────────────────────────────────────┤
       │ PHASE 2: RUNTIME-INTEGRATED UI (Async Decoder Dependency)   │
       │   • Task 6: Video Gallery 6-State Preview (VideoControls.kt)│
       └─────────────────────────────────────────────────────────────┘
```

---

## 2. Prioritized Engineering Backlog

| Priority | Task ID | Target Component | File Location | Complexity | Runtime Dependency |
|:---|:---|:---|:---|:---|:---|
| **P0** | **TASK-01** | Mode Card 5-State Logic (UX-01) | `ui/ObsidianChrome.kt` | Low | None (uses existing `CameraUiState`) |
| **P0** | **TASK-02** | Top Capsule Font Scaling (UX-02) | `ui/ObsidianChrome.kt` | Low | None (Compose layout refinement) |
| **P0** | **TASK-03** | Video Quality Translation (UX-03) | `ui/ObsidianChrome.kt` | Low | None (String mapping dictionary) |
| **P0** | **TASK-04** | Zoom Semantics & Formatting (UX-04)| `ui/CameraScreen.kt` | Low | None (Semantics formatting) |
| **P1** | **TASK-05** | Technical Panel Provenance (UX-06) | `ui/CameraScreen.kt` | Low-Med | None (Structural partition in dialog) |
| **P1** | **TASK-06** | Video Thumbnail Preview (UX-05) | `ui/VideoControls.kt` | Med | `MediaMetadataRetriever` / async worker |

---

## 3. Detailed Component Specifications & Compose Blueprints

### Task 1: Mode Card 5-State Engine (Remediating UX-01)

#### Affected File
`app/src/main/kotlin/com/precisioncam/app/ui/ObsidianChrome.kt` (Codex camera runtime branch, Lines 220–245)

#### Current Problem
Lines 233–236 check `val active = mode in setOf(CameraMode.PHOTO, CameraMode.VIDEO)` and unconditionally print `if (active) "Session required" else "Planned · not active"`. Active running modes state that a session is required, which contradicts the live camera preview.

#### Proposed Behavior & State Mapping
Replace the binary boolean with an explicit state resolver function:

```kotlin
private enum class ModeCardState {
    CURRENTLY_ACTIVE,
    READY_TO_SWITCH,
    TEMPORARILY_BLOCKED,
    HARDWARE_UNSUPPORTED,
    PLANNED_ROADMAP
}

private fun resolveModeCardState(mode: CameraMode, model: CameraUiState, enabled: Boolean): ModeCardState {
    val isCurrentMode = model.camera.mode == mode && model.camera.preview == PreviewLifecycle.ACTIVE
    val isExecutable = mode in setOf(CameraMode.PHOTO, CameraMode.VIDEO)
    
    return when {
        isCurrentMode -> ModeCardState.CURRENTLY_ACTIVE
        isExecutable && enabled -> ModeCardState.READY_TO_SWITCH
        isExecutable && !enabled -> ModeCardState.TEMPORARILY_BLOCKED
        mode in setOf(CameraMode.PORTRAIT, CameraMode.NIGHT) -> {
            // Check if OEM extension query was executed and returned unsupported
            val extKind = if (mode == CameraMode.PORTRAIT) ExtensionKind.BOKEH else ExtensionKind.NIGHT
            val isUnsupported = model.extensions?.observations?.get(extKind)?.availability == ExtensionAvailability.UNSUPPORTED
            if (isUnsupported) ModeCardState.HARDWARE_UNSUPPORTED else ModeCardState.PLANNED_ROADMAP
        }
        else -> ModeCardState.PLANNED_ROADMAP
    }
}
```

#### Compose Rendering Blueprint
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
                ModeCardState.HARDWARE_UNSUPPORTED -> "SENSOR EXTENSION ABSENT"
                ModeCardState.PLANNED_ROADMAP -> "PLANNED IN ROADMAP"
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

### Task 2: Top Capsule Font Scaling (Remediating UX-02)

#### Affected File
`app/src/main/kotlin/com/precisioncam/app/ui/ObsidianChrome.kt` (Codex camera runtime branch, Lines 37–58)

#### Current Problem
Capsule is constrained to `widthIn(max = 360.dp)` with a rigid `Box(Modifier.size(48.dp))` for the experimental build badge. At 200% font scale, `"P2.3 LAB"` wraps awkwardly into two lines and collides with the outer capsule border.

#### Proposed Behavior
1. Expand max capsule width to `420.dp` in portrait (and `480.dp` in landscape).
2. Check `LocalDensity.current.fontScale`:
   - If `fontScale >= 1.3f`: allow capsule to expand height gracefully (`heightIn(min = 52.dp)`), wrap the badge in an auto-expanding pill (`Modifier.wrapContentWidth().padding(horizontal = 10.dp)`), and abbreviate the telemetry string.

#### Compose Rendering Blueprint
```kotlin
@Composable internal fun TopInstrumentCapsule(
    model: CameraUiState, interactive: Boolean, flash: Boolean,
    toggleFlash: () -> Unit, settings: () -> Unit
) {
    if (model.camera.mode == CameraMode.VIDEO && model.camera.video.busy) {
        VideoRecordingHud(model); return
    }
    
    val fontScale = LocalDensity.current.fontScale
    val isLargeFont = fontScale >= 1.3f
    val active = model.camera.preview == PreviewLifecycle.ACTIVE
    
    val telemetry = when {
        !active -> model.camera.preview.name.replace('_', ' ')
        model.camera.mode == CameraMode.VIDEO -> {
            val q = model.recording.selectedQuality ?: "SDR"
            if (isLargeFont) "REC · $q" else "VIDEO · $q"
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
            // Left Action / Build Badge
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
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp),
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

### Task 3: Video Quality Selection Translation (Remediating UX-03)

#### Affected File
`app/src/main/kotlin/com/precisioncam/app/ui/ObsidianChrome.kt` (Codex camera runtime branch, Line 301)

#### Current Problem
Line 301 prints `model.recording.qualityReason?.name?.replace('_', ' ')`, emitting raw enum token `"EXPLICIT"`.

#### Proposed Behavior
Provide a clean user-facing translation function:

```kotlin
private fun formatQualityReason(reason: QualitySelectionReason?): String = when (reason) {
    QualitySelectionReason.BALANCED_CANDIDATE -> "Automatic Selection · Balanced for device memory and sensor headroom."
    QualitySelectionReason.RESOURCE_FALLBACK -> "Resource-Optimized Profile · Adjusted for thermal and memory headroom."
    QualitySelectionReason.EXPLICIT -> "Configured Quality Preference · Retained preference verified for this sensor."
    QualitySelectionReason.REQUEST_UNAVAILABLE -> "Quality Fallback Active · Requested profile is unsupported by this sensor."
    QualitySelectionReason.NO_SAFE_CANDIDATE -> "Recording Blocked · No advertised profile meets safety admission criteria."
    null -> "Negotiating camera recording profile..."
}
```

#### Compose Rendering Blueprint
In `UnifiedSettingsSheet`:
```kotlin
Text(
    text = formatQualityReason(model.recording.qualityReason),
    style = MaterialTheme.typography.bodySmall,
    color = CamColors.Secondary,
    modifier = Modifier.padding(top = 4.dp)
)
Text(
    text = "Advertised SDR profiles require a successful session; frame rate and stabilization vary by sensor.",
    style = MaterialTheme.typography.bodySmall,
    color = CamColors.Secondary.copy(alpha = 0.7f),
    modifier = Modifier.padding(top = 2.dp)
)
```

---

### Task 4: Zoom Semantics & Formatting (Remediating UX-04)

#### Affected File
[`app/src/main/kotlin/com/precisioncam/app/ui/CameraScreen.kt`](../../../app/src/main/kotlin/com/precisioncam/app/ui/CameraScreen.kt) (Lines 131–146)

#### Current Problem
Line 132 sets `contentDescription = "Zoom ${model.zoom}"`, emitting long floats (`2.1000003814697265`) into TalkBack, with no optical lens distinction.

#### Proposed Behavior
Format visible text to one decimal place (`2.1×`), determine whether the active zoom ratio represents an optical lens or a digital crop, and emit clean spoken semantics.

#### Compose Rendering Blueprint
```kotlin
val isOptical = model.zoom <= 1.05f // On single-lens device, > 1.05x is digital crop
val opticalDescription = if (isOptical) "standard wide lens" else "digital sensor crop"
val spokenZoom = String.format(locale, "Zoom %.1f times, %s. Tap to adjust.", model.zoom, opticalDescription)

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
            if (!isOptical) {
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

### Task 5: Technical Panel Provenance Partition (Remediating UX-06)

#### Affected File
[`app/src/main/kotlin/com/precisioncam/app/ui/CameraScreen.kt`](../../../app/src/main/kotlin/com/precisioncam/app/ui/CameraScreen.kt) (Lines 205–240)

#### Current Problem
`model.measurements` (historical capture metrics) is rendered directly below live camera extensions without a clear visual boundary or camera origin label.

#### Proposed Behavior
Split the dialog into **Section 1: Live Session Binding** and **Section 2: Last Capture Provenance (Historical Record)**:

#### Compose Rendering Blueprint
```kotlin
@Composable private fun TechnicalPanel(model: CameraUiState, dismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.technical_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // SECTION 1: LIVE SESSION BINDING
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(CamColors.Sage, CircleShape))
                    Spacer(Modifier.width(8.dp))
                    Text("CURRENT LIVE SESSION BINDING", style = MaterialTheme.typography.titleSmall, color = CamColors.Sage)
                }
                
                model.camera.generation?.let { current ->
                    Text("Active Camera: " + stringResource(when (model.capabilities?.facing) {
                        com.precisioncam.core.device.Facing.FRONT -> R.string.front_camera
                        com.precisioncam.core.device.Facing.BACK -> R.string.rear_camera
                        else -> R.string.other_camera
                    }))
                    Text("Active Mode: ${model.camera.mode.name}")
                    model.capabilities?.controls?.focus?.availableFor(current)?.let {
                        Text("Focus: ${it.type}; minimum distance: ${it.minimumFocusDistanceDiopters ?: "unknown"} diopters (advertised limit).")
                    }
                }
                Text("Thermal State: ${model.thermal.name}")
                
                HorizontalDivider(color = CamColors.Hairline, modifier = Modifier.padding(vertical = 4.dp))
                
                // SECTION 2: LAST CAPTURE PROVENANCE (HISTORICAL)
                Text("LAST CAPTURE PROVENANCE (HISTORICAL)", style = MaterialTheme.typography.titleSmall, color = CamColors.Gold)
                
                Surface(
                    color = CamColors.Base,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, CamColors.Hairline),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                ) {
                    Text(
                        text = "Historical record from previous capture. Does not reflect current session parameters if camera or mode was switched.",
                        style = MaterialTheme.typography.bodySmall,
                        color = CamColors.Secondary,
                        modifier = Modifier.padding(8.dp)
                    )
                }
                
                val value = model.measurements
                if (value == null) {
                    Text("No capture recorded in this session yet.", color = CamColors.Secondary)
                } else {
                    Text(
                        remember(value) {
                            FeedbackReport.create(model, "", true, false).let {
                                org.json.JSONObject(it).getJSONObject("last_capture_measurements").toString(2)
                            }
                        },
                        style = CamTelemetry.copy(fontSize = 11.sp)
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.close_panel)) } }
    )
}
```

---

### Task 6: Video Gallery 6-State Preview (Remediating UX-05)

#### Affected File
`app/src/main/kotlin/com/precisioncam/app/ui/VideoControls.kt` (Codex camera runtime branch, Lines 34–37)

#### Current Problem
Video gallery renders a generic static icon (`CamIconButton("Review video", CameraGlyph.GALLERY, ...)`) rather than an actual video thumbnail. During video finalization, the button is simply disabled with no visual indication of background work.

#### Proposed Behavior
1. Check recording and storage state:
   - If `phase == RecordingState.FINALIZING || model.recording.storageBusy`: Display 48dp slot with spinning progress indicator (`CamColors.Amber`). Do not claim saved.
   - If `lastPublished != null`: Asynchronously load video thumbnail (via `ContentResolver.loadThumbnail` on API 29+ or `MediaMetadataRetriever` on older APIs) and render inside 48dp rounded square with a mini video play badge overlay.
   - If `retained.isNotEmpty()`: Display an amber recovery badge button.
   - Else: Display muted empty slot.

#### Runtime Dependency for Codex
Codex can add a lightweight async thumbnail loader in `VideoRepository` or `VideoFeatureController` (similar to `PhotoThumbnail` in `PhotoRepository`).

#### Compose Rendering Blueprint
```kotlin
@Composable internal fun VideoGalleryDeckButton(
    model: CameraUiState,
    review: () -> Unit,
    openRetained: () -> Unit
) {
    val phase = model.camera.video.phase
    val isFinalizing = phase == RecordingState.FINALIZING || model.recording.storageBusy
    val lastUri = model.recording.lastPublished
    val hasRetained = model.recording.retained.isNotEmpty()
    
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(CamColors.Surface)
            .border(1.dp, if (hasRetained) CamColors.Amber else CamColors.Hairline, RoundedCornerShape(12.dp))
            .clickable(
                enabled = !isFinalizing && !model.camera.video.busy && (lastUri != null || hasRetained),
                role = Role.Button,
                onClick = { if (lastUri != null) review() else openRetained() }
            )
            .clearAndSetSemantics {
                contentDescription = when {
                    isFinalizing -> "Finalizing video, not yet saved to gallery. Please wait."
                    lastUri != null -> "Review last recorded video in gallery"
                    hasRetained -> "Review private retained video (${model.recording.retained.size} items pending recovery)"
                    else -> "No recorded videos in gallery"
                }
                role = Role.Button
                if (isFinalizing || (lastUri == null && !hasRetained)) disabled()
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
            hasRetained && lastUri == null -> {
                // Retained Media Recovery Icon
                Text("REC", style = CamTypography.BadgeMicro, color = CamColors.Amber)
            }
            lastUri != null -> {
                // Async thumbnail rendering slot with mini play glyph overlay
                // (Codex hooks async bitmap; fallback renders video glyph)
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = CamColors.Ink,
                    modifier = Modifier.size(20.dp)
                )
            }
            else -> {
                // Empty state
                Icon(
                    imageVector = Icons.Default.PhotoLibrary,
                    contentDescription = null,
                    tint = CamColors.Secondary.copy(alpha = 0.38f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
```

---

## 4. Regression Risks & Acceptance Criteria

| Task | Primary Regression Risk | Verification Strategy | Acceptance Gate |
|:---|:---|:---|:---|
| **TASK-01** | Card click handler failure during active recording. | Verify mode switching is blocked when `!navigationEnabled(model)`. | **TRU-01, TRU-07** |
| **TASK-02** | Telemetry text truncation at standard 100% font scale. | Verify 100% and 200% scaling in both portrait and landscape. | **ACC-01, ACC-02** |
| **TASK-03** | Missing string resource mapping for future enum values. | Provide fallback `reason?.name?.replace('_', ' ')` if unknown. | **TRU-03** |
| **TASK-04** | Slider jumpiness due to TalkBack state updates. | Verify `stateDescription` does not cause extra recompositions. | **ACC-03, TRU-06** |
| **TASK-05** | Dialog scroll clipping on small screen devices. | Verify dialog height is capped (`heightIn(max = 480.dp)`) with `verticalScroll`. | **ERG-04, TRU-05** |
| **TASK-06** | UI thread jank from synchronous video frame decoding. | Ensure video thumbnail decoding runs strictly on background worker (`VideoWorkers.storage`). | **TRU-04** |
