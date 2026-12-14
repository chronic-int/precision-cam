package com.precisioncam.app.ui.screens

import android.content.Context
import android.os.Build
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.precisioncam.app.R
import com.precisioncam.app.camera.ActiveSheet
import com.precisioncam.app.camera.AspectRatioOption
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.app.camera.CameraViewModel
import com.precisioncam.app.camera.CaptureMode
import com.precisioncam.app.camera.GridOverlayMode
import com.precisioncam.app.ui.components.ElectronicSpiritLevelOverlay
import com.precisioncam.app.ui.components.ExposureBorderPulseOverlay
import com.precisioncam.app.ui.components.FocusReticleAndEvOverlay
import com.precisioncam.app.ui.components.LumaHistogramOverlay
import com.precisioncam.app.ui.components.ModeSelectorStrip
import com.precisioncam.app.ui.components.PrimaryCaptureDeck
import com.precisioncam.app.ui.components.ProManualControlArc
import com.precisioncam.app.ui.components.QuickSettingsTray
import com.precisioncam.app.ui.components.TopInstrumentBar
import com.precisioncam.app.ui.components.ViewfinderGridOverlay
import com.precisioncam.app.ui.components.ZoomAndLensBar
import com.precisioncam.app.ui.theme.PrecisionCamColors
import com.precisioncam.app.ui.theme.PrecisionCamType
import com.precisioncam.core.camera.CameraError
import com.precisioncam.core.camera.PreviewLifecycle
import com.precisioncam.core.camera.RecoveryState

@Composable
fun CameraScreen(
    uiState: CameraUiState,
    viewModel: CameraViewModel,
    hasAudioPermission: Boolean,
    onRequestCameraPermission: () -> Unit,
    onRequestAudioPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val hasVibrator = remember(context) { detectHasVibrator(context) }

    fun triggerHaptic(constant: Int) {
        if (uiState.preferences.hapticsEnabled && hasVibrator) {
            view.performHapticFeedback(constant)
        }
    }

    LaunchedEffect(uiState.exposurePulseTick) {
        if (uiState.exposurePulseTick > 0L) {
            triggerHaptic(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(PrecisionCamColors.SurfaceBase)
            .safeDrawingPadding(),
    ) {
        val isWideOrLandscape = maxWidth > maxHeight && maxWidth >= 560.dp

        if (isWideOrLandscape) {
            // Split Two-Handed Instrument Layout for Landscape & Tablets (DESIGN_SYSTEM.md §4.3)
            Row(modifier = Modifier.fillMaxSize()) {
                // Left Control Rail
                Column(
                    modifier = Modifier
                        .width(120.dp)
                        .fillMaxHeight()
                        .background(PrecisionCamColors.SurfaceElevated)
                        .padding(vertical = 8.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    TopInstrumentBar(
                        uiState = uiState,
                        onCycleFlash = viewModel::cycleFlashOption,
                        onOpenProfileInspector = { viewModel.openSheet(ActiveSheet.PROFILE_INSPECTOR) },
                        onCycleTimer = viewModel::cycleTimerOption,
                        onToggleVideoAudio = viewModel::toggleVideoAudioPreference,
                        onResetEv = viewModel::resetExposureCompensation,
                        onToggleQuickSettings = { viewModel.toggleQuickSettings() },
                        onOpenSettings = { viewModel.openSheet(ActiveSheet.SETTINGS) },
                    )
                    ModeSelectorStrip(
                        uiState = uiState,
                        onSelectMode = {
                            triggerHaptic(HapticFeedbackConstants.CLOCK_TICK)
                            viewModel.selectCaptureMode(it)
                        },
                    )
                }

                // Center Viewfinder Stage
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    ViewfinderStage(
                        uiState = uiState,
                        viewModel = viewModel,
                        lifecycleOwner = lifecycleOwner,
                        onRequestCameraPermission = onRequestCameraPermission,
                        onOpenAppSettings = onOpenAppSettings,
                        onHaptic = ::triggerHaptic,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Right Capture Rail
                PrimaryCaptureDeck(
                    uiState = uiState,
                    mediaRepository = viewModel.mediaRepository,
                    onShutterClick = {
                        triggerHaptic(HapticFeedbackConstants.KEYBOARD_TAP)
                        viewModel.onShutterTapped(hasAudioPermission)
                    },
                    onOpenGallery = { viewModel.openSheet(ActiveSheet.REVIEW) },
                    onSwitchCamera = {
                        triggerHaptic(HapticFeedbackConstants.CLOCK_TICK)
                        viewModel.toggleFrontBackCamera()
                    },
                    vertical = true,
                    modifier = Modifier
                        .width(104.dp)
                        .fillMaxHeight()
                        .background(PrecisionCamColors.SurfaceElevated),
                )
            }
        } else {
            // Standard 4-Zone Portrait Architecture (DESIGN_SYSTEM.md §4.1)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
            ) {
                // ZONE 1: Top Status & Quick Controls
                TopInstrumentBar(
                    uiState = uiState,
                    onCycleFlash = viewModel::cycleFlashOption,
                    onOpenProfileInspector = { viewModel.openSheet(ActiveSheet.PROFILE_INSPECTOR) },
                    onCycleTimer = viewModel::cycleTimerOption,
                    onToggleVideoAudio = viewModel::toggleVideoAudioPreference,
                    onResetEv = viewModel::resetExposureCompensation,
                    onToggleQuickSettings = { viewModel.toggleQuickSettings() },
                    onOpenSettings = { viewModel.openSheet(ActiveSheet.SETTINGS) },
                )

                // Persistent Private Media Unexported Banner (MEDIA_AND_PRIVACY_CONTRACT.md)
                if (uiState.privateInventory.unexportedPrivateMediaCount > 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(PrecisionCamColors.AccentOverride.copy(alpha = 0.16f))
                            .border(1.dp, PrecisionCamColors.AccentOverride)
                            .clickable { viewModel.openSheet(ActiveSheet.REVIEW) }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                            .testTag("private_retention_banner"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Inventory2,
                                contentDescription = null,
                                tint = PrecisionCamColors.AccentOverride,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "${uiState.privateInventory.unexportedPrivateMediaCount} capture(s) in private storage (lost on uninstall)",
                                style = PrecisionCamType.BodyCaption,
                                color = PrecisionCamColors.AccentOverride,
                            )
                        }
                        Text(
                            text = "EXPORT",
                            style = PrecisionCamType.TelemetryLabel,
                            color = PrecisionCamColors.AccentOverride,
                        )
                    }
                }

                // ZONE 2: Live Viewfinder Stage
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    ViewfinderStage(
                        uiState = uiState,
                        viewModel = viewModel,
                        lifecycleOwner = lifecycleOwner,
                        onRequestCameraPermission = onRequestCameraPermission,
                        onOpenAppSettings = onOpenAppSettings,
                        onHaptic = ::triggerHaptic,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // One-handed swipe-down Quick Settings Tray above Zone 3
                AnimatedVisibility(visible = uiState.quickSettingsExpanded) {
                    QuickSettingsTray(
                        uiState = uiState,
                        onSelectAspect = { aspect ->
                            viewModel.updatePreferences { it.copy(aspectRatio = aspect) }
                        },
                        onCycleGrid = {
                            val entries = GridOverlayMode.entries
                            val next = entries[(uiState.preferences.gridMode.ordinal + 1) % entries.size]
                            viewModel.updatePreferences { it.copy(gridMode = next) }
                        },
                        onToggleLevel = {
                            viewModel.updatePreferences { it.copy(spiritLevelEnabled = !it.spiritLevelEnabled) }
                        },
                        onToggleHistogram = {
                            viewModel.updatePreferences { it.copy(histogramEnabled = !it.histogramEnabled) }
                        },
                    )
                }

                // Pro Manual Control Arc (when in PRO mode)
                AnimatedVisibility(visible = uiState.captureMode == CaptureMode.PRO && !uiState.cameraState.video.busy) {
                    ProManualControlArc(
                        uiState = uiState,
                        onUpdatePro = viewModel::updateProSettings,
                    )
                }

                // ZONE 3: Mode Selector Strip
                ModeSelectorStrip(
                    uiState = uiState,
                    onSelectMode = {
                        triggerHaptic(HapticFeedbackConstants.CLOCK_TICK)
                        viewModel.selectCaptureMode(it)
                    },
                )

                // ZONE 4: Primary Capture Deck
                PrimaryCaptureDeck(
                    uiState = uiState,
                    mediaRepository = viewModel.mediaRepository,
                    onShutterClick = {
                        triggerHaptic(HapticFeedbackConstants.KEYBOARD_TAP)
                        viewModel.onShutterTapped(hasAudioPermission)
                    },
                    onOpenGallery = { viewModel.openSheet(ActiveSheet.REVIEW) },
                    onSwitchCamera = {
                        triggerHaptic(HapticFeedbackConstants.CLOCK_TICK)
                        viewModel.toggleFrontBackCamera()
                    },
                )
            }
        }
    }

    // In-context Microphone Permission Dialog for Video Mode (UX_FOUNDATION.md §6.1)
    if (uiState.showAudioPermissionDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissAudioDialog,
            containerColor = PrecisionCamColors.SurfaceElevated,
            titleContentColor = PrecisionCamColors.InkPrimary,
            textContentColor = PrecisionCamColors.InkSecondary,
            title = {
                Text(
                    text = stringResource(R.string.permission_audio_title),
                    style = PrecisionCamType.DisplayHero.copy(fontSize = 19.sp),
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.permission_audio_rationale),
                    style = PrecisionCamType.BodyPrimary,
                )
            },
            confirmButton = {
                Button(
                    onClick = onRequestAudioPermission,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrecisionCamColors.AccentVerified,
                        contentColor = PrecisionCamColors.SurfaceBase,
                    ),
                    modifier = Modifier.testTag("grant_audio_button"),
                ) {
                    Text(stringResource(R.string.action_grant_audio))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::onRecordSilentConfirmed,
                    modifier = Modifier.testTag("record_silent_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_record_silent),
                        color = PrecisionCamColors.AccentOverride,
                    )
                }
            },
        )
    }
}

@Composable
private fun ViewfinderStage(
    uiState: CameraUiState,
    viewModel: CameraViewModel,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    onRequestCameraPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onHaptic: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = uiState.cameraState
    val stageRatio = if (uiState.captureMode == CaptureMode.VIDEO || uiState.preferences.aspectRatio == AspectRatioOption.RATIO_16_9) {
        9f / 16f
    } else {
        3f / 4f
    }

    var stageSize by remember { mutableStateOf(IntSize.Zero) }
    var dragAccum by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .aspectRatio(stageRatio, matchHeightConstraintsFirst = false)
                .clip(RoundedCornerShape(10.dp))
                .background(PrecisionCamColors.SurfaceBase)
                .border(1.dp, PrecisionCamColors.BorderHairline, RoundedCornerShape(10.dp))
                .onSizeChanged { stageSize = it }
                .pointerInput(state.preview, uiState.zoomRatio, uiState.minZoomRatio, uiState.maxZoomRatio) {
                    if (state.preview != PreviewLifecycle.ACTIVE) return@pointerInput
                    detectTransformGestures { _, _, zoom, _ ->
                        if (zoom != 1f) {
                            viewModel.setZoomRatio(uiState.zoomRatio * zoom)
                        }
                    }
                }
                .pointerInput(state.preview, stageSize) {
                    if (state.preview != PreviewLifecycle.ACTIVE) return@pointerInput
                    detectTapGestures(
                        onTap = { offset ->
                            if (stageSize.width > 0 && stageSize.height > 0) {
                                viewModel.onViewfinderTap(
                                    xPx = offset.x,
                                    yPx = offset.y,
                                    widthPx = stageSize.width.toFloat(),
                                    heightPx = stageSize.height.toFloat(),
                                    lockAfAe = false,
                                )
                            }
                        },
                        onLongPress = { offset ->
                            if (stageSize.width > 0 && stageSize.height > 0) {
                                onHaptic(HapticFeedbackConstants.LONG_PRESS)
                                viewModel.onViewfinderTap(
                                    xPx = offset.x,
                                    yPx = offset.y,
                                    widthPx = stageSize.width.toFloat(),
                                    heightPx = stageSize.height.toFloat(),
                                    lockAfAe = true,
                                )
                            }
                        },
                    )
                }
                .pointerInput(state.preview) {
                    if (state.preview != PreviewLifecycle.ACTIVE) return@pointerInput
                    detectVerticalDragGestures(
                        onDragStart = { dragAccum = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            dragAccum += dragAmount
                            if (dragAccum > 80f) {
                                viewModel.toggleQuickSettings(expanded = true)
                                dragAccum = 0f
                            } else if (dragAccum < -80f) {
                                viewModel.toggleQuickSettings(expanded = false)
                                dragAccum = 0f
                            }
                        },
                    )
                }
                .testTag("viewfinder_stage"),
        ) {
            // Live CameraX PreviewView
            if (state.permissionGranted && !uiState.noCameraHardware && !state.thermalBlocked) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            previewStreamState.observe(lifecycleOwner) { streamState ->
                                viewModel.onPreviewStreamStateChanged(streamState == PreviewView.StreamState.STREAMING)
                            }
                            viewModel.attachPreviewHost(lifecycleOwner, this)
                        }
                    },
                    update = { pv ->
                        viewModel.attachPreviewHost(lifecycleOwner, pv)
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Optical Overlays when preview is ACTIVE
            if (state.preview == PreviewLifecycle.ACTIVE) {
                ViewfinderGridOverlay(mode = uiState.preferences.gridMode)

                if (uiState.preferences.spiritLevelEnabled) {
                    ElectronicSpiritLevelOverlay(rollDegrees = uiState.rollDegrees)
                }

                if (uiState.preferences.histogramEnabled && uiState.histogramBins.isNotEmpty() && uiState.captureMode != CaptureMode.VIDEO) {
                    LumaHistogramOverlay(
                        bins = uiState.histogramBins,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp),
                    )
                }

                // Live exposure border pulse (90ms, zero blackout)
                ExposureBorderPulseOverlay(pulseTick = uiState.exposurePulseTick)

                // Tap AF/AE Reticle + EV scrub buttons
                FocusReticleAndEvOverlay(
                    reticle = uiState.focusReticle,
                    evIndex = uiState.evIndex,
                    evCap = uiState.capabilities?.controls?.exposureCompensation?.descriptor,
                    onEvStepDelta = { delta -> viewModel.setExposureCompensationIndex(uiState.evIndex + delta) },
                    onUnlock = viewModel::unlockAfAe,
                )

                // Self-Timer large countdown readout
                if (uiState.timerCountdownRemaining > 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(PrecisionCamColors.ScrimTranslucent.copy(alpha = 0.4f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${uiState.timerCountdownRemaining}",
                            style = PrecisionCamType.DisplayHero.copy(fontSize = 72.sp, lineHeight = 76.sp),
                            color = PrecisionCamColors.AccentVerified,
                            modifier = Modifier.testTag("timer_countdown_text"),
                        )
                    }
                }

                // Zoom & Lens bar anchored at bottom of viewfinder stage
                ZoomAndLensBar(
                    zoomRatio = uiState.zoomRatio,
                    minZoom = uiState.minZoomRatio,
                    maxZoom = uiState.maxZoomRatio,
                    onSelectZoom = {
                        onHaptic(HapticFeedbackConstants.CLOCK_TICK)
                        viewModel.setZoomRatio(it)
                    },
                    onStepZoom = viewModel::stepZoom,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp),
                )
            }

            // Status Banner Toast (Polite LiveRegion)
            AnimatedVisibility(
                visible = uiState.statusBannerText != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp, start = 16.dp, end = 16.dp),
            ) {
                uiState.statusBannerText?.let { msg ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(PrecisionCamColors.ScrimHeavy)
                            .border(1.dp, PrecisionCamColors.BorderStrong, RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite }
                            .testTag("status_banner"),
                    ) {
                        Text(
                            text = msg,
                            style = PrecisionCamType.BodyCaption,
                            color = PrecisionCamColors.InkPrimary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            // Blocking / Transition Overlays (AWAITING_PERMISSION, DISCOVERING, BINDING, COOLING_DOWN, NO_CAMERA, ERROR)
            when {
                uiState.noCameraHardware -> {
                    RecoveryOverlayCard(
                        icon = Icons.Filled.CameraAlt,
                        iconTint = PrecisionCamColors.AccentOverride,
                        title = stringResource(R.string.state_no_camera_title),
                        body = stringResource(R.string.state_no_camera_body),
                        primaryLabel = stringResource(R.string.action_retry_camera),
                        onPrimaryClick = { viewModel.onForeground(state.permissionGranted) },
                    )
                }
                state.thermalBlocked || state.recovery == RecoveryState.COOLING_DOWN -> {
                    RecoveryOverlayCard(
                        icon = Icons.Filled.Thermostat,
                        iconTint = PrecisionCamColors.AccentRecording,
                        title = stringResource(R.string.state_cooling_down_title),
                        body = stringResource(R.string.state_cooling_down_body),
                        primaryLabel = null,
                        onPrimaryClick = null,
                    )
                }
                state.preview == PreviewLifecycle.AWAITING_PERMISSION || state.recovery == RecoveryState.PERMISSION_REQUIRED -> {
                    PermissionOverlayCard(
                        permanentlyDenied = uiState.cameraPermissionPermanentlyDenied,
                        onGrantClick = onRequestCameraPermission,
                        onOpenSettingsClick = onOpenAppSettings,
                    )
                }
                state.preview == PreviewLifecycle.DISCOVERING || state.preview == PreviewLifecycle.BINDING -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(PrecisionCamColors.ScrimHeavy),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(
                                color = PrecisionCamColors.AccentVerified,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(32.dp),
                            )
                            Text(
                                text = if (state.preview == PreviewLifecycle.DISCOVERING) {
                                    stringResource(R.string.state_discovering_camera)
                                } else {
                                    stringResource(R.string.state_binding_session)
                                },
                                style = PrecisionCamType.BodyCaption,
                                color = PrecisionCamColors.InkSecondary,
                            )
                        }
                    }
                }
                state.preview == PreviewLifecycle.ERROR -> {
                    val bodyText = when (state.recoveryError) {
                        CameraError.CAMERA_BUSY -> stringResource(R.string.state_error_camera_busy)
                        CameraError.CAMERA_DISCONNECTED -> stringResource(R.string.state_error_camera_disconnected)
                        CameraError.BIND_FAILED -> stringResource(R.string.state_error_bind_failed)
                        CameraError.STORAGE_FULL -> stringResource(R.string.state_error_storage_full)
                        else -> stringResource(R.string.state_error_generic)
                    }
                    RecoveryOverlayCard(
                        icon = Icons.Filled.ErrorOutline,
                        iconTint = PrecisionCamColors.AccentRecording,
                        title = "Camera Session Interrupted",
                        body = bodyText,
                        primaryLabel = stringResource(R.string.action_retry_camera),
                        onPrimaryClick = viewModel::onRetryCamera,
                        secondaryLabel = if (uiState.discoveredCameras.size > 1) stringResource(R.string.action_switch_primary) else null,
                        onSecondaryClick = if (uiState.discoveredCameras.size > 1) viewModel::switchToPrimaryCamera else null,
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionOverlayCard(
    permanentlyDenied: Boolean,
    onGrantClick: () -> Unit,
    onOpenSettingsClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PrecisionCamColors.ScrimHeavy)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 400.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(PrecisionCamColors.SurfaceElevated)
                .border(1.dp, PrecisionCamColors.BorderHairline, RoundedCornerShape(14.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.CameraAlt,
                contentDescription = null,
                tint = PrecisionCamColors.AccentVerified,
                modifier = Modifier.size(36.dp),
            )
            Text(
                text = stringResource(R.string.permission_camera_title),
                style = PrecisionCamType.DisplayHero,
                color = PrecisionCamColors.InkPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = if (permanentlyDenied) {
                    stringResource(R.string.permission_camera_permanently_denied)
                } else {
                    stringResource(R.string.permission_camera_rationale)
                },
                style = PrecisionCamType.BodyPrimary,
                color = PrecisionCamColors.InkSecondary,
                textAlign = TextAlign.Center,
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(PrecisionCamColors.SurfaceContainer)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = PrecisionCamColors.AccentPrecision,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.privacy_assurance_badge),
                    style = PrecisionCamType.BodyCaption,
                    color = PrecisionCamColors.AccentVerified,
                )
            }
            Button(
                onClick = if (permanentlyDenied) onOpenSettingsClick else onGrantClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrecisionCamColors.AccentVerified,
                    contentColor = PrecisionCamColors.SurfaceBase,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("grant_camera_permission_button"),
            ) {
                Text(
                    text = if (permanentlyDenied) {
                        stringResource(R.string.action_open_settings)
                    } else {
                        stringResource(R.string.action_grant_camera)
                    },
                    style = PrecisionCamType.TitleMode,
                )
            }
        }
    }
}

@Composable
private fun RecoveryOverlayCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: androidx.compose.ui.graphics.Color,
    title: String,
    body: String,
    primaryLabel: String?,
    onPrimaryClick: (() -> Unit)?,
    secondaryLabel: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PrecisionCamColors.ScrimHeavy)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 400.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(PrecisionCamColors.SurfaceElevated)
                .border(1.dp, PrecisionCamColors.BorderHairline, RoundedCornerShape(14.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(36.dp),
            )
            Text(
                text = title,
                style = PrecisionCamType.DisplayHero,
                color = PrecisionCamColors.InkPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = body,
                style = PrecisionCamType.BodyPrimary,
                color = PrecisionCamColors.InkSecondary,
                textAlign = TextAlign.Center,
            )
            if (primaryLabel != null && onPrimaryClick != null) {
                Button(
                    onClick = onPrimaryClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrecisionCamColors.AccentVerified,
                        contentColor = PrecisionCamColors.SurfaceBase,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("recovery_primary_button"),
                ) {
                    Text(text = primaryLabel, style = PrecisionCamType.TitleMode)
                }
            }
            if (secondaryLabel != null && onSecondaryClick != null) {
                OutlinedButton(
                    onClick = onSecondaryClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("recovery_secondary_button"),
                ) {
                    Text(
                        text = secondaryLabel,
                        style = PrecisionCamType.TitleMode,
                        color = PrecisionCamColors.InkPrimary,
                    )
                }
            }
        }
    }
}

private fun detectHasVibrator(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        mgr?.defaultVibrator?.hasVibrator() == true
    } else {
        @Suppress("DEPRECATION")
        val vib = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        vib?.hasVibrator() == true
    }
}
