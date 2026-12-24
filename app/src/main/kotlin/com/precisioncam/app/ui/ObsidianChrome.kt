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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import com.precisioncam.core.device.Facing
import com.precisioncam.core.device.Feature
import com.precisioncam.core.processing.PhotoProfile
import com.precisioncam.core.video.RecordingState
import java.util.Locale
import kotlin.math.abs

internal fun navigationEnabled(model: CameraUiState) = !model.camera.photo.busy && !model.camera.video.busy &&
    model.countdown == null && !model.captureInFlight && !model.ioBusy && !model.recording.storageBusy && !model.controlsBusy &&
    model.camera.preview in setOf(PreviewLifecycle.ACTIVE, PreviewLifecycle.ERROR) && model.camera.foreground && model.camera.permissionGranted && !model.camera.thermalBlocked

private fun flashDescription(value: FlashSetting) = when (value) {
    FlashSetting.OFF -> R.string.flash_off; FlashSetting.AUTO -> R.string.flash_auto; FlashSetting.ON -> R.string.flash_on
}

@Composable internal fun TopInstrumentCapsule(model: CameraUiState, interactive: Boolean, flash: Boolean,
    toggleFlash: () -> Unit, cycleResolution: () -> Unit, settings: () -> Unit) {
    if (model.camera.mode == CameraMode.VIDEO && model.camera.video.busy && model.camera.preview != PreviewLifecycle.ERROR) { VideoRecordingHud(model); return }
    val active = model.camera.preview == PreviewLifecycle.ACTIVE
    val telemetry = when {
        model.sensor != null -> "${model.sensor.megapixels} MP"
        model.camera.preview == PreviewLifecycle.ERROR -> stringResource(R.string.session_error)
        model.camera.preview == PreviewLifecycle.AWAITING_PERMISSION -> stringResource(R.string.session_permission)
        model.camera.preview in setOf(PreviewLifecycle.BINDING, PreviewLifecycle.DISCOVERING) -> stringResource(R.string.session_connecting)
        !active -> stringResource(R.string.session_not_ready)
        model.camera.mode == CameraMode.VIDEO -> "VIDEO · ${model.recording.selectedQuality ?: "SDR"}"
        else -> ""
    }
    val lab = stringResource(R.string.lab_build_label)
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).heightIn(min = CamMetrics.TouchTarget), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp)) {
            if (flash) CamIconButton(stringResource(flashDescription(model.flash)),
                when (model.flash) { FlashSetting.OFF -> CameraGlyph.FLASH_OFF; FlashSetting.AUTO -> CameraGlyph.FLASH_AUTO; FlashSetting.ON -> CameraGlyph.FLASH },
                enabled = interactive, color = if (model.flash == FlashSetting.OFF) CamColors.Ink else CamColors.Gold, action = toggleFlash)
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            if (active && model.camera.mode == CameraMode.PHOTO) ResolutionChip(model, interactive, cycleResolution)
            else Text(telemetry, color = CamColors.Secondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            // The laboratory build stays recognisable without competing with the picture.
            if (BuildConfig.EXPERIMENTAL_BUILD) Box(Modifier.padding(start = 8.dp).size(6.dp).background(CamColors.Amber, CircleShape).semantics { contentDescription = lab })
        }
        CamIconButton(stringResource(R.string.quick_settings), CameraGlyph.CHEVRON,
            enabled = !model.camera.video.busy && !model.captureInFlight && model.countdown == null, action = settings)
    }
}

@Composable private fun ResolutionChip(model: CameraUiState, enabled: Boolean, cycle: () -> Unit) {
    val megapixels = model.activeResolution?.megapixels ?: model.photoDimensions?.let { Math.round(it.pixels / 1_000_000.0).toInt() } ?: return
    val choice = model.resolutionOptions.isNotEmpty()
    val label = stringResource(R.string.resolution_state, megapixels)
    val change = stringResource(R.string.resolution_change)
    val high = model.activeResolution != null
    Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled && choice, onClickLabel = change, role = Role.Button, onClick = cycle)
        .semantics { contentDescription = label }.padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
        Text("$megapixels MP", Modifier.border(1.2.dp, if (high) CamColors.Gold else if (choice) CamColors.Ink else CamColors.Muted, RoundedCornerShape(8.dp)).padding(horizontal = 9.dp, vertical = 3.dp),
            color = if (high) CamColors.Gold else CamColors.Ink, fontSize = badgeText(13, 1.6f), fontWeight = FontWeight.SemiBold)
    }
}

internal val photoProfiles = listOf(PhotoProfile.NATURAL to R.string.profile_natural, PhotoProfile.PRECISION_ADAPTIVE to R.string.profile_adaptive, PhotoProfile.MAXIMUM_QUALITY to R.string.profile_maximum)
/** How much processing the next photo gets. [compact] is one button that steps through the choices. */
@Composable internal fun ProfileSelector(profile: PhotoProfile, enabled: Boolean, compact: Boolean, select: (PhotoProfile) -> Unit) {
    val title = stringResource(R.string.profile_label)
    if (compact) {
        val index = photoProfiles.indexOfFirst { it.first == profile }.coerceAtLeast(0); val name = stringResource(photoProfiles[index].second)
        Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button) { select(photoProfiles[(index + 1) % photoProfiles.size].first) }
            .semantics { contentDescription = title; stateDescription = name }, contentAlignment = Alignment.Center) {
            Text(name, Modifier.background(CamColors.Elevated, CircleShape).padding(horizontal = 12.dp, vertical = 7.dp), color = CamColors.Gold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    } else Row(Modifier.padding(horizontal = 12.dp).semantics { contentDescription = title }.drawBehind {
        val inset = 7.dp.toPx(); drawRoundRect(CamColors.Elevated, Offset(0f, inset), Size(size.width, size.height - 2 * inset), CornerRadius(size.height))
    }, verticalAlignment = Alignment.CenterVertically) {
        for ((value, name) in photoProfiles) {
            val active = value == profile
            Box(Modifier.weight(1f, fill = false).heightIn(min = 48.dp).selectable(active, enabled = enabled, role = Role.RadioButton) { select(value) }, contentAlignment = Alignment.Center) {
                Text(stringResource(name), Modifier.background(if (active) CamColors.Muted else CamColors.Elevated, CircleShape).padding(horizontal = 14.dp, vertical = 6.dp),
                    color = if (active) CamColors.Ink else CamColors.Secondary, fontSize = 13.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
            }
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
    val libraryEnabled = model.countdown == null && !model.camera.video.busy && !model.camera.photo.busy && !model.captureInFlight && !model.ioBusy && !model.recording.storageBusy
    val state = rememberLazyListState()
    val view = LocalView.current
    val selectLatest by rememberUpdatedState(select)
    val libraryLatest by rememberUpdatedState(library)
    val current by rememberUpdatedState(model.camera.mode)
    val enabledLatest by rememberUpdatedState(enabled)
    val libraryEnabledLatest by rememberUpdatedState(libraryEnabled)
    var programmatic by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = if (LocalDensity.current.fontScale > 1.4f) 64.dp else 48.dp)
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
        val itemWidth = minimum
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
            contentPadding = PaddingValues(horizontal = if (fits) (maxWidth - itemWidth * 3) / 2 else ((maxWidth - itemWidth) / 2).coerceAtLeast(0.dp)),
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
                    }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text(stringResource(when (mode) { CameraMode.PHOTO -> R.string.photo_mode; CameraMode.VIDEO -> R.string.video_mode; else -> R.string.more_modes }),
                        fontSize = badgeText(13, if (itemWidth > 100.dp) 1.6f else 1.2f), letterSpacing = 1.sp, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1,
                        color = if (isSelected) CamColors.Gold else CamColors.Ink)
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
                    val readiness = ModeReadinessPolicy.resolve(descriptor.identity, model.camera,
                        model.controlsBusy || model.ioBusy || model.captureInFlight || model.recording.storageBusy)
                    val readinessLabel = stringResource(when (readiness) {
                        ModeReadiness.ACTIVE -> R.string.mode_active; ModeReadiness.BINDING -> R.string.mode_binding
                        ModeReadiness.READY_TO_SWITCH -> R.string.mode_switch; ModeReadiness.BLOCKED -> R.string.mode_blocked
                        ModeReadiness.UNAVAILABLE -> R.string.mode_unavailable; ModeReadiness.PLANNED -> R.string.mode_planned
                    })
                    Column(Modifier.weight(1f).heightIn(min = 96.dp)
                        .background(CamColors.Container, RoundedCornerShape(CamMetrics.CardRadius))
                        .border(1.dp, CamColors.Hairline, RoundedCornerShape(CamMetrics.CardRadius))
                        .clickable(enabled = if (active) navigationEnabled(model) else true, role = Role.Button) {
                            if (active) { select(descriptor.identity); dismiss() } else explanation = descriptor.identity
                        }.semantics { stateDescription = readinessLabel; if (!active) contentDescription = "About ${modeTitle(descriptor.identity)} — Planned" }
                        .padding(14.dp)) {
                        Text(modeTitle(descriptor.identity), fontWeight = FontWeight.SemiBold, color = if (active) CamColors.Ink else CamColors.Secondary)
                        Spacer(Modifier.height(6.dp))
                        Text(readinessLabel, style = MaterialTheme.typography.bodySmall,
                            color = if (active) CamColors.Sage else CamColors.Secondary)
                        val kind = when (descriptor.identity) { CameraMode.PORTRAIT -> OemExtension.BOKEH; CameraMode.NIGHT -> OemExtension.NIGHT; else -> null }
                        if (kind != null) {
                            val availability = model.camera.generation?.let { model.extensions?.observation(kind, it)?.availability }
                            Text(when (availability) {
                                ExtensionAvailability.UNSUPPORTED -> stringResource(R.string.oem_absent_planned)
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

@Composable private fun SettingSwitch(label: String, checked: Boolean, enabled: Boolean = true, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(enabled = enabled) { change(!checked) }.clearAndSetSemantics {
        contentDescription = label; role = Role.Switch; toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
        if (enabled) onClick { change(!checked); true } else disabled()
    }, verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, null, enabled = enabled)
    }
}

@Composable private fun PhotoQualitySettings(model: CameraUiState, controller: CameraCoordinator, enabled: Boolean) {
    Text(stringResource(R.string.resolution_label), style = MaterialTheme.typography.titleMedium)
    val ordinary = model.photoDimensions?.let { Math.round(it.pixels / 1_000_000.0).toInt() }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (ordinary != null) FilterChip(model.resolution == null, { controller.selectResolution(null) }, enabled = enabled, label = { Text("$ordinary MP") })
        model.resolutionOptions.forEach { option -> FilterChip(model.resolution == option, { controller.selectResolution(option) }, enabled = enabled, label = { Text("${option.megapixels} MP") }) }
    }
    val withheld = model.withheldMegapixels
    Text(when {
        withheld != null -> stringResource(R.string.resolution_withheld, withheld)
        model.resolutionOptions.isEmpty() -> stringResource(R.string.resolution_only)
        else -> stringResource(R.string.resolution_note)
    }, style = MaterialTheme.typography.bodySmall, color = CamColors.Secondary)
    Text(stringResource(R.string.profile_label), style = MaterialTheme.typography.titleMedium)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        photoProfiles.forEach { (value, name) -> FilterChip(model.profile == value, { controller.selectProfile(value) }, label = { Text(stringResource(name)) }) }
    }
    Text(stringResource(when (model.profile) { PhotoProfile.NATURAL -> R.string.profile_natural_note; PhotoProfile.PRECISION_ADAPTIVE -> R.string.profile_adaptive_note; PhotoProfile.MAXIMUM_QUALITY -> R.string.profile_maximum_note }),
        style = MaterialTheme.typography.bodySmall, color = CamColors.Secondary)
    if (model.profile != PhotoProfile.NATURAL) SettingSwitch(stringResource(R.string.keep_originals), model.keepOriginals) { controller.setKeepOriginals(it) }
    HorizontalDivider(color = CamColors.Hairline)
}

@Composable internal fun UnifiedSettingsSheet(model: CameraUiState, controller: CameraCoordinator,
    grid: Boolean, setGrid: (Boolean) -> Unit, gridCross: Boolean, setGridCross: (Boolean) -> Unit, level: Boolean, setLevel: ((Boolean) -> Unit)?, openEv: (() -> Unit)?, requestAudio: () -> Unit,
    info: () -> Unit, feedback: () -> Unit, laboratory: () -> Unit, retained: () -> Unit, dismiss: () -> Unit) {
    val enabled = navigationEnabled(model) && model.camera.preview == PreviewLifecycle.ACTIVE
    val gridLabel = stringResource(R.string.grid_label)
    TacticalSheet(stringResource(R.string.quick_settings), dismiss) {
        if (model.camera.mode == CameraMode.PHOTO) PhotoQualitySettings(model, controller, enabled)
        SettingSwitch(gridLabel, grid, change = setGrid)
        if (grid) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(!gridCross, { setGridCross(false) }, label = { Text(stringResource(R.string.grid_thirds)) })
            FilterChip(gridCross, { setGridCross(true) }, label = { Text(stringResource(R.string.grid_cross)) })
        }
        if (setLevel != null) SettingSwitch(stringResource(R.string.level_label), level, change = setLevel)
        if (torchAvailable(model)) SettingSwitch(stringResource(R.string.torch_label), model.torchOn, enabled) { controller.toggleTorch() }
        if (model.camera.mode == CameraMode.PHOTO) {
            if (model.camera.generation?.let { model.capabilities?.supports(Feature.FLASH, it) } == true) {
                Text(stringResource(R.string.flash_label), style = MaterialTheme.typography.titleMedium)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FlashSetting.entries.forEach { option ->
                        val description = stringResource(flashDescription(option))
                        FilterChip(option == model.flash, { controller.selectFlash(option) }, enabled = enabled && !model.torchOn,
                            modifier = Modifier.semantics { contentDescription = description }, label = {
                                Text(stringResource(when (option) { FlashSetting.OFF -> R.string.flash_option_off
                                    FlashSetting.AUTO -> R.string.flash_option_auto; FlashSetting.ON -> R.string.flash_option_on }))
                            })
                    }
                }
            }
            if (model.choices.any { it.facing == Facing.FRONT })
                SettingSwitch(stringResource(R.string.mirror_selfies_label), model.mirrorSelfies) { controller.setMirrorSelfies(it) }
            Text(stringResource(R.string.timer_label), style = MaterialTheme.typography.titleMedium)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SelfTimer.entries.forEach { option ->
                    FilterChip(option == model.selfTimer, { controller.setSelfTimer(option) }, label = {
                        Text(if (option == SelfTimer.OFF) stringResource(R.string.timer_off) else stringResource(R.string.timer_seconds, option.seconds))
                    })
                }
            }
            if (openEv != null) TextButton(onClick = { dismiss(); openEv() }, enabled = enabled) { Text(stringResource(R.string.ev_control)) }
        } else {
            Text("Recording quality", style = MaterialTheme.typography.titleMedium)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                model.recording.qualities.forEach { quality ->
                    FilterChip(quality == model.recording.selectedQuality, { controller.selectVideoQuality(quality); dismiss() },
                        enabled = enabled && quality in model.recording.eligibleQualities, label = { Text(quality) })
                }
            }
            Text(stringResource(when (model.recording.qualityReason) {
                com.precisioncam.core.video.QualitySelectionReason.BALANCED_CANDIDATE -> R.string.video_quality_balanced
                com.precisioncam.core.video.QualitySelectionReason.RESOURCE_FALLBACK -> R.string.video_quality_resource
                com.precisioncam.core.video.QualitySelectionReason.EXPLICIT -> R.string.video_quality_requested
                com.precisioncam.core.video.QualitySelectionReason.REQUEST_UNAVAILABLE -> R.string.video_quality_fallback
                com.precisioncam.core.video.QualitySelectionReason.NO_SAFE_CANDIDATE -> R.string.video_quality_none
                null -> R.string.video_quality_pending
            }), style = MaterialTheme.typography.bodySmall, color = CamColors.Secondary)
            Text(stringResource(R.string.video_quality_disclaimer), style = MaterialTheme.typography.bodySmall, color = CamColors.Secondary)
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
