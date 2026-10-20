# Precision Cam — P1.12 Premium Visual Polish & Experimental UX Handoff

**Document Status:** Approved P1.12 Design Handoff (Agent B — Antigravity)  
**Date:** 2026-10-20 (Prepared for physical test session ~17:00 Africa/Maputo)  
**Repository:** `chronic-int/precision-cam`  
**Integrated Baseline:** `integration/p0` at `f816d8bd8882da40a003a1a387883fffa99fbf71`  
**Target Module:** `app/src/main/kotlin/com/precisioncam/app/ui/`  
**Owner:** Antigravity (Product Design & QA Lead)  
**Technical Lead:** Codex  

---

## 1. Executive Summary & Design Mission

With the integration of Codex's robust runtime foundation (`fc29cf2`) and Antigravity's aligned architectural specifications (`c27e175`) into `integration/p0` (`f816d8b`), Precision Cam possesses a crash-resilient, strictly truthful camera engine.

The owner's mandate for today's physical test sprint is clear: **achieve iPhone-class tactile refinement and visual elegance without disrupting camera runtime stability or introducing expensive GPU shaders.**

This specification provides:
1. **Five concrete, Compose-ready visual improvements** that can be implemented in minutes without touching CameraX or capture pipeline code.
2. **Strict UX contracts for internal-only experimental features** (High-Resolution investigation and the CPU neural laboratory), preventing premature marketing claims while enabling safe diagnostics.

---

## 2. Five High-Value, Compose-Ready UI Polish Improvements

The following five improvements have been designed to require **zero architectural changes** to `CameraCoordinator.kt` or `CameraUiState.kt`. They operate purely within `CameraScreen.kt`, `CameraControls.kt`, and `CameraViewfinder.kt`.

```
+--------------------------------------------------------------------------------------------------+
| FIVE CONCRETE COMPOSE POLISH IMPROVEMENTS                                                        |
+--------------------------------------------------------------------------------------------------+
| Improvement                | Target File        | Visual Impact                      | Runtime Risk|
+----------------------------+--------------------+------------------------------------+-------------+
| 1. Obsidian Top Capsule    | CameraScreen.kt    | Unifies loose header icons into    | ZERO        |
|                            |                    | a calm, high-end optical capsule   | (Compose)   |
| 2. Subdued Mode Label      | CameraControls.kt  | Eliminates loud green text; calm   | ZERO        |
|                            |                    | typography frees visual focus      | (Compose)   |
| 3. Thumbnail Publication   | CameraControls.kt  | Fluid 140ms scale-in on save;      | ZERO        |
|    Transition              |                    | eliminates jarring bitmap pop      | (Compose)   |
| 4. Precision Vernier EV    | CameraViewfinder.kt| Refines scrubber into optical scale| ZERO        |
|    Scrubber                |                    | with verified rational steps       | (Compose)   |
| 5. Separated Notification  | CameraScreen.kt    | Moves transient chips to top;      | ZERO        |
|    Deck                    |                    | clears bottom HUD overcrowding     | (Compose)   |
+--------------------------------------------------------------------------------------------------+
```

---

### Improvement 1: Unified Top Telemetry Capsule ("The Obsidian Capsule")
**File:** `app/src/main/kotlin/com/precisioncam/app/ui/CameraScreen.kt`

- **Current Friction:** The top 48.dp bar renders loose text buttons and scattered icons (`Flash`, `Chevron`, `Archive`, `EV readout`). It feels like a standard Android utility toolbar rather than an integrated optical instrument.
- **Polish Solution:** Group the telemetry and secondary controls into a centered, rounded glass capsule (`CamColors.Glass`) flanked by symmetrical 48.dp icon buttons:
  - Left: `Flash` icon button (48.dp target).
  - Center: Rounded pill `[ NATURAL · JPEG · 12.2 MP ]` using `CamTelemetry` typography. Tapping it opens the Technical/Settings sheet.
  - Right: Symmetrical group housing the `Archive [!]` indicator (only when retained media exists) and the `Quick Settings [v]` chevron.

**Compose-Ready Implementation Snippet:**
```kotlin
// In CameraScreen.kt (replace current top Row):
Row(
    modifier = Modifier
        .fillMaxWidth()
        .height(48.dp)
        .padding(horizontal = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
) {
    // Left: Flash Action
    if (flash) {
        CamIconButton(
            label = stringResource(if (model.flashOn) R.string.flash_on else R.string.flash_off),
            glyph = if (model.flashOn) CameraGlyph.FLASH else CameraGlyph.FLASH_OFF,
            color = if (model.flashOn) CamColors.Gold else CamColors.Ink,
            enabled = interactive,
            action = { haptic(); controller.toggleFlash() }
        )
    } else {
        Spacer(Modifier.size(48.dp))
    }

    // Center: Integrated Obsidian Telemetry Capsule
    val resLabel = model.photoDimensions?.let { String.format(locale, "%.1f MP", (it.width * it.height) / 1_000_000.0) } ?: "12.9 MP"
    Box(
        modifier = Modifier
            .height(34.dp)
            .background(CamColors.Glass, RoundedCornerShape(17.dp))
            .border(0.75.dp, CamColors.Hairline, RoundedCornerShape(17.dp))
            .clickable(role = Role.Button, onClick = { trayOpen = !trayOpen; zoomOpen = false; evOpen = false })
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "NATURAL · JPEG · $resLabel",
            style = CamTelemetry.copy(fontSize = 11.sp, color = CamColors.Secondary, letterSpacing = 0.5.sp),
            maxLines = 1
        )
    }

    // Right: Symmetrical Actions
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (model.retained.isNotEmpty()) {
            val label = pluralStringResource(R.plurals.unexported_count, model.retained.size, model.retained.size)
            CamIconButton(label, CameraGlyph.ARCHIVE, color = CamColors.Amber) { retainedOpen = true }
        }
        CamIconButton(stringResource(R.string.quick_settings), CameraGlyph.CHEVRON) {
            trayOpen = !trayOpen; zoomOpen = false; evOpen = false
        }
    }
}
```

---

### Improvement 2: Subdued Mode Label & Capture Deck Ergonomics
**File:** `app/src/main/kotlin/com/precisioncam/app/ui/CameraControls.kt`

- **Current Friction:** The large bold green text `"PHOTO"` sits prominently above the shutter button, consuming vertical screen real estate and introducing unnecessary visual noise when the app operates in baseline photo mode.
- **Polish Solution:** Transform `"PHOTO"` into a refined, quiet typographic label (`11.sp`, `CamColors.Secondary`, `letterSpacing = 2.sp`). Center the 3-piece capture console (`48.dp` Gallery squircle, `76.dp` Shutter, `48.dp` Flip) within a dedicated `104.dp` lower letterbox deck.

**Compose-Ready Implementation Snippet:**
```kotlin
// In CameraControls.kt (CaptureDeck portrait branch):
Column(
    modifier = Modifier
        .fillMaxWidth()
        .background(CamColors.Base)
        .padding(bottom = 16.dp),
    horizontalAlignment = Alignment.CenterHorizontally
) {
    Text(
        text = stringResource(R.string.photo_mode).uppercase(),
        color = CamColors.Secondary.copy(alpha = 0.7f),
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 2.sp,
        modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(80.dp)
            .padding(horizontal = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        gallery()
        Shutter(interactive, busy, shutter)
        swap()
    }
}
```

---

### Improvement 3: Gallery Thumbnail Publication Choreography
**File:** `app/src/main/kotlin/com/precisioncam/app/ui/CameraControls.kt`

- **Current Friction:** When a JPEG is published, the newly decoded bitmap replaces the gallery icon abruptly with a hard jump cut.
- **Polish Solution:** Introduce a lightweight, zero-overhead scale-in transition (`0.92f` -> `1.0f` over `140ms` using `FastOutSlowInEasing`). When saving is active, render an elegant `1.5.dp` circular progress track in `CamColors.Sage` over the squircle border.

**Compose-Ready Implementation Snippet:**
```kotlin
// In CameraControls.kt (gallery lambda):
val thumbnailScale by animateFloatAsState(
    targetValue = if (thumbnail != null) 1f else 0.92f,
    animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
    label = "Thumbnail Publication Scale"
)

Box(
    modifier = Modifier
        .size(48.dp)
        .scale(thumbnailScale)
        .clip(RoundedCornerShape(12.dp))
        .background(CamColors.Container)
        .border(1.dp, if (saving) CamColors.Sage else CamColors.Hairline, RoundedCornerShape(12.dp))
        .clickable(enabled = hasMedia, role = Role.Button, onClick = review)
        .semantics { contentDescription = galleryLabel; if (!hasMedia) disabled() },
    contentAlignment = Alignment.Center
) {
    if (thumbnail != null) {
        Image(thumbnail.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    } else {
        CamIcon(CameraGlyph.GALLERY, color = CamColors.Secondary)
    }
    if (saving) {
        CircularProgressIndicator(
            modifier = Modifier.size(44.dp),
            color = CamColors.Sage,
            strokeWidth = 2.dp
        )
    }
    if (retained) {
        Text("!", color = CamColors.Amber, modifier = Modifier.align(Alignment.TopEnd).background(CamColors.Base, CircleShape).padding(horizontal = 4.dp), fontWeight = FontWeight.Bold)
    }
}
```

---

### Improvement 4: Precision Vernier EV Scrubber & Rangefinder Reticle
**File:** `app/src/main/kotlin/com/precisioncam/app/ui/CameraViewfinder.kt`

- **Current Friction:** The contextual vertical EV slider renders as a wide card that occludes the subject and uses a plain vertical line without ticks.
- **Polish Solution:** Refine the contextual scrubber into a compact vernier optical scale (`40.dp` width, `100.dp` height) with subtle hairline tick marks indicating verified EV steps, centered next to the Rangefinder Reticle. Keep Codex's contact-pause logic intact.

**Compose-Ready Implementation Snippet:**
```kotlin
// In CameraViewfinder.kt (EV contextual scrubber box):
Column(
    modifier = Modifier
        .offset(x, y)
        .width(44.dp)
        .height(104.dp)
        .background(CamColors.Glass, RoundedCornerShape(18.dp))
        .border(0.75.dp, CamColors.Hairline, RoundedCornerShape(18.dp))
        .progressSemantics(evDraft.toFloat(), ev.minIndex.toFloat()..ev.maxIndex.toFloat())
        .semantics {
            contentDescription = exposureLabel
            setProgress { value ->
                evDraft = value.roundToInt().coerceIn(ev.minIndex, ev.maxIndex)
                tapSequence++
                evRequest(evDraft)
                true
            }
        }
        .pointerInput(ev) {
            detectVerticalDragGestures { change, _ ->
                change.consume()
                val fraction = (change.position.y / size.height).coerceIn(0f, 1f)
                evDraft = (ev.maxIndex - fraction * (ev.maxIndex - ev.minIndex)).roundToInt().coerceIn(ev.minIndex, ev.maxIndex)
                tapSequence++
                evRequest(evDraft)
            }
        },
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.SpaceEvenly
) {
    CamIcon(CameraGlyph.SUN, Modifier.size(16.dp), color = CamColors.Gold)
    Text(
        text = String.format(locale, "%+.1f", ev.evAt(evDraft)),
        color = CamColors.Gold,
        fontSize = 11.sp,
        style = CamTelemetry
    )
    Canvas(Modifier.width(16.dp).height(44.dp)) {
        drawLine(CamColors.Hairline, Offset(center.x, 0f), Offset(center.x, size.height), 1.5.dp.toPx())
        val fraction = if (ev.maxIndex == ev.minIndex) 0.5f else (ev.maxIndex - evDraft).toFloat() / (ev.maxIndex - ev.minIndex)
        drawCircle(CamColors.Gold, 3.5.dp.toPx(), Offset(center.x, size.height * fraction))
    }
}
```

---

### Improvement 5: Separated Notification Deck (Clearing Bottom Overcrowding)
**File:** `app/src/main/kotlin/com/precisioncam/app/ui/CameraScreen.kt`

- **Current Friction:** Non-urgent notices (`"Focused"`, `"Ready"`) and urgent banners stack on top of the zoom pill and slider in the bottom center, crowding the composition stage.
- **Polish Solution:**
  1. **Top Transient Chips:** Non-urgent notices appear as an unobtrusive pill docked directly under the top telemetry capsule (`Alignment.TopCenter`), auto-dismissing cleanly.
  2. **Bottom Urgent Banner:** Critical capture errors (`CaptureOutcome.Failed`, storage full) remain anchored safely above the capture deck (`Alignment.BottomCenter`) with high-contrast amber styling.

---

## 3. Experimental Feature UX Contracts

Precision Cam strictly separates **production camera truth** from **laboratory engineering experiments**:

```
+--------------------------------------------------------------------------------------------------+
| PRODUCTION CAMERA UI vs. EXPERIMENTAL DIAGNOSTICS                                                |
+--------------------------------------------------------------------------------------------------+
| Feature Area           | Public Viewfinder Presentation     | Technical / About Sheet Disclosure |
+------------------------+------------------------------------+------------------------------------+
| 1. Standard JPEG       | [ NATURAL · JPEG · 12.2 MP ]       | Preferred 4:3 size <= 12.9 MP      |
|    (P1 Baseline)       | Verified active mode badge         | ceiling (JpegCapturePolicy)        |
+------------------------+------------------------------------+------------------------------------+
| 2. High-Resolution     | PROHIBITED from public HUD         | Discloses advertised capability    |
|    Investigation       | (No clickable 50MP/200MP buttons)  | lists in JpegResolutionInventory;  |
|    (ADR HR-01)         |                                    | marked "UNVERIFIED / NOT ADMITTED" |
+------------------------+------------------------------------+------------------------------------+
| 3. CPU Neural Lab      | PROHIBITED from public HUD         | Discloses SingleFrameGovernor      |
|    (P1.11 Spike)       | (No "AI" or "Adaptive" badges)     | benchmarks (identity / blur spike);|
|                        |                                    | marked "CPU Spike: No Enhancement" |
+------------------------+------------------------------------+------------------------------------+
| 4. Thermal / Memory    | Subtle warning toast when cooling; | Full disclosure of GovernorFallback|
|    Fallbacks           | capture blocked if CRITICAL        | and FallbackReason sets            |
+--------------------------------------------------------------------------------------------------+
```

### 3.1 Strict Rules for Experimental Disclosures
1. **The CPU Neural Laboratory (P1.11):**
   - The executed CPU spike (`experiments/neural/`) proved runtime viability of identity and Gaussian blur operators (~8.6 ms execution).
   - **Contract Rule:** These control models **do not enhance image quality**. In fact, Gaussian blur reduces texture. The UI must **never** claim neural enhancement, AI de-noising, or super-resolution based on these control spikes.
2. **High-Resolution Mode Gating (ADR HR-01):**
   - Advertised sensor pixel counts (48 MP, 50 MP, 108 MP, 200 MP) must **never** appear in the active HUD until a verified remosaiced Camera2 stream is admitted on hardware with measured memory budgets.
3. **Graceful Fallback Truth:**
   - If an experimental pipeline fails or is cancelled, `SingleFrameGovernor` emits a typed `GovernorFallback` (e.g. `RUNTIME_INCOMPATIBLE`, `THERMAL_THROTTLED`, `MEMORY`). The UI immediately reverts to Natural baseline JPEG without freezing the camera stream.
