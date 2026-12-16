package com.precisioncam.app.camera

import android.app.Application
import android.net.Uri
import android.view.Surface
import androidx.camera.view.PreviewView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.precisioncam.app.R
import com.precisioncam.app.media.MediaRepository
import com.precisioncam.core.camera.AppliedProcessing
import com.precisioncam.core.camera.CameraEffect
import com.precisioncam.core.camera.CameraError
import com.precisioncam.core.camera.CameraEvent
import com.precisioncam.core.camera.CameraReducer
import com.precisioncam.core.camera.CameraState
import com.precisioncam.core.camera.CameraTransition
import com.precisioncam.core.camera.CaptureOutcome
import com.precisioncam.core.camera.PhotoDecision
import com.precisioncam.core.camera.PhotoPolicy
import com.precisioncam.core.camera.PreviewLifecycle
import com.precisioncam.core.camera.StillOutput
import com.precisioncam.core.device.CameraCapabilities
import com.precisioncam.core.device.Facing
import com.precisioncam.core.device.Feature
import com.precisioncam.core.device.SessionGeneration
import com.precisioncam.core.media.MediaKind
import com.precisioncam.core.media.PrivateMediaInventory
import com.precisioncam.core.performance.ThermalState
import com.precisioncam.core.processing.PhotoProfile
import com.precisioncam.core.video.RecordingError
import com.precisioncam.core.video.RecordingResult
import com.precisioncam.core.video.RecordingState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference
import java.util.UUID

data class FocusReticleState(
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.5f,
    val visible: Boolean = false,
    val locked: Boolean = false,
    val dimmed: Boolean = false,
)

enum class ActiveSheet {
    NONE,
    PROFILE_INSPECTOR,
    SETTINGS,
    REVIEW,
}

data class CameraUiState(
    val cameraState: CameraState = CameraState(),
    val discoveredCameras: List<DiscoveredCamera> = emptyList(),
    val activeCameraId: String? = null,
    val capabilities: CameraCapabilities? = null,
    val thermalState: ThermalState = ThermalState.UNKNOWN,
    val captureMode: CaptureMode = CaptureMode.PHOTO,
    val stillOutput: StillOutput = StillOutput.JPEG,
    val requestedProfile: PhotoProfile = PhotoProfile.NATURAL,
    val photoDecision: PhotoDecision? = null,
    val flashOption: FlashOption = FlashOption.OFF,
    val timerOption: TimerOption = TimerOption.OFF,
    val timerCountdownRemaining: Int = 0,
    val zoomRatio: Float = 1.0f,
    val minZoomRatio: Float = 1.0f,
    val maxZoomRatio: Float = 1.0f,
    val evIndex: Int = 0,
    val focusReticle: FocusReticleState = FocusReticleState(),
    val proSettings: ProManualSettings = ProManualSettings(),
    val preferences: UserPreferences = UserPreferences(),
    val rollDegrees: Float = 0f,
    val histogramBins: List<Float> = emptyList(),
    val recordingDurationMillis: Long = 0L,
    val videoAudioEnabled: Boolean = true,
    val showAudioPermissionDialog: Boolean = false,
    val exposurePulseTick: Long = 0L,
    val quickSettingsExpanded: Boolean = false,
    val activeSheet: ActiveSheet = ActiveSheet.NONE,
    val recentCaptures: List<SessionCaptureItem> = emptyList(),
    val privateInventory: PrivateMediaInventory = PrivateMediaInventory(),
    val statusBannerText: String? = null,
    val effectiveVideoHeight: Int? = null,
    val capabilityNotice: CapabilityNotice? = null,
    val cameraPermissionPermanentlyDenied: Boolean = false,
    val noCameraHardware: Boolean = false,
)

class CameraViewModel(application: Application) : AndroidViewModel(application) {

    private val processNonce = UUID.randomUUID().toString()
    private val preferencesStore = PreferencesStore(application)
    val mediaRepository = MediaRepository(application)
    private val probe = AndroidCapabilityProbe(application)
    private val thermalMonitor = ThermalMonitor(application)
    private val levelTracker = OrientationAndLevelTracker(application)
    private val controller = PrecisionCameraController(application, probe, mediaRepository)

    private val _uiState = MutableStateFlow(
        CameraUiState(
            preferences = preferencesStore.load(),
            privateInventory = mediaRepository.privateInventory.value,
        ),
    )
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private var boundLifecycleOwnerRef: WeakReference<LifecycleOwner>? = null
    private var boundPreviewViewRef: WeakReference<PreviewView>? = null
    private var generationCounter = 0L
    private var sessionJob: Job? = null
    private var modeDebounceJob: Job? = null
    private var focusFadeJob: Job? = null
    private var timerJob: Job? = null
    private var bannerJob: Job? = null
    private var currentSurfaceRotation: Int = Surface.ROTATION_0
    private var pendingRecordingAudioChoice = false

    init {
        thermalMonitor.start()
        levelTracker.start()

        viewModelScope.launch {
            thermalMonitor.thermalState.collect { thermal ->
                val prev = _uiState.value.thermalState
                _uiState.update { it.copy(thermalState = thermal) }
                if (thermal == ThermalState.CRITICAL && prev != ThermalState.CRITICAL) {
                    dispatchEvent(CameraEvent.CriticalThermal)
                } else if (prev == ThermalState.CRITICAL && thermal != ThermalState.CRITICAL) {
                    dispatchEvent(CameraEvent.ThermalRecovered)
                    reopenIfForeground()
                }
                refreshPhotoDecision()
            }
        }

        viewModelScope.launch {
            levelTracker.rollDegrees.collect { roll ->
                _uiState.update { it.copy(rollDegrees = roll) }
            }
        }

        viewModelScope.launch {
            levelTracker.surfaceRotation.collect { rotation ->
                currentSurfaceRotation = rotation
                controller.updateTargetRotation(rotation)
            }
        }

        viewModelScope.launch {
            mediaRepository.privateInventory.collect { inv ->
                _uiState.update { it.copy(privateInventory = inv) }
            }
        }
    }

    fun attachPreviewHost(lifecycleOwner: LifecycleOwner, previewView: PreviewView) {
        val prevView = boundPreviewViewRef?.get()
        val prevOwner = boundLifecycleOwnerRef?.get()
        boundLifecycleOwnerRef = WeakReference(lifecycleOwner)
        boundPreviewViewRef = WeakReference(previewView)
        if (_uiState.value.cameraState.preview == PreviewLifecycle.BINDING &&
            (prevView !== previewView || prevOwner !== lifecycleOwner)
        ) {
            bindCurrentSession()
        }
    }

    fun detachPreviewHost(previewView: PreviewView) {
        if (boundPreviewViewRef?.get() === previewView) {
            boundPreviewViewRef = null
            boundLifecycleOwnerRef = null
        }
    }

    fun onForeground(cameraPermissionGranted: Boolean) {
        val currentState = _uiState.value
        val camState = currentState.cameraState
        // Avoid duplicate opens when permission dialog closes and ON_RESUME fires immediately after
        if (camState.foreground &&
            camState.permissionGranted == cameraPermissionGranted &&
            camState.preview in setOf(PreviewLifecycle.DISCOVERING, PreviewLifecycle.BINDING, PreviewLifecycle.ACTIVE) &&
            currentState.discoveredCameras.isNotEmpty()
        ) {
            return
        }

        sessionJob?.cancel()
        sessionJob = viewModelScope.launch {
            controller.ensureInitialized()
            val discovered = probe.discoverCameras()
            if (discovered.isEmpty()) {
                _uiState.update { it.copy(discoveredCameras = emptyList(), noCameraHardware = true) }
                return@launch
            }
            val selectedId = _uiState.value.activeCameraId?.takeIf { id -> discovered.any { it.cameraId == id } }
                ?: discovered.firstOrNull { it.facing == Facing.BACK }?.cameraId
                ?: discovered.first().cameraId

            _uiState.update {
                it.copy(
                    discoveredCameras = discovered,
                    activeCameraId = selectedId,
                    noCameraHardware = false,
                )
            }

            val nextGen = allocateNextGeneration(selectedId)
            val events = CapabilityLogic.buildRecoveryEvents(
                current = _uiState.value.cameraState,
                permissionGranted = cameraPermissionGranted,
                nextGeneration = nextGen,
            )
            var lastTransition: CameraTransition? = null
            for (evt in events) {
                lastTransition = dispatchEvent(evt)
            }
            if (lastTransition is CameraTransition.Accepted && cameraPermissionGranted) {
                val activeGen = lastTransition.state.generation ?: nextGen
                runProbeAndBind(activeGen)
            }
        }
    }

    fun onBackground() {
        sessionJob?.cancel()
        modeDebounceJob?.cancel()
        timerJob?.cancel()
        _uiState.update { it.copy(timerCountdownRemaining = 0) }
        dispatchEvent(CameraEvent.Backgrounded)
    }

    fun onCameraPermissionResult(granted: Boolean, permanentlyDenied: Boolean) {
        _uiState.update { it.copy(cameraPermissionPermanentlyDenied = permanentlyDenied && !granted) }
        if (granted) {
            onForeground(cameraPermissionGranted = true)
        } else {
            dispatchEvent(CameraEvent.PermissionRevoked)
        }
    }

    fun onPreviewStreamStateChanged(streaming: Boolean) {
        if (!streaming) return
        val state = _uiState.value.cameraState
        val gen = state.generation ?: return
        if (state.preview == PreviewLifecycle.BINDING) {
            dispatchEvent(CameraEvent.PreviewStarted(gen))
            refreshPhotoDecision()
        }
    }

    fun onRetryCamera() {
        val current = _uiState.value.cameraState
        val cameraId = _uiState.value.activeCameraId ?: run {
            onForeground(cameraPermissionGranted = current.permissionGranted)
            return
        }
        sessionJob?.cancel()
        sessionJob = viewModelScope.launch {
            controller.ensureInitialized()
            val nextGen = allocateNextGeneration(cameraId)
            val events = CapabilityLogic.buildRecoveryEvents(
                current = _uiState.value.cameraState,
                permissionGranted = _uiState.value.cameraState.permissionGranted,
                nextGeneration = nextGen,
            )
            var lastTransition: CameraTransition? = null
            for (evt in events) {
                lastTransition = dispatchEvent(evt)
            }
            if (lastTransition is CameraTransition.Accepted && lastTransition.state.permissionGranted) {
                val activeGen = lastTransition.state.generation ?: nextGen
                runProbeAndBind(activeGen)
            }
        }
    }

    fun switchToPrimaryCamera() {
        val primary = _uiState.value.discoveredCameras.firstOrNull { it.facing == Facing.BACK }
            ?: _uiState.value.discoveredCameras.firstOrNull()
            ?: return
        switchCameraTo(primary.cameraId)
    }

    fun toggleFrontBackCamera() {
        val state = _uiState.value
        if (state.cameraState.video.busy || state.cameraState.photo.busy) return
        val cams = state.discoveredCameras
        if (cams.size < 2) return
        val currentIndex = cams.indexOfFirst { it.cameraId == state.activeCameraId }.coerceAtLeast(0)
        val nextCam = cams[(currentIndex + 1) % cams.size]
        switchCameraTo(nextCam.cameraId)
        showStatusBanner("Switched to ${nextCam.displayLabel}")
    }

    private fun switchCameraTo(targetCameraId: String) {
        val state = _uiState.value
        if (state.cameraState.video.busy || state.cameraState.photo.busy) return
        if (state.activeCameraId == targetCameraId && state.cameraState.preview == PreviewLifecycle.ACTIVE) return

        // Reset per-camera controls strictly on switch (QA-05)
        _uiState.update {
            it.copy(
                activeCameraId = targetCameraId,
                evIndex = 0,
                zoomRatio = 1.0f,
                flashOption = FlashOption.OFF,
                focusReticle = FocusReticleState(),
                proSettings = ProManualSettings(),
                histogramBins = emptyList(),
            )
        }
        rebindWithFreshGeneration(targetCameraId)
    }

    fun selectCaptureMode(mode: CaptureMode) {
        val state = _uiState.value
        if (state.cameraState.video.busy || state.cameraState.photo.busy) return
        if (state.captureMode == mode) return

        // Immediate pill feedback; 120ms debounced camera session rebind (DESIGN_SYSTEM.md §6.1)
        _uiState.update {
            it.copy(
                captureMode = mode,
                quickSettingsExpanded = false,
                proSettings = if (mode == CaptureMode.PRO) it.proSettings else ProManualSettings(),
            )
        }
        refreshDerivedCapabilityState()
        modeDebounceJob?.cancel()
        modeDebounceJob = viewModelScope.launch {
            delay(120L)
            val camId = _uiState.value.activeCameraId ?: return@launch
            rebindWithFreshGeneration(camId)
        }
    }

    fun selectPhotoProfile(profile: PhotoProfile) {
        _uiState.update { it.copy(requestedProfile = profile) }
        refreshPhotoDecision()
    }

    fun selectStillOutput(output: StillOutput) {
        _uiState.update { it.copy(stillOutput = output) }
        refreshPhotoDecision()
    }

    fun cycleFlashOption() {
        val caps = _uiState.value.capabilities
        val gen = _uiState.value.cameraState.generation
        if (caps == null || gen == null || !caps.supports(Feature.FLASH, gen)) return

        val options = if (_uiState.value.captureMode == CaptureMode.VIDEO) {
            listOf(FlashOption.OFF, FlashOption.TORCH)
        } else {
            listOf(FlashOption.OFF, FlashOption.AUTO, FlashOption.ON, FlashOption.TORCH)
        }
        val currentIdx = options.indexOf(_uiState.value.flashOption).coerceAtLeast(0)
        val next = options[(currentIdx + 1) % options.size]
        _uiState.update { it.copy(flashOption = next) }
        controller.applyFlashOption(next)
    }

    fun cycleTimerOption() {
        val options = TimerOption.entries
        val next = options[(_uiState.value.timerOption.ordinal + 1) % options.size]
        _uiState.update { it.copy(timerOption = next) }
    }

    fun onShutterTapped(hasAudioPermission: Boolean) {
        val state = _uiState.value
        if (state.captureMode == CaptureMode.VIDEO) {
            onVideoRecordTapped(hasAudioPermission)
            return
        }
        if (state.cameraState.preview != PreviewLifecycle.ACTIVE || state.cameraState.photo.busy || state.cameraState.video.busy) {
            return
        }
        val timerSec = state.timerOption.seconds
        if (timerSec > 0 && state.timerCountdownRemaining == 0) {
            timerJob?.cancel()
            timerJob = viewModelScope.launch {
                for (sec in timerSec downTo 1) {
                    _uiState.update { it.copy(timerCountdownRemaining = sec) }
                    delay(1_000L)
                }
                _uiState.update { it.copy(timerCountdownRemaining = 0) }
                executePhotoCapture()
            }
        } else if (state.timerCountdownRemaining > 0) {
            // Cancel active countdown on second tap
            timerJob?.cancel()
            _uiState.update { it.copy(timerCountdownRemaining = 0) }
        } else {
            executePhotoCapture()
        }
    }

    private fun executePhotoCapture() {
        refreshPhotoDecision()
        val decision = _uiState.value.photoDecision
        if (decision !is PhotoDecision.Available) {
            showStatusBanner("Capture unavailable: ${(decision as? PhotoDecision.Unavailable)?.reason?.name ?: "NOT_READY"}")
            return
        }
        val captureId = "photo_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        val shutterTransition = dispatchEvent(CameraEvent.Shutter(captureId))
        if (shutterTransition !is CameraTransition.Accepted) return

        val applied = AppliedProcessing(PhotoProfile.NATURAL)
        val isFront = _uiState.value.capabilities?.facing == Facing.FRONT
        val mirrorSelfie = isFront && _uiState.value.preferences.saveMirroredSelfies

        controller.capturePhotoToTempFile(
            onAcquired = { tempFile ->
                // Sensor acquisition completed — emit ExposureCompleted and pulse viewfinder frame (90ms)
                dispatchEvent(CameraEvent.ExposureCompleted(captureId, processingRequired = false))
                _uiState.update { it.copy(exposurePulseTick = it.exposurePulseTick + 1L) }

                dispatchEvent(CameraEvent.SaveStarted(captureId))
                viewModelScope.launch {
                    val persistResult = mediaRepository.persistCapturedJpeg(
                        tempJpegFile = tempFile,
                        applied = applied,
                        mirrorHorizontally = mirrorSelfie,
                    )
                    when (val outcome = persistResult.outcome) {
                        is CaptureOutcome.Published -> {
                            dispatchEvent(CameraEvent.MediaPublished(captureId, outcome.media))
                            prependSessionCapture(
                                SessionCaptureItem(
                                    id = captureId,
                                    mediaUri = outcome.media.uri,
                                    retainedToken = null,
                                    kind = MediaKind.PHOTO,
                                    timestampMillis = System.currentTimeMillis(),
                                    applied = outcome.applied,
                                    exifSummary = persistResult.exifSummary,
                                ),
                            )
                            showStatusBanner(getStringRes(R.string.status_photo_published))
                        }
                        is CaptureOutcome.Retained -> {
                            dispatchEvent(CameraEvent.MediaRetained(captureId, outcome.media))
                            prependSessionCapture(
                                SessionCaptureItem(
                                    id = captureId,
                                    mediaUri = null,
                                    retainedToken = outcome.media.token,
                                    kind = MediaKind.PHOTO,
                                    timestampMillis = System.currentTimeMillis(),
                                    applied = applied,
                                    exifSummary = persistResult.exifSummary,
                                ),
                            )
                            showStatusBanner(getStringRes(R.string.status_photo_retained))
                        }
                        is CaptureOutcome.Failed -> {
                            dispatchEvent(CameraEvent.PhotoFailed(captureId, outcome.error))
                            showStatusBanner("Save failed: ${outcome.error.name}")
                        }
                    }
                }
            },
            onError = { error ->
                dispatchEvent(CameraEvent.PhotoFailed(captureId, error))
                showStatusBanner("Capture failed: ${error.name}")
            },
        )
    }

    private fun onVideoRecordTapped(hasAudioPermission: Boolean) {
        val state = _uiState.value
        val videoPhase = state.cameraState.video.phase
        if (videoPhase == RecordingState.RECORDING || videoPhase == RecordingState.STARTING) {
            showStatusBanner(getStringRes(R.string.status_video_finalizing))
            dispatchEvent(CameraEvent.VideoStopRequested)
            return
        }
        if (state.cameraState.preview != PreviewLifecycle.ACTIVE || state.cameraState.video.busy || state.cameraState.photo.busy) {
            return
        }
        if (state.capabilities?.videoProfiles.isNullOrEmpty()) {
            showStatusBanner("Video recording unavailable: no supported encoder profiles on this camera")
            return
        }
        if (state.videoAudioEnabled && !hasAudioPermission) {
            pendingRecordingAudioChoice = true
            _uiState.update { it.copy(showAudioPermissionDialog = true) }
            return
        }
        startVideoSession(audioEnabled = state.videoAudioEnabled && hasAudioPermission)
    }

    fun dismissAudioDialog() {
        pendingRecordingAudioChoice = false
        _uiState.update { it.copy(showAudioPermissionDialog = false) }
    }

    fun onRecordSilentConfirmed() {
        pendingRecordingAudioChoice = false
        _uiState.update { it.copy(showAudioPermissionDialog = false, videoAudioEnabled = false) }
        startVideoSession(audioEnabled = false)
    }

    fun onAudioPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(showAudioPermissionDialog = false, videoAudioEnabled = granted) }
        if (pendingRecordingAudioChoice) {
            pendingRecordingAudioChoice = false
            if (granted) {
                startVideoSession(audioEnabled = true)
            } else {
                _uiState.update { it.copy(showAudioPermissionDialog = true) }
            }
        }
    }

    fun toggleVideoAudioPreference() {
        if (_uiState.value.cameraState.video.busy) return
        _uiState.update { it.copy(videoAudioEnabled = !it.videoAudioEnabled) }
    }

    private fun startVideoSession(audioEnabled: Boolean) {
        val videoId = "video_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        val startReq = dispatchEvent(CameraEvent.VideoStartRequested(videoId))
        if (startReq !is CameraTransition.Accepted) return

        _uiState.update { it.copy(recordingDurationMillis = 0L) }
        val started = controller.startVideoRecording(
            audioEnabled = audioEnabled,
            onStarted = {
                dispatchEvent(CameraEvent.VideoStarted(videoId))
            },
            onDurationUpdate = { durationMs ->
                _uiState.update { it.copy(recordingDurationMillis = durationMs) }
            },
            onFinalized = { result ->
                // Ensure reducer is in FINALIZING before VideoFinalized if encoder terminated early
                if (_uiState.value.cameraState.video.phase in setOf(RecordingState.STARTING, RecordingState.RECORDING)) {
                    dispatchEvent(CameraEvent.VideoStopRequested)
                }
                dispatchEvent(CameraEvent.VideoFinalized(videoId, result))
                _uiState.update { it.copy(recordingDurationMillis = 0L) }
                when (result) {
                    is RecordingResult.Published -> {
                        prependSessionCapture(
                            SessionCaptureItem(
                                id = videoId,
                                mediaUri = result.media.uri,
                                retainedToken = null,
                                kind = MediaKind.VIDEO,
                                timestampMillis = System.currentTimeMillis(),
                                hasAudio = result.hasAudio,
                            ),
                        )
                        showStatusBanner(
                            if (result.hasAudio) {
                                getStringRes(R.string.status_video_published)
                            } else {
                                getStringRes(R.string.status_video_published_silent)
                            },
                        )
                    }
                    is RecordingResult.Failed -> {
                        showStatusBanner("Recording ended: ${result.error.name}")
                    }
                }
            },
        )
        if (!started) {
            if (_uiState.value.cameraState.video.phase == RecordingState.STARTING) {
                dispatchEvent(CameraEvent.VideoStopRequested)
                dispatchEvent(CameraEvent.VideoFinalized(videoId, RecordingResult.Failed(RecordingError.ENCODER_FAILED)))
            }
        }
    }

    fun setZoomRatio(ratio: Float) {
        val state = _uiState.value
        val clamped = ratio.coerceIn(state.minZoomRatio, state.maxZoomRatio)
        _uiState.update { it.copy(zoomRatio = clamped) }
        controller.setZoomRatio(clamped)
    }

    fun stepZoom(delta: Float) {
        setZoomRatio(_uiState.value.zoomRatio + delta)
    }

    fun setExposureCompensationIndex(index: Int) {
        val evCap = _uiState.value.capabilities?.controls?.exposureCompensation?.descriptor ?: return
        val clamped = index.coerceIn(evCap.minIndex, evCap.maxIndex)
        _uiState.update { it.copy(evIndex = clamped) }
        controller.setExposureCompensationIndex(clamped)
    }

    fun resetExposureCompensation() {
        setExposureCompensationIndex(0)
    }

    fun onViewfinderTap(xPx: Float, yPx: Float, widthPx: Float, heightPx: Float, lockAfAe: Boolean) {
        val pv = boundPreviewViewRef?.get() ?: return
        val caps = _uiState.value.capabilities
        val gen = _uiState.value.cameraState.generation ?: return
        val focusCap = caps?.controls?.focus?.availableFor(gen)
        if (focusCap != null && !focusCap.supportsTapAf && !focusCap.supportsTapAe) return

        controller.tapToFocus(pv, xPx, yPx, lockAfAe)
        val xFrac = (xPx / widthPx.coerceAtLeast(1f)).coerceIn(0.08f, 0.92f)
        val yFrac = (yPx / heightPx.coerceAtLeast(1f)).coerceIn(0.08f, 0.92f)
        _uiState.update {
            it.copy(
                focusReticle = FocusReticleState(
                    xFraction = xFrac,
                    yFraction = yFrac,
                    visible = true,
                    locked = lockAfAe,
                    dimmed = false,
                ),
            )
        }
        focusFadeJob?.cancel()
        if (!lockAfAe) {
            focusFadeJob = viewModelScope.launch {
                delay(4_000L)
                _uiState.update { it.copy(focusReticle = it.focusReticle.copy(dimmed = true)) }
            }
        }
    }

    fun unlockAfAe() {
        controller.cancelFocusLock()
        _uiState.update { it.copy(focusReticle = FocusReticleState()) }
    }

    fun updateProSettings(transform: (ProManualSettings) -> ProManualSettings) {
        val next = transform(_uiState.value.proSettings)
        _uiState.update { it.copy(proSettings = next) }
        val caps = _uiState.value.capabilities
        val gen = _uiState.value.cameraState.generation
        val manualExpOk = caps != null && gen != null && caps.supports(Feature.MANUAL_EXPOSURE, gen)
        val manualFocusOk = caps != null && gen != null && caps.supports(Feature.MANUAL_FOCUS, gen)
        controller.applyProManualSettings(next, manualExpOk, manualFocusOk)
    }

    fun updatePreferences(transform: (UserPreferences) -> UserPreferences) {
        val prev = _uiState.value.preferences
        val next = transform(prev)
        preferencesStore.save(next)
        _uiState.update { it.copy(preferences = next) }
        refreshDerivedCapabilityState()
        val requiresRebind = prev.aspectRatio != next.aspectRatio ||
            prev.histogramEnabled != next.histogramEnabled ||
            prev.preferredVideoHeight != next.preferredVideoHeight
        if (requiresRebind && _uiState.value.cameraState.preview == PreviewLifecycle.ACTIVE && !_uiState.value.cameraState.video.busy) {
            _uiState.value.activeCameraId?.let { rebindWithFreshGeneration(it) }
        }
    }

    fun toggleQuickSettings(expanded: Boolean? = null) {
        _uiState.update { it.copy(quickSettingsExpanded = expanded ?: !it.quickSettingsExpanded) }
    }

    fun openSheet(sheet: ActiveSheet) {
        _uiState.update { it.copy(activeSheet = sheet, quickSettingsExpanded = false) }
    }

    fun closeSheet() {
        _uiState.update { it.copy(activeSheet = ActiveSheet.NONE) }
    }

    fun exportRetainedMedia(token: String, targetUri: Uri) {
        viewModelScope.launch {
            val ok = mediaRepository.exportRetainedToUri(token, targetUri)
            showStatusBanner(if (ok) "Exported retained capture to device storage" else "Export failed")
        }
    }

    fun buildDiagnosticJson(): String {
        val state = _uiState.value
        return mediaRepository.buildRedactedDiagnosticJson(
            appVersion = mediaRepository.resolveAppVersionName(),
            capabilities = state.capabilities,
            thermalState = state.thermalState,
            lastDecision = state.photoDecision,
        )
    }

    private fun rebindWithFreshGeneration(cameraId: String) {
        sessionJob?.cancel()
        sessionJob = viewModelScope.launch {
            val nextGen = allocateNextGeneration(cameraId)
            val events = CapabilityLogic.buildRecoveryEvents(
                current = _uiState.value.cameraState,
                permissionGranted = _uiState.value.cameraState.permissionGranted,
                nextGeneration = nextGen,
            )
            var lastTransition: CameraTransition? = null
            for (evt in events) {
                lastTransition = dispatchEvent(evt)
            }
            if (lastTransition is CameraTransition.Accepted && lastTransition.state.permissionGranted) {
                val activeGen = lastTransition.state.generation ?: nextGen
                runProbeAndBind(activeGen)
            }
        }
    }

    private suspend fun runProbeAndBind(generation: SessionGeneration) {
        val probed = probe.inspect(generation)
        if (_uiState.value.cameraState.generation != generation) return
        _uiState.update { it.copy(capabilities = probed) }
        refreshDerivedCapabilityState()
        val probeTransition = dispatchEvent(CameraEvent.ProbeCompleted(generation))
        if (probeTransition is CameraTransition.Accepted) {
            bindCurrentSession()
        }
    }

    private fun bindCurrentSession() {
        val owner = boundLifecycleOwnerRef?.get() ?: return
        val pv = boundPreviewViewRef?.get() ?: return
        val state = _uiState.value
        val gen = state.cameraState.generation ?: return
        val camId = state.activeCameraId ?: return

        val enableHistogram = state.preferences.histogramEnabled &&
            state.thermalState != ThermalState.SEVERE &&
            state.thermalState != ThermalState.CRITICAL

        val effectiveHeight = CapabilityLogic.resolveEffectiveVideoHeight(
            capabilities = state.capabilities,
            preferredHeight = state.preferences.preferredVideoHeight,
        )
        val videoProfilesAvailable = effectiveHeight != null

        val ok = controller.bindSession(
            lifecycleOwner = owner,
            previewView = pv,
            cameraId = camId,
            mode = state.captureMode,
            aspectRatio = state.preferences.aspectRatio,
            flashOption = state.flashOption,
            preferredVideoHeight = effectiveHeight ?: state.preferences.preferredVideoHeight,
            videoProfilesAvailable = videoProfilesAvailable,
            enableHistogram = enableHistogram,
            targetRotation = currentSurfaceRotation,
            onHistogramBins = { bins -> _uiState.update { it.copy(histogramBins = bins) } },
            onZoomRangeObserved = { minZ, maxZ ->
                _uiState.update {
                    it.copy(
                        minZoomRatio = minZ,
                        maxZoomRatio = maxZ,
                        zoomRatio = it.zoomRatio.coerceIn(minZ, maxZ),
                    )
                }
            },
        )
        if (!ok) {
            dispatchEvent(CameraEvent.CameraFailed(CameraError.BIND_FAILED))
            return
        }

        // Upgrade bound baseline session to Support.VERIFIED with DEVICE_OBSERVATION
        _uiState.value.capabilities?.let { currentCaps ->
            val verifiedCaps = if (state.captureMode == CaptureMode.VIDEO) {
                probe.withVerifiedVideoProfiles(currentCaps, gen)
            } else {
                probe.withVerifiedBaselineJpeg(currentCaps, gen)
            }
            _uiState.update { it.copy(capabilities = verifiedCaps) }
        }

        // If preview stream is already active (e.g. fast rebind), notify reducer immediately
        if (pv.previewStreamState.value == PreviewView.StreamState.STREAMING) {
            dispatchEvent(CameraEvent.PreviewStarted(gen))
        }
        refreshPhotoDecision()
    }

    private fun reopenIfForeground() {
        val current = _uiState.value.cameraState
        if (current.foreground && current.permissionGranted && !current.thermalBlocked) {
            val camId = _uiState.value.activeCameraId ?: return
            rebindWithFreshGeneration(camId)
        }
    }

    private fun refreshPhotoDecision() {
        val state = _uiState.value
        val caps = state.capabilities
        val gen = state.cameraState.generation
        if (caps != null && gen != null) {
            val budget = thermalMonitor.buildWorkloadBudget(recordingActive = state.cameraState.video.busy)
            val decision = PhotoPolicy.select(
                camera = caps,
                current = gen,
                permissionGranted = state.cameraState.permissionGranted,
                output = state.stillOutput,
                profile = state.requestedProfile,
                budget = budget,
                recipes = emptyList(),
                runtime = null,
            )
            _uiState.update { it.copy(photoDecision = decision) }
        }
        refreshDerivedCapabilityState()
    }

    private fun refreshDerivedCapabilityState() {
        val state = _uiState.value
        val effectiveHeight = CapabilityLogic.resolveEffectiveVideoHeight(
            capabilities = state.capabilities,
            preferredHeight = state.preferences.preferredVideoHeight,
        )
        val notice = CapabilityLogic.resolveCapabilityNotice(
            captureMode = state.captureMode,
            stillOutput = state.stillOutput,
            capabilities = state.capabilities,
            generation = state.cameraState.generation,
            photoDecision = state.photoDecision,
        )
        _uiState.update {
            it.copy(
                effectiveVideoHeight = effectiveHeight,
                capabilityNotice = notice,
            )
        }
    }

    private fun getStringRes(resId: Int): String = getApplication<Application>().getString(resId)

    private fun dispatchEvent(event: CameraEvent): CameraTransition {
        val current = _uiState.value.cameraState
        val transition = CameraReducer.reduce(current, event)
        if (transition is CameraTransition.Accepted) {
            _uiState.update { it.copy(cameraState = transition.state) }
            executeEffects(transition.effects)
        }
        return transition
    }

    private fun executeEffects(effects: Set<CameraEffect>) {
        if (CameraEffect.INVALIDATE_CAPABILITIES in effects) {
            _uiState.update { it.copy(photoDecision = null) }
        }
        if (CameraEffect.FINALIZE_VIDEO in effects) {
            controller.stopVideoRecording()
        }
        if (CameraEffect.RELEASE_CAMERA in effects) {
            controller.unbindAll()
        }
    }

    private fun allocateNextGeneration(cameraId: String): SessionGeneration {
        val existing = _uiState.value.cameraState.generation
        generationCounter = maxOf(generationCounter + 1L, (existing?.number ?: 0L) + 1L)
        return SessionGeneration(
            cameraId = cameraId,
            processNonce = processNonce,
            number = generationCounter,
        )
    }

    private fun prependSessionCapture(item: SessionCaptureItem) {
        _uiState.update { it.copy(recentCaptures = (listOf(item) + it.recentCaptures).take(30)) }
    }

    private fun showStatusBanner(message: String) {
        _uiState.update { it.copy(statusBannerText = message) }
        bannerJob?.cancel()
        bannerJob = viewModelScope.launch {
            delay(3_200L)
            _uiState.update { it.copy(statusBannerText = null) }
        }
    }

    override fun onCleared() {
        thermalMonitor.stop()
        levelTracker.stop()
        controller.shutdown()
        super.onCleared()
    }
}
