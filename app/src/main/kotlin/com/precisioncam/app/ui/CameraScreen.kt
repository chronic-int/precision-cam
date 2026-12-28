package com.precisioncam.app.ui

import java.util.Locale
import android.graphics.Bitmap
import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.pointerInput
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
import com.precisioncam.app.Visit
import com.precisioncam.app.R
import com.precisioncam.app.UpdateCheck
import com.precisioncam.app.camera.*
import com.precisioncam.app.feedback.FeedbackReport
import com.precisioncam.app.media.PhotoThumbnail
import com.precisioncam.app.media.RetainedPhoto
import com.precisioncam.app.media.RetainedVideo
import com.precisioncam.core.camera.*
import com.precisioncam.core.device.Feature
import com.precisioncam.core.device.ZoomCapability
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
    /** The very first film: ask for the microphone without being told to. */ firstMicrophone: () -> Unit = {}, /** The gallery may turn with the phone; the camera does not need to. */ turnable: (Boolean) -> Unit = {}, visit: Visit = Visit(),
    /** A notification asked for the gallery. */ library: Boolean = false, libraryOpened: () -> Unit = {}, /** A photo that another app has shared. */ arrived: android.net.Uri? = null, arrivalSeen: () -> Unit = {}) {
    // Over the lock screen, and for another app, nothing of what is already stored may be seen.
    val model = controller.ui.let { if (!visit.narrow) it else it.copy(lastPublished = null, retained = emptyList(), recording = it.recording.copy(lastPublished = null, retained = emptyList())) }
    val context = LocalContext.current
    val view = LocalView.current
    val evLabel = stringResource(R.string.ev_control)
    var retainedOpen by remember { mutableStateOf(false) }
    var trayOpen by remember { mutableStateOf(false) }
    var infoOpen by remember { mutableStateOf(false) }; var testOpen by remember { mutableStateOf(false) }
    var feedbackOpen by remember { mutableStateOf(false) }
    var labOpen by remember { mutableStateOf(false) }
    var modesOpen by remember { mutableStateOf(false) }; var bandOpen by remember { mutableStateOf(false) }; var codeOpen by remember { mutableStateOf<com.precisioncam.core.camera.CodeText?>(null) }; var storageOpen by remember { mutableStateOf(false) }; var welcome by remember { mutableStateOf(!visit.narrow && Welcome.wanted(context)) }
    var videosOpen by remember { mutableStateOf(false) }
    var labEnabled by remember { mutableStateOf(false) }
    var labTelemetry by remember { mutableStateOf(false) }
    var zoomOpen by remember { mutableStateOf(false) }
    var evOpen by remember { mutableStateOf(false) }
    var quickOpen by remember { mutableStateOf(false) }
    var galleryOpen by remember { mutableStateOf(false) }
    var libraryOpen by remember { mutableStateOf(false) }
    LaunchedEffect(library) { if (library) { galleryOpen = false; libraryOpen = true; libraryOpened() } }
    val private = galleryOpen || libraryOpen || trayOpen || videosOpen || retainedOpen || infoOpen || bandOpen
    LaunchedEffect(private, visit.narrow) { if (private && visit.narrow) { val gallery = galleryOpen || libraryOpen; galleryOpen = false; libraryOpen = false; trayOpen = false; videosOpen = false; retainedOpen = false; infoOpen = false; bandOpen = false; if (visit.locked) visit.unlock(gallery) } }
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
    val flash = model.flashOffered
    val filming = model.camera.mode == CameraMode.VIDEO && ready
    LaunchedEffect(filming, welcome) { if (filming && !welcome && controller.wantsMicrophone()) firstMicrophone() }
    val shelves = (galleryOpen || libraryOpen) && !visit.narrow; var turned by remember { mutableStateOf(false) }
    LaunchedEffect(shelves) { if (shelves != turned) { turned = shelves; turnable(shelves) } }
    LaunchedEffect(desiredEv, canDispatch) {
        if (canDispatch) {
            val exposure = desiredEv
            if (exposure != null) { desiredEv = null; controller.setExposure(exposure) }
        }
    }
    LaunchedEffect(current, ready) { zoomOpen = false; evOpen = false; desiredEv = null }
    LaunchedEffect(model.camera.video.busy) {
        if (model.camera.video.busy) { quickOpen = false; trayOpen = false; modesOpen = false; infoOpen = false; feedbackOpen = false; labOpen = false; videosOpen = false; retainedOpen = false; galleryOpen = false; libraryOpen = false }
    }
    val thumbnailUri = model.lastPublished ?: model.retained.firstOrNull { it.decodable }?.let { controller.privateViewUri(it.token) }
    var thumbnail by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(thumbnailUri) {
        thumbnail = null
        if (thumbnailUri != null) thumbnail = withContext(Dispatchers.IO) { PhotoThumbnail.load(context.applicationContext, thumbnailUri) }
    }
    BackHandler(zoomOpen || evOpen) { zoomOpen = false; evOpen = false }
    BackHandler(quickOpen) { quickOpen = false }
    BackHandler(model.countdown != null) { controller.cancelCountdown() }
    BackHandler(model.camera.video.busy && !zoomOpen && !evOpen) { controller.stopVideo() }
    val haptic = { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); Unit }
    val recoverMedia = { if (model.camera.mode == CameraMode.VIDEO) videosOpen = true else retainedOpen = true }
    val guides = Guides(grid, gridCross, level, { grid = it; composition.write(CompositionPreferences.GRID, it) }, { gridCross = it; composition.write(CompositionPreferences.GRID_CROSS, it) },
        if (levelAvailable) ({ level = it; composition.write(CompositionPreferences.LEVEL, it) }) else null)
    // Another app wants one photo. How the camera is set in general is not its business.
    val openSettings: (() -> Unit)? = if (visit.asked) null else { { if (!model.camera.video.busy) { quickOpen = false; trayOpen = true; zoomOpen = false; evOpen = false } } }
    LaunchedEffect(UpdateCheck.opening) { if (UpdateCheck.opening) { UpdateCheck.opening = false; openSettings?.invoke() } }
    val openQuick = { if (navigationEnabled(model) && !quickOpen) { haptic(); zoomOpen = false; evOpen = false; quickOpen = true } }
    val openEv: (() -> Unit)? = if (ev == null) null else ({ evOpen = true; zoomOpen = false })
    // The zoom as people know it: 1 is the main camera, whichever lens is open.
    val lens = model.lensScale; val wide = model.wideLens.takeIf { !model.camera.video.busy }
    val reach = if (zoom != null && wide != null) ZoomCapability(wide.ratio.toDouble(), maxOf(zoom.maxRatio, 1.0)) else zoom?.let { if (lens == 1f) it else ZoomCapability(it.minRatio * lens, it.maxRatio * lens) }
    val shape = model.cut?.toFloat() ?: model.previewDimensions?.let { maxOf(it.width, it.height).toFloat() / minOf(it.width, it.height) } ?: if (model.camera.mode == CameraMode.VIDEO) 16f / 9 else 4f / 3
    CompositionLocalProvider(LocalTilt provides model.tilt) { BoxWithConstraints(Modifier.fillMaxSize().background(CamColors.Void)) {
        val landscape = maxWidth > maxHeight
        val wideRail = maxHeight < 340.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.4f
        val narrowText = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.4f
        val sideBySideHeader = landscape && maxWidth >= 600.dp && !wideRail
        val recovery: @Composable () -> Unit = { if (model.sensor == null && model.crossing == null) CameraRecovery(model, requestPermission, settings, controller::retry) }
        val panels: @Composable () -> Unit = {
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
        }
        val status: @Composable () -> Unit = {
            if (model.camera.mode == CameraMode.PHOTO && BuildConfig.EXPERIMENTAL_BUILD && labEnabled && labTelemetry && ready)
                BoundResolutionTelemetry(model.photoDimensions?.width ?: 0, model.photoDimensions?.height ?: 0)
            if (model.camera.mode == CameraMode.VIDEO) {
                val phase = model.camera.video.phase
                if (phase in setOf(com.precisioncam.core.video.RecordingState.STARTING, com.precisioncam.core.video.RecordingState.FINALIZING, com.precisioncam.core.video.RecordingState.FINALIZED, com.precisioncam.core.video.RecordingState.FAILED) ||
                    model.recording.error != null || model.recording.blockers.isNotEmpty() || model.recording.storageBusy) VideoStatus(model, if (landscape) Modifier else Modifier.background(CamColors.Glass, RoundedCornerShape(16.dp)))
            }
        }
        val floating: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.align(Alignment.TopCenter), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (model.focusHeld && ready) Text(stringResource(R.string.focus_held_label), color = CamColors.Void, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp)
                        .background(CamColors.Gold, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite })
                    StageStatus(model, ready, filmNews(model), Modifier)
                }
                if (ready) Histogram(controller.extras.aids, Modifier.align(Alignment.TopStart).padding(12.dp))
                if (ready) ViewfinderTools(model, canDispatch, { haptic(); controller.toggleTorch() }, Modifier.align(Alignment.TopEnd))
                if (!ready && !landscape) recovery()
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (ready && !model.focusHeld && !model.camera.photo.busy && !quickOpen) SceneBadges(model, Modifier.align(Alignment.Start).padding(start = 12.dp, bottom = 8.dp))
                    if (!landscape) status()
                    if (ready && !quickOpen) controller.extras.code?.let { found -> CodePill(found, { haptic(); codeOpen = found }) }
                    if (!quickOpen) Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                        if (ready && zoom != null && reach != null && reach.maxRatio > reach.minRatio && !(landscape && zoomOpen))
                            ZoomPills(reach, (model.zoomControl?.takeIf { it.pending }?.requestedRatio?.toFloat() ?: model.zoom) * lens, { (if (model.zoomControl?.pending == true) controller.zoomShown else model.zoom) * lens }, controlInput, { haptic(); controller.zoomTo(it) }, { zoomOpen = !zoomOpen; evOpen = false }, Modifier.align(Alignment.Center))
                        if (ready && !model.camera.video.busy) CamIconButton(stringResource(R.string.quick_options), CameraGlyph.CHEVRON, Modifier.align(Alignment.CenterEnd).rotate(180f), navigationEnabled(model), action = openQuick)
                    }
                    if (!landscape && (zoomOpen && zoom != null || evOpen && ev != null || model.shownMode in setOf(CameraMode.PRO_PHOTO, CameraMode.PRO_VIDEO)) && !quickOpen)
                        Column(Modifier.fillMaxWidth().background(CamColors.Shade).verticalSwipe({}, {}), horizontalAlignment = Alignment.CenterHorizontally) { panels() }
                    if (landscape && zoomOpen && zoom != null) Surface(color = CamColors.Base, modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth()) { FluidZoomControl(model, zoom, controlInput, controller) }
                }
                // Beside the bar any touch only puts it away.
                if (quickOpen) Box(Modifier.fillMaxSize().verticalSwipe({}, { quickOpen = false }).pointerInput(Unit) { detectTapGestures { quickOpen = false } })
                AnimatedVisibility(quickOpen, Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp), enter = slideInVertically { it / 2 } + fadeIn(), exit = slideOutVertically { it / 2 } + fadeOut()) {
                    QuickBar(model, controller, guides, openEv, requestAudioPermission, openSettings, { quickOpen = false })
                }
            }
        }
        val stageNow = rememberUpdatedState<@Composable () -> Unit> {
            CameraViewfinder(controller, owner, model, landscape, ready, interactive, grid, gridCross, level && levelAvailable, zoom, ev, shape,
                zoomRequest = { if (controlInput) controller.setZoom(it) },
                beyondLens = { asked -> if (controlInput && wide != null && (if (lens == 1f) asked < 0.88f else asked * lens > 1.08f)) { haptic(); controller.zoomTo(if (lens == 1f) wide.ratio else asked * lens); true } else false },
                evRequest = { if (controlInput) desiredEv = it }, openSettings = openSettings ?: {}, openQuick = openQuick,
                swipeMode = { step -> if (navigationEnabled(model) && !visit.asked) carouselModes(model).let { modes -> modes.getOrNull(modes.indexOf(model.shownMode) + if (step > 0) 1 else -1) }?.let { haptic(); controller.selectMode(it) } },
                recovery = { if (landscape) recovery() }) {
                model.sensor?.let { SensorOverlay(it, ready, colours = styleFilter(shownStyle(model))) }
                ShutterBlink(model.captureInFlight)
                if (landscape) floating()
            }
        }
        // The same viewfinder goes from one layout to the other, so that turning or folding the phone interrupts neither the picture nor a recording.
        val stage = remember { movableContentOf { stageNow.value() } }
        // What always stands below the picture. Anything that opens for a moment floats instead, so that the picture stays where it is.
        val choices: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (landscape) panels()
                if (model.shownMode == CameraMode.PORTRAIT && !(landscape && zoomOpen)) ApertureSelector(model.aperture, !model.captureInFlight && model.countdown == null) { haptic(); controller.selectAperture(it) }
                val note = if (model.camera.video.busy || model.shownMode == CameraMode.PORTRAIT && !landscape) null else modeHint(model)
                if (note != null) { if (!landscape) Text(note, Modifier.padding(horizontal = 24.dp).heightIn(min = 48.dp).wrapContentHeight(), color = CamColors.Secondary, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                else if (!visit.asked && model.camera.mode == CameraMode.PHOTO && model.shownMode != CameraMode.PORTRAIT && !(evOpen && landscape))
                    ProfileSelector(model.profile, !model.captureInFlight && model.countdown == null, landscape || narrowText, { haptic(); controller.selectProfile(it) })
            }
        }
        val deck: @Composable (Boolean) -> Unit = { vertical ->
            if (model.camera.mode == CameraMode.VIDEO) VideoCaptureDeck(model, controller, owner, vertical, ready, { galleryOpen = true }, { videosOpen = true }) else CaptureDeck(vertical, interactive, controlInput && desiredEv == null && (!model.controlsBusy || model.settling), model.camera.photo.busy || model.captureInFlight,
                model.camera.photo.saving == MediaSavingState.WRITING || model.ioBusy,
                thumbnailUri != null || visit.locked || model.retained.isNotEmpty(), model.retained.isNotEmpty(), thumbnail, if (model.shownMode == CameraMode.MACRO) 1 else model.choices.size, model.countdown != null,
                if (model.improvement.active != null) model.improvement.progress else if (model.processing != null) model.processing.progress else if (model.improvement.waiting > 0) 0f else null,
                queueing = ready && model.sensor == null && !model.queued && (model.camera.photo.busy || model.ioBusy || model.captureInFlight), exposures = model.exposures,
                shutter = { haptic(); controller.pressShutter() },
                review = { if (model.retained.isNotEmpty()) retainedOpen = true else galleryOpen = true },
                switch = { haptic(); controller.switchCamera() }, hold = { controller.startSeries().also { if (it) haptic() } }, release = controller::endSeries)
        }
        val capsule: @Composable () -> Unit = {
            TopInstrumentCapsule(model, interactive, flash && !model.torchOn, { haptic(); controller.cycleFlash() }, { haptic(); controller.setSelfTimer(SelfTimer.entries[(model.selfTimer.ordinal + 1) % SelfTimer.entries.size]) }, { haptic(); controller.cycleResolution() }, { haptic(); controller.selectFormat(model.format.next) },
                FilmChoices({ haptic(); if (model.recording.audioRequested) controller.setVideoAudio(false) else requestAudioPermission() }, { haptic(); controller.selectVideoQuality(it) }, { haptic(); controller.selectFrameRate(it) }, { haptic(); controller.setVideoSteady(it) }), { controller.video.level }, openSettings)
        }
        val modes: @Composable () -> Unit = { if (!visit.asked) ModeCarousel(model, controller::selectMode) { modesOpen = true } }
        val safe = WindowInsets.safeDrawing
        if (!landscape) UprightStage(shape,
            above = { Box(Modifier.windowInsetsPadding(safe.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) { capsule() } },
            below = { Column(Modifier.verticalSwipe(openQuick) { quickOpen = false }.windowInsetsPadding(safe.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))) { choices(); modes(); deck(false) } },
            floating = floating, stage = stage)
        else Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            // A 128dp grip cannot expose three primary modes. Give navigation its
            // own real width instead of making a clipped neighbouring tab the only
            // pointer route. Large text uses a full-width row below the capsule.
            if (sideBySideHeader) Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { capsule() }
                Box(Modifier.width(288.dp)) { modes() }
            } else { capsule(); modes() }
            Row(Modifier.weight(1f)) {
                Column(Modifier.weight(1f)) { Box(Modifier.weight(1f)) { stage() }; Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { status() } }
                Column(Modifier.width(if (wideRail) 208.dp else 128.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    choices()
                    if (wideRail) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { deck(false) }
                    else Box(Modifier.weight(1f)) { deck(true) }
                }
            }
        }
    }
    }
    codeOpen?.let { found -> CodeDialog(found) { codeOpen = null; controller.extras.dropCode() } }
    WindowCare(model, (owner as? android.app.Activity)?.window)
    if (model.screenLight) Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFFFFF6EC)).pointerInput(Unit) { detectTapGestures { } })
    controller.ui.served?.let { VisitPage(it, model.camera.mode == CameraMode.VIDEO, visit) }
    // The effect above closes these again. Until it has run they must not show for a single frame either.
    if (visit.narrow) { if (modesOpen && !visit.asked) ModeLibrarySheet(model, controller::selectMode, { modesOpen = false }) { modesOpen = false }; return }
    if (trayOpen) SettingsPage(model, controller, guides, openEv, SettingsWays(requestAudioPermission, { infoOpen = true }, { feedbackOpen = true }, { labOpen = true }, recoverMedia, { testOpen = true }, { bandOpen = true }, { storageOpen = true; libraryOpen = true }, { welcome = true }, settings)) { trayOpen = false }
    if (retainedOpen) RetainedMediaPanel(controller, model, review, save, export) { retainedOpen = false }
    if (galleryOpen || libraryOpen) MediaGallery(model, !libraryOpen, remember(controller) { GalleryActions(controller::improve, { controller.edit(it.photo, it.edit, it.instead) }, controller::processingThreads, controller::steadyVideo, shareAll, review, controller::film, controller::hurryVideos) }, arrived, arrivalSeen, storageOpen) {
        galleryOpen = false; libraryOpen = false; storageOpen = false }
    if (modesOpen) ModeLibrarySheet(model, controller::selectMode, { modesOpen = false; bandOpen = true }) { modesOpen = false }
    if (bandOpen) ModeBandSheet(model, { band -> controller.wish { it.copy(band = band) } }) { bandOpen = false }
    if (welcome) WelcomePage(requestPermission, model.profile, controller::selectProfile) { welcome = false }
    if (videosOpen) RetainedVideoPanel(model, controller, review, exportVideo) { videosOpen = false }
    if (testOpen) PhoneTestSheet(model, controller, shareFeedback) { testOpen = false; controller.closePhoneTest() }
    if (infoOpen) TechnicalPanel(model, remember(current) { controller.previewResponsiveness() }) { infoOpen = false }
    if (feedbackOpen) FeedbackPanel(model, shareFeedback) { feedbackOpen = false }
    if (BuildConfig.EXPERIMENTAL_BUILD && labOpen) LaboratoryPanel(model, labEnabled, labTelemetry,
        enable = { labEnabled = it; if (!it) labTelemetry = false }, telemetry = { labTelemetry = it }) { labOpen = false }
}

/**
 * Keeps the screen on while something runs that nobody touches: a recording, a countdown, a photo out of several exposures. A long time-lapse
 * goes dark after a while instead of stopping, and a touch brings the picture back. A screen that lights a selfie is as bright as it can be.
 */
@Composable private fun WindowCare(model: CameraUiState, window: android.view.Window?) {
    val view = LocalView.current; val filming = model.camera.video.busy; val awake = filming || model.countdown != null || model.exposures != null || model.sensor != null || model.screenLight
    DisposableEffect(view, awake) { view.keepScreenOn = awake; onDispose { view.keepScreenOn = false } }
    val patient = filming && model.shownMode == CameraMode.TIME_LAPSE; var dark by remember(patient) { mutableStateOf(false) }
    if (patient && !dark) LaunchedEffect(Unit) { delay(DARK_AFTER); dark = true }
    val bright = if (model.screenLight) 1f else if (patient && dark) 0.01f else android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
    DisposableEffect(window, bright) {
        fun set(value: Float) { window?.let { it.attributes = it.attributes.apply { screenBrightness = value } } }
        set(bright); onDispose { set(android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) }
    }
    if (patient && dark) Box(Modifier.fillMaxSize().background(CamColors.Void).clickable(interactionSource = null, indication = null, role = Role.Button) { dark = false }, contentAlignment = Alignment.Center) { Text(stringResource(R.string.time_lapse_dark), color = CamColors.Secondary, fontSize = 15.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(32.dp)) }
}
private const val DARK_AFTER = 20_000L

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
        if (model.resting) SceneBadge(stringResource(R.string.badge_resting))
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
        model.series -> stringResource(R.string.series_running, model.exposures?.done ?: 0)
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
            Text("Preview ${model.previewDimensions ?: "unknown"}; bound still ${model.photoDimensions ?: "unknown"}. FILL_CENTER, format ${model.format}.")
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
