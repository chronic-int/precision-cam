package com.precisioncam.app.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import androidx.camera.core.CameraInfo
import androidx.camera.core.DynamicRange
import androidx.camera.core.Preview
import androidx.camera.video.*
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.precisioncam.app.media.Processing
import com.precisioncam.app.media.*
import com.precisioncam.core.camera.CameraEvent
import com.precisioncam.core.camera.CameraMode
import com.precisioncam.core.device.SessionGeneration
import com.precisioncam.core.video.*
import java.util.concurrent.Executor
import java.util.concurrent.Executors

private object VideoWorkers {
    val encoder = Executors.newSingleThreadExecutor()
    val storage = Executors.newSingleThreadExecutor()
}
enum class VideoMediaNotice { NONE, PUBLISHED, EXPORTED }
data class VideoUiState(
    val qualities: List<String> = emptyList(), val selectedQuality: String? = null,
    val audioRequested: Boolean = false, val elapsedNanos: Long = 0, val recordedBytes: Long = 0,
    val controlPending: Boolean = false, val storageBusy: Boolean = false,
    val blockers: Set<VideoAdmissionBlock> = emptySet(), val error: RecordingError? = null,
    val retained: List<RetainedVideo> = emptyList(), val lastPublished: Uri? = null,
    val measurement: VideoMeasurement? = null,
    val mediaNotice: VideoMediaNotice = VideoMediaNotice.NONE,
    val eligibleQualities: List<String> = emptyList(),
    val rates: List<FrameRate> = listOf(FrameRate.STEADY), val rate: FrameRate = FrameRate.STEADY,
    /** The phone gives no 60 frames a second, so the app calculates the missing ones after the recording. */ val smoothMade: Boolean = false,
    /** Whether this camera can steady video at all, whether that is wanted, and what the open session does. */
    val steadyOffered: Boolean = false, val steady: SteadyChoice = SteadyChoice.NORMAL, val stream: VideoStream? = null,
    /** Frames per second of a high-speed session, or null in an ordinary one. */ val fast: Int? = null,
    val qualityReason: QualitySelectionReason? = null,
    val timings: RecordingTimings? = null,
    val storageProfile: VideoStorageProfile? = null,
)

/** Recorder/encoder ownership is separate from JPEG acquisition and publication workers. */
class VideoFeatureController(context: Context, private val main: Executor,
    private val changed: (VideoUiState) -> Unit,
    private val event: (CameraEvent) -> Unit,
    private val canStart: (String, SessionGeneration) -> Boolean,
    private val interruption: (String) -> RecordingError?,
    private val thermal: () -> com.precisioncam.core.performance.ThermalState,
    private val phase: () -> RecordingState,
) {
    private val app = context.applicationContext
    private val repository by lazy { VideoRepository(app) }
    private var recorder: Recorder? = null
    var useCase: VideoCapture<Recorder>? = null
        private set
    private var active: Recording? = null
    private var activeId: String? = null
    private var prepared: PreparedVideo? = null
    private var stopping = false
    private var finishing = false
    private var durationLimitMillis = 0L
    private var timings: RecordingTimings? = null
    private var qualityCamera: String? = null
    private var requestedQuality: String? = null
    private val rejectedQualities = mutableSetOf<RecordingQuality>()
    /** The session refused the extras at this quality, so it opens without them. */
    private var plainQuality: String? = null
    private var chosen: Quality? = null
    /** Which mode of the video session is open. It changes only between sessions. */ var scene = CameraMode.VIDEO
    /** Cameras whose high-speed session failed although it was advertised. */ private val slowOnly = mutableSetOf<String>()
    /** How many steps lighter the session has to be on this camera so that the viewfinder flows, see [com.precisioncam.core.camera.PaceRelief]. */ var lighter = 0
    private var fastRange: android.util.Range<Int>? = null
    private val preferences = app.getSharedPreferences("video", Context.MODE_PRIVATE)
    var ui = VideoUiState(rate = FrameRate.entries.getOrElse(preferences.getInt(RATE, 0)) { FrameRate.STEADY }, steady = SteadyChoice.entries.getOrElse(preferences.getInt(CHOICE, -1)) { if (preferences.getBoolean(STEADY, true)) SteadyChoice.NORMAL else SteadyChoice.OFF },
        audioRequested = preferences.getBoolean(AUDIO, true) && ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        private set
    private fun update(next: VideoUiState) { ui = next; changed(next) }
    private fun label(quality: Quality) = when (quality) {
        Quality.UHD -> "UHD"; Quality.FHD -> "FHD"; Quality.HD -> "HD"; Quality.SD -> "SD"
        else -> "Device quality"
    }
    /** What the app may still use. What was thrown away counts as used until it is collected, which must not cost a recording its quality. */
    private fun headroom(): Long {
        fun free() = Runtime.getRuntime().run { maxMemory() - (totalMemory() - freeMemory()) }
        val now = free(); if (now >= ENOUGH_MEMORY) return now
        Runtime.getRuntime().gc(); return free()
    }
    /** Chooses quality, frame rate, steadiness and data rate from what this camera advertises. */
    fun plan(info: CameraInfo, cameraId: String): VideoStream {
        check(activeId == null)
        val preferred = requestedQuality.takeIf { qualityCamera == cameraId }
        val previousError = ui.error.takeIf { phase() == RecordingState.FAILED }
        if (qualityCamera != cameraId) { rejectedQualities.clear(); requestedQuality = null; plainQuality = null }
        qualityCamera = cameraId
        update(ui.copy(qualities = emptyList(), eligibleQualities = emptyList(), selectedQuality = null, error = previousError, mediaNotice = VideoMediaNotice.NONE))
        fast(info, cameraId)?.let { return it }
        val capabilities = Recorder.getVideoCapabilities(info); val qualities = capabilities.getSupportedQualities(DynamicRange.SDR)
        if (qualities.isEmpty()) update(ui.copy(error = RecordingError.CAMERA_UNAVAILABLE))
        check(qualities.isNotEmpty()) { "No advertised SDR recorder quality" }
        val available = qualities.mapNotNull { runCatching { RecordingQuality.valueOf(label(it)) }.getOrNull() }.toSet()
        val selection = VideoQualityPolicy.selectAvoiding(rejectedQualities, available,
            // A sweep or an hour of time-lapse needs no more than full HD, and slow motion needs speed before size.
            if (scene in WORKED && RecordingQuality.FHD in available) RecordingQuality.FHD else preferred?.let { runCatching { RecordingQuality.valueOf(it) }.getOrNull() } ?: lightest(available), thermal(),
            headroom())
        // Trying a failed profile again means that every alternative is exhausted: start a new round.
        if (selection.selected in rejectedQualities) rejectedQualities.clear()
        update(ui.copy(qualityReason = if (preferred == null && lighter > 0) QualitySelectionReason.RESOURCE_FALLBACK else selection.reason, eligibleQualities = selection.eligible.map { it.name }))
        val choice = qualities.firstOrNull { label(it) == selection.selected?.name }
            ?: error("No resource-admitted advertised SDR quality")
        update(ui.copy(qualities = qualities.map(::label), selectedQuality = label(choice),
            error = previousError, blockers = emptySet(), controlPending = false))
        val rates = info.supportedFrameRateRanges.map { RateRange(it.lower, it.upper) }.toSet()
        val size = when (choice) { Quality.UHD -> android.util.Size(3840, 2160); Quality.HD -> android.util.Size(1280, 720); Quality.SD -> android.util.Size(720, 480); else -> android.util.Size(1920, 1080) }
        // A steadied viewfinder is worked out frame by frame, which a weaker phone does not manage in time.
        val viewfinder = lighter == 0 && Preview.getPreviewCapabilities(info).isStabilizationSupported
        val rate = when (scene) { CameraMode.SLOW_MOTION -> FrameRate.SMOOTH; CameraMode.TIME_LAPSE, CameraMode.PANORAMA -> FrameRate.STEADY; else -> ui.rate }
        // The app's stronger way needs the whole picture, and a sweep must not be held back at all.
        val phone = if (scene == CameraMode.PANORAMA) false else ui.steady == SteadyChoice.NORMAL
        val stream = VideoStreamPolicy.select(size.width, size.height, rate, rates, phone, capabilities.isStabilizationSupported, viewfinder, plainQuality == label(choice), thermal())
        chosen = choice; val real = VideoStreamPolicy.rates(rates, thermal()); val makes = android.os.Build.VERSION.SDK_INT >= 29 && FrameRate.SMOOTH !in real
        update(ui.copy(fast = null, rates = if (makes) FrameRate.entries else real, smoothMade = makes, steadyOffered = viewfinder || capabilities.isStabilizationSupported, stream = stream))
        return stream
    }
    /** The best size that a slower phone should start with, unless its owner asks for another. */
    private fun lightest(available: Set<RecordingQuality>): RecordingQuality? = if (lighter == 0) null else available.filter { it <= if (lighter == 1) RecordingQuality.FHD else RecordingQuality.HD }.maxOrNull()
    /** Four or eight times the ordinary frame rate, where the phone has a session for it. Only slow motion asks for that. */
    private fun fast(info: CameraInfo, cameraId: String): VideoStream? {
        fastRange = null; if (scene != CameraMode.SLOW_MOTION || cameraId in slowOnly) return null
        return runCatching {
            val offered = Recorder.getHighSpeedVideoCapabilities(info)?.getSupportedQualities(DynamicRange.SDR).orEmpty(); val quality = listOf(Quality.FHD, Quality.HD, Quality.SD).firstOrNull { it in offered } ?: return null
            val trial = HighSpeedVideoSessionConfig(VideoCapture.withOutput(Recorder.Builder().setQualitySelector(QualitySelector.from(quality)).build()), Preview.Builder().build())
            val range = info.getSupportedFrameRateRanges(trial).filter { it.lower == it.upper && it.upper >= 90 }.minByOrNull { it.upper } ?: return null
            val (width, height) = when (quality) { Quality.FHD -> 1920 to 1080; Quality.HD -> 1280 to 720; else -> 720 to 480 }
            chosen = quality; fastRange = range; val stream = VideoStream(RateRange(range.lower, range.upper), Steadiness.NONE, VideoStreamPolicy.bitRate(width, height, range.upper))
            update(ui.copy(qualities = listOf(label(quality)), eligibleQualities = listOf(label(quality)), selectedQuality = label(quality), qualityReason = QualitySelectionReason.BALANCED_CANDIDATE, blockers = emptySet(), controlPending = false,
                rates = listOf(FrameRate.STEADY), smoothMade = false, steadyOffered = false, stream = stream, fast = range.upper)); stream
        }.getOrNull()
    }
    /** The session for [preview] and the recorder when the ordinary one is not fast enough. */
    fun fastSession(preview: Preview): androidx.camera.core.SessionConfig? = fastRange?.let { HighSpeedVideoSessionConfig(checkNotNull(useCase), preview, it, false) }
    fun build(stream: VideoStream, rotation: Int): VideoCapture<Recorder> {
        check(activeId == null)
        val recorder = Recorder.Builder().setQualitySelector(QualitySelector.from(checkNotNull(chosen))).setTargetVideoEncodingBitRate(stream.bitRate).setExecutor(VideoWorkers.encoder).build()
        this.recorder = recorder
        return VideoCapture.Builder(recorder).setDynamicRange(DynamicRange.SDR).setTargetRotation(rotation).apply {
            if (fastRange == null) stream.rate?.let { setTargetFrameRate(android.util.Range(it.lower, it.upper)) }
            // A steady viewfinder steadies the recording as well; saying it twice, or denying it here, would undo that.
            if (stream.steadiness == Steadiness.VIDEO) setVideoStabilizationEnabled(true)
        }.build().also { useCase = it }
    }
    fun selectRate(rate: FrameRate): Boolean {
        if (activeId != null || ui.storageBusy || rate == ui.rate || rate !in ui.rates) return false
        preferences.edit { putInt(RATE, rate.ordinal) }; plainQuality = null; update(ui.copy(rate = rate)); return true
    }
    /** True when the open session has to change for it. */
    fun selectSteady(steady: SteadyChoice): Boolean {
        if (activeId != null || ui.storageBusy || steady == ui.steady) return false
        val phone = ui.steadyOffered && (steady == SteadyChoice.NORMAL || ui.steady == SteadyChoice.NORMAL)
        preferences.edit { putInt(CHOICE, steady.ordinal) }; if (phone) plainQuality = null; update(ui.copy(steady = steady)); return phone
    }
    fun selectQuality(label: String): Boolean {
        if (activeId != null || ui.storageBusy || label !in ui.eligibleQualities || label == ui.selectedQuality) return false
        requestedQuality = label; plainQuality = null; update(ui.copy(selectedQuality = label)); return true
    }
    /** Sound belongs to a film, so the microphone is asked for before the first one. Whoever says no is not asked again. */
    fun wantsMicrophone(): Boolean {
        if (preferences.contains(AUDIO) || preferences.getBoolean(ASKED, false) || ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) return false
        preferences.edit { putBoolean(ASKED, true) }; return true
    }
    fun setAudio(requested: Boolean) {
        if (activeId != null || ui.storageBusy) return
        val allowed = !requested || ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (allowed) preferences.edit { putBoolean(AUDIO, requested) }
        update(ui.copy(audioRequested = requested && allowed, error = if (allowed) null else RecordingError.AUDIO_PERMISSION_DENIED))
    }
    fun blocked(reasons: Set<VideoAdmissionBlock>) { update(ui.copy(blockers = reasons, storageBusy = false)) }
    fun reserve(id: String) {
        check(activeId == null); Processing.hold(app); activeId = id; stopping = false; finishing = false
        timings = RecordingTimings(SystemClock.elapsedRealtimeNanos())
        update(ui.copy(storageBusy = true, elapsedNanos = 0, recordedBytes = 0, error = null, blockers = emptySet(), measurement = null, storageProfile = null, mediaNotice = VideoMediaNotice.NONE, timings = timings))
    }
    fun decline(id: String, error: RecordingError) { terminal(id, error) }
    fun qualityAdmitted(): Boolean {
        val quality = ui.selectedQuality?.let { runCatching { RecordingQuality.valueOf(it) }.getOrNull() } ?: return false
        return VideoQualityPolicy.select(ui.qualities.mapNotNull { runCatching { RecordingQuality.valueOf(it) }.getOrNull() }.toSet(),
            quality, thermal(), headroom()).selected == quality
    }
    fun start(id: String, generation: SessionGeneration, limits: VideoLimits) {
        if (activeId != id || finishing) return
        if (stopping || !canStart(id, generation)) { terminal(id, RecordingError.CANCELLED); return }
        durationLimitMillis = limits.maximumDurationMillis
        // What is played faster, slower or as a picture has no use for its sound.
        val audio = ui.audioRequested && scene !in WORKED
        VideoWorkers.storage.execute {
            val output = runCatching { repository.prepare(audio) }
            main.execute {
                val source = output.getOrNull()
                if (source == null) { terminal(id, RecordingError.STORAGE_FULL); return@execute }
                prepared = source
                if (stopping || !canStart(id, generation)) { terminal(id, RecordingError.CANCELLED); return@execute }
                try {
                    if (ContextCompat.checkSelfPermission(app, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) throw SecurityException()
                    var pending = requireNotNull(recorder).prepareRecording(app, FileOutputOptions.Builder(source.file)
                        .setFileSizeLimit(limits.maximumBytes).setDurationLimitMillis(limits.maximumDurationMillis).build())
                    if (audio) {
                        if (ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                            terminal(id, RecordingError.AUDIO_PERMISSION_DENIED); return@execute
                        }
                        pending = pending.withAudioEnabled()
                    }
                    update(ui.copy(storageBusy = false))
                    active = pending.start(main) { native -> handle(id, native) }
                } catch (_: SecurityException) { terminal(id, when {
                    ContextCompat.checkSelfPermission(app, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED -> RecordingError.CAMERA_PERMISSION_REVOKED
                    audio && ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED -> RecordingError.AUDIO_PERMISSION_DENIED
                    else -> RecordingError.CAMERA_UNAVAILABLE
                }) }
                catch (_: Exception) { terminal(id, RecordingError.ENCODER_FAILED) }
            }
        }
    }
    private fun handle(id: String, native: VideoRecordEvent) {
        if (id != activeId || finishing) return
        when (native) {
            is VideoRecordEvent.Start -> {
                timings = timings?.copy(startCallbackNanos = SystemClock.elapsedRealtimeNanos())
                update(ui.copy(timings = timings)); event(CameraEvent.VideoStarted(id))
            }
            is VideoRecordEvent.Pause -> if (!stopping && phase() == RecordingState.RECORDING) { update(ui.copy(controlPending = false)); event(CameraEvent.VideoPaused(id)) }
            is VideoRecordEvent.Resume -> if (!stopping && phase() == RecordingState.PAUSED) { update(ui.copy(controlPending = false)); event(CameraEvent.VideoResumed(id)) }
            is VideoRecordEvent.Status -> {
                checkPermissions()
                enforceThermal(thermal(), native.recordingStats.recordedDurationNanos)
                if (ui.elapsedNanos / 1_000_000_000 != native.recordingStats.recordedDurationNanos / 1_000_000_000)
                    update(ui.copy(elapsedNanos = native.recordingStats.recordedDurationNanos, recordedBytes = native.recordingStats.numBytesRecorded))
            }
            is VideoRecordEvent.Finalize -> {
                timings = timings?.copy(finalizeCallbackNanos = SystemClock.elapsedRealtimeNanos())
                update(ui.copy(elapsedNanos = native.recordingStats.recordedDurationNanos, recordedBytes = native.recordingStats.numBytesRecorded))
                active = null
                val error = when (native.error) {
                    VideoRecordEvent.Finalize.ERROR_NONE, VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED, VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED -> null
                    VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE -> RecordingError.STORAGE_FULL
                    VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE -> RecordingError.SOURCE_INACTIVE
                    VideoRecordEvent.Finalize.ERROR_NO_VALID_DATA -> RecordingError.NO_VALID_DATA
                    VideoRecordEvent.Finalize.ERROR_ENCODING_FAILED, VideoRecordEvent.Finalize.ERROR_RECORDER_ERROR -> RecordingError.ENCODER_FAILED
                    else -> RecordingError.FINALIZATION_FAILED
                }
                terminal(id, interruption(id) ?: error)
            }
        }
    }
    private fun terminal(id: String, failure: RecordingError?) {
        if (id != activeId || finishing) return
        finishing = true
        event(CameraEvent.VideoStopRequested)
        val cause = interruption(id) ?: failure
        update(ui.copy(storageBusy = true, controlPending = false))
        val output = prepared
        val queuedAt = SystemClock.elapsedRealtimeNanos()
        VideoWorkers.storage.execute {
            val startedAt = SystemClock.elapsedRealtimeNanos()
            val result = runCatching {
                if (output == null) VideoWriteResult(RecordingResult.Failed(cause ?: RecordingError.FINALIZATION_FAILED))
                else repository.finish(output.token, cause)
            }.getOrElse { VideoWriteResult(RecordingResult.Failed(cause ?: RecordingError.PUBLICATION_FAILED)) }
            val repositoryCompletedAt = SystemClock.elapsedRealtimeNanos()
            val items = runCatching { repository.retained() }.getOrDefault(emptyList())
            val inventoryCompletedAt = SystemClock.elapsedRealtimeNanos()
            main.execute {
                if (activeId != id) return@execute
                activeId = null; active = null; prepared = null; stopping = false; finishing = false
                val completedAt = SystemClock.elapsedRealtimeNanos()
                timings = timings?.copy(storageResultNanos = completedAt,
                    publicationNanos = result.storageProfile?.durableAcknowledgementNanos.takeIf { result.result is RecordingResult.Published },
                    storageQueuedNanos = queuedAt, storageStartedNanos = startedAt,
                    repositoryCompletedNanos = repositoryCompletedAt, inventoryCompletedNanos = inventoryCompletedAt)
                update(ui.copy(storageBusy = false, error = (result.result as? RecordingResult.Failed)?.error, retained = items,
                    lastPublished = (result.result as? RecordingResult.Published)?.media?.uri?.value?.let(Uri::parse) ?: ui.lastPublished,
                    measurement = result.measurement, storageProfile = result.storageProfile, mediaNotice = if (result.result is RecordingResult.Published) VideoMediaNotice.PUBLISHED else VideoMediaNotice.NONE, timings = timings))
                event(CameraEvent.VideoFinalized(id, result.result)); Processing.release(app)
            }
        }
    }
    fun savedComposition(requestNanos: Long) {
        val current = timings ?: return
        if (current.requestNanos != requestNanos || current.savedCompositionNanos != null || current.publicationNanos == null ||
            ui.mediaNotice != VideoMediaNotice.PUBLISHED || phase() != RecordingState.FINALIZED) return
        timings = current.copy(savedCompositionNanos = SystemClock.elapsedRealtimeNanos())
        update(ui.copy(timings = timings))
    }
    fun stop() {
        if (activeId == null || stopping) return
        timings = timings?.copy(stopRequestNanos = SystemClock.elapsedRealtimeNanos())
        stopping = true
        // If storage is still preparing, its completion will decline start and retain safely.
        runCatching { active?.stop() }.onFailure { /* Await Recorder's terminal callback; do not publish an open file. */ }
    }
    fun enforceThermal(state: com.precisioncam.core.performance.ThermalState, elapsed: Long = ui.elapsedNanos) {
        val id = activeId ?: return
        if (finishing) return
        VideoAdmissionPolicy.continuationFailure(state, elapsed, durationLimitMillis)?.let { event(CameraEvent.VideoInterrupted(id, it)) }
    }
    fun pause() {
        if (phase() != RecordingState.RECORDING || ui.controlPending || stopping || active == null) return
        update(ui.copy(controlPending = true))
        runCatching { active?.pause() }.onFailure { update(ui.copy(controlPending = false, error = RecordingError.CAMERA_UNAVAILABLE)) }
    }
    fun resume() {
        if (phase() != RecordingState.PAUSED || ui.controlPending || stopping || active == null) return
        update(ui.copy(controlPending = true))
        runCatching { active?.resume() }.onFailure { update(ui.copy(controlPending = false, error = RecordingError.CAMERA_UNAVAILABLE)) }
    }
    fun unbound() { check(activeId == null); useCase = null; recorder = null }
    private fun extras() = ui.stream?.let { it.rate != null || it.steadiness != Steadiness.NONE } == true && plainQuality != ui.selectedQuality
    fun alternativeBindingCandidate() = fastRange != null || extras() || ui.eligibleQualities.any { label -> label != ui.selectedQuality && rejectedQualities.none { it.name == label } }
    fun bindingFailed(cameraId: String) {
        if (qualityCamera != cameraId || activeId != null) return
        if (fastRange != null) { slowOnly += cameraId; fastRange = null; return }
        // The size alone may work where size, frame rate and steadiness together did not.
        if (extras()) { plainQuality = ui.selectedQuality; return }
        ui.selectedQuality?.let { label -> RecordingQuality.entries.firstOrNull { it.name == label }?.let(rejectedQualities::add) }
    }
    fun checkPermissions() {
        val id = activeId ?: return
        if (finishing || stopping) return
        when {
            ContextCompat.checkSelfPermission(app, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED -> event(CameraEvent.VideoInterrupted(id, RecordingError.CAMERA_PERMISSION_REVOKED))
            ui.audioRequested && ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED -> event(CameraEvent.VideoInterrupted(id, RecordingError.AUDIO_PERMISSION_DENIED))
        }
    }
    fun refresh() { VideoWorkers.storage.execute {
        runCatching { repository.reconcile() }
        val items = runCatching { repository.retained() }.getOrDefault(emptyList())
        val last = runCatching { repository.lastPublished() }.getOrNull()
        main.execute { update(ui.copy(retained = items, lastPublished = last ?: ui.lastPublished)) }
    } }
    fun retry(token: String, destination: Uri? = null) {
        if (activeId != null || ui.storageBusy) return
        update(ui.copy(storageBusy = true))
        VideoWorkers.storage.execute {
            val result = runCatching { if (destination == null) repository.publish(token) else repository.export(token, destination) }
                .getOrElse { VideoWriteResult(RecordingResult.Failed(RecordingError.PUBLICATION_FAILED)) }
            val items = runCatching { repository.retained() }.getOrDefault(emptyList())
            main.execute { update(ui.copy(storageBusy = false, error = (result.result as? RecordingResult.Failed)?.error,
                retained = items, lastPublished = (result.result as? RecordingResult.Published)?.media?.uri?.value?.let(Uri::parse) ?: ui.lastPublished,
                mediaNotice = if (result.result is RecordingResult.Published) { if (destination == null) VideoMediaNotice.PUBLISHED else VideoMediaNotice.EXPORTED } else VideoMediaNotice.NONE)) }
        }
    }
    private companion object { /** From here on every quality is offered, see [VideoQualityPolicy]. */ const val ENOUGH_MEMORY = 96L * 1024 * 1024; const val ASKED = "audio_asked"; const val RATE = "frame_rate"; const val STEADY = "steady"; const val CHOICE = "steady_choice"; val WORKED = setOf(CameraMode.TIME_LAPSE, CameraMode.SLOW_MOTION, CameraMode.PANORAMA); const val AUDIO = "audio" }
    /** This app's videos, newest first. Reads its journal, so call it off the main thread. */
    fun privateUri(token: String): Uri = repository.privateViewUri(token)
    fun diskAndStart(action: (Long) -> Unit) {
        update(ui.copy(storageBusy = true))
        VideoWorkers.storage.execute {
        val free = runCatching { repository.availableBytes() }.getOrDefault(0); main.execute { action(free) }
        }
    }
}
