package com.precisioncam.app.ui.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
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

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // Left group: Flash / Torch or Recording Tally
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isRecording) {
                    RecordingTallyBadge(durationMillis = uiState.recordingDurationMillis)
                } else if (flashVerified) {
                    val flashIcon = when (uiState.flashOption) {
                        FlashOption.OFF -> Icons.Filled.FlashOff
                        FlashOption.AUTO -> Icons.Filled.FlashAuto
                        FlashOption.ON -> Icons.Filled.FlashOn
                        FlashOption.TORCH -> Icons.Filled.FlashlightOn
                    }
                    val flashTint = if (uiState.flashOption == FlashOption.OFF) {
                        PrecisionCamColors.InkSecondary
                    } else {
                        PrecisionCamColors.AccentOverride
                    }
                    IconButton(
                        onClick = onCycleFlash,
                        enabled = !isVideoBusy,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(PrecisionCamColors.ScrimTranslucent)
                            .testTag("flash_button"),
                    ) {
                        Icon(
                            imageVector = flashIcon,
                            contentDescription = stringResource(R.string.cd_flash_toggle),
                            tint = flashTint,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(8.dp))
                }

                // Active EV override reset badge
                if (uiState.evIndex != 0 && evCap != null && !isRecording) {
                    val evVal = evCap.evAt(uiState.evIndex.coerceIn(evCap.minIndex, evCap.maxIndex))
                    InstrumentPill(
                        text = String.format(Locale.US, "%+.1f EV", evVal),
                        accentColor = PrecisionCamColors.AccentOverride,
                        onClick = onResetEv,
                        testTag = "ev_reset_pill",
                        contentDesc = stringResource(R.string.cd_reset_ev),
                    )
                }
            }

            // Center group: Profile Pill (Photo/Pro) OR Video Spec + Audio Toggle (Video)
            if (uiState.captureMode == CaptureMode.VIDEO) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val activeHeight = uiState.preferences.preferredVideoHeight
                    val resLabel = if (activeHeight >= 2160) "4K · 30" else "${activeHeight}p · 30"
                    InstrumentPill(
                        text = resLabel,
                        accentColor = PrecisionCamColors.AccentVerified,
                        onClick = { if (!isVideoBusy) onOpenSettings() },
                        testTag = "video_spec_pill",
                    )
                    InstrumentPill(
                        text = if (uiState.videoAudioEnabled) "MIC ON" else "MUTED",
                        accentColor = if (uiState.videoAudioEnabled) PrecisionCamColors.AccentVerified else PrecisionCamColors.AccentOverride,
                        leadingIcon = if (uiState.videoAudioEnabled) Icons.Filled.Mic else Icons.Filled.MicOff,
                        onClick = { if (!isVideoBusy) onToggleVideoAudio() },
                        testTag = "video_audio_pill",
                    )
                }
            } else {
                ProfileStatusPill(
                    requested = uiState.requestedProfile,
                    output = uiState.stillOutput,
                    decision = uiState.photoDecision,
                    onClick = onOpenProfileInspector,
                )
            }

            // Right group: Timer + Quick Settings + Settings
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (uiState.captureMode != CaptureMode.VIDEO && !isVideoBusy) {
                    InstrumentPill(
                        text = uiState.timerOption.label,
                        accentColor = if (uiState.timerOption.seconds > 0) PrecisionCamColors.AccentOverride else PrecisionCamColors.InkSecondary,
                        leadingIcon = Icons.Filled.Timer,
                        onClick = onCycleTimer,
                        testTag = "timer_button",
                        contentDesc = stringResource(R.string.cd_timer_toggle),
                    )
                }
                if (!isRecording) {
                    IconButton(
                        onClick = onToggleQuickSettings,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(PrecisionCamColors.ScrimTranslucent)
                            .testTag("quick_settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = stringResource(R.string.cd_quick_settings),
                            tint = if (uiState.quickSettingsExpanded) PrecisionCamColors.AccentVerified else PrecisionCamColors.InkPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(PrecisionCamColors.ScrimTranslucent)
                            .testTag("settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.cd_open_settings),
                            tint = PrecisionCamColors.InkPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        // Thermal Severe quiet amber warning pill
        if (uiState.thermalState == ThermalState.SEVERE) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .clip(RoundedCornerShape(6.dp))
                    .background(PrecisionCamColors.ScrimTranslucent)
                    .border(1.dp, PrecisionCamColors.AccentOverride, RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = PrecisionCamColors.AccentOverride,
                    modifier = Modifier.size(14.dp),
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
private fun RecordingTallyBadge(durationMillis: Long) {
    val totalSec = (durationMillis / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    val timeText = String.format(Locale.US, "%02d:%02d", mins, secs)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(PrecisionCamColors.AccentRecording)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("recording_tally_badge"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(PrecisionCamColors.InkPrimary),
        )
        Text(
            text = "REC $timeText",
            style = PrecisionCamType.TelemetryValue,
            color = PrecisionCamColors.InkPrimary,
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
    val (label, dotColor, textColor) = when (decision) {
        is PhotoDecision.Available -> {
            val prefix = if (output == StillOutput.RAW_DNG) "RAW · " else ""
            if (decision.fallbackReasons.isNotEmpty()) {
                Triple("${prefix}$shortReq → NAT", PrecisionCamColors.AccentOverride, PrecisionCamColors.AccentOverride)
            } else if (decision.pipeline == PhotoPipeline.MULTI_FRAME) {
                Triple("${prefix}$shortReq · MULTI", PrecisionCamColors.AccentVerified, PrecisionCamColors.AccentVerified)
            } else {
                Triple("${prefix}NAT", PrecisionCamColors.AccentVerified, PrecisionCamColors.InkPrimary)
            }
        }
        is PhotoDecision.Unavailable -> Triple(
            "$shortReq · WAIT",
            PrecisionCamColors.InkDisabled,
            PrecisionCamColors.InkSecondary,
        )
        null -> Triple(shortReq, PrecisionCamColors.InkSecondary, PrecisionCamColors.InkSecondary)
    }

    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .background(PrecisionCamColors.ScrimTranslucent)
            .border(1.dp, PrecisionCamColors.BorderHairline, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("profile_status_pill")
            .semantics { contentDescription = "Photo profile $label. Tap to inspect policy." },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = label,
            style = PrecisionCamType.TelemetryValue,
            color = textColor,
        )
    }
}

@Composable
fun InstrumentPill(
    text: String,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    contentDesc: String? = null,
) {
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .background(PrecisionCamColors.ScrimTranslucent)
            .border(1.dp, PrecisionCamColors.BorderHairline, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag)
            .semantics { if (contentDesc != null) contentDescription = contentDesc },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(14.dp),
            )
        }
        Text(
            text = text,
            style = PrecisionCamType.TelemetryValue,
            color = accentColor,
        )
    }
}

@Composable
fun ZoomAndLensBar(
    zoomRatio: Float,
    minZoom: Float,
    maxZoom: Float,
    onSelectZoom: (Float) -> Unit,
    onStepZoom: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val stops = remember(minZoom, maxZoom) {
        buildList {
            if (minZoom < 0.95f) add(minZoom)
            add(1.0f.coerceIn(minZoom, maxZoom))
            if (maxZoom >= 2.0f) add(2.0f)
            if (maxZoom >= 4.0f) add(4.0f)
        }.distinct()
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(PrecisionCamColors.ScrimTranslucent)
            .border(1.dp, PrecisionCamColors.BorderHairline, RoundedCornerShape(24.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        IconButton(
            onClick = { onStepZoom(-0.5f) },
            enabled = zoomRatio > minZoom + 0.05f,
            modifier = Modifier.size(36.dp).minimumInteractiveComponentSize().testTag("zoom_out_button"),
        ) {
            Icon(
                imageVector = Icons.Filled.Remove,
                contentDescription = stringResource(R.string.cd_zoom_out),
                tint = PrecisionCamColors.InkSecondary,
                modifier = Modifier.size(16.dp),
            )
        }

        stops.forEach { stop ->
            val isSelected = kotlin.math.abs(zoomRatio - stop) < 0.18f
            val label = if (isSelected) {
                String.format(Locale.US, "%.1fx", zoomRatio)
            } else {
                String.format(Locale.US, "%.1fx", stop).replace(".0x", "x")
            }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .background(if (isSelected) PrecisionCamColors.AccentVerified else Color.Transparent)
                    .clickable { onSelectZoom(stop) }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("zoom_stop_${stop}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = PrecisionCamType.TelemetryValue,
                    color = if (isSelected) PrecisionCamColors.SurfaceBase else PrecisionCamColors.InkPrimary,
                )
            }
        }

        IconButton(
            onClick = { onStepZoom(0.5f) },
            enabled = zoomRatio < maxZoom - 0.05f,
            modifier = Modifier.size(36.dp).minimumInteractiveComponentSize().testTag("zoom_in_button"),
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = stringResource(R.string.cd_zoom_in),
                tint = PrecisionCamColors.InkSecondary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
fun QuickSettingsTray(
    uiState: CameraUiState,
    onSelectAspect: (AspectRatioOption) -> Unit,
    onCycleGrid: () -> Unit,
    onToggleLevel: () -> Unit,
    onToggleHistogram: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(PrecisionCamColors.SurfaceElevated)
            .border(1.dp, PrecisionCamColors.BorderHairline, RoundedCornerShape(12.dp))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("quick_settings_tray"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val nextAspect = if (uiState.preferences.aspectRatio == AspectRatioOption.RATIO_4_3) {
            AspectRatioOption.RATIO_16_9
        } else {
            AspectRatioOption.RATIO_4_3
        }
        InstrumentPill(
            text = "RATIO ${uiState.preferences.aspectRatio.label}",
            accentColor = PrecisionCamColors.AccentVerified,
            onClick = { onSelectAspect(nextAspect) },
            testTag = "quick_aspect_pill",
        )
        InstrumentPill(
            text = "GRID ${uiState.preferences.gridMode.name}",
            accentColor = if (uiState.preferences.gridMode != GridOverlayMode.OFF) PrecisionCamColors.AccentVerified else PrecisionCamColors.InkSecondary,
            leadingIcon = Icons.Filled.GridOn,
            onClick = onCycleGrid,
            testTag = "quick_grid_pill",
        )
        InstrumentPill(
            text = if (uiState.preferences.spiritLevelEnabled) "LEVEL ON" else "LEVEL OFF",
            accentColor = if (uiState.preferences.spiritLevelEnabled) PrecisionCamColors.AccentVerified else PrecisionCamColors.InkSecondary,
            onClick = onToggleLevel,
            testTag = "quick_level_pill",
        )
        InstrumentPill(
            text = if (uiState.preferences.histogramEnabled) "HISTO ON" else "HISTO OFF",
            accentColor = if (uiState.preferences.histogramEnabled) PrecisionCamColors.AccentVerified else PrecisionCamColors.InkSecondary,
            onClick = onToggleHistogram,
            testTag = "quick_histogram_pill",
        )
    }
}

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

    var expandedControl by remember { mutableStateOf("ISO") }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(PrecisionCamColors.SurfaceElevated)
            .border(1.dp, PrecisionCamColors.BorderHairline)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("pro_manual_control_arc"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Parameter selector chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (manualExpCap != null) {
                ProChip(
                    label = "ISO",
                    value = if (pro.manualExposureEnabled) "${pro.iso}" else "AUTO",
                    active = expandedControl == "ISO",
                    overridden = pro.manualExposureEnabled,
                    onClick = { expandedControl = "ISO" },
                )
                ProChip(
                    label = "SHUTTER",
                    value = if (pro.manualExposureEnabled) formatNanosShutter(pro.exposureNanos) else "AUTO",
                    active = expandedControl == "SHUTTER",
                    overridden = pro.manualExposureEnabled,
                    onClick = { expandedControl = "SHUTTER" },
                )
            }
            ProChip(
                label = "WB",
                value = pro.whiteBalance.label,
                active = expandedControl == "WB",
                overridden = pro.whiteBalance != WhiteBalancePreset.AUTO,
                onClick = { expandedControl = "WB" },
            )
            if (manualFocusVerified && focusCap?.minimumFocusDistanceDiopters != null) {
                ProChip(
                    label = "FOCUS",
                    value = if (pro.manualFocusEnabled) String.format(Locale.US, "%.1fD", pro.focusDistanceDiopters) else "AF",
                    active = expandedControl == "FOCUS",
                    overridden = pro.manualFocusEnabled,
                    onClick = { expandedControl = "FOCUS" },
                )
            }
        }

        // Active parameter dial/slider
        when (expandedControl) {
            "ISO" -> if (manualExpCap != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    InstrumentPill(
                        text = if (pro.manualExposureEnabled) "MAN" else "AUTO",
                        accentColor = if (pro.manualExposureEnabled) PrecisionCamColors.AccentOverride else PrecisionCamColors.AccentVerified,
                        onClick = {
                            onUpdatePro { it.copy(manualExposureEnabled = !it.manualExposureEnabled) }
                        },
                        testTag = "pro_manual_exp_toggle",
                    )
                    Slider(
                        value = pro.iso.coerceIn(manualExpCap.minIso, manualExpCap.maxIso).toFloat(),
                        onValueChange = { v ->
                            onUpdatePro { it.copy(manualExposureEnabled = true, iso = v.toInt()) }
                        },
                        valueRange = manualExpCap.minIso.toFloat()..manualExpCap.maxIso.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = PrecisionCamColors.AccentOverride,
                            activeTrackColor = PrecisionCamColors.AccentOverride,
                            inactiveTrackColor = PrecisionCamColors.SurfaceContainer,
                        ),
                        modifier = Modifier.weight(1f).testTag("pro_iso_slider"),
                    )
                }
            }
            "SHUTTER" -> if (manualExpCap != null) {
                val presets = listOf(
                    250_000L, // 1/4000
                    1_000_000L, // 1/1000
                    2_000_000L, // 1/500
                    4_000_000L, // 1/250
                    8_000_000L, // 1/125
                    16_666_666L, // 1/60
                    33_333_333L, // 1/30
                    66_666_666L, // 1/15
                    250_000_000L, // 1/4
                    1_000_000_000L, // 1s
                ).filter { it in manualExpCap.minExposureNanos..manualExpCap.maxExposureNanos }
                    .ifEmpty { listOf(manualExpCap.minExposureNanos) }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    InstrumentPill(
                        text = "AUTO",
                        accentColor = if (!pro.manualExposureEnabled) PrecisionCamColors.AccentVerified else PrecisionCamColors.InkSecondary,
                        onClick = { onUpdatePro { it.copy(manualExposureEnabled = false) } },
                        testTag = "pro_shutter_auto",
                    )
                    presets.forEach { ns ->
                        val selected = pro.manualExposureEnabled && pro.exposureNanos == ns
                        InstrumentPill(
                            text = formatNanosShutter(ns),
                            accentColor = if (selected) PrecisionCamColors.AccentOverride else PrecisionCamColors.InkPrimary,
                            onClick = {
                                onUpdatePro { it.copy(manualExposureEnabled = true, exposureNanos = ns) }
                            },
                            testTag = "pro_shutter_$ns",
                        )
                    }
                }
            }
            "WB" -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    WhiteBalancePreset.entries.forEach { wb ->
                        val selected = pro.whiteBalance == wb
                        InstrumentPill(
                            text = wb.label,
                            accentColor = if (selected) PrecisionCamColors.AccentOverride else PrecisionCamColors.InkSecondary,
                            onClick = { onUpdatePro { it.copy(whiteBalance = wb) } },
                            testTag = "pro_wb_${wb.name}",
                        )
                    }
                }
            }
            "FOCUS" -> {
                val minDiopters = focusCap?.minimumFocusDistanceDiopters
                if (manualFocusVerified && minDiopters != null) {
                    val maxDiopters = minDiopters.toFloat().coerceAtLeast(0.1f)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    InstrumentPill(
                        text = if (pro.manualFocusEnabled) "MF" else "AF",
                        accentColor = if (pro.manualFocusEnabled) PrecisionCamColors.AccentOverride else PrecisionCamColors.AccentVerified,
                        onClick = { onUpdatePro { it.copy(manualFocusEnabled = !it.manualFocusEnabled) } },
                        testTag = "pro_focus_toggle",
                    )
                    Slider(
                        value = pro.focusDistanceDiopters.coerceIn(0f, maxDiopters),
                        onValueChange = { d ->
                            onUpdatePro { it.copy(manualFocusEnabled = true, focusDistanceDiopters = d) }
                        },
                        valueRange = 0f..maxDiopters,
                        colors = SliderDefaults.colors(
                            thumbColor = PrecisionCamColors.AccentOverride,
                            activeTrackColor = PrecisionCamColors.AccentOverride,
                            inactiveTrackColor = PrecisionCamColors.SurfaceContainer,
                        ),
                        modifier = Modifier.weight(1f).testTag("pro_focus_slider"),
                    )
                }
                }
            }
        }
    }
}

@Composable
private fun ProChip(
    label: String,
    value: String,
    active: Boolean,
    overridden: Boolean,
    onClick: () -> Unit,
) {
    val borderColor = when {
        active -> PrecisionCamColors.AccentVerified
        overridden -> PrecisionCamColors.AccentOverride
        else -> PrecisionCamColors.BorderHairline
    }
    Column(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) PrecisionCamColors.SurfaceContainer else PrecisionCamColors.SurfaceBase)
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = PrecisionCamType.TelemetryLabel,
            color = PrecisionCamColors.InkSecondary,
        )
        Text(
            text = value,
            style = PrecisionCamType.TelemetryValue,
            color = if (overridden) PrecisionCamColors.AccentOverride else PrecisionCamColors.InkPrimary,
        )
    }
}

@Composable
fun ModeSelectorStrip(
    uiState: CameraUiState,
    onSelectMode: (CaptureMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val caps = uiState.capabilities
    val gen = uiState.cameraState.generation
    val isVideoBusy = uiState.cameraState.video.busy

    // Three-state truthfulness: only show modes verified/implemented on this camera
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
            .height(48.dp)
            .background(PrecisionCamColors.SurfaceElevated),
        contentAlignment = Alignment.Center,
    ) {
        if (isVideoBusy) {
            Text(
                text = stringResource(R.string.status_recording_locked),
                style = PrecisionCamType.TelemetryLabel,
                color = PrecisionCamColors.AccentOverride,
                modifier = Modifier.testTag("mode_strip_locked"),
            )
        } else {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) PrecisionCamColors.SurfaceContainer else Color.Transparent)
                            .border(
                                width = 1.dp,
                                color = if (isSelected) PrecisionCamColors.BorderStrong else Color.Transparent,
                                shape = RoundedCornerShape(8.dp),
                            )
                            .clickable { onSelectMode(mode) }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                            .testTag("mode_tab_${mode.name.lowercase(Locale.US)}")
                            .semantics {
                                role = Role.Tab
                                selected = isSelected
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = PrecisionCamType.TitleMode,
                            color = if (isSelected) PrecisionCamColors.AccentVerified else PrecisionCamColors.InkSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PrimaryCaptureDeck(
    uiState: CameraUiState,
    mediaRepository: MediaRepository,
    onShutterClick: () -> Unit,
    onOpenGallery: () -> Unit,
    onSwitchCamera: () -> Unit,
    vertical: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val isVideoBusy = uiState.cameraState.video.busy
    val canSwitch = uiState.discoveredCameras.size > 1 && !isVideoBusy && !uiState.cameraState.photo.busy

    if (vertical) {
        Column(
            modifier = modifier.padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            if (canSwitch) {
                CameraSwitchButton(onClick = onSwitchCamera)
            } else {
                Spacer(modifier = Modifier.size(56.dp))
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
                .height(108.dp)
                .background(PrecisionCamColors.SurfaceElevated)
                .padding(horizontal = 28.dp),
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
                CameraSwitchButton(onClick = onSwitchCamera)
            } else {
                Spacer(modifier = Modifier.size(56.dp))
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
        animationSpec = tween(durationMillis = 120),
        label = "shutter_scale",
    )
    val innerCorner by animateDpAsState(
        targetValue = if (isRecording || isFinalizing) 8.dp else 31.dp,
        animationSpec = tween(durationMillis = 180),
        label = "shutter_corner",
    )
    val innerSize by animateDpAsState(
        targetValue = when {
            isRecording || isFinalizing -> 28.dp
            isVideoMode -> 30.dp
            else -> 60.dp
        },
        animationSpec = tween(durationMillis = 180),
        label = "shutter_size",
    )
    val innerColor by animateColorAsState(
        targetValue = when {
            !isReady -> PrecisionCamColors.InkDisabled.copy(alpha = 0.3f)
            isVideoMode -> PrecisionCamColors.AccentRecording
            isExposing -> PrecisionCamColors.AccentVerified
            isSaving -> PrecisionCamColors.InkPrimary.copy(alpha = 0.42f)
            else -> PrecisionCamColors.InkPrimary
        },
        animationSpec = tween(durationMillis = 140),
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
            .size(76.dp)
            .clip(CircleShape)
            .border(
                width = 3.dp,
                color = if (isReady) PrecisionCamColors.InkPrimary else PrecisionCamColors.InkDisabled,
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
                color = PrecisionCamColors.AccentVerified,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(70.dp),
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

    var bitmap by remember(latest?.mediaUri?.value) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(latest?.mediaUri?.value) {
        val uriStr = latest?.mediaUri?.value
        if (uriStr != null && latest.kind == MediaKind.PHOTO) {
            bitmap = withContext(Dispatchers.IO) {
                mediaRepository.loadThumbnailBitmap(Uri.parse(uriStr), 192)
            }
        } else {
            bitmap = null
        }
    }

    val openGalleryDesc = stringResource(R.string.cd_open_gallery)

    Box(
        modifier = Modifier
            .size(56.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag("gallery_thumbnail_button")
            .semantics { contentDescription = openGalleryDesc },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(PrecisionCamColors.SurfaceContainer)
                .border(1.5.dp, PrecisionCamColors.BorderHairline, CircleShape),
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
                        tint = PrecisionCamColors.AccentVerified,
                        modifier = Modifier.size(22.dp),
                    )
                }
                else -> {
                    Icon(
                        imageVector = Icons.Filled.PhotoLibrary,
                        contentDescription = null,
                        tint = PrecisionCamColors.InkSecondary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }

        if (isWriting) {
            CircularProgressIndicator(
                color = PrecisionCamColors.AccentVerified,
                strokeWidth = 2.dp,
                modifier = Modifier.size(54.dp),
            )
        } else if (unexportedCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(PrecisionCamColors.AccentOverride),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Inventory2,
                    contentDescription = "Private retained captures",
                    tint = PrecisionCamColors.SurfaceBase,
                    modifier = Modifier.size(12.dp),
                )
            }
        } else if (isPublished && latest != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(PrecisionCamColors.AccentPrecision),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = PrecisionCamColors.SurfaceBase,
                    modifier = Modifier.size(11.dp),
                )
            }
        }
    }
}

@Composable
private fun CameraSwitchButton(onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(PrecisionCamColors.SurfaceContainer)
            .border(1.dp, PrecisionCamColors.BorderHairline, CircleShape)
            .testTag("switch_camera_button"),
    ) {
        Icon(
            imageVector = Icons.Filled.Cameraswitch,
            contentDescription = stringResource(R.string.cd_switch_camera),
            tint = PrecisionCamColors.InkPrimary,
            modifier = Modifier.size(24.dp),
        )
    }
}

private fun formatNanosShutter(nanos: Long): String {
    if (nanos >= 1_000_000_000L) {
        return String.format(Locale.US, "%.1fs", nanos / 1_000_000_000.0)
    }
    val denom = (1_000_000_000L / nanos.coerceAtLeast(1L)).coerceAtLeast(1L)
    return "1/${denom}s"
}
