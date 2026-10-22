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
    val view = LocalView.current
    val zoomLabel = stringResource(R.string.zoom_control)
    val evLabel = stringResource(R.string.ev_control)
    var retainedOpen by remember { mutableStateOf(false) }
    var trayOpen by remember { mutableStateOf(false) }
    var infoOpen by remember { mutableStateOf(false) }
    var feedbackOpen by remember { mutableStateOf(false) }
    var labOpen by remember { mutableStateOf(false) }
    var modesOpen by remember { mutableStateOf(false) }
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
    LaunchedEffect(desiredZoom, desiredEv, canDispatch) {
        if (canDispatch) {
            val exposure = desiredEv; val ratio = desiredZoom
            if (exposure != null) { desiredEv = null; controller.setExposure(exposure) }
            else if (ratio != null) { desiredZoom = null; controller.setZoom(ratio) }
        }
    }
    LaunchedEffect(current, ready) { zoomOpen = false; evOpen = false; desiredZoom = null; desiredEv = null }
    LaunchedEffect(model.camera.video.busy) {
        if (model.camera.video.busy) { trayOpen = false; modesOpen = false; infoOpen = false; feedbackOpen = false; labOpen = false; videosOpen = false; retainedOpen = false }
    }
    val thumbnailUri = model.lastPublished ?: model.retained.firstOrNull { it.decodable }?.let { controller.privateViewUri(it.token) }
    var thumbnail by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(thumbnailUri) {
        thumbnail = null
        if (thumbnailUri != null) thumbnail = withContext(Dispatchers.IO) { PhotoThumbnail.load(context.applicationContext, thumbnailUri) }
    }
    BackHandler(zoomOpen || evOpen) { zoomOpen = false; evOpen = false }
    BackHandler(model.camera.video.busy && !zoomOpen && !evOpen) { controller.stopVideo() }
    val haptic = { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); Unit }
    val recoverMedia = { if (model.camera.mode == CameraMode.VIDEO) videosOpen = true else retainedOpen = true }
    BoxWithConstraints(Modifier.fillMaxSize().background(CamColors.Base).safeDrawingPadding()) {
        val landscape = maxWidth > maxHeight
        val wideRail = maxHeight < 340.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.4f
        val sideBySideHeader = landscape && maxWidth >= 600.dp && !wideRail
        val stage: @Composable () -> Unit = {
            CameraViewfinder(controller, owner, model, landscape, ready, interactive, grid, zoom, ev,
                zoomRequest = { if (controlInput) desiredZoom = it }, evRequest = { if (controlInput) desiredEv = it },
                openSettings = { if (!model.camera.video.busy) trayOpen = true }) {
                CameraRecovery(model, requestPermission, settings, controller::retry)
            }
        }
        val status: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (model.camera.mode == CameraMode.PHOTO && BuildConfig.EXPERIMENTAL_BUILD && labEnabled && labTelemetry && ready)
                    BoundResolutionTelemetry(model.photoDimensions?.width ?: 0, model.photoDimensions?.height ?: 0)
                if (model.camera.mode == CameraMode.VIDEO) {
                    val phase = model.camera.video.phase
                    if (phase in setOf(com.precisioncam.core.video.RecordingState.STARTING, com.precisioncam.core.video.RecordingState.FINALIZING, com.precisioncam.core.video.RecordingState.FINALIZED, com.precisioncam.core.video.RecordingState.FAILED) ||
                        model.recording.error != null || model.recording.blockers.isNotEmpty() || model.recording.storageBusy) VideoStatus(model)
                } else if (model.notice != CameraNotice.READY || model.camera.photo.busy || model.ioBusy || model.camera.photo.outcome is CaptureOutcome.Failed)
                    Text(if (model.camera.photo.outcome is CaptureOutcome.Failed) stringResource(R.string.capture_failed_status) else cameraNotice(model), color = if (model.notice in setOf(CameraNotice.RETAINED, CameraNotice.STORAGE_FULL, CameraNotice.SAVE_FAILED)) CamColors.Amber else CamColors.Secondary,
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
        val controls: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    if (zoom != null && zoom.maxRatio > zoom.minRatio) TextButton(onClick = { zoomOpen = !zoomOpen; evOpen = false }, enabled = controlInput,
                        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Zoom ${model.zoom}" }) {
                        Text(String.format(locale, "%.1f×", model.zoom), style = CamTelemetry, color = CamColors.Gold)
                    }
                    if (ev != null) TextButton(onClick = { evOpen = !evOpen; zoomOpen = false }, enabled = controlInput,
                        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = evLabel }) {
                        Text(String.format(locale, "%+.1f EV", ev.evAt(model.ev)), style = CamTelemetry, color = if (model.ev == 0) CamColors.Secondary else CamColors.Amber)
                    }
                }
                if (zoomOpen && zoom != null) Column(Modifier.widthIn(max = 320.dp).padding(horizontal = 16.dp)) {
                    Text(stringResource(R.string.zoom_truth), style = MaterialTheme.typography.bodySmall)
                    Slider(value = (desiredZoom ?: model.zoom).coerceIn(zoom.minRatio.toFloat(), zoom.maxRatio.toFloat()),
                        onValueChange = { desiredZoom = it }, enabled = controlInput, valueRange = zoom.minRatio.toFloat()..zoom.maxRatio.toFloat(),
                        modifier = Modifier.clearAndSetSemantics { contentDescription = zoomLabel
                            progressBarRangeInfo = ProgressBarRangeInfo(model.zoom, zoom.minRatio.toFloat()..zoom.maxRatio.toFloat())
                            setProgress { if (controlInput) desiredZoom = it.coerceIn(zoom.minRatio.toFloat(), zoom.maxRatio.toFloat()); controlInput } })
                }
                if (evOpen && ev != null) Column(Modifier.widthIn(max = 320.dp).padding(horizontal = 16.dp)) {
                    Slider(value = (desiredEv ?: model.ev).toFloat(), onValueChange = { desiredEv = it.roundToInt() }, enabled = controlInput,
                        valueRange = ev.minIndex.toFloat()..ev.maxIndex.toFloat(), steps = (ev.maxIndex - ev.minIndex - 1).coerceAtLeast(0),
                        modifier = Modifier.clearAndSetSemantics { contentDescription = evLabel
                            progressBarRangeInfo = ProgressBarRangeInfo(model.ev.toFloat(), ev.minIndex.toFloat()..ev.maxIndex.toFloat())
                            setProgress { if (controlInput) desiredEv = it.roundToInt().coerceIn(ev.minIndex, ev.maxIndex); controlInput } })
                    TextButton(onClick = { desiredEv = 0 }, enabled = controlInput) { Text(stringResource(R.string.ev_reset)) }
                }
            }
        }
        val deck: @Composable (Boolean) -> Unit = { vertical ->
            if (model.camera.mode == CameraMode.VIDEO) VideoCaptureDeck(model, controller, vertical, ready) {
                if (model.recording.retained.isNotEmpty()) videosOpen = true else model.recording.lastPublished?.let(review)
            } else CaptureDeck(vertical, interactive, model.camera.photo.busy || model.captureInFlight,
                model.camera.photo.saving == MediaSavingState.WRITING || model.ioBusy,
                thumbnailUri != null || model.retained.isNotEmpty(), model.retained.isNotEmpty(), thumbnail, model.choices.size,
                shutter = { haptic(); controller.takePhoto() },
                review = { if (model.retained.isNotEmpty()) retainedOpen = true else thumbnailUri?.let(review) },
                switch = { haptic(); controller.switchCamera() })
        }
        Column(Modifier.fillMaxSize()) {
            val capsule: @Composable () -> Unit = {
                TopInstrumentCapsule(model, interactive, flash, { haptic(); controller.toggleFlash() }, { trayOpen = true; zoomOpen = false; evOpen = false })
            }
            val modes: @Composable () -> Unit = { ModeCarousel(model, controller::selectMode) { modesOpen = true } }
            // A 128dp grip cannot expose three primary modes. Give navigation its
            // own real width instead of making a clipped neighbouring tab the only
            // pointer route. Large text uses a full-width row below the capsule.
            if (sideBySideHeader) Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { capsule() }
                Box(Modifier.width(288.dp)) { modes() }
            } else {
                capsule()
                if (landscape) modes()
            }
            if (landscape) Row(Modifier.weight(1f)) {
                Column(Modifier.weight(1f)) { Box(Modifier.weight(1f)) { stage() }; status() }
                Column(Modifier.width(if (wideRail) 208.dp else 128.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    controls()
                    if (wideRail) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { deck(false) }
                    else Box(Modifier.weight(1f)) { deck(true) }
                }
            } else {
                Box(Modifier.weight(1f)) { stage() }
                status(); controls()
                modes()
                deck(false)
            }
        }
    }
    if (trayOpen) UnifiedSettingsSheet(model, controller, grid, { grid = it }, if (ev == null) null else ({ evOpen = true; zoomOpen = false }),
        requestAudioPermission, { infoOpen = true }, { feedbackOpen = true }, { labOpen = true }, recoverMedia, { trayOpen = false })
    if (retainedOpen) RetainedMediaPanel(controller, model, review, save, export) { retainedOpen = false }
    if (modesOpen) ModeLibrarySheet(model, controller::selectMode) { modesOpen = false }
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
                model.recording.timings?.let { timing -> Text("Request → native start ${timing.requestToStartMillis ?: "unknown"} ms; stop → native finalize ${timing.stopToFinalizeMillis ?: "unknown"} ms; native finalize → storage result ${timing.finalizeToStorageResultMillis ?: "unknown"} ms. Preview cadence is measured independently.") }
                model.recording.storageProfile?.let { Text(com.precisioncam.app.feedback.VideoDiagnostics.create(model.recording).toString(2), style = CamTelemetry.copy(fontSize = 11.sp)) }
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
            model.extensions?.takeIf { it.generation == model.camera.generation }?.let { inventory ->
                Text("OEM extension discovery — not capture qualification", color = CamColors.Sage)
                inventory.observations.values.forEach { Text("${it.kind}: ${it.availability.name.replace('_', ' ')}", style = MaterialTheme.typography.bodySmall) }
            }
            model.professional?.takeIf { it.generation == model.camera.generation }?.let { pro ->
                Text("Advertised professional controls — not applied settings", color = CamColors.Sage)
                Text("Manual exposure ${pro.manualExposure?.let { "ISO ${it.minIso}–${it.maxIso}; ${it.minExposureNanos}–${it.maxExposureNanos} ns" } ?: "not reported"}; AE OFF ${pro.aeOff}; required request keys ${pro.manualSensorRequestKeys}.")
                Text("Focus maximum ${pro.maximumFocusDiopters ?: "unknown"} diopters; calibration ${pro.focusCalibration}; AF OFF ${pro.afOff}. White balance presets ${pro.whiteBalancePresets.joinToString()}; AE/AWB locks ${pro.aeLock}/${pro.awbLock}.")
                Text("RAW advertised ${pro.rawAdvertised}; ${pro.rawSizes.size} RAW_SENSOR output sizes. No DNG adapter or active Pro mode is claimed.")
            }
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
