package com.precisioncam.app.ui

import android.view.HapticFeedbackConstants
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
import java.util.Locale
import kotlin.math.abs

internal fun navigationEnabled(model: CameraUiState) = !model.camera.photo.busy && !model.camera.video.busy &&
    !model.captureInFlight && !model.ioBusy && !model.recording.storageBusy && !model.controlsBusy &&
    model.camera.preview in setOf(PreviewLifecycle.ACTIVE, PreviewLifecycle.ERROR) && model.camera.foreground && model.camera.permissionGranted && !model.camera.thermalBlocked

@Composable internal fun TopInstrumentCapsule(model: CameraUiState, interactive: Boolean, flash: Boolean,
    toggleFlash: () -> Unit, settings: () -> Unit) {
    val active = model.camera.preview == PreviewLifecycle.ACTIVE
    val telemetry = when {
        !active -> "${model.camera.preview.name.replace('_', ' ')}"
        model.camera.mode == CameraMode.VIDEO -> "VIDEO · ${model.recording.selectedQuality ?: "SDR"}"
        else -> model.photoDimensions?.let { String.format(Locale.ROOT, "NATURAL · %.1f MP", it.pixels / 1_000_000.0) } ?: "NATURAL"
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

private val carouselModes = listOf(CameraMode.PRO_PHOTO, CameraMode.PORTRAIT, CameraMode.PHOTO, CameraMode.VIDEO, CameraMode.NIGHT, null)
internal fun modeTitle(mode: CameraMode) = when (mode) {
    CameraMode.PRO_PHOTO -> "Pro Photo"; CameraMode.PRO_VIDEO -> "Pro Video"; CameraMode.RAW_DNG -> "RAW / DNG"
    CameraMode.TIME_LAPSE -> "Time-lapse"; CameraMode.SLOW_MOTION -> "Slow Motion"; CameraMode.HIGH_RESOLUTION -> "High Resolution"
    else -> mode.name.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase() }
}

/** Scrollable/snap primary navigation; planned entries open the library and never dispatch capture. */
@Composable internal fun ModeCarousel(model: CameraUiState, select: (CameraMode) -> Unit, library: () -> Unit) {
    val enabled = navigationEnabled(model)
    val libraryEnabled = !model.camera.video.busy && !model.camera.photo.busy && !model.captureInFlight && !model.ioBusy && !model.recording.storageBusy
    val state = rememberLazyListState(initialFirstVisibleItemIndex = 2)
    val view = LocalView.current
    val selectLatest by rememberUpdatedState(select)
    val libraryLatest by rememberUpdatedState(library)
    val current by rememberUpdatedState(model.camera.mode)
    val enabledLatest by rememberUpdatedState(enabled)
    val libraryEnabledLatest by rememberUpdatedState(libraryEnabled)
    var programmatic by remember { mutableStateOf(false) }
    LaunchedEffect(model.camera.mode) {
        programmatic = true
        state.animateScrollToItem(carouselModes.indexOf(model.camera.mode).takeIf { it >= 0 } ?: 2)
        programmatic = false
    }
    LaunchedEffect(state) {
        var dragged = false
        snapshotFlow { state.isScrollInProgress }.collect { scrolling ->
            if (scrolling && !programmatic) dragged = true
            if (!scrolling && dragged) {
                dragged = false
                val layout = state.layoutInfo
                val center = (layout.viewportStartOffset + layout.viewportEndOffset) / 2
                val item = layout.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - center) } ?: return@collect
                val mode = carouselModes[item.index]
                if (mode != current && enabledLatest) {
                    view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    if (mode in setOf(CameraMode.PHOTO, CameraMode.VIDEO)) selectLatest(requireNotNull(mode))
                    else if (libraryEnabledLatest) libraryLatest()
                }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = if (LocalDensity.current.fontScale > 1.4f) 64.dp else 56.dp)
        .semantics {
            contentDescription = "Camera mode carousel"
            customActions = if (enabled) listOf(
                CustomAccessibilityAction("Switch to Photo") { select(CameraMode.PHOTO); true },
                CustomAccessibilityAction("Switch to Video") { select(CameraMode.VIDEO); true },
                CustomAccessibilityAction("Open camera modes") { library(); true },
            ) else if (libraryEnabled) listOf(CustomAccessibilityAction("Open camera modes") { library(); true }) else emptyList()
        }) {
        val itemWidth = if (LocalDensity.current.fontScale > 1.4f) 132.dp else 96.dp
        LazyRow(state = state, flingBehavior = rememberSnapFlingBehavior(state), userScrollEnabled = enabled,
            contentPadding = PaddingValues(horizontal = ((maxWidth - itemWidth) / 2).coerceAtLeast(0.dp)),
            verticalAlignment = Alignment.CenterVertically) {
            items(carouselModes.size, key = { index -> "$index-$enabledLatest-$libraryEnabledLatest" }) { index ->
                val mode = carouselModes[index]
                val implemented = mode in setOf(CameraMode.PHOTO, CameraMode.VIDEO)
                val label = mode?.let(::modeTitle) ?: "Modes"
                val isSelected = mode == current
                Column(Modifier.width(itemWidth).heightIn(min = 48.dp).clickable(
                    enabled = if (implemented) enabledLatest else libraryEnabledLatest, role = Role.Tab,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                        if (implemented) select(requireNotNull(mode)) else library()
                    }).semantics {
                        selected = isSelected
                        contentDescription = if (mode == null || implemented) label else "$label — Planned"
                        if (!(if (implemented) enabledLatest else libraryEnabledLatest)) disabled()
                    }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (mode == null) "MORE" else if (mode == CameraMode.PRO_PHOTO) "PRO" else if (mode == CameraMode.PHOTO) stringResource(R.string.photo_mode) else label.uppercase(Locale.ROOT),
                        fontSize = 11.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) CamColors.Sage else if (implemented || mode == null) CamColors.Secondary else CamColors.Muted)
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
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                CamIconButton(stringResource(R.string.close_panel), CameraGlyph.CLOSE, action = dismiss)
            }
            HorizontalDivider(color = CamColors.Hairline)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }
}

@Composable internal fun ModeLibrarySheet(model: CameraUiState, select: (CameraMode) -> Unit, dismiss: () -> Unit) {
    TacticalSheet("Camera modes", dismiss) {
        Text("Photo and Video are implemented. Planned modes do not capture. Availability is specific to this camera and session.", color = CamColors.Secondary)
        ModeCatalog.modes.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { descriptor ->
                    val active = descriptor.implementation == ModeImplementation.IMPLEMENTED
                    Column(Modifier.weight(1f).heightIn(min = 96.dp)
                        .background(CamColors.Container, RoundedCornerShape(CamMetrics.CardRadius))
                        .border(1.dp, CamColors.Hairline, RoundedCornerShape(CamMetrics.CardRadius))
                        .then(if (active) Modifier.clickable(enabled = navigationEnabled(model), role = Role.Button) { select(descriptor.identity); dismiss() } else Modifier)
                        .padding(14.dp)) {
                        Text(modeTitle(descriptor.identity), fontWeight = FontWeight.SemiBold, color = if (active) CamColors.Ink else CamColors.Secondary)
                        Spacer(Modifier.height(6.dp))
                        Text(if (active) "Session required" else "Planned · not active", style = MaterialTheme.typography.bodySmall,
                            color = if (active) CamColors.Sage else CamColors.Muted)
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
