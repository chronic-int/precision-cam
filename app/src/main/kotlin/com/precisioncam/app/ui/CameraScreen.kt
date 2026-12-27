package com.precisioncam.app.ui

import java.util.Locale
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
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
import com.precisioncam.core.video.FrameRate
import com.precisioncam.core.video.SteadyChoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable fun CameraScreen(controller: CameraCoordinator, owner: LifecycleOwner,
    requestPermission: () -> Unit, settings: () -> Unit, review: (Uri) -> Unit, share: (Uri) -> Unit,
    save: (String) -> Unit, export: (RetainedPhoto) -> Unit, shareFeedback: (String) -> Unit,
    requestAudioPermission: () -> Unit, exportVideo: (RetainedVideo) -> Unit, shareAll: (List<Uri>) -> Unit = { it.firstOrNull()?.let(share) },
    /** A notification asked for the gallery. */ library: Boolean = false, libraryOpened: () -> Unit = {}) {
    val model = controller.ui
    val context = LocalContext.current
    val view = LocalView.current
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
    var galleryOpen by remember { mutableStateOf(false) }
    var libraryOpen by remember { mutableStateOf(false) }
    LaunchedEffect(library) { if (library) { galleryOpen = false; libraryOpen = true; libraryOpened() } }
    val composition = remember(context) { CompositionPreferences(context) }
    var grid by remember { mutableStateOf(composition.read(CompositionPreferences.GRID)) }
    var gridCross by remember { mutableStateOf(composition.read(CompositionPreferences.GRID_CROSS)) }
    val levelAvailable = remember(context) { gravitySensor(context) != null }
    var level by remember { mutableStateOf(composition.read(CompositionPreferences.LEVEL)) }
    var desiredEv by remember(model.camera.generation) { mutableStateOf<Int?>(null) }
    val current = model.camera.generation
    val ready = model.camera.preview == PreviewLifecycle.ACTIVE && model.permission == CameraPermission.GRANTED && !model.camera.thermalBlocked
    val controlInput = ready && model.countdown == null && !model.camera.photo.busy && !model.captureInFlight && !model.ioBusy && !model.recording.storageBusy &&
        model.camera.video.phase !in setOf(com.precisioncam.core.video.RecordingState.STARTING, com.precisioncam.core.video.RecordingState.FINALIZING)
    val canDispatch = controlInput && !model.controlsBusy
    val interactive = canDispatch && desiredEv == null
    val zoom = current?.let { model.capabilities?.controls?.zoom?.availableFor(it) }
    val ev = current?.let { model.capabilities?.controls?.exposureCompensation?.availableFor(it) }
    val flash = model.camera.mode == CameraMode.PHOTO && current?.let { model.capabilities?.supports(Feature.FLASH, it) } == true
    LaunchedEffect(desiredEv, canDispatch) {
        if (canDispatch) {
            val exposure = desiredEv
            if (exposure != null) { desiredEv = null; controller.setExposure(exposure) }
        }
    }
    LaunchedEffect(current, ready) { zoomOpen = false; evOpen = false; desiredEv = null }
    LaunchedEffect(model.camera.video.busy) {
        if (model.camera.video.busy) { trayOpen = false; modesOpen = false; infoOpen = false; feedbackOpen = false; labOpen = false; videosOpen = false; retainedOpen = false; galleryOpen = false; libraryOpen = false }
    }
    val thumbnailUri = model.lastPublished ?: model.retained.firstOrNull { it.decodable }?.let { controller.privateViewUri(it.token) }
    var thumbnail by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(thumbnailUri) {
        thumbnail = null
        if (thumbnailUri != null) thumbnail = withContext(Dispatchers.IO) { PhotoThumbnail.load(context.applicationContext, thumbnailUri) }
    }
    BackHandler(zoomOpen || evOpen) { zoomOpen = false; evOpen = false }
    BackHandler(model.countdown != null) { controller.cancelCountdown() }
    BackHandler(model.camera.video.busy && !zoomOpen && !evOpen) { controller.stopVideo() }
    val haptic = { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); Unit }
    val recoverMedia = { if (model.camera.mode == CameraMode.VIDEO) videosOpen = true else retainedOpen = true }
    BoxWithConstraints(Modifier.fillMaxSize().background(CamColors.Base).safeDrawingPadding()) {
        val landscape = maxWidth > maxHeight
        val wideRail = maxHeight < 340.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.4f
        val narrowText = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.4f
        val sideBySideHeader = landscape && maxWidth >= 600.dp && !wideRail
        val stage: @Composable () -> Unit = {
            CameraViewfinder(controller, owner, model, landscape, ready, interactive, grid, gridCross, level && levelAvailable, zoom, ev,
                zoomRequest = { if (controlInput) controller.setZoom(it) }, evRequest = { if (controlInput) desiredEv = it },
                openSettings = { if (!model.camera.video.busy) trayOpen = true },
                swipeMode = { step -> if (navigationEnabled(model)) carouselModes(model.shownMode).let { modes -> modes.getOrNull(modes.indexOf(model.shownMode) + if (step > 0) 1 else -1) }?.let { haptic(); controller.selectMode(it) } },
                recovery = {
                if (model.sensor == null) CameraRecovery(model, requestPermission, settings, controller::retry)
            }) {
            model.sensor?.let { SensorOverlay(it, ready) }
            ShutterBlink(model.captureInFlight)
            StageStatus(model, ready, filmNews(model), Modifier.align(Alignment.TopCenter))
            if (ready && !model.focusHeld && !model.camera.photo.busy) SceneBadges(model, Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 68.dp))
            if (ready && zoom != null && zoom.maxRatio > zoom.minRatio && !(landscape && zoomOpen))
                ZoomPills(zoom, model.zoomControl?.takeIf { it.pending }?.requestedRatio?.toFloat() ?: model.zoom, { if (model.zoomControl?.pending == true) controller.zoomShown else model.zoom }, controlInput, { haptic(); controller.glideZoom(it) }, { zoomOpen = !zoomOpen; evOpen = false }, Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
            if (ready) ViewfinderTools(model, canDispatch, { haptic(); controller.toggleTorch() }, Modifier.align(Alignment.TopEnd))
            if (landscape && zoomOpen && zoom != null) Surface(color = CamColors.Base,
                modifier = Modifier.align(Alignment.BottomCenter).widthIn(max = 400.dp).fillMaxWidth()) {
                FluidZoomControl(model, zoom, controlInput, controller)
            }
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
                }
            }
        }
        val controls: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (!landscape && zoomOpen && zoom != null) FluidZoomControl(model, zoom, controlInput, controller)
                if (evOpen && ev != null) Column(Modifier.widthIn(max = 320.dp).padding(horizontal = 16.dp)) {
                    Slider(value = (desiredEv ?: model.ev).toFloat(), onValueChange = { desiredEv = it.roundToInt() }, enabled = controlInput,
                        valueRange = ev.minIndex.toFloat()..ev.maxIndex.toFloat(), steps = (ev.maxIndex - ev.minIndex - 1).coerceAtLeast(0),
                        modifier = Modifier.clearAndSetSemantics { contentDescription = evLabel
                            progressBarRangeInfo = ProgressBarRangeInfo(model.ev.toFloat(), ev.minIndex.toFloat()..ev.maxIndex.toFloat())
                            setProgress { if (controlInput) desiredEv = it.roundToInt().coerceIn(ev.minIndex, ev.maxIndex); controlInput } })
                    TextButton(onClick = { desiredEv = 0 }, enabled = controlInput) { Text(stringResource(R.string.ev_reset)) }
                }
                if ((model.shownMode == CameraMode.PRO_PHOTO || model.shownMode == CameraMode.PRO_VIDEO && !model.camera.video.busy) && !zoomOpen) ProControls(model, controller, controlInput, ev, desiredEv ?: model.ev) { desiredEv = it }
                if (model.shownMode == CameraMode.PORTRAIT && !zoomOpen) ApertureSelector(model.aperture, !model.captureInFlight && model.countdown == null) { haptic(); controller.selectAperture(it) }
                val note = if (model.camera.video.busy || model.shownMode == CameraMode.PORTRAIT && !landscape) null else modeHint(model)
                if (note != null) { if (!landscape) Text(note, Modifier.padding(horizontal = 24.dp).heightIn(min = 48.dp).wrapContentHeight(), color = CamColors.Secondary, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                else if (model.camera.mode == CameraMode.PHOTO && model.shownMode != CameraMode.PORTRAIT && !(evOpen && landscape))
                    ProfileSelector(model.profile, !model.captureInFlight && model.countdown == null, landscape || narrowText, { haptic(); controller.selectProfile(it) })
            }
        }
        val deck: @Composable (Boolean) -> Unit = { vertical ->
            if (model.camera.mode == CameraMode.VIDEO) VideoCaptureDeck(model, controller, owner, vertical, ready, { galleryOpen = true }, { videosOpen = true }) else CaptureDeck(vertical, interactive, controlInput && desiredEv == null && (!model.controlsBusy || model.settling), model.camera.photo.busy || model.captureInFlight,
                model.camera.photo.saving == MediaSavingState.WRITING || model.ioBusy,
                thumbnailUri != null || model.retained.isNotEmpty(), model.retained.isNotEmpty(), thumbnail, if (model.shownMode == CameraMode.MACRO) 1 else model.choices.size, model.countdown != null,
                if (model.improvement.active != null) model.improvement.progress else if (model.processing != null) model.processing.progress else if (model.improvement.waiting > 0) 0f else null,
                queueing = ready && model.sensor == null && !model.queued && (model.camera.photo.busy || model.ioBusy || model.captureInFlight), exposures = model.exposures,
                shutter = { haptic(); controller.pressShutter() },
                review = { if (model.retained.isNotEmpty()) retainedOpen = true else galleryOpen = true },
                switch = { haptic(); controller.switchCamera() })
        }
        Column(Modifier.fillMaxSize()) {
            val capsule: @Composable () -> Unit = {
                TopInstrumentCapsule(model, interactive, flash && !model.torchOn, { haptic(); controller.cycleFlash() }, { haptic(); controller.setSelfTimer(SelfTimer.entries[(model.selfTimer.ordinal + 1) % SelfTimer.entries.size]) }, { haptic(); controller.cycleResolution() },
                    FilmChoices({ haptic(); if (model.recording.audioRequested) controller.setVideoAudio(false) else requestAudioPermission() }, { haptic(); controller.selectVideoQuality(it) }, { haptic(); controller.selectFrameRate(it) }, { haptic(); controller.setVideoSteady(it) }), { trayOpen = true; zoomOpen = false; evOpen = false })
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
    if (trayOpen) UnifiedSettingsSheet(model, controller, grid, { grid = it; composition.write(CompositionPreferences.GRID, it) },
        gridCross, { gridCross = it; composition.write(CompositionPreferences.GRID_CROSS, it) },
        level, if (levelAvailable) ({ level = it; composition.write(CompositionPreferences.LEVEL, it) }) else null, if (ev == null) null else ({ evOpen = true; zoomOpen = false }),
        requestAudioPermission, { infoOpen = true }, { feedbackOpen = true }, { labOpen = true }, recoverMedia, { trayOpen = false })
    if (retainedOpen) RetainedMediaPanel(controller, model, review, save, export) { retainedOpen = false }
    if (galleryOpen || libraryOpen) MediaGallery(model, !libraryOpen, remember(controller) { GalleryActions(controller::improve, controller::edit, controller::processingThreads, controller::steadyVideo, shareAll, review, controller::film) }) {
        galleryOpen = false; libraryOpen = false }
    if (modesOpen) ModeLibrarySheet(model, controller::selectMode) { modesOpen = false }
    if (videosOpen) RetainedVideoPanel(model, controller, review, exportVideo) { videosOpen = false }
    if (infoOpen) TechnicalPanel(model, remember(current) { controller.previewResponsiveness() }) { infoOpen = false }
    if (feedbackOpen) FeedbackPanel(model, shareFeedback) { feedbackOpen = false }
    if (BuildConfig.EXPERIMENTAL_BUILD && labOpen) LaboratoryPanel(model, labEnabled, labTelemetry,
        enable = { labEnabled = it; if (!it) labTelemetry = false }, telemetry = { labTelemetry = it }) { labOpen = false }
}

/** How strongly the background of a portrait is blurred, in the numbers of lenses. */
@Composable private fun ApertureSelector(chosen: Float, enabled: Boolean, choose: (Float) -> Unit) {
    val label = stringResource(R.string.aperture_label)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp).semantics { contentDescription = label }, Arrangement.Center) {
        com.precisioncam.core.processing.PortraitRows.APERTURES.forEach { value -> EditorChip(stringResource(R.string.editor_aperture, "%.1f".format(Locale.ROOT, value)), value == chosen, enabled) { choose(value) } } }
}

@Composable private fun modeHint(model: CameraUiState): String? = when (model.shownMode) {
    CameraMode.NIGHT -> stringResource(R.string.night_hint); CameraMode.PORTRAIT -> stringResource(R.string.portrait_hint)
    CameraMode.DOCUMENT -> stringResource(R.string.document_hint); CameraMode.RAW_DNG -> stringResource(R.string.raw_hint)
    CameraMode.MACRO -> model.nearestMetres?.takeIf { it in 0.01f..0.5f }?.let { stringResource(R.string.macro_hint_near, "${(it * 100).roundToInt()}") } ?: stringResource(R.string.macro_hint)
    CameraMode.HIGH_RESOLUTION -> stringResource(if (model.activeResolution?.unproven == true) R.string.high_resolution_try else R.string.high_resolution_hint)
    CameraMode.PANORAMA -> stringResource(R.string.panorama_hint); CameraMode.TIME_LAPSE -> stringResource(R.string.time_lapse_hint)
    CameraMode.SLOW_MOTION -> model.recording.fast?.let { stringResource(R.string.slow_motion_fast, "$it") } ?: stringResource(R.string.slow_motion_hint)
    CameraMode.PHOTO, CameraMode.PRO_PHOTO, CameraMode.VIDEO, CameraMode.PRO_VIDEO -> null
}

/** What the camera has noticed about the scene and now does about it. */
@Composable private fun SceneBadges(model: CameraUiState, modifier: Modifier) {
    val freezing = model.freezing
    Column(modifier, Arrangement.spacedBy(6.dp)) {
        if (freezing != null) SceneBadge(if (freezing > 0) stringResource(R.string.badge_motion_time, (1e9 / freezing).roundToInt()) else stringResource(R.string.badge_motion))
        if (model.wide) SceneBadge(stringResource(R.string.badge_landscape))
    }
}
@Composable private fun SceneBadge(text: String) = Text(text, Modifier.background(CamColors.Glass, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 5.dp), color = CamColors.Gold, fontSize = 12.sp)

/** Says for a moment what a change of the video settings means, and what of it the app does after the recording. */
@Composable private fun filmNews(model: CameraUiState): String? {
    val video = model.recording; val filming = model.camera.mode == CameraMode.VIDEO && !ownSpeed(model.shownMode) && !model.camera.video.busy
    var before by remember { mutableStateOf<Pair<FrameRate, SteadyChoice>?>(null) }; var news by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(filming, video.rate, video.steady) {
        val old = before; before = if (filming) video.rate to video.steady else null
        news = when { old == null || !filming -> null; old.first != video.rate -> if (video.rate != FrameRate.SMOOTH) R.string.video_news_30 else if (video.smoothMade) R.string.video_news_60_made else R.string.video_news_60
            old.second != video.steady -> when (video.steady) { SteadyChoice.OFF -> R.string.video_news_steady_off; SteadyChoice.NORMAL -> if (video.steadyOffered) R.string.video_news_steady_phone else R.string.video_news_steady; SteadyChoice.STRONG -> R.string.video_news_steady_strong }
            else -> null }
        if (news != null) { delay(4_000); news = null }
    }
    return news?.let { stringResource(it) }
}

@Composable private fun StageStatus(model: CameraUiState, ready: Boolean, news: String?, modifier: Modifier) {
    val failed = model.camera.photo.outcome is CaptureOutcome.Failed && model.notice == CameraNotice.CAMERA_FAILED
    val working = model.camera.photo.busy || (model.ioBusy && model.sensor == null)
    val lasting = model.notice in setOf(CameraNotice.RETAINED, CameraNotice.STORAGE_FULL, CameraNotice.SAVE_FAILED)
    val message = when {
        news != null -> news
        !ready || model.sensor != null -> null
        model.finishing.active != null && !working && !model.camera.video.busy && model.processing == null && model.improvement.active == null -> finishingText(model.finishing.kind)
        model.camera.mode != CameraMode.PHOTO -> if (model.notice in setOf(CameraNotice.VIDEO_FINISHED, CameraNotice.VIDEO_UNFINISHED) && !model.camera.video.busy) cameraNotice(model) else null
        model.exposures != null -> stringResource(R.string.sensor_hold)
        failed -> stringResource(R.string.capture_failed_status)
        model.processing != null && !working -> pluralStringResource(R.plurals.sensor_processing, model.processing.frames, model.processing.frames)
        model.improvement.active != null && !working -> stringResource(R.string.improving_status)
        model.notice != CameraNotice.READY || working -> cameraNotice(model)
        else -> null
    }
    StatusPill(message, lasting || failed || working || model.exposures != null, lasting || failed, modifier)
}

@Composable private fun TechnicalPanel(model: CameraUiState, responsiveness: PreviewResponsiveness?, dismiss: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text(stringResource(R.string.technical_info)) }, text = {
        Column(Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            Text(stringResource(R.string.live_telemetry), color = CamColors.Sage, style = MaterialTheme.typography.titleSmall)
            Text("${model.camera.mode} · ${model.camera.preview} · ${model.capabilities?.facing ?: "unknown"}")
            Text("Preview ${model.previewDimensions ?: "unknown"}; bound still ${model.photoDimensions ?: "unknown"}. FIT_CENTER.")
            Text("Thermal ${model.thermal}; applied zoom ${String.format(Locale.ROOT, "%.1f", model.zoom)}×. No verified optical lens routing.")
            if (model.camera.mode == CameraMode.VIDEO) Text("Selected SDR candidate ${model.recording.selectedQuality ?: "unknown"}; requested ${model.recording.stream}; not measured.")
            responsiveness?.let { Text(FeedbackReport.previewCadence(it).toString(2), style = CamTelemetry.copy(fontSize = 11.sp)) }
            model.professional?.takeIf { it.generation == model.camera.generation }?.let { pro ->
                Text("Advertised only, not applied: ISO ${pro.manualExposure?.minIso}–${pro.manualExposure?.maxIso}; AF OFF ${pro.afOff}; focus calibration ${pro.focusCalibration}; RAW sizes ${pro.rawSizes.size}.")
            }
            HorizontalDivider(color = CamColors.Hairline)
            Text(stringResource(R.string.capture_history), color = CamColors.Gold, style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.capture_history_notice), color = CamColors.Secondary)
            val value = model.measurements
            if (value == null) Text(stringResource(R.string.capture_history_empty))
            else Text(remember(value) { org.json.JSONObject(FeedbackReport.create(model, "", true, false)).getJSONObject("last_capture_measurements").toString(2) }, style = CamTelemetry.copy(fontSize = 11.sp))
            model.recording.measurement?.let { video -> Text("Historical validated MP4: ${video.width} × ${video.height}; rotation ${video.rotation}°; ${video.durationMillis} ms; audio ${video.hasAudio}.") }
            model.recording.timings?.let { Text("Historical request→start ${it.requestToStartMillis} ms; stop→finalize ${it.stopToFinalizeMillis} ms; finalize→storage ${it.finalizeToStorageResultMillis} ms.") }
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
