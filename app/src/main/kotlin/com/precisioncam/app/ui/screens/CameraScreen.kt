package com.precisioncam.app.ui.screens

import android.content.Context
import android.os.Build
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.precisioncam.app.ui.components.LandscapeInstrumentRail
import com.precisioncam.app.ui.components.LumaHistogramOverlay
import com.precisioncam.app.ui.components.ModeSelectorStrip
import com.precisioncam.app.ui.components.PrecisionZoomDialOverlay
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
import com.precisioncam.core.camera.StillOutput
import com.precisioncam.core.device.Feature
import kotlin.math.abs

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
    var zoomDialExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.captureMode, uiState.activeCameraId) {
        zoomDialExpanded = false
    }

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

    val availableModes = remember(uiState.capabilities, uiState.cameraState.generation) {
        val caps = uiState.capabilities
        val gen = uiState.cameraState.generation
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

    fun swipeMode(direction: Int) {
        if (uiState.cameraState.video.busy || uiState.cameraState.photo.busy) return
        val idx = availableModes.indexOf(uiState.captureMode)
        if (idx < 0) return
        val target = (idx + direction).coerceIn(0, availableModes.lastIndex)
        if (target != idx) {
            triggerHaptic(HapticFeedbackConstants.CLOCK_TICK)
            viewModel.selectCaptureMode(availableModes[target])
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(PrecisionCamColors.PureBlack),
    ) {
        val isWideOrLandscape = maxWidth > maxHeight && maxWidth >= 560.dp

        if (isWideOrLandscape) {
            // Split Two-Handed Instrument Layout for Landscape & Tablets
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                LandscapeInstrumentRail(
                    uiState = uiState,
                    onCycleFlash = viewModel::cycleFlashOption,
                    onOpenProfileInspector = { viewModel.openSheet(ActiveSheet.PROFILE_INSPECTOR) },
                    onToggleVideoAudio = viewModel::toggleVideoAudioPreference,
                    onToggleQuickSettings = {
                        triggerHaptic(HapticFeedbackConstants.CLOCK_TICK)
                        viewModel.toggleQuickSettings()
                    },
                    onOpenSettings = { viewModel.openSheet(ActiveSheet.SETTINGS) },
                    onSelectMode = {
                        triggerHaptic(HapticFeedbackConstants.CLOCK_TICK)
                        viewModel.selectCaptureMode(it)
                    },
                    modifier = Modifier
                        .width(108.dp)
                        .fillMaxHeight(),
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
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
                            zoomDialExpanded = zoomDialExpanded,
                            onToggleZoomDial = { zoomDialExpanded = !zoomDialExpanded },
                            onDismissZoomDial = { zoomDialExpanded = false },
                            onSwipeMode = ::swipeMode,
                            onRequestCameraPermission = onRequestCameraPermission,
                            onOpenAppSettings = onOpenAppSettings,
                            onHaptic = ::triggerHaptic,
                            isLandscape = true,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    AnimatedVisibility(
                        visible = uiState.quickSettingsExpanded && !uiState.cameraState.video.busy,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        QuickSettingsTray(
                            uiState = uiState,
                            onCycleTimer = {
                                triggerHaptic(HapticFeedbackConstants.CLOCK_TICK)
                                viewModel.cycleTimerOption()
                            },
                            onSelectAspect = { aspect ->
                                triggerHaptic(HapticFeedbackConstants.CLOCK_TICK)
                                viewModel.updatePreferences { it.copy(aspectRatio = aspect) }
                            },
                            onCycleGrid = {
                                triggerHaptic(HapticFeedbackConstants.CLOCK_TICK)
                                val entries = GridOverlayMode.entries
                                val next = entries[(uiState.preferences.gridMode.ordinal + 1) % entries.size]
                                viewModel.updatePreferences { it.copy(gridMode = next) }
                            },
                            onToggleLevel = {
                                triggerHaptic(HapticFeedbackConstants.CLOCK_TICK)
                                viewModel.updatePreferences { it.copy(spiritLevelEnabled = !it.spiritLevelEnabled) }
                            },
                            onToggleHistogram = {
                                triggerHaptic(HapticFeedbackConstants.CLOCK_TICK)
                                viewModel.updatePreferences { it.copy(histogramEnabled = !it.histogramEnabled) }
                            },
                            onOpenProfileInspector = { viewModel.openSheet(ActiveSheet.PROFILE_INSPECTOR) },
                        )
                    }

                    AnimatedVisibility(
                        visible = uiState.captureMode == CaptureMode.PRO && !uiState.cameraState.video.busy,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        ProManualControlArc(
                            uiState = uiState,
                            onUpdatePro = viewModel::updateProSettings,
                        )
                    }
                }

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
                    modifier = Modifier
                        .width(104.dp)
                        .fillMaxHeight(),
                    vertical = true,
                )
            }
        } else {
            // Iconic Edge-to-Edge Full-Bleed Portrait Layout (iPhone Camera Style)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PrecisionCamColors.PureBlack)
                    .navigationBarsPadding(),
            ) {
                // Full-bleed Viewfinder Stage with Floating Top Bar Over Soft Vignette Gradient
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    ViewfinderStage(
                        uiState = uiState,
                        viewModel = viewModel,
                        lifecycleOwner = lifecycleOwner,
                        zoomDialExpanded = zoomDialExpanded,
                        onToggleZoomDial = { zoomDialExpanded = !zoomDialExpanded },
                        onDismissZoomDial = { zoomDialExpanded = false },
                        onSwipeMode = ::swipeMode,
                        onRequestCameraPermission = onRequestCameraPermission,
                        onOpenAppSettings = onOpenAppSettings,
                        onHaptic = ::triggerHaptic,
                        modifier = Modifier.fillMaxSize(),
                    )

                    // Soft top atmospheric gradient scrim behind floating Top Bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(108.dp)
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        PrecisionCamColors.PureBlack.copy(alpha = 0.72f),
                                        PrecisionCamColors.PureBlack.copy(alpha = 0.28f),
                                        Color.Transparent,
                                    ),
                                ),
                            ),
                    )

                    // Floating Top Bar & Retained Media Warning
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .statusBarsPadding(),
                    ) {
                        TopInstrumentBar(
                            uiState = uiState,
                            onCycleFlash = viewModel::cycleFlashOption,
                            onOpenProfileInspector = { viewModel.openSheet(ActiveSheet.PROFILE_INSPECTOR) },
                            onCycleTimer = viewModel::cycleTimerOption,
                            onToggleVideoAudio = viewModel::toggleVideoAudioPreference,
                            onResetEv = viewModel::resetExposureCompensation,
                            onToggleQuickSettings = {
                                triggerHaptic(HapticFeedbackConstants.CLOCK_TICK)
                                viewModel.toggleQuickSettings()
                            },
                            onOpenSettings = { viewModel.openSheet(ActiveSheet.SETTINGS) },
                        )

                        if (uiState.privateInventory.unexportedPrivateMediaCount > 0) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 4.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(PrecisionCamColors.GlassSurfaceActive)
                                    .border(0.75.dp, PrecisionCamColors.AccentOverride, RoundedCornerShape(10.dp))
                                    .clickable { viewModel.openSheet(ActiveSheet.REVIEW) }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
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
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = "${uiState.privateInventory.unexportedPrivateMediaCount} capture(s) in private storage",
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
                    }
                }

                // Expandable iPhone Quick Controls Strip above Mode Carousel
                AnimatedVisibility(
                    visible = uiState.quickSettingsExpanded && !uiState.cameraState.video.busy,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    QuickSettingsTray(
                        uiState = uiState,
                        onCycleTimer = {
                            triggerHaptic(HapticFeedbackConstants.CLOCK_TICK)
                            viewModel.cycleTimerOption()
                        },
                        onSelectAspect = { aspect ->
                            triggerHaptic(HapticFeedbackConstants.CLOCK_TICK)
                            viewModel.updatePreferences { it.copy(aspectRatio = aspect) }
                        },
                        onCycleGrid = {
                            triggerHaptic(HapticFeedbackConstants.CLOCK_TICK)
                            val entries = GridOverlayMode.entries
                            val next = entries[(uiState.preferences.gridMode.ordinal + 1) % entries.size]
                            viewModel.updatePreferences { it.copy(gridMode = next) }
                        },
                        onToggleLevel = {
                            triggerHaptic(HapticFeedbackConstants.CLOCK_TICK)
                            viewModel.updatePreferences { it.copy(spiritLevelEnabled = !it.spiritLevelEnabled) }
                        },
                        onToggleHistogram = {
                            triggerHaptic(HapticFeedbackConstants.CLOCK_TICK)
                            viewModel.updatePreferences { it.copy(histogramEnabled = !it.histogramEnabled) }
                        },
                        onOpenProfileInspector = { viewModel.openSheet(ActiveSheet.PROFILE_INSPECTOR) },
                    )
                }

                // Studio Pro Manual Telemetry Strip (in PRO mode)
                AnimatedVisibility(
                    visible = uiState.captureMode == CaptureMode.PRO && !uiState.cameraState.video.busy,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    ProManualControlArc(
                        uiState = uiState,
                        onUpdatePro = viewModel::updateProSettings,
                    )
                }

                // Iconic Magnetic Gold Mode Carousel
                ModeSelectorStrip(
                    uiState = uiState,
                    onSelectMode = {
                        triggerHaptic(HapticFeedbackConstants.CLOCK_TICK)
                        viewModel.selectCaptureMode(it)
                    },
                )

                // Iconic Machined Capture Deck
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

    // In-context Microphone Permission Dialog for Video Mode
    if (uiState.showAudioPermissionDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissAudioDialog,
            containerColor = PrecisionCamColors.SurfaceElevated,
            titleContentColor = PrecisionCamColors.InkPrimary,
            textContentColor = PrecisionCamColors.InkSecondary,
            shape = RoundedCornerShape(20.dp),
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
                        containerColor = PrecisionCamColors.OpticalGold,
                        contentColor = PrecisionCamColors.PureBlack,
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
                        color = PrecisionCamColors.InkPrimary,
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
    zoomDialExpanded: Boolean,
    onToggleZoomDial: () -> Unit,
    onDismissZoomDial: () -> Unit,
    onSwipeMode: (Int) -> Unit,
    onRequestCameraPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onHaptic: (Int) -> Unit,
    modifier: Modifier = Modifier,
    isLandscape: Boolean = false,
) {
    val state = uiState.cameraState
    val isFull16x9 = isLandscape || uiState.captureMode == CaptureMode.VIDEO || uiState.preferences.aspectRatio == AspectRatioOption.RATIO_16_9

    var stageSize by remember { mutableStateOf(IntSize.Zero) }
    val latestZoom by rememberUpdatedState(uiState.zoomRatio)
    val latestZoomDialExpanded by rememberUpdatedState(zoomDialExpanded)
    val latestOnDismissZoomDial by rememberUpdatedState(onDismissZoomDial)
    val latestOnSwipeMode by rememberUpdatedState(onSwipeMode)
    val latestOnHaptic by rememberUpdatedState(onHaptic)
    val latestStageSize by rememberUpdatedState(stageSize)
    var previewHostRef by remember { mutableStateOf<PreviewView?>(null) }

    DisposableEffect(previewHostRef) {
        val pv = previewHostRef
        onDispose {
            if (pv != null) {
                viewModel.detachPreviewHost(pv)
            }
        }
    }

    Box(
        modifier = modifier.background(PrecisionCamColors.PureBlack),
        contentAlignment = Alignment.Center,
    ) {
        val frameModifier = if (isFull16x9) {
            Modifier.fillMaxSize()
        } else {
            Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f, matchHeightConstraintsFirst = false)
                .clip(RoundedCornerShape(14.dp))
        }

        val isPreviewActive = state.preview == PreviewLifecycle.ACTIVE

        Box(
            modifier = frameModifier
                .background(PrecisionCamColors.SurfaceBase)
                .onSizeChanged { stageSize = it }
                .pointerInput(isPreviewActive) {
                    if (!isPreviewActive) return@pointerInput
                    detectTapGestures(
                        onTap = { offset ->
                            if (latestZoomDialExpanded) {
                                latestOnDismissZoomDial()
                                return@detectTapGestures
                            }
                            val sz = latestStageSize
                            if (sz.width > 0 && sz.height > 0) {
                                viewModel.onViewfinderTap(
                                    xPx = offset.x,
                                    yPx = offset.y,
                                    widthPx = sz.width.toFloat(),
                                    heightPx = sz.height.toFloat(),
                                    lockAfAe = false,
                                )
                            }
                        },
                        onLongPress = { offset ->
                            val sz = latestStageSize
                            if (sz.width > 0 && sz.height > 0) {
                                latestOnHaptic(HapticFeedbackConstants.LONG_PRESS)
                                viewModel.onViewfinderTap(
                                    xPx = offset.x,
                                    yPx = offset.y,
                                    widthPx = sz.width.toFloat(),
                                    heightPx = sz.height.toFloat(),
                                    lockAfAe = true,
                                )
                            }
                        },
                    )
                }
                .pointerInput(isPreviewActive) {
                    if (!isPreviewActive) return@pointerInput
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var isPinching = false
                        var totalDx = 0f
                        var totalDy = 0f
                        var axisLocked = 0 // 0=none, 1=horizontal, 2=vertical
                        var quickDrawerTriggered = false

                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.size >= 2) {
                                isPinching = true
                                val zoomChange = event.calculateZoom()
                                if (zoomChange != 1f) {
                                    viewModel.setZoomRatio(latestZoom * zoomChange)
                                    event.changes.forEach { it.consume() }
                                }
                            } else if (!isPinching && pressed.size == 1) {
                                val change = pressed.first()
                                if (!change.isConsumed) {
                                    val delta = change.position - change.previousPosition
                                    totalDx += delta.x
                                    totalDy += delta.y
                                    if (axisLocked == 0 && (abs(totalDx) > 24f || abs(totalDy) > 24f)) {
                                        axisLocked = if (abs(totalDx) >= abs(totalDy)) 1 else 2
                                    }
                                    if (axisLocked == 2 && !quickDrawerTriggered) {
                                        if (totalDy < -85f) {
                                            viewModel.toggleQuickSettings(expanded = true)
                                            quickDrawerTriggered = true
                                            change.consume()
                                        } else if (totalDy > 85f) {
                                            viewModel.toggleQuickSettings(expanded = false)
                                            quickDrawerTriggered = true
                                            change.consume()
                                        }
                                    }
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        if (!isPinching && axisLocked == 1) {
                            if (totalDx < -95f) {
                                latestOnSwipeMode(1)
                            } else if (totalDx > 95f) {
                                latestOnSwipeMode(-1)
                            }
                        }
                    }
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
                            previewHostRef = this
                            viewModel.attachPreviewHost(lifecycleOwner, this)
                        }
                    },
                    update = { pv ->
                        previewHostRef = pv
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
                            .padding(top = if (isFull16x9) 92.dp else 12.dp, end = 12.dp),
                    )
                }

                ExposureBorderPulseOverlay(pulseTick = uiState.exposurePulseTick)

                FocusReticleAndEvOverlay(
                    reticle = uiState.focusReticle,
                    evIndex = uiState.evIndex,
                    evCap = uiState.capabilities?.controls?.exposureCompensation?.descriptor,
                    onEvSetIndex = viewModel::setExposureCompensationIndex,
                    onUnlock = viewModel::unlockAfAe,
                )

                // Self-Timer Countdown
                if (uiState.timerCountdownRemaining > 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(PrecisionCamColors.PureBlack.copy(alpha = 0.35f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${uiState.timerCountdownRemaining}",
                            style = PrecisionCamType.DisplayHero.copy(fontSize = 80.sp, lineHeight = 84.sp),
                            color = PrecisionCamColors.OpticalGold,
                            modifier = Modifier.testTag("timer_countdown_text"),
                        )
                    }
                }

                // Soft bottom vignette behind floating Zoom Pill / Zoom Dial
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    PrecisionCamColors.PureBlack.copy(alpha = 0.62f),
                                ),
                            ),
                        ),
                )

                // Floating Lens Cluster OR Expanded Precision Zoom Dial
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    if (zoomDialExpanded) {
                        PrecisionZoomDialOverlay(
                            zoomRatio = uiState.zoomRatio,
                            minZoom = uiState.minZoomRatio,
                            maxZoom = uiState.maxZoomRatio,
                            onZoomChange = viewModel::setZoomRatio,
                            onDismiss = onDismissZoomDial,
                        )
                    } else {
                        ZoomAndLensBar(
                            zoomRatio = uiState.zoomRatio,
                            minZoom = uiState.minZoomRatio,
                            maxZoom = uiState.maxZoomRatio,
                            onSelectZoom = {
                                onHaptic(HapticFeedbackConstants.CLOCK_TICK)
                                viewModel.setZoomRatio(it)
                            },
                            onToggleZoomDial = {
                                onHaptic(HapticFeedbackConstants.CLOCK_TICK)
                                onToggleZoomDial()
                            },
                        )
                    }
                }
            }

            // Top-Center Banners: Transient Toast OR Persistent Hardware Capability Notice
            val topBannerPadding = if (isFull16x9 && !isLandscape) 96.dp else 14.dp
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = topBannerPadding, start = 16.dp, end = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AnimatedVisibility(
                    visible = uiState.statusBannerText != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    uiState.statusBannerText?.let { msg ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(PrecisionCamColors.GlassSurfaceActive)
                                .border(0.75.dp, PrecisionCamColors.GlassBorder, RoundedCornerShape(18.dp))
                                .padding(horizontal = 14.dp, vertical = 7.dp)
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

                AnimatedVisibility(
                    visible = uiState.capabilityNotice != null && state.preview == PreviewLifecycle.ACTIVE,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    uiState.capabilityNotice?.let { notice ->
                        val borderColor = if (notice.isWarning) PrecisionCamColors.AccentOverride else PrecisionCamColors.GlassBorder
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(PrecisionCamColors.GlassSurfaceActive)
                                .border(0.75.dp, borderColor, RoundedCornerShape(16.dp))
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                .testTag("capability_notice_banner"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = notice.message,
                                style = PrecisionCamType.BodyCaption,
                                color = if (notice.isWarning) PrecisionCamColors.AccentOverride else PrecisionCamColors.InkPrimary,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (notice.actionLabel != null) {
                                Text(
                                    text = notice.actionLabel,
                                    style = PrecisionCamType.TelemetryLabel,
                                    color = PrecisionCamColors.OpticalGold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { viewModel.selectStillOutput(StillOutput.JPEG) }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                        .testTag("capability_notice_action"),
                                )
                            }
                        }
                    }
                }
            }

            // Blocking / Recovery States
            when {
                uiState.noCameraHardware -> {
                    RecoveryOverlayCard(
                        icon = Icons.Filled.CameraAlt,
                        iconTint = PrecisionCamColors.OpticalGold,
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
                            .background(PrecisionCamColors.PureBlack.copy(alpha = 0.85f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(
                                color = PrecisionCamColors.OpticalGold,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(30.dp),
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
                .widthIn(max = 380.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(PrecisionCamColors.SurfaceElevated)
                .border(0.75.dp, PrecisionCamColors.GlassBorder, RoundedCornerShape(22.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.CameraAlt,
                contentDescription = null,
                tint = PrecisionCamColors.OpticalGold,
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
                    .clip(RoundedCornerShape(12.dp))
                    .background(PrecisionCamColors.SurfaceContainer)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = PrecisionCamColors.AccentPrecision,
                    modifier = Modifier.size(15.dp),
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
                    containerColor = PrecisionCamColors.OpticalGold,
                    contentColor = PrecisionCamColors.PureBlack,
                ),
                shape = RoundedCornerShape(14.dp),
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
    iconTint: Color,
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
                .widthIn(max = 380.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(PrecisionCamColors.SurfaceElevated)
                .border(0.75.dp, PrecisionCamColors.GlassBorder, RoundedCornerShape(22.dp))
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
                        containerColor = PrecisionCamColors.OpticalGold,
                        contentColor = PrecisionCamColors.PureBlack,
                    ),
                    shape = RoundedCornerShape(14.dp),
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
                    shape = RoundedCornerShape(14.dp),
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
