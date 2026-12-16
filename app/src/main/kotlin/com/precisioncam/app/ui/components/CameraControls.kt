package com.precisioncam.app.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.precisioncam.app.R
import com.precisioncam.app.camera.AspectRatioOption
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.app.camera.CaptureMode
import com.precisioncam.app.camera.FlashOption
import com.precisioncam.app.camera.GridOverlayMode
import com.precisioncam.app.camera.ProManualSettings
import com.precisioncam.app.camera.WhiteBalancePreset
import com.precisioncam.app.media.MediaRepository
import com.precisioncam.app.ui.theme.PrecisionCamColors
import com.precisioncam.app.ui.theme.PrecisionCamType
import com.precisioncam.core.camera.ExposureState
import com.precisioncam.core.camera.MediaSavingState
import com.precisioncam.core.camera.PhotoDecision
import com.precisioncam.core.camera.PhotoPipeline
import com.precisioncam.core.camera.PreviewLifecycle
import com.precisioncam.core.camera.StillOutput
import com.precisioncam.core.device.Feature
import com.precisioncam.core.media.MediaKind
import com.precisioncam.core.performance.ThermalState
import com.precisioncam.core.processing.PhotoProfile
import com.precisioncam.core.video.RecordingState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

/**
 * Ultra-minimal flagship floating top bar:
 * Left: Circular Flash glass button (+ active EV override badge)
 * Center: Iconic chevron drawer trigger (or crimson REC timer pill while recording)
 * Right: Profile/RAW or Video spec glass capsule + circular Settings icon
 */
@Composable
fun TopInstrumentBar(
    uiState: CameraUiState,
    onCycleFlash: () -> Unit,
    onOpenProfileInspector: () -> Unit,
    onCycleTimer: () -> Unit,
    onToggleVideoAudio: () -> Unit,
    onResetEv: () -> Unit,
    onToggleQuickSettings: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val caps = uiState.capabilities
    val gen = uiState.cameraState.generation
    val flashVerified = caps != null && gen != null && caps.supports(Feature.FLASH, gen)
    val isRecording = uiState.cameraState.video.phase == RecordingState.RECORDING
    val isVideoBusy = uiState.cameraState.video.busy
    val evCap = caps?.controls?.exposureCompensation?.descriptor

    val chevronRotation by animateFloatAsState(
        targetValue = if (uiState.quickSettingsExpanded) 180f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "chevron_rotation",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) {
            // LEFT GROUP
            Row(
                modifier = Modifier.align(Alignment.CenterStart),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (flashVerified && !isRecording) {
                    val flashIcon = when (uiState.flashOption) {
                        FlashOption.OFF -> Icons.Filled.FlashOff
                        FlashOption.AUTO -> Icons.Filled.FlashAuto
                        FlashOption.ON -> Icons.Filled.FlashOn
                        FlashOption.TORCH -> Icons.Filled.FlashlightOn
                    }
                    val flashActive = uiState.flashOption != FlashOption.OFF
                    GlassCircleIconButton(
                        icon = flashIcon,
                        contentDescription = stringResource(R.string.cd_flash_toggle),
                        active = flashActive,
                        enabled = !isVideoBusy,
                        onClick = onCycleFlash,
                        testTag = "flash_button",
                    )
                }

                if (uiState.evIndex != 0 && evCap != null && !isRecording) {
                    val evVal = evCap.evAt(uiState.evIndex.coerceIn(evCap.minIndex, evCap.maxIndex))
                    GlassCapsulePill(
                        text = String.format(Locale.US, "%+.1f", evVal),
                        accentColor = PrecisionCamColors.OpticalGold,
                        onClick = onResetEv,
                        testTag = "ev_reset_pill",
                        contentDesc = stringResource(R.string.cd_reset_ev),
                    )
                }
            }

            // CENTER: Iconic iPhone Chevron Handle OR Active Recording Tally Pill
            Box(modifier = Modifier.align(Alignment.Center)) {
                if (isRecording) {
                    RecordingTallyBadge(durationMillis = uiState.recordingDurationMillis)
                } else if (!isVideoBusy) {
                    val quickDesc = stringResource(R.string.cd_quick_settings)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clickable(onClick = onToggleQuickSettings)
                            .testTag("quick_settings_button")
                            .semantics { contentDescription = quickDesc },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(
                                    if (uiState.quickSettingsExpanded) {
                                        PrecisionCamColors.OpticalGold.copy(alpha = 0.22f)
                                    } else {
                                        PrecisionCamColors.GlassSurface
                                    },
                                )
                                .border(
                                    0.75.dp,
                                    if (uiState.quickSettingsExpanded) PrecisionCamColors.OpticalGold else PrecisionCamColors.GlassBorder,
                                    CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowUp,
                                contentDescription = null,
                                tint = if (uiState.quickSettingsExpanded) PrecisionCamColors.OpticalGold else PrecisionCamColors.InkPrimary,
                                modifier = Modifier
                                    .size(20.dp)
                                    .rotate(chevronRotation),
                            )
                        }
                    }
                }
            }

            // RIGHT GROUP
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (uiState.captureMode == CaptureMode.VIDEO) {
                    val activeHeight = uiState.effectiveVideoHeight
                    val resLabel = when {
                        activeHeight == null -> "NO PROFILES"
                        activeHeight >= 2160 -> "4K·30"
                        else -> "${activeHeight}p"
                    }
                    GlassCapsulePill(
                        text = resLabel,
                        accentColor = if (activeHeight == null) PrecisionCamColors.AccentOverride else PrecisionCamColors.InkPrimary,
                        onClick = { if (!isVideoBusy) onOpenSettings() },
                        testTag = "video_spec_pill",
                    )
                    GlassCircleIconButton(
                        icon = if (uiState.videoAudioEnabled) Icons.Filled.Mic else Icons.Filled.MicOff,
                        contentDescription = if (uiState.videoAudioEnabled) "Microphone enabled" else "Microphone muted",
                        active = !uiState.videoAudioEnabled,
                        enabled = !isVideoBusy,
                        onClick = onToggleVideoAudio,
                        testTag = "video_audio_pill",
                    )
                } else {
                    if (uiState.timerOption.seconds > 0) {
                        GlassCapsulePill(
                            text = uiState.timerOption.label,
                            accentColor = PrecisionCamColors.OpticalGold,
                            leadingIcon = Icons.Filled.Timer,
                            onClick = onCycleTimer,
                            testTag = "timer_button",
                            contentDesc = stringResource(R.string.cd_timer_toggle),
                        )
                    }
                    ProfileStatusPill(
                        requested = uiState.requestedProfile,
                        output = uiState.stillOutput,
                        decision = uiState.photoDecision,
                        onClick = onOpenProfileInspector,
                    )
                }

                if (!isRecording) {
                    GlassCircleIconButton(
                        icon = Icons.Filled.Settings,
                        contentDescription = stringResource(R.string.cd_open_settings),
                        active = false,
                        enabled = true,
                        onClick = onOpenSettings,
                        testTag = "settings_button",
                    )
                }
            }
        }

        // Severe thermal pill
        if (uiState.thermalState == ThermalState.SEVERE) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .clip(RoundedCornerShape(14.dp))
                    .background(PrecisionCamColors.GlassSurfaceActive)
                    .border(0.75.dp, PrecisionCamColors.AccentOverride, RoundedCornerShape(14.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = PrecisionCamColors.AccentOverride,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = stringResource(R.string.status_thermal_severe),
                    style = PrecisionCamType.BodyCaption,
                    color = PrecisionCamColors.AccentOverride,
                )
            }
        }
    }
}

@Composable
private fun GlassCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .minimumInteractiveComponentSize()
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(if (active) PrecisionCamColors.OpticalGold.copy(alpha = 0.22f) else PrecisionCamColors.GlassSurface)
                .border(
                    width = 0.75.dp,
                    color = if (active) PrecisionCamColors.OpticalGold else PrecisionCamColors.GlassBorder,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) PrecisionCamColors.OpticalGold else PrecisionCamColors.InkPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun RecordingTallyBadge(durationMillis: Long) {
    val totalSec = (durationMillis / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    val timeText = String.format(Locale.US, "%02d:%02d", mins, secs)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(PrecisionCamColors.AccentRecording)
            .padding(horizontal = 12.dp, vertical = 5.dp)
            .testTag("recording_tally_badge"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(Color.White),
        )
        Text(
            text = timeText,
            style = PrecisionCamType.TelemetryValue.copy(fontSize = 13.5.sp),
            color = Color.White,
        )
    }
}

@Composable
fun ProfileStatusPill(
    requested: PhotoProfile,
    output: StillOutput,
    decision: PhotoDecision?,
    onClick: () -> Unit,
) {
    val shortReq = when (requested) {
        PhotoProfile.NATURAL -> "NAT"
        PhotoProfile.PRECISION_ADAPTIVE -> "ADP"
        PhotoProfile.MAXIMUM_QUALITY -> "MAX"
    }
    val (label, accentColor) = when (decision) {
        is PhotoDecision.Available -> {
            val prefix = if (output == StillOutput.RAW_DNG) "RAW·" else ""
            if (decision.fallbackReasons.isNotEmpty()) {
                "${prefix}$shortReq→NAT" to PrecisionCamColors.AccentOverride
            } else if (decision.pipeline == PhotoPipeline.MULTI_FRAME) {
                "${prefix}$shortReq" to PrecisionCamColors.OpticalGold
            } else {
                "${prefix}NAT" to PrecisionCamColors.InkPrimary
            }
        }
        is PhotoDecision.Unavailable -> shortReq to PrecisionCamColors.InkSecondary
        null -> shortReq to PrecisionCamColors.InkSecondary
    }

    val inspectorDesc = stringResource(R.string.cd_profile_inspector)
    GlassCapsulePill(
        text = label,
        accentColor = accentColor,
        onClick = onClick,
        testTag = "profile_status_pill",
        contentDesc = "$inspectorDesc ($label)",
    )
}

@Composable
fun GlassCapsulePill(
    text: String,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String,
    leadingIcon: ImageVector? = null,
    contentDesc: String? = null,
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag(testTag)
            .semantics { if (contentDesc != null) contentDescription = contentDesc },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(PrecisionCamColors.GlassSurface)
                .border(0.75.dp, PrecisionCamColors.GlassBorder, RoundedCornerShape(16.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(13.dp),
                )
            }
            Text(
                text = text,
                style = PrecisionCamType.TelemetryValue.copy(fontSize = 11.5.sp),
                color = accentColor,
            )
        }
    }
}

/**
 * Iconic iPhone floating lens / zoom pill cluster:
 * Active pill enlarges smoothly with bold golden tabular text; tapping active pill toggles the Precision Zoom Dial.
 */
@Composable
fun ZoomAndLensBar(
    zoomRatio: Float,
    minZoom: Float,
    maxZoom: Float,
    onSelectZoom: (Float) -> Unit,
    onToggleZoomDial: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stops = remember(minZoom, maxZoom) {
        buildList {
            if (minZoom < 0.92f) add(minZoom)
            add(1.0f.coerceIn(minZoom, maxZoom))
            if (maxZoom >= 2.0f) add(2.0f)
            if (maxZoom >= 4.0f) add(4.0f)
        }.distinct()
    }

    val closestStop = stops.minByOrNull { abs(it - zoomRatio) } ?: 1.0f

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(PrecisionCamColors.GlassSurface)
            .border(0.75.dp, PrecisionCamColors.GlassBorder, RoundedCornerShape(24.dp))
            .padding(horizontal = 5.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        stops.forEach { stop ->
            val isSelected = stop == closestStop
            val pillSize by animateDpAsState(
                targetValue = if (isSelected) 38.dp else 30.dp,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                label = "zoom_pill_size",
            )
            val label = if (isSelected) {
                String.format(Locale.US, "%.1fx", zoomRatio)
            } else {
                val clean = String.format(Locale.US, "%.1f", stop)
                if (clean.endsWith(".0")) clean.dropLast(2) else clean
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clickable {
                        if (isSelected && maxZoom > minZoom + 0.1f) {
                            onToggleZoomDial()
                        } else {
                            onSelectZoom(stop)
                        }
                    }
                    .testTag("zoom_stop_$stop"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(pillSize)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) PrecisionCamColors.PureBlack.copy(alpha = 0.68f) else Color.Transparent,
                        )
                        .border(
                            width = if (isSelected) 0.75.dp else 0.dp,
                            color = if (isSelected) PrecisionCamColors.GlassBorder else Color.Transparent,
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = PrecisionCamType.TelemetryValue.copy(
                            fontSize = if (isSelected) 11.5.sp else 11.sp,
                        ),
                        color = if (isSelected) PrecisionCamColors.OpticalGold else PrecisionCamColors.InkPrimary,
                    )
                }
            }
        }
    }
}

/**
 * iPhone Camera Quick-Controls Strip (opened via chevron tap or vertical viewfinder swipe):
 * Circular frosted icon tiles with crisp micro-labels underneath.
 */
@Composable
fun QuickSettingsTray(
    uiState: CameraUiState,
    onCycleTimer: () -> Unit,
    onSelectAspect: (AspectRatioOption) -> Unit,
    onCycleGrid: () -> Unit,
    onToggleLevel: () -> Unit,
    onToggleHistogram: () -> Unit,
    onOpenProfileInspector: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val nextAspect = if (uiState.preferences.aspectRatio == AspectRatioOption.RATIO_4_3) {
        AspectRatioOption.RATIO_16_9
    } else {
        AspectRatioOption.RATIO_4_3
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(PrecisionCamColors.PureBlack.copy(alpha = 0.84f))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("quick_settings_tray"),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QuickDrawerTile(
            icon = Icons.Filled.Timer,
            label = if (uiState.timerOption.seconds > 0) uiState.timerOption.label else "TIMER",
            active = uiState.timerOption.seconds > 0,
            onClick = onCycleTimer,
            testTag = "quick_timer_tile",
        )
        QuickDrawerTile(
            icon = Icons.Filled.AspectRatio,
            label = uiState.preferences.aspectRatio.label,
            active = uiState.preferences.aspectRatio == AspectRatioOption.RATIO_16_9,
            onClick = { onSelectAspect(nextAspect) },
            testTag = "quick_aspect_pill",
        )
        QuickDrawerTile(
            icon = Icons.Filled.GridOn,
            label = when (uiState.preferences.gridMode) {
                GridOverlayMode.OFF -> "GRID"
                GridOverlayMode.THIRDS -> "3×3"
                GridOverlayMode.CROSSHAIR -> "CROSS"
            },
            active = uiState.preferences.gridMode != GridOverlayMode.OFF,
            onClick = onCycleGrid,
            testTag = "quick_grid_pill",
        )
        QuickDrawerTile(
            icon = Icons.Filled.Explore,
            label = "LEVEL",
            active = uiState.preferences.spiritLevelEnabled,
            onClick = onToggleLevel,
            testTag = "quick_level_pill",
        )
        QuickDrawerTile(
            icon = Icons.Filled.Equalizer,
            label = "HISTO",
            active = uiState.preferences.histogramEnabled,
            onClick = onToggleHistogram,
            testTag = "quick_histogram_pill",
        )
        QuickDrawerTile(
            icon = Icons.Filled.Settings,
            label = "PROFILE",
            active = uiState.requestedProfile != PhotoProfile.NATURAL,
            onClick = onOpenProfileInspector,
            testTag = "quick_profile_tile",
        )
    }
}

@Composable
private fun QuickDrawerTile(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    Column(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (active) PrecisionCamColors.OpticalGold.copy(alpha = 0.2f) else PrecisionCamColors.SurfaceContainer)
                .border(
                    width = 0.75.dp,
                    color = if (active) PrecisionCamColors.OpticalGold else PrecisionCamColors.GlassBorder,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) PrecisionCamColors.OpticalGold else PrecisionCamColors.InkPrimary,
                modifier = Modifier.size(19.dp),
            )
        }
        Text(
            text = label,
            style = PrecisionCamType.TelemetryLabel.copy(fontSize = 9.sp),
            color = if (active) PrecisionCamColors.OpticalGold else PrecisionCamColors.InkSecondary,
        )
    }
}

/**
 * Studio-grade Pro Manual Telemetry Strip with graduated precision tick-ruler scrubbing.
 */
@Composable
fun ProManualControlArc(
    uiState: CameraUiState,
    onUpdatePro: ((ProManualSettings) -> ProManualSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    val caps = uiState.capabilities
    val gen = uiState.cameraState.generation
    val manualExpCap = if (caps != null && gen != null) caps.controls.manualExposure?.availableFor(gen) else null
    val focusCap = if (caps != null && gen != null) caps.controls.focus?.availableFor(gen) else null
    val manualFocusVerified = caps != null && gen != null && caps.supports(Feature.MANUAL_FOCUS, gen)
    val pro = uiState.proSettings

    var expandedControl by remember(manualExpCap != null) {
        mutableStateOf(if (manualExpCap != null) "ISO" else "WB")
    }
    val minFocusDiopters = focusCap?.minimumFocusDistanceDiopters
    val focusManualSupported = manualFocusVerified && minFocusDiopters != null

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(PrecisionCamColors.PureBlack.copy(alpha = 0.86f))
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag("pro_manual_control_arc"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            ProTelemetryTab(
                label = "ISO",
                value = when {
                    manualExpCap == null -> "AUTO*"
                    pro.manualExposureEnabled -> "${pro.iso}"
                    else -> "AUTO"
                },
                selected = expandedControl == "ISO",
                overridden = manualExpCap != null && pro.manualExposureEnabled,
                onClick = { expandedControl = "ISO" },
            )
            ProTelemetryTab(
                label = "SHUTTER",
                value = when {
                    manualExpCap == null -> "AUTO*"
                    pro.manualExposureEnabled -> formatNanosShutter(pro.exposureNanos)
                    else -> "AUTO"
                },
                selected = expandedControl == "SHUTTER",
                overridden = manualExpCap != null && pro.manualExposureEnabled,
                onClick = { expandedControl = "SHUTTER" },
            )
            ProTelemetryTab(
                label = "WB",
                value = pro.whiteBalance.label,
                selected = expandedControl == "WB",
                overridden = pro.whiteBalance != WhiteBalancePreset.AUTO,
                onClick = { expandedControl = "WB" },
            )
            ProTelemetryTab(
                label = "FOCUS",
                value = when {
                    !focusManualSupported -> "AF*"
                    pro.manualFocusEnabled -> String.format(Locale.US, "%.1fD", pro.focusDistanceDiopters)
                    else -> "AF"
                },
                selected = expandedControl == "FOCUS",
                overridden = focusManualSupported && pro.manualFocusEnabled,
                onClick = { expandedControl = "FOCUS" },
            )
        }

        when (expandedControl) {
            "ISO" -> if (manualExpCap != null) {
                val span = (manualExpCap.maxIso - manualExpCap.minIso).coerceAtLeast(1).toFloat()
                val frac = ((pro.iso - manualExpCap.minIso) / span).coerceIn(0f, 1f)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    GlassCapsulePill(
                        text = if (pro.manualExposureEnabled) "MAN" else "AUTO",
                        accentColor = if (pro.manualExposureEnabled) PrecisionCamColors.OpticalGold else PrecisionCamColors.InkSecondary,
                        onClick = { onUpdatePro { it.copy(manualExposureEnabled = !it.manualExposureEnabled) } },
                        testTag = "pro_manual_exp_toggle",
                    )
                    MachinedTickScrubber(
                        fraction = frac,
                        onFractionChange = { nextFrac ->
                            val newIso = (manualExpCap.minIso + nextFrac * span).toInt()
                                .coerceIn(manualExpCap.minIso, manualExpCap.maxIso)
                            onUpdatePro { it.copy(manualExposureEnabled = true, iso = newIso) }
                        },
                        modifier = Modifier.weight(1f).testTag("pro_iso_slider"),
                    )
                }
            } else {
                ProUnsupportedNoticeRow(
                    text = "Manual ISO is not supported by this camera sensor (locked to Auto).",
                )
            }
            "SHUTTER" -> if (manualExpCap != null) {
                val presets = listOf(
                    250_000L, 1_000_000L, 2_000_000L, 4_000_000L, 8_000_000L,
                    16_666_666L, 33_333_333L, 66_666_666L, 250_000_000L, 1_000_000_000L,
                ).filter { it in manualExpCap.minExposureNanos..manualExpCap.maxExposureNanos }
                    .ifEmpty { listOf(manualExpCap.minExposureNanos) }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    GlassCapsulePill(
                        text = "AUTO",
                        accentColor = if (!pro.manualExposureEnabled) PrecisionCamColors.OpticalGold else PrecisionCamColors.InkSecondary,
                        onClick = { onUpdatePro { it.copy(manualExposureEnabled = false) } },
                        testTag = "pro_shutter_auto",
                    )
                    presets.forEach { ns ->
                        val selected = pro.manualExposureEnabled && pro.exposureNanos == ns
                        GlassCapsulePill(
                            text = formatNanosShutter(ns),
                            accentColor = if (selected) PrecisionCamColors.OpticalGold else PrecisionCamColors.InkPrimary,
                            onClick = { onUpdatePro { it.copy(manualExposureEnabled = true, exposureNanos = ns) } },
                            testTag = "pro_shutter_$ns",
                        )
                    }
                }
            } else {
                ProUnsupportedNoticeRow(
                    text = "Manual shutter speed is not supported by this camera sensor (locked to Auto).",
                )
            }
            "WB" -> {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    WhiteBalancePreset.entries.forEach { wb ->
                        val selected = pro.whiteBalance == wb
                        GlassCapsulePill(
                            text = wb.label,
                            accentColor = if (selected) PrecisionCamColors.OpticalGold else PrecisionCamColors.InkSecondary,
                            onClick = { onUpdatePro { it.copy(whiteBalance = wb) } },
                            testTag = "pro_wb_${wb.name}",
                        )
                    }
                }
            }
            "FOCUS" -> {
                if (manualFocusVerified && minFocusDiopters != null) {
                    val maxDiopters = minFocusDiopters.toFloat().coerceAtLeast(0.1f)
                    val frac = (pro.focusDistanceDiopters / maxDiopters).coerceIn(0f, 1f)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GlassCapsulePill(
                            text = if (pro.manualFocusEnabled) "MF" else "AF",
                            accentColor = if (pro.manualFocusEnabled) PrecisionCamColors.OpticalGold else PrecisionCamColors.InkSecondary,
                            onClick = { onUpdatePro { it.copy(manualFocusEnabled = !it.manualFocusEnabled) } },
                            testTag = "pro_focus_toggle",
                        )
                        MachinedTickScrubber(
                            fraction = frac,
                            onFractionChange = { nextFrac ->
                                onUpdatePro { it.copy(manualFocusEnabled = true, focusDistanceDiopters = nextFrac * maxDiopters) }
                            },
                            modifier = Modifier.weight(1f).testTag("pro_focus_slider"),
                        )
                    }
                } else {
                    ProUnsupportedNoticeRow(
                        text = "Manual focus distance is not supported by this lens (locked to AF).",
                    )
                }
            }
        }
    }
}

@Composable
private fun ProUnsupportedNoticeRow(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(PrecisionCamColors.SurfaceContainer)
            .border(0.75.dp, PrecisionCamColors.GlassBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .testTag("pro_unsupported_notice"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.WarningAmber,
            contentDescription = null,
            tint = PrecisionCamColors.AccentOverride,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = text,
            style = PrecisionCamType.BodyCaption,
            color = PrecisionCamColors.InkSecondary,
        )
    }
}

@Composable
private fun ProTelemetryTab(
    label: String,
    value: String,
    selected: Boolean,
    overridden: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) PrecisionCamColors.SurfaceContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = PrecisionCamType.TelemetryLabel.copy(fontSize = 9.sp),
            color = if (selected) PrecisionCamColors.OpticalGold else PrecisionCamColors.InkSecondary,
        )
        Text(
            text = value,
            style = PrecisionCamType.TelemetryValue.copy(fontSize = 12.sp),
            color = if (overridden) PrecisionCamColors.OpticalGold else PrecisionCamColors.InkPrimary,
        )
    }
}

@Composable
private fun MachinedTickScrubber(
    fraction: Float,
    onFractionChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestFraction by rememberUpdatedState(fraction)
    val latestOnFractionChange by rememberUpdatedState(onFractionChange)
    Box(
        modifier = modifier
            .height(34.dp)
            .pointerInput(Unit) {
                var dragFrac = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragFrac = latestFraction },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        val delta = -dragAmount / (size.width.toFloat().coerceAtLeast(1f))
                        dragFrac = (dragFrac + delta).coerceIn(0f, 1f)
                        latestOnFractionChange(dragFrac)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val ticks = 31
            val spacing = size.width / (ticks - 1)
            val centerX = size.width / 2f
            val activePos = fraction * (ticks - 1)
            for (i in 0 until ticks) {
                val x = centerX + (i - activePos) * spacing
                if (x < 4f || x > size.width - 4f) continue
                val dist = (abs(x - centerX) / (size.width / 2f)).coerceIn(0f, 1f)
                val alpha = (1f - dist * 0.85f).coerceIn(0.12f, 1f)
                val major = i % 5 == 0
                val h = if (major) 15.dp.toPx() else 9.dp.toPx()
                val top = (size.height - h) / 2f
                drawLine(
                    color = Color.White.copy(alpha = alpha * if (major) 0.9f else 0.45f),
                    start = Offset(x, top),
                    end = Offset(x, top + h),
                    strokeWidth = if (major) 1.4.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            drawLine(
                color = PrecisionCamColors.OpticalGold,
                start = Offset(centerX, 3.dp.toPx()),
                end = Offset(centerX, size.height - 3.dp.toPx()),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

/**
 * Iconic iPhone Camera Magnetic Mode Carousel:
 * Weightless uppercase labels on pure black with Optical Gold active highlight & micro-indicator dot.
 */
@Composable
fun ModeSelectorStrip(
    uiState: CameraUiState,
    onSelectMode: (CaptureMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val caps = uiState.capabilities
    val gen = uiState.cameraState.generation
    val isVideoBusy = uiState.cameraState.video.busy

    val modes = remember(caps, gen) {
        buildList {
            add(CaptureMode.VIDEO)
            add(CaptureMode.PHOTO)
            add(CaptureMode.PRO)
            if (caps != null && gen != null && caps.supports(Feature.NIGHT_EXTENSION, gen)) {
                add(CaptureMode.NIGHT)
            }
            if (caps != null && gen != null && caps.supports(Feature.PORTRAIT_EXTENSION, gen)) {
                add(CaptureMode.PORTRAIT)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(PrecisionCamColors.PureBlack),
        contentAlignment = Alignment.Center,
    ) {
        if (isVideoBusy) {
            Text(
                text = stringResource(R.string.status_recording_locked),
                style = PrecisionCamType.TelemetryLabel,
                color = PrecisionCamColors.OpticalGold,
                modifier = Modifier.testTag("mode_strip_locked"),
            )
        } else {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                modes.forEach { mode ->
                    val isSelected = uiState.captureMode == mode
                    val label = when (mode) {
                        CaptureMode.PHOTO -> stringResource(R.string.mode_photo)
                        CaptureMode.VIDEO -> stringResource(R.string.mode_video)
                        CaptureMode.PRO -> stringResource(R.string.mode_pro)
                        CaptureMode.NIGHT -> stringResource(R.string.mode_night)
                        CaptureMode.PORTRAIT -> stringResource(R.string.mode_portrait)
                    }
                    val textColor by animateColorAsState(
                        targetValue = if (isSelected) PrecisionCamColors.OpticalGold else Color.White.copy(alpha = 0.62f),
                        animationSpec = tween(160),
                        label = "mode_label_color",
                    )

                    Column(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { onSelectMode(mode) }
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .testTag("mode_tab_${mode.name.lowercase(Locale.US)}")
                            .semantics {
                                role = Role.Tab
                                selected = isSelected
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = label,
                            style = PrecisionCamType.TitleMode.copy(letterSpacing = 1.6.sp),
                            color = textColor,
                        )
                        Box(
                            modifier = Modifier
                                .size(if (isSelected) 4.dp else 0.dp)
                                .clip(CircleShape)
                                .background(PrecisionCamColors.OpticalGold),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Iconic iPhone Primary Capture Deck:
 * Left: 52dp rounded-square Gallery Thumbnail
 * Center: 78dp machined double-ring Shutter / Morphing Record Button
 * Right: 50dp frosted circular Flip Camera button with animated 180° rotation
 */
@Composable
fun PrimaryCaptureDeck(
    uiState: CameraUiState,
    mediaRepository: MediaRepository,
    onShutterClick: () -> Unit,
    onOpenGallery: () -> Unit,
    onSwitchCamera: () -> Unit,
    modifier: Modifier = Modifier,
    vertical: Boolean = false,
) {
    val isVideoBusy = uiState.cameraState.video.busy
    val canSwitch = uiState.discoveredCameras.size > 1 && !isVideoBusy && !uiState.cameraState.photo.busy
    var flipSpinDegrees by remember { mutableFloatStateOf(0f) }

    val handleSwitch: () -> Unit = {
        flipSpinDegrees += 180f
        onSwitchCamera()
    }

    if (vertical) {
        Column(
            modifier = modifier
                .background(PrecisionCamColors.PureBlack)
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            if (canSwitch) {
                CameraSwitchButton(spinDegrees = flipSpinDegrees, onClick = handleSwitch)
            } else {
                Spacer(modifier = Modifier.size(52.dp))
            }
            ShutterButton(uiState = uiState, onClick = onShutterClick)
            GalleryThumbnailButton(
                uiState = uiState,
                mediaRepository = mediaRepository,
                enabled = !isVideoBusy,
                onClick = onOpenGallery,
            )
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(106.dp)
                .background(PrecisionCamColors.PureBlack)
                .padding(horizontal = 32.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            GalleryThumbnailButton(
                uiState = uiState,
                mediaRepository = mediaRepository,
                enabled = !isVideoBusy,
                onClick = onOpenGallery,
            )
            ShutterButton(uiState = uiState, onClick = onShutterClick)
            if (canSwitch) {
                CameraSwitchButton(spinDegrees = flipSpinDegrees, onClick = handleSwitch)
            } else {
                Spacer(modifier = Modifier.size(52.dp))
            }
        }
    }
}

@Composable
private fun ShutterButton(
    uiState: CameraUiState,
    onClick: () -> Unit,
) {
    val state = uiState.cameraState
    val isVideoMode = uiState.captureMode == CaptureMode.VIDEO
    val isReady = state.preview == PreviewLifecycle.ACTIVE && !state.thermalBlocked
    val isExposing = state.photo.exposure == ExposureState.EXPOSING
    val isSaving = state.photo.saving == MediaSavingState.WRITING
    val videoPhase = state.video.phase
    val isRecording = videoPhase == RecordingState.RECORDING
    val isFinalizing = videoPhase == RecordingState.FINALIZING

    val enabled = when {
        !isReady -> false
        isVideoMode -> videoPhase in setOf(RecordingState.IDLE, RecordingState.FINALIZED, RecordingState.FAILED, RecordingState.RECORDING)
        else -> !state.photo.busy && !state.video.busy
    }

    val innerScale by animateFloatAsState(
        targetValue = if (isExposing) 0.84f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh),
        label = "shutter_scale",
    )
    val innerCorner by animateDpAsState(
        targetValue = if (isRecording || isFinalizing) 8.dp else 32.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "shutter_corner",
    )
    val innerSize by animateDpAsState(
        targetValue = when {
            isRecording || isFinalizing -> 28.dp
            isVideoMode -> 56.dp
            else -> 62.dp
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "shutter_size",
    )
    val innerColor by animateColorAsState(
        targetValue = when {
            !isReady -> PrecisionCamColors.InkDisabled.copy(alpha = 0.35f)
            isVideoMode -> PrecisionCamColors.AccentRecording
            isExposing -> PrecisionCamColors.OpticalGold
            isSaving -> Color.White.copy(alpha = 0.55f)
            else -> Color.White
        },
        animationSpec = tween(durationMillis = 150),
        label = "shutter_color",
    )

    val cdText = when {
        !isReady -> stringResource(R.string.cd_shutter_disabled)
        isVideoMode && isRecording -> stringResource(R.string.cd_record_stop)
        isVideoMode && videoPhase == RecordingState.STARTING -> stringResource(R.string.cd_record_starting)
        isVideoMode && isFinalizing -> stringResource(R.string.cd_record_finalizing)
        isVideoMode -> stringResource(R.string.cd_record_start)
        isExposing -> stringResource(R.string.cd_shutter_exposing)
        isSaving -> stringResource(R.string.cd_shutter_saving)
        else -> stringResource(R.string.cd_shutter_photo)
    }

    Box(
        modifier = Modifier
            .size(78.dp)
            .clip(CircleShape)
            .border(
                width = 3.5.dp,
                color = if (isReady) Color.White else PrecisionCamColors.InkDisabled,
                shape = CircleShape,
            )
            .clickable(enabled = enabled, onClick = onClick)
            .testTag("shutter_button")
            .semantics { contentDescription = cdText },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(innerSize)
                .scale(innerScale)
                .clip(RoundedCornerShape(innerCorner))
                .background(innerColor),
        )
        if (isSaving || isFinalizing || videoPhase == RecordingState.STARTING) {
            CircularProgressIndicator(
                color = PrecisionCamColors.OpticalGold,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(72.dp),
            )
        }
    }
}

@Composable
private fun GalleryThumbnailButton(
    uiState: CameraUiState,
    mediaRepository: MediaRepository,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val latest = uiState.recentCaptures.firstOrNull()
    val isWriting = uiState.cameraState.photo.saving == MediaSavingState.WRITING
    val isPublished = uiState.cameraState.photo.saving == MediaSavingState.PUBLISHED
    val unexportedCount = uiState.privateInventory.unexportedPrivateMediaCount

    var bitmap by remember(latest?.mediaUri?.value, latest?.retainedToken) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(latest?.mediaUri?.value, latest?.retainedToken) {
        val uriStr = latest?.mediaUri?.value
        val retainedTok = latest?.retainedToken
        bitmap = if (uriStr != null && latest.kind == MediaKind.PHOTO) {
            withContext(Dispatchers.IO) {
                mediaRepository.loadThumbnailBitmap(uriStr.toUri(), 192)
            }
        } else if (retainedTok != null && latest.kind == MediaKind.PHOTO) {
            withContext(Dispatchers.IO) {
                mediaRepository.loadRetainedThumbnailBitmap(retainedTok, 192)
            }
        } else {
            null
        }
    }

    val openGalleryDesc = stringResource(R.string.cd_open_gallery)

    Box(
        modifier = Modifier
            .size(54.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag("gallery_thumbnail_button")
            .semantics { contentDescription = openGalleryDesc },
        contentAlignment = Alignment.Center,
    ) {
        // Classic iPhone Camera rounded-square thumbnail (10.dp squircle)
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(PrecisionCamColors.SurfaceContainer)
                .border(1.dp, PrecisionCamColors.GlassBorder, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            when {
                bitmap != null -> {
                    Image(
                        bitmap = bitmap!!.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                latest?.kind == MediaKind.VIDEO -> {
                    Icon(
                        imageVector = Icons.Filled.Videocam,
                        contentDescription = null,
                        tint = PrecisionCamColors.InkPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                else -> {
                    Icon(
                        imageVector = Icons.Filled.PhotoLibrary,
                        contentDescription = null,
                        tint = PrecisionCamColors.InkSecondary,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }

        if (isWriting) {
            CircularProgressIndicator(
                color = PrecisionCamColors.OpticalGold,
                strokeWidth = 2.dp,
                modifier = Modifier.size(54.dp),
            )
        } else if (unexportedCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(19.dp)
                    .clip(CircleShape)
                    .background(PrecisionCamColors.AccentOverride),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Inventory2,
                    contentDescription = "Private retained captures",
                    tint = PrecisionCamColors.PureBlack,
                    modifier = Modifier.size(11.dp),
                )
            }
        } else if (isPublished && latest != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(17.dp)
                    .clip(CircleShape)
                    .background(PrecisionCamColors.AccentPrecision),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = PrecisionCamColors.PureBlack,
                    modifier = Modifier.size(10.dp),
                )
            }
        }
    }
}

@Composable
private fun CameraSwitchButton(
    spinDegrees: Float,
    onClick: () -> Unit,
) {
    val animatedRotation by animateFloatAsState(
        targetValue = spinDegrees,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "camera_flip_spin",
    )

    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(50.dp)
            .clip(CircleShape)
            .background(PrecisionCamColors.SurfaceContainer)
            .border(0.75.dp, PrecisionCamColors.GlassBorder, CircleShape)
            .testTag("switch_camera_button"),
    ) {
        Icon(
            imageVector = Icons.Filled.Cameraswitch,
            contentDescription = stringResource(R.string.cd_switch_camera),
            tint = Color.White,
            modifier = Modifier
                .size(24.dp)
                .rotate(animatedRotation),
        )
    }
}

/**
 * Dedicated compact vertical rail for landscape & tablet screens so controls never clip or overlap.
 */
@Composable
fun LandscapeInstrumentRail(
    uiState: CameraUiState,
    onCycleFlash: () -> Unit,
    onOpenProfileInspector: () -> Unit,
    onToggleVideoAudio: () -> Unit,
    onToggleQuickSettings: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectMode: (CaptureMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val caps = uiState.capabilities
    val gen = uiState.cameraState.generation
    val flashVerified = caps != null && gen != null && caps.supports(Feature.FLASH, gen)
    val isRecording = uiState.cameraState.video.phase == RecordingState.RECORDING
    val isVideoBusy = uiState.cameraState.video.busy

    val modes = remember(caps, gen) {
        buildList {
            add(CaptureMode.VIDEO)
            add(CaptureMode.PHOTO)
            add(CaptureMode.PRO)
            if (caps != null && gen != null && caps.supports(Feature.NIGHT_EXTENSION, gen)) {
                add(CaptureMode.NIGHT)
            }
            if (caps != null && gen != null && caps.supports(Feature.PORTRAIT_EXTENSION, gen)) {
                add(CaptureMode.PORTRAIT)
            }
        }
    }

    Column(
        modifier = modifier
            .background(PrecisionCamColors.PureBlack)
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp, horizontal = 6.dp)
            .testTag("landscape_instrument_rail"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (isRecording) {
            RecordingTallyBadge(durationMillis = uiState.recordingDurationMillis)
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (flashVerified) {
                    val flashIcon = when (uiState.flashOption) {
                        FlashOption.OFF -> Icons.Filled.FlashOff
                        FlashOption.AUTO -> Icons.Filled.FlashAuto
                        FlashOption.ON -> Icons.Filled.FlashOn
                        FlashOption.TORCH -> Icons.Filled.FlashlightOn
                    }
                    GlassCircleIconButton(
                        icon = flashIcon,
                        contentDescription = stringResource(R.string.cd_flash_toggle),
                        active = uiState.flashOption != FlashOption.OFF,
                        enabled = !isVideoBusy,
                        onClick = onCycleFlash,
                        testTag = "flash_button",
                    )
                }
                GlassCircleIconButton(
                    icon = Icons.Filled.Settings,
                    contentDescription = stringResource(R.string.cd_open_settings),
                    active = false,
                    enabled = true,
                    onClick = onOpenSettings,
                    testTag = "settings_button",
                )
            }

            if (uiState.captureMode == CaptureMode.VIDEO) {
                val activeHeight = uiState.effectiveVideoHeight
                GlassCapsulePill(
                    text = when {
                        activeHeight == null -> "NO VID"
                        activeHeight >= 2160 -> "4K"
                        else -> "${activeHeight}p"
                    },
                    accentColor = if (activeHeight == null) PrecisionCamColors.AccentOverride else PrecisionCamColors.InkPrimary,
                    onClick = { if (!isVideoBusy) onOpenSettings() },
                    testTag = "video_spec_pill",
                )
                GlassCircleIconButton(
                    icon = if (uiState.videoAudioEnabled) Icons.Filled.Mic else Icons.Filled.MicOff,
                    contentDescription = if (uiState.videoAudioEnabled) "Microphone enabled" else "Microphone muted",
                    active = !uiState.videoAudioEnabled,
                    enabled = !isVideoBusy,
                    onClick = onToggleVideoAudio,
                    testTag = "video_audio_pill",
                )
            } else {
                ProfileStatusPill(
                    requested = uiState.requestedProfile,
                    output = uiState.stillOutput,
                    decision = uiState.photoDecision,
                    onClick = onOpenProfileInspector,
                )
            }

            if (!isVideoBusy) {
                GlassCircleIconButton(
                    icon = Icons.Filled.KeyboardArrowUp,
                    contentDescription = stringResource(R.string.cd_quick_settings),
                    active = uiState.quickSettingsExpanded,
                    enabled = true,
                    onClick = onToggleQuickSettings,
                    testTag = "quick_settings_button",
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        if (isVideoBusy) {
            Text(
                text = stringResource(R.string.status_recording_locked),
                style = PrecisionCamType.TelemetryLabel,
                color = PrecisionCamColors.OpticalGold,
            )
        } else {
            modes.forEach { mode ->
                val isSelected = uiState.captureMode == mode
                val label = when (mode) {
                    CaptureMode.PHOTO -> stringResource(R.string.mode_photo)
                    CaptureMode.VIDEO -> stringResource(R.string.mode_video)
                    CaptureMode.PRO -> stringResource(R.string.mode_pro)
                    CaptureMode.NIGHT -> stringResource(R.string.mode_night)
                    CaptureMode.PORTRAIT -> stringResource(R.string.mode_portrait)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) PrecisionCamColors.OpticalGold.copy(alpha = 0.18f) else Color.Transparent)
                        .clickable { onSelectMode(mode) }
                        .padding(vertical = 6.dp, horizontal = 4.dp)
                        .testTag("mode_tab_${mode.name.lowercase(Locale.US)}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = PrecisionCamType.TitleMode.copy(fontSize = 11.5.sp, letterSpacing = 1.2.sp),
                        color = if (isSelected) PrecisionCamColors.OpticalGold else Color.White.copy(alpha = 0.65f),
                    )
                }
            }
        }
    }
}

private fun formatNanosShutter(nanos: Long): String {
    if (nanos >= 1_000_000_000L) {
        return String.format(Locale.US, "%.1fs", nanos / 1_000_000_000.0)
    }
    val denom = (1_000_000_000L / nanos.coerceAtLeast(1L)).coerceAtLeast(1L)
    return "1/${denom}s"
}
