package com.precisioncam.app.ui

import android.graphics.Bitmap
import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.LifecycleOwner
import com.precisioncam.app.BuildConfig
import com.precisioncam.app.R
import com.precisioncam.app.camera.*
import com.precisioncam.app.feedback.FeedbackReport
import com.precisioncam.app.media.PhotoThumbnail
import com.precisioncam.app.media.RetainedPhoto
import com.precisioncam.app.media.RetainedVideo
import com.precisioncam.core.camera.*
import com.precisioncam.core.device.Feature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable fun CameraScreen(controller: CameraCoordinator, owner: LifecycleOwner,
    requestPermission: () -> Unit, settings: () -> Unit, review: (Uri) -> Unit,
    save: (String) -> Unit, export: (RetainedPhoto) -> Unit, shareFeedback: (String) -> Unit,
    requestAudioPermission: () -> Unit, exportVideo: (RetainedVideo) -> Unit) {
    val model = controller.ui
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val zoomLabel = stringResource(R.string.zoom_control)
    val evLabel = stringResource(R.string.ev_control)
    val gridLabel = stringResource(R.string.grid_label)
    val resetEvLabel = stringResource(R.string.ev_reset)
    val view = LocalView.current
    var retainedOpen by remember { mutableStateOf(false) }
    var trayOpen by remember { mutableStateOf(false) }
    var infoOpen by remember { mutableStateOf(false) }
    var feedbackOpen by remember { mutableStateOf(false) }
    var labOpen by remember { mutableStateOf(false) }
    var modesOpen by remember { mutableStateOf(false) }
    var videoSettingsOpen by remember { mutableStateOf(false) }
    var videosOpen by remember { mutableStateOf(false) }
    var labEnabled by remember { mutableStateOf(false) }
    var labTelemetry by remember { mutableStateOf(false) }
    var zoomOpen by remember { mutableStateOf(false) }
    var evOpen by remember { mutableStateOf(false) }
    var grid by rememberSaveable { mutableStateOf(false) }
    var desiredZoom by remember(model.camera.generation) { mutableStateOf<Float?>(null) }
    var desiredEv by remember(model.camera.generation) { mutableStateOf<Int?>(null) }
    val current = model.camera.generation
    val ready = model.camera.preview == PreviewLifecycle.ACTIVE && model.permission == CameraPermission.GRANTED && !model.camera.thermalBlocked
    val controlInput = ready && !model.camera.photo.busy && !model.captureInFlight && !model.ioBusy && !model.recording.storageBusy &&
        model.camera.video.phase !in setOf(com.precisioncam.core.video.RecordingState.STARTING, com.precisioncam.core.video.RecordingState.FINALIZING)
    val canDispatch = controlInput && !model.controlsBusy
    val interactive = canDispatch && desiredZoom == null && desiredEv == null
    val zoom = current?.let { model.capabilities?.controls?.zoom?.availableFor(it) }
    val ev = current?.let { model.capabilities?.controls?.exposureCompensation?.availableFor(it) }
    val flash = model.camera.mode == CameraMode.PHOTO && current?.let { model.capabilities?.supports(Feature.FLASH, it) } == true
    // Coalesce gesture events while CameraX acknowledges the preceding command; no command flood or stale-generation replay.
    LaunchedEffect(desiredZoom, desiredEv, canDispatch) {
        if (canDispatch) {
            val exposure = desiredEv
            val ratio = desiredZoom
            if (exposure != null) { desiredEv = null; controller.setExposure(exposure) }
            else if (ratio != null) { desiredZoom = null; controller.setZoom(ratio) }
        }
    }
    LaunchedEffect(model.camera.generation, ready) { zoomOpen = false; evOpen = false; desiredZoom = null; desiredEv = null }
    val thumbnailUri = model.lastPublished ?: model.retained.firstOrNull { it.decodable }?.let { controller.privateViewUri(it.token) }
    var thumbnail by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(thumbnailUri) {
        thumbnail = null
        if (thumbnailUri != null) thumbnail = withContext(Dispatchers.IO) { PhotoThumbnail.load(context.applicationContext, thumbnailUri) }
    }
    var noticeVisible by remember { mutableStateOf(false) }
    val urgent = model.notice in setOf(CameraNotice.RETAINED, CameraNotice.STORAGE_FULL, CameraNotice.SAVE_FAILED, CameraNotice.CONTROL_FAILED)
    LaunchedEffect(model.notice, model.camera.photo.exposure, model.ioBusy) {
        noticeVisible = model.notice != CameraNotice.READY
        if (!urgent) { delay(3_500); noticeVisible = false }
    }
    BackHandler(trayOpen || zoomOpen || evOpen) { trayOpen = false; zoomOpen = false; evOpen = false }
    BackHandler(model.camera.video.busy && !trayOpen && !zoomOpen && !evOpen) { controller.stopVideo() }
    val haptic = { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); Unit }
    BoxWithConstraints(Modifier.fillMaxSize().background(CamColors.Base).safeDrawingPadding()) {
        val landscape = maxWidth > maxHeight
        val deck: @Composable () -> Unit = {
            if (model.camera.mode == CameraMode.VIDEO) VideoCaptureDeck(model, controller, landscape, ready) {
                if (model.recording.retained.isNotEmpty()) videosOpen = true else model.recording.lastPublished?.let(review)
            } else
            CaptureDeck(landscape, interactive, model.camera.photo.busy || model.captureInFlight,
                model.camera.photo.saving == MediaSavingState.WRITING || model.ioBusy,
                thumbnailUri != null || model.retained.isNotEmpty(), model.retained.isNotEmpty(), thumbnail, model.choices.size,
                shutter = { haptic(); controller.takePhoto() },
                review = { if (model.retained.isNotEmpty()) retainedOpen = true else thumbnailUri?.let(review) },
                switch = { haptic(); controller.switchCamera() })
        }
        val stage: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize()) {
                CameraViewfinder(controller, owner, model, landscape, ready, interactive, grid, zoom, ev,
                    zoomRequest = { if (controlInput) desiredZoom = it }, evRequest = { if (controlInput) desiredEv = it },
                    openSettings = { trayOpen = true; zoomOpen = false; evOpen = false }) {
                    CameraRecovery(model, requestPermission, settings, controller::retry)
                }
                if (model.camera.mode == CameraMode.VIDEO) Box(Modifier.align(Alignment.TopCenter).padding(12.dp)) { VideoStatus(model) }
                if (model.camera.mode == CameraMode.PHOTO && BuildConfig.EXPERIMENTAL_BUILD && labEnabled && labTelemetry && ready && !noticeVisible && !urgent && !model.camera.photo.busy && !model.ioBusy)
                    Box(Modifier.align(Alignment.TopCenter).padding(12.dp)) {
                        BoundResolutionTelemetry(model.photoDimensions?.width ?: 0, model.photoDimensions?.height ?: 0)
                    }
                if (ready && model.camera.mode == CameraMode.PHOTO) Box(Modifier.align(Alignment.TopCenter).padding(horizontal = 16.dp, vertical = 12.dp)) {
                    AnimatedVisibility(!urgent && (noticeVisible || model.camera.photo.busy || model.ioBusy), enter = fadeIn(), exit = fadeOut()) {
                        Text(cameraNotice(model), color = CamColors.Ink, fontSize = 12.sp,
                            modifier = Modifier.background(CamColors.Glass, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 8.dp)
                                .semantics { liveRegion = LiveRegionMode.Polite })
                    }
                }
                if (ready) Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (model.camera.mode == CameraMode.PHOTO && model.camera.photo.outcome is CaptureOutcome.Failed) Text(stringResource(R.string.capture_failed_status), color = CamColors.Alert,
                        fontSize = 12.sp, modifier = Modifier.background(CamColors.Glass, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 8.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite })
                    AnimatedVisibility(urgent && model.camera.mode == CameraMode.PHOTO, enter = fadeIn(), exit = fadeOut()) {
                        Text(cameraNotice(model), color = if (urgent) CamColors.Amber else CamColors.Ink,
                            fontSize = 12.sp, modifier = Modifier.background(CamColors.Glass, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 8.dp)
                                .semantics { liveRegion = LiveRegionMode.Polite })
                    }
                    if (zoom != null && zoom.maxRatio > zoom.minRatio) {
                        Box(Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).background(CamColors.Glass, CircleShape)
                            .border(1.dp, CamColors.Hairline, CircleShape).clickable(enabled = ready, role = Role.Button) { zoomOpen = !zoomOpen; evOpen = false; trayOpen = false }
                            .semantics { contentDescription = "Zoom ${model.zoom}" }, contentAlignment = Alignment.Center) {
                            Text(String.format(locale, "%.1f×", model.zoom), style = CamTelemetry, color = CamColors.Gold)
                        }
                    }
                    AnimatedVisibility(zoomOpen && zoom != null) {
                        Column(Modifier.widthIn(max = 320.dp).background(CamColors.Glass, RoundedCornerShape(20.dp)).padding(12.dp)) {
                            Text(stringResource(R.string.zoom_truth), color = CamColors.Secondary, fontSize = 11.sp)
                            if (zoom != null) Slider(value = (desiredZoom ?: model.zoom).coerceIn(zoom.minRatio.toFloat(), zoom.maxRatio.toFloat()),
                                onValueChange = { desiredZoom = it }, valueRange = zoom.minRatio.toFloat()..zoom.maxRatio.toFloat(),
                                modifier = Modifier.clearAndSetSemantics {
                                    contentDescription = zoomLabel
                                    progressBarRangeInfo = ProgressBarRangeInfo(model.zoom, zoom.minRatio.toFloat()..zoom.maxRatio.toFloat())
                                    setProgress { desiredZoom = it.coerceIn(zoom.minRatio.toFloat(), zoom.maxRatio.toFloat()); true }
                                })
                        }
                    }
                    AnimatedVisibility(evOpen && ev != null) {
                        Column(Modifier.widthIn(max = 280.dp).background(CamColors.Glass, RoundedCornerShape(20.dp)).padding(12.dp)) {
                            Text(stringResource(R.string.ev_control), color = CamColors.Secondary, fontSize = 12.sp)
                            if (ev != null) Slider(value = (desiredEv ?: model.ev).toFloat(), onValueChange = { desiredEv = it.roundToInt() },
                                valueRange = ev.minIndex.toFloat()..ev.maxIndex.toFloat(), steps = (ev.maxIndex - ev.minIndex - 1).coerceAtLeast(0),
                                modifier = Modifier.clearAndSetSemantics {
                                    contentDescription = evLabel
                                    progressBarRangeInfo = ProgressBarRangeInfo(model.ev.toFloat(), ev.minIndex.toFloat()..ev.maxIndex.toFloat(), (ev.maxIndex - ev.minIndex - 1).coerceAtLeast(0))
                                    setProgress { desiredEv = it.roundToInt().coerceIn(ev.minIndex, ev.maxIndex); true }
                                })
                        }
                    }
                }
                AnimatedVisibility(trayOpen, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
                    Column(Modifier.fillMaxWidth().heightIn(max = if (landscape) 240.dp else 360.dp).background(CamColors.Glass, RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
                        .padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.quick_settings), style = MaterialTheme.typography.titleMedium)
                            CamIconButton(stringResource(R.string.close_panel), CameraGlyph.CLOSE) { trayOpen = false }
                        }
                        // Dismiss stays visible when accessibility focus scrolls the settings body.
                        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { grid = !grid }
                            .clearAndSetSemantics {
                                contentDescription = gridLabel; role = Role.Switch
                                toggleableState = if (grid) ToggleableState.On else ToggleableState.Off
                                onClick { grid = !grid; true }
                            }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.grid_label))
                            Switch(grid, onCheckedChange = null)
                        }
                        if (landscape) {
                            // Keep the secondary actions in view on short, wide windows.
                            // The enclosing scroll remains available for larger accessibility fonts.
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                if (ev != null) TextButton(modifier = Modifier.weight(1f), onClick = { evOpen = true; zoomOpen = false; trayOpen = false }) { Text(stringResource(R.string.ev_control)) }
                                TextButton(modifier = Modifier.weight(1f), onClick = { trayOpen = false; infoOpen = true }) { Text(stringResource(R.string.technical_info)) }
                                TextButton(modifier = Modifier.weight(1f), onClick = { trayOpen = false; feedbackOpen = true }) { Text(stringResource(R.string.feedback_title)) }
                            }
                        } else {
                            if (ev != null) TextButton(onClick = { evOpen = true; zoomOpen = false; trayOpen = false }) { Text(stringResource(R.string.ev_control)) }
                            TextButton(onClick = { trayOpen = false; infoOpen = true }) { CamIcon(CameraGlyph.INFO); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.technical_info)) }
                            TextButton(onClick = { trayOpen = false; feedbackOpen = true }) { Text(stringResource(R.string.feedback_title)) }
                        }
                        if (BuildConfig.EXPERIMENTAL_BUILD) TextButton(onClick = { trayOpen = false; labOpen = true }) { Text(stringResource(R.string.lab_settings)) }
                        if (model.camera.mode == CameraMode.VIDEO) TextButton(onClick = { trayOpen = false; videoSettingsOpen = true }) { Text("Video settings") }
                        }
                    }
                }
            }
        }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                if (flash) CamIconButton(stringResource(if (model.flashOn) R.string.flash_on else R.string.flash_off),
                    if (model.flashOn) CameraGlyph.FLASH else CameraGlyph.FLASH_OFF, enabled = interactive, color = if (model.flashOn) CamColors.Gold else CamColors.Ink) { haptic(); controller.toggleFlash() }
                else Spacer(Modifier.size(48.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (BuildConfig.EXPERIMENTAL_BUILD) Text(stringResource(R.string.lab_build_label), color = CamColors.Amber, style = CamTelemetry, fontSize = 11.sp)
                    CamIconButton(stringResource(R.string.quick_settings), CameraGlyph.CHEVRON) { trayOpen = !trayOpen; zoomOpen = false; evOpen = false }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (model.retained.isNotEmpty()) {
                        val label = pluralStringResource(R.plurals.unexported_count, model.retained.size, model.retained.size)
                        CamIconButton(label, CameraGlyph.ARCHIVE, color = CamColors.Amber) { retainedOpen = true }
                    }
                    if (ev != null) TextButton(onClick = { if (model.ev != 0) desiredEv = 0 else { evOpen = !evOpen; zoomOpen = false; trayOpen = false } },
                        enabled = ready, modifier = Modifier.height(48.dp).semantics { contentDescription = if (model.ev == 0) evLabel else resetEvLabel }) {
                        if (model.ev == 0) CamIcon(CameraGlyph.SUN)
                        else Text(String.format(locale, "%+.1f", ev.evAt(model.ev)), style = CamTelemetry, color = CamColors.Amber)
                    } else Spacer(Modifier.size(48.dp))
                }
            }
            ModeNavigation(model, controller::selectMode) { modesOpen = true }
            if (landscape) Row(Modifier.weight(1f)) { Box(Modifier.weight(1f)) { stage() }; deck() }
            else { Box(Modifier.weight(1f)) { stage() }; deck() }
        }
    }
    if (retainedOpen) RetainedMediaPanel(controller, model, review, save, export) { retainedOpen = false }
    if (modesOpen) ModeLibrary { modesOpen = false }
    if (videoSettingsOpen) VideoSettings(model, controller, requestAudioPermission) { videoSettingsOpen = false }
    if (videosOpen) RetainedVideoPanel(model, controller, review, exportVideo) { videosOpen = false }
    if (infoOpen) TechnicalPanel(model, remember(current) { controller.previewResponsiveness() }) { infoOpen = false }
    if (feedbackOpen) FeedbackPanel(model, shareFeedback) { feedbackOpen = false }
    if (BuildConfig.EXPERIMENTAL_BUILD && labOpen) LaboratoryPanel(model, labEnabled, labTelemetry,
        enable = { labEnabled = it; if (!it) labTelemetry = false }, telemetry = { labTelemetry = it }) { labOpen = false }
}

@Composable private fun TechnicalPanel(model: CameraUiState, responsiveness: PreviewResponsiveness?, dismiss: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text(stringResource(R.string.technical_info)) }, text = {
        Column(Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("${stringResource(R.string.app_title)} ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            Text(stringResource(R.string.alpha_notice), color = CamColors.Secondary)
            Text(if (model.camera.mode == CameraMode.PHOTO) stringResource(R.string.natural_jpeg) else "VIDEO · CameraX Recorder · SDR", color = CamColors.Sage)
            if (model.camera.mode == CameraMode.VIDEO) {
                Text("Advertised qualities: ${model.recording.qualities.joinToString()}. Selected: ${model.recording.selectedQuality ?: "unknown"}. No frame rate or stabilization qualification.")
                model.recording.measurement?.let { video -> Text("Last validated MP4: ${video.width} × ${video.height}; rotation ${video.rotation}°; ${video.durationMillis} ms; ${video.bytes} bytes; audio track ${video.hasAudio}; codec ${video.videoMime}.") }
            }
            Text("FIT_CENTER · no UI crop. Optical framing must be checked against the saved photo.")
            Text("Preview ${model.previewDimensions?.let { "${it.width} × ${it.height}" } ?: "unknown"}; JPEG ${model.photoDimensions?.let { "${it.width} × ${it.height}" } ?: "unknown"}.")
            Text("Ordinary JPEG request ${model.requestedPhotoDimensions?.let { "${it.width} × ${it.height}" } ?: "unknown"}; exploration ceiling 12.9 MP. Advertised high-resolution sizes are discovery only, not an enabled mode.")
            Text("The front preview can be mirrored while the saved JPEG is unmirrored. Compare framing and orientation before relying on it.")
            Text("Preview responsiveness snapshot (independent of shutter). UI callbacks and sensor results are separate proxies, not displayed frame rate.")
            responsiveness?.let { Text(remember(it) { FeedbackReport.previewCadence(it).toString(2) }, style = CamTelemetry.copy(fontSize = 11.sp)) }
            model.camera.generation?.let { current ->
                Text(stringResource(when (model.capabilities?.facing) {
                    com.precisioncam.core.device.Facing.FRONT -> R.string.front_camera
                    com.precisioncam.core.device.Facing.BACK -> R.string.rear_camera
                    else -> R.string.other_camera
                }))
                model.capabilities?.controls?.focus?.availableFor(current)?.let { Text("Focus: ${it.type}; minimum distance: ${it.minimumFocusDistanceDiopters ?: "unknown"} diopters. This is an advertised limit, not a measured subject distance.") }
            }
            Text("Last Photo capture (not a quality score)", style = MaterialTheme.typography.titleSmall)
            val value = model.measurements
            if (value == null) Text("No measurements in this session.")
            else Text(remember(value) { FeedbackReport.create(model, "", true, false).let { org.json.JSONObject(it).getJSONObject("last_capture_measurements").toString(2) } }, style = CamTelemetry.copy(fontSize = 11.sp))
        }
    }, confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.close_panel)) } })
}

@Composable private fun FeedbackPanel(model: CameraUiState, share: (String) -> Unit, dismiss: () -> Unit) {
    var description by remember { mutableStateOf("") }
    var include by remember { mutableStateOf(false) }
    val tablet = LocalConfiguration.current.smallestScreenWidthDp >= 600
    val report = remember(model.measurements, model.notice, model.camera.photo.outcome, description, include, tablet) { FeedbackReport.create(model, description, include, tablet) }
    val includeLabel = stringResource(R.string.feedback_metrics)
    AlertDialog(onDismissRequest = dismiss, title = { Text(stringResource(R.string.feedback_title)) }, text = {
        Column(Modifier.heightIn(max = 450.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.feedback_privacy), color = CamColors.Secondary)
            OutlinedTextField(description, { description = it.take(2_000) }, label = { Text(stringResource(R.string.feedback_description)) }, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { include = !include }
                .clearAndSetSemantics {
                    contentDescription = includeLabel; role = Role.Checkbox
                    toggleableState = if (include) ToggleableState.On else ToggleableState.Off
                    onClick { include = !include; true }
                }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(include, null); Text(includeLabel)
            }
            Text(report, style = CamTelemetry.copy(fontSize = 11.sp))
        }
    }, confirmButton = { TextButton(onClick = { share(report) }) { Text(stringResource(R.string.feedback_share)) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.close_panel)) } })
}
