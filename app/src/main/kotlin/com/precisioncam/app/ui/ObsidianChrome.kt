package com.precisioncam.app.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.precisioncam.app.BuildConfig
import com.precisioncam.app.R
import com.precisioncam.app.camera.CameraCoordinator
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.core.camera.*
import com.precisioncam.core.device.Feature
import com.precisioncam.core.video.RecordingState
import java.util.Locale
import kotlin.math.abs

internal fun navigationEnabled(model: CameraUiState) = !model.camera.photo.busy && !model.camera.video.busy &&
    !model.captureInFlight && !model.ioBusy && !model.recording.storageBusy && !model.controlsBusy &&
    model.camera.preview in setOf(PreviewLifecycle.ACTIVE, PreviewLifecycle.ERROR) && model.camera.foreground && model.camera.permissionGranted && !model.camera.thermalBlocked

@Composable internal fun TopInstrumentCapsule(model: CameraUiState, interactive: Boolean, flash: Boolean,
    toggleFlash: () -> Unit, settings: () -> Unit) {
    if (model.camera.mode == CameraMode.VIDEO && model.camera.video.busy) { VideoRecordingHud(model); return }
    val active = model.camera.preview == PreviewLifecycle.ACTIVE
    val telemetry = when {
        !active -> "${model.camera.preview.name.replace('_', ' ')}"
        model.camera.mode == CameraMode.VIDEO -> "VIDEO · ${model.recording.selectedQuality ?: "SDR"}"
        else -> model.photoDimensions?.let { String.format(Locale.ROOT, "NATURAL · JPEG · %.1f MP", it.pixels / 1_000_000.0) } ?: "NATURAL"
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.Center) {
        Row(Modifier.widthIn(max = 360.dp).heightIn(min = CamMetrics.TouchTarget)
            .background(CamColors.Glass, RoundedCornerShape(CamMetrics.CapsuleRadius))
            .border(1.dp, CamColors.Hairline, RoundedCornerShape(CamMetrics.CapsuleRadius)),
            verticalAlignment = Alignment.CenterVertically) {
            if (flash) CamIconButton(stringResource(if (model.flashOn) R.string.flash_on else R.string.flash_off),
                if (model.flashOn) CameraGlyph.FLASH else CameraGlyph.FLASH_OFF, enabled = interactive,
                color = if (model.flashOn) CamColors.Gold else CamColors.Ink, action = toggleFlash)
            else Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Text(if (BuildConfig.EXPERIMENTAL_BUILD) stringResource(R.string.lab_build_label) else "DEV", color = CamColors.Amber, style = CamTelemetry.copy(fontSize = 10.sp))
            }
            Column(Modifier.weight(1f, fill = false).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(telemetry, style = CamTelemetry.copy(fontSize = 11.sp), color = CamColors.Ink,
                    modifier = Modifier.semantics { contentDescription = if (active && model.camera.mode == CameraMode.PHOTO) "Bound JPEG $telemetry" else telemetry })
                if (flash && BuildConfig.EXPERIMENTAL_BUILD) Text(stringResource(R.string.lab_build_label), color = CamColors.Amber, style = CamTelemetry.copy(fontSize = 8.sp))
            }
            CamIconButton(stringResource(R.string.quick_settings), CameraGlyph.CHEVRON,
                enabled = !model.camera.video.busy && !model.captureInFlight, action = settings)
        }
    }
}

/** The pulse is a small layer invalidation; it never writes camera state or rebinds a surface. */
@Composable private fun RecordingDot(recording: Boolean) {
    if (recording) {
        val transition = rememberInfiniteTransition(label = "Recorder indicator")
        val pulse by transition.animateFloat(.4f, 1f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "Recording pulse")
        Box(Modifier.size(10.dp).graphicsLayer { alpha = pulse }.background(CamColors.RecordingRed, CircleShape))
    } else Box(Modifier.size(10.dp).background(CamColors.Amber, CircleShape))
}

@Composable private fun VideoRecordingHud(model: CameraUiState) {
    val phase = model.camera.video.phase
    val seconds = model.recording.elapsedNanos / 1_000_000_000
    val time = String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
    val title = when (phase) {
        RecordingState.STARTING -> "Preparing"
        RecordingState.FINALIZING -> "Finalizing"
        RecordingState.PAUSED -> "PAUSED $time"
        else -> "REC $time"
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.Center) {
        Row(Modifier.widthIn(max = 420.dp).heightIn(min = 48.dp)
            .background(CamColors.Glass, RoundedCornerShape(CamMetrics.CapsuleRadius))
            .border(1.dp, CamColors.Hairline, RoundedCornerShape(CamMetrics.CapsuleRadius))
            .padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RecordingDot(phase == RecordingState.RECORDING)
            Column(Modifier.weight(1f, fill = false)) {
                Text(title, style = CamTelemetry.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold), color = CamColors.Ink)
                Text("${model.recording.selectedQuality ?: "SDR"} · SDR", style = CamTelemetry.copy(fontSize = 10.sp), color = CamColors.Secondary)
            }
            Text(if (model.recording.audioRequested) "Audio requested" else "SILENT", style = MaterialTheme.typography.bodySmall,
                color = if (model.recording.audioRequested) CamColors.Sage else CamColors.Amber,
                modifier = Modifier.background(CamColors.Container, RoundedCornerShape(12.dp)).padding(horizontal = 8.dp, vertical = 6.dp))
            // Keep the disabled action discoverable without allowing a sheet to cover Stop.
            CamIconButton(stringResource(R.string.quick_settings), CameraGlyph.CHEVRON, enabled = false) {}
        }
    }
}

private val carouselModes: List<CameraMode?> = listOf(CameraMode.PHOTO, CameraMode.VIDEO, null)
internal fun modeTitle(mode: CameraMode) = when (mode) {
    CameraMode.PRO_PHOTO -> "Pro Photo"; CameraMode.PRO_VIDEO -> "Pro Video"; CameraMode.RAW_DNG -> "RAW / DNG"
    CameraMode.TIME_LAPSE -> "Time-lapse"; CameraMode.SLOW_MOTION -> "Slow Motion"; CameraMode.HIGH_RESOLUTION -> "High Resolution"
    else -> mode.name.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase() }
}

/** Three primary actions from the latest P2.2 handoff. Overflow rails snap; all 13 modes remain in the sheet. */
@Composable internal fun ModeCarousel(model: CameraUiState, select: (CameraMode) -> Unit, library: () -> Unit) {
    val enabled = navigationEnabled(model)
    val libraryEnabled = !model.camera.video.busy && !model.camera.photo.busy && !model.captureInFlight && !model.ioBusy && !model.recording.storageBusy
    val state = rememberLazyListState()
    val view = LocalView.current
    val selectLatest by rememberUpdatedState(select)
    val libraryLatest by rememberUpdatedState(library)
    val current by rememberUpdatedState(model.camera.mode)
    val enabledLatest by rememberUpdatedState(enabled)
    val libraryEnabledLatest by rememberUpdatedState(libraryEnabled)
    var programmatic by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = if (LocalDensity.current.fontScale > 1.4f) 64.dp else 56.dp)
        .semantics {
            contentDescription = "Camera mode carousel"
            customActions = if (enabled) listOf(
                CustomAccessibilityAction("Switch to Photo") { select(CameraMode.PHOTO); true },
                CustomAccessibilityAction("Switch to Video") { select(CameraMode.VIDEO); true },
                CustomAccessibilityAction("Open camera modes") { library(); true },
            ) else if (libraryEnabled) listOf(CustomAccessibilityAction("Open camera modes") { library(); true }) else emptyList()
        }) {
        val minimum = if (LocalDensity.current.fontScale > 1.4f) 120.dp else 88.dp
        val fits = maxWidth >= minimum * 3 + 24.dp
        val itemWidth = if (fits) (maxWidth - 24.dp) / 3 else minimum
        LaunchedEffect(model.camera.mode, fits) {
            programmatic = true
            if (fits) state.scrollToItem(0) else state.animateScrollToItem(carouselModes.indexOf(model.camera.mode).takeIf { it >= 0 } ?: 0)
            programmatic = false
        }
        LaunchedEffect(state, fits) {
            var dragged = false
            snapshotFlow { state.isScrollInProgress }.collect { scrolling ->
                if (scrolling && !programmatic) dragged = true
                if (!scrolling && dragged && !fits) {
                    dragged = false
                    val layout = state.layoutInfo
                    val center = (layout.viewportStartOffset + layout.viewportEndOffset) / 2
                    val item = layout.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - center) } ?: return@collect
                    val mode = carouselModes[item.index]
                    if (mode != current && enabledLatest) {
                        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                        if (mode != null) selectLatest(mode) else if (libraryEnabledLatest) libraryLatest()
                    }
                }
            }
        }
        LazyRow(state = state, flingBehavior = rememberSnapFlingBehavior(state), userScrollEnabled = enabled && !fits,
            contentPadding = PaddingValues(horizontal = if (fits) 12.dp else ((maxWidth - itemWidth) / 2).coerceAtLeast(0.dp)),
            verticalAlignment = Alignment.CenterVertically) {
            items(carouselModes.size, key = { index -> "$index-$enabledLatest-$libraryEnabledLatest" }) { index ->
                val mode = carouselModes[index]
                val label = mode?.let(::modeTitle) ?: "Modes"
                val isSelected = mode == current
                Column(Modifier.width(itemWidth).heightIn(min = 48.dp).clickable(
                    enabled = if (mode != null) enabledLatest else libraryEnabledLatest, role = Role.Tab,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                        if (mode != null) select(mode) else library()
                    }).semantics {
                        selected = isSelected; contentDescription = label
                        if (!(if (mode != null) enabledLatest else libraryEnabledLatest)) disabled()
                    }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (mode == CameraMode.PHOTO) stringResource(R.string.photo_mode) else label.uppercase(Locale.ROOT),
                        fontSize = if (isSelected) 13.sp else 12.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) CamColors.Sage else CamColors.Secondary)
                    Spacer(Modifier.height(5.dp))
                    Box(Modifier.size(3.dp).background(if (isSelected) CamColors.Amber else CamColors.Base, CircleShape))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun TacticalSheet(title: String, dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CamColors.Elevated, dragHandle = null) {
        Column(Modifier.fillMaxWidth().heightIn(max = 620.dp).padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            // The fixed header must precede scrolled children in accessibility's
            // paint-order occlusion calculation, including a partially scrolled row.
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).background(CamColors.Elevated).zIndex(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                CamIconButton(stringResource(R.string.close_panel), CameraGlyph.CLOSE, action = dismiss)
            }
            HorizontalDivider(color = CamColors.Hairline)
            // Keep off-screen child semantics inside the body as well as its drawing.
            // Otherwise an upstream scrolled row can occlude the fixed Close action
            // in Android's accessibility bounds even while the header paints correctly.
            Column(Modifier.weight(1f, fill = false).clipToBounds().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }
}

@Composable internal fun ModeLibrarySheet(model: CameraUiState, select: (CameraMode) -> Unit, dismiss: () -> Unit) {
    var explanation by remember { mutableStateOf<CameraMode?>(null) }
    TacticalSheet("Camera modes", dismiss) {
        Text("Photo and Video are implemented. Planned modes do not capture. Availability is specific to this camera and session.", color = CamColors.Secondary)
        ModeCatalog.modes.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { descriptor ->
                    val active = descriptor.implementation == ModeImplementation.IMPLEMENTED
                    Column(Modifier.weight(1f).heightIn(min = 96.dp)
                        .background(CamColors.Container, RoundedCornerShape(CamMetrics.CardRadius))
                        .border(1.dp, CamColors.Hairline, RoundedCornerShape(CamMetrics.CardRadius))
                        .clickable(enabled = if (active) navigationEnabled(model) else true, role = Role.Button) {
                            if (active) { select(descriptor.identity); dismiss() } else explanation = descriptor.identity
                        }.semantics { if (!active) contentDescription = "About ${modeTitle(descriptor.identity)} — Planned" }
                        .padding(14.dp)) {
                        Text(modeTitle(descriptor.identity), fontWeight = FontWeight.SemiBold, color = if (active) CamColors.Ink else CamColors.Secondary)
                        Spacer(Modifier.height(6.dp))
                        Text(if (active) "Session required" else "Planned · not active", style = MaterialTheme.typography.bodySmall,
                            color = if (active) CamColors.Sage else CamColors.Secondary)
                        val kind = when (descriptor.identity) { CameraMode.PORTRAIT -> OemExtension.BOKEH; CameraMode.NIGHT -> OemExtension.NIGHT; else -> null }
                        if (kind != null) {
                            val availability = model.camera.generation?.let { model.extensions?.observation(kind, it)?.availability }
                            Text(when (availability) {
                                ExtensionAvailability.UNSUPPORTED -> "OEM route unavailable on this camera"
                                ExtensionAvailability.ADVERTISED_BIND_REQUIRED -> "OEM reports support · capture not qualified"
                                ExtensionAvailability.RUNTIME_UNAVAILABLE -> "OEM extension runtime unavailable"
                                ExtensionAvailability.QUERY_FAILED -> "Capability query failed"
                                else -> "Availability not yet observed"
                            }, style = MaterialTheme.typography.bodySmall, color = CamColors.Secondary)
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    explanation?.let { mode -> AlertDialog(onDismissRequest = { explanation = null }, title = { Text("${modeTitle(mode)} — Planned") },
        text = { Text("This mode has no active capture adapter in this build. Device capabilities and a qualified session are required before capture can be enabled. Photo and Video remain the executable routes. Release assignment is an owner decision.") },
        confirmButton = { TextButton(onClick = { explanation = null }) { Text("Back to catalog") } }) }
}

@Composable internal fun UnifiedSettingsSheet(model: CameraUiState, controller: CameraCoordinator,
    grid: Boolean, setGrid: (Boolean) -> Unit, openEv: (() -> Unit)?, requestAudio: () -> Unit,
    info: () -> Unit, feedback: () -> Unit, laboratory: () -> Unit, retained: () -> Unit, dismiss: () -> Unit) {
    val enabled = navigationEnabled(model) && model.camera.preview == PreviewLifecycle.ACTIVE
    val gridLabel = stringResource(R.string.grid_label)
    TacticalSheet(stringResource(R.string.quick_settings), dismiss) {
        Text(if (model.camera.mode == CameraMode.PHOTO) "PHOTO · Natural JPEG" else "VIDEO · SDR", color = CamColors.Sage, style = CamTelemetry)
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { setGrid(!grid) }.clearAndSetSemantics {
            contentDescription = gridLabel; role = Role.Switch; toggleableState = if (grid) ToggleableState.On else ToggleableState.Off
            onClick { setGrid(!grid); true }
        }, verticalAlignment = Alignment.CenterVertically) {
            Text(gridLabel, Modifier.weight(1f))
            Switch(grid, null)
        }
        if (model.camera.mode == CameraMode.PHOTO) {
            if (model.camera.generation?.let { model.capabilities?.supports(Feature.FLASH, it) } == true) {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Flash", Modifier.weight(1f)); Switch(model.flashOn, { controller.toggleFlash() }, enabled = enabled,
                        modifier = Modifier.semantics { contentDescription = "Photo flash" })
                }
            }
            Text("Camera-negotiated framing · FIT_CENTER", color = CamColors.Secondary)
            if (openEv != null) TextButton(onClick = { dismiss(); openEv() }, enabled = enabled) { Text(stringResource(R.string.ev_control)) }
        } else {
            Text("Recording quality", style = MaterialTheme.typography.titleMedium)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                model.recording.qualities.forEach { quality ->
                    FilterChip(quality == model.recording.selectedQuality, { controller.selectVideoQuality(quality); dismiss() },
                        enabled = enabled && quality in model.recording.eligibleQualities, label = { Text(quality) })
                }
            }
            Text("${model.recording.qualityReason?.name?.replace('_', ' ') ?: "Awaiting capabilities"}. Advertised profiles require a successful session; no FPS or stabilization guarantee.", style = MaterialTheme.typography.bodySmall, color = CamColors.Secondary)
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Microphone", Modifier.weight(1f))
                Switch(model.recording.audioRequested, { if (it) requestAudio() else controller.setVideoAudio(false) }, enabled = enabled,
                    modifier = Modifier.semantics { contentDescription = "Record audio" })
            }
            Text("Off by default. Permission does not start recording. Unknown/moderate thermal information limits clips to 60 seconds.", color = CamColors.Secondary, style = MaterialTheme.typography.bodySmall)
        }
        HorizontalDivider(color = CamColors.Hairline)
        if (model.retained.isNotEmpty() || model.recording.retained.isNotEmpty()) TextButton(onClick = { dismiss(); retained() }) {
            Text(if (model.camera.mode == CameraMode.PHOTO && model.retained.isNotEmpty()) pluralStringResource(R.plurals.unexported_count, model.retained.size, model.retained.size) else "Private media recovery")
        }
        TextButton(onClick = { dismiss(); info() }) { Text(stringResource(R.string.technical_info)) }
        TextButton(onClick = { dismiss(); feedback() }) { Text(stringResource(R.string.feedback_title)) }
        if (BuildConfig.EXPERIMENTAL_BUILD) TextButton(onClick = { dismiss(); laboratory() }) { Text(stringResource(R.string.lab_settings)) }
    }
}
