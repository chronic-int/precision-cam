package com.precisioncam.app.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CaptureRequest
import android.provider.MediaStore
import android.view.Surface
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.extensions.ExtensionMode as CameraXExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.concurrent.futures.await
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.precisioncam.app.media.MediaRepository
import com.precisioncam.core.camera.CameraError
import com.precisioncam.core.media.MediaKind
import com.precisioncam.core.media.MediaOutput
import com.precisioncam.core.media.MediaUri
import com.precisioncam.core.media.PublishedMedia
import com.precisioncam.core.video.RecordingError
import com.precisioncam.core.video.RecordingResult
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Hardware CameraX 1.6.2 + Camera2 Interop controller.
 * Owns ProcessCameraProvider binding, ImageCapture, VideoCapture<Recorder>, ImageAnalysis,
 * and Camera2CameraControl Pro manual controls.
 */
@OptIn(ExperimentalCamera2Interop::class)
class PrecisionCameraController(
    private val context: Context,
    private val probe: AndroidCapabilityProbe,
    private val mediaRepository: MediaRepository,
) {
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val mainExecutor = ContextCompat.getMainExecutor(context)

    private var cameraProvider: ProcessCameraProvider? = null
    private var extensionsManager: ExtensionsManager? = null
    private var boundCamera: Camera? = null
    private var previewUseCase: Preview? = null
    private var imageCaptureUseCase: ImageCapture? = null
    private var videoCaptureUseCase: VideoCapture<Recorder>? = null
    private var analysisUseCase: ImageAnalysis? = null
    private var activeRecording: Recording? = null

    suspend fun ensureInitialized(): Boolean {
        return try {
            if (cameraProvider == null) {
                val provider = ProcessCameraProvider.getInstance(context).await()
                cameraProvider = provider
                probe.cameraProvider = provider
            }
            if (extensionsManager == null) {
                cameraProvider?.let { provider ->
                    val ext = runCatching {
                        ExtensionsManager.getInstanceAsync(context, provider).await()
                    }.getOrNull()
                    extensionsManager = ext
                    probe.extensionsManager = ext
                }
            }
            cameraProvider != null
        } catch (_: Exception) {
            false
        }
    }

    fun bindSession(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        cameraId: String,
        mode: CaptureMode,
        aspectRatio: AspectRatioOption,
        flashOption: FlashOption,
        preferredVideoHeight: Int,
        videoProfilesAvailable: Boolean,
        enableHistogram: Boolean,
        targetRotation: Int,
        onHistogramBins: (List<Float>) -> Unit,
        onZoomRangeObserved: (Float, Float) -> Unit,
    ): Boolean {
        val provider = cameraProvider ?: return false
        return try {
            provider.unbindAll()
            boundCamera = null
            imageCaptureUseCase = null
            videoCaptureUseCase = null
            analysisUseCase = null

            val baseSelector = probe.selectorForCameraId(cameraId)
            val effectiveSelector = resolveExtensionSelector(baseSelector, mode)

            val aspectStrategy = when (if (mode == CaptureMode.VIDEO) AspectRatioOption.RATIO_16_9 else aspectRatio) {
                AspectRatioOption.RATIO_4_3 -> AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                AspectRatioOption.RATIO_16_9 -> AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
            }
            val resolutionSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(aspectStrategy)
                .build()

            val preview = Preview.Builder()
                .setResolutionSelector(resolutionSelector)
                .setTargetRotation(targetRotation)
                .build()
                .also { it.surfaceProvider = previewView.surfaceProvider }
            previewUseCase = preview

            val camera = if (mode == CaptureMode.VIDEO) {
                if (!videoProfilesAvailable) {
                    // Camera has no supported EncoderProfiles (e.g. emulator virtual camera): keep preview live cleanly without invoking CapabilitiesByQuality
                    provider.bindToLifecycle(lifecycleOwner, effectiveSelector, preview)
                } else {
                    val desiredQuality = when {
                        preferredVideoHeight >= 2160 -> Quality.UHD
                        preferredVideoHeight >= 1080 -> Quality.FHD
                        preferredVideoHeight >= 720 -> Quality.HD
                        else -> Quality.SD
                    }
                    val qualitySelector = QualitySelector.fromOrderedList(
                        listOf(desiredQuality, Quality.FHD, Quality.HD, Quality.SD),
                        FallbackStrategy.lowerQualityOrHigherThan(Quality.SD),
                    )
                    val recorder = Recorder.Builder()
                        .setQualitySelector(qualitySelector)
                        .build()
                    val videoCapture = VideoCapture.Builder(recorder)
                        .setTargetRotation(targetRotation)
                        .build()
                    try {
                        videoCaptureUseCase = videoCapture
                        provider.bindToLifecycle(lifecycleOwner, effectiveSelector, preview, videoCapture)
                    } catch (_: Exception) {
                        videoCaptureUseCase = null
                        provider.unbindAll()
                        provider.bindToLifecycle(lifecycleOwner, effectiveSelector, preview)
                    }
                }
            } else {
                val imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setResolutionSelector(resolutionSelector)
                    .setTargetRotation(targetRotation)
                    .setFlashMode(mapFlashMode(flashOption))
                    .build()
                imageCaptureUseCase = imageCapture

                val useCases = mutableListOf(preview, imageCapture)
                if (enableHistogram && mode != CaptureMode.NIGHT && mode != CaptureMode.PORTRAIT) {
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setTargetRotation(targetRotation)
                        .build()
                        .also { it.setAnalyzer(analysisExecutor, LumaHistogramAnalyzer(onHistogramBins)) }
                    analysisUseCase = analysis
                    useCases += analysis
                }
                try {
                    provider.bindToLifecycle(lifecycleOwner, effectiveSelector, *useCases.toTypedArray())
                } catch (_: Exception) {
                    // Fallback to strict 2-stream baseline (Preview + ImageCapture) if 3-stream fails
                    analysisUseCase = null
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, effectiveSelector, preview, imageCapture)
                }
            }

            boundCamera = camera
            camera.cameraControl.enableTorch(flashOption == FlashOption.TORCH)
            camera.cameraInfo.zoomState.value?.let { zs ->
                onZoomRangeObserved(zs.minZoomRatio, zs.maxZoomRatio)
            }
            true
        } catch (_: Exception) {
            boundCamera = null
            false
        }
    }

    fun capturePhotoToTempFile(
        onAcquired: (File) -> Unit,
        onError: (CameraError) -> Unit,
    ) {
        val imageCapture = imageCaptureUseCase
        if (imageCapture == null) {
            onError(CameraError.CAPTURE_FAILED)
            return
        }
        val tempFile = File(context.cacheDir, "pcam_capture_${System.nanoTime()}.jpg")
        val outputOptions = ImageCapture.OutputFileOptions.Builder(tempFile).build()
        imageCapture.takePicture(
            outputOptions,
            mainExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    onAcquired(tempFile)
                }

                override fun onError(exception: ImageCaptureException) {
                    runCatching { tempFile.delete() }
                    val mapped = when (exception.imageCaptureError) {
                        ImageCapture.ERROR_CAMERA_CLOSED -> CameraError.CAMERA_DISCONNECTED
                        ImageCapture.ERROR_FILE_IO -> CameraError.SAVE_FAILED
                        else -> CameraError.CAPTURE_FAILED
                    }
                    onError(mapped)
                }
            },
        )
    }

    fun startVideoRecording(
        audioEnabled: Boolean,
        onStarted: () -> Unit,
        onDurationUpdate: (Long) -> Unit,
        onFinalized: (RecordingResult) -> Unit,
    ): Boolean {
        val videoCapture = videoCaptureUseCase ?: return false
        val hasAudioPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (audioEnabled && !hasAudioPermission) {
            onFinalized(RecordingResult.Failed(RecordingError.AUDIO_PERMISSION_DENIED, MediaOutput.None))
            return false
        }

        val values = mediaRepository.createVideoMediaStoreContentValues()
        val mediaStoreOptions = MediaStoreOutputOptions.Builder(
            context.contentResolver,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
        ).setContentValues(values).build()

        return try {
            var pending = videoCapture.output.prepareRecording(context, mediaStoreOptions)
            if (audioEnabled && hasAudioPermission) {
                @Suppress("MissingPermission")
                pending = pending.withAudioEnabled()
            }
            activeRecording = pending.start(mainExecutor) { event ->
                when (event) {
                    is VideoRecordEvent.Start -> onStarted()
                    is VideoRecordEvent.Status -> {
                        onDurationUpdate(event.recordingStats.recordedDurationNanos / 1_000_000L)
                    }
                    is VideoRecordEvent.Finalize -> {
                        activeRecording = null
                        val uri = event.outputResults.outputUri
                        val uriString = uri.toString()
                        val validContentUri = uriString.startsWith("content://") && uriString.length > "content://".length
                        if (!event.hasError() && validContentUri) {
                            onFinalized(
                                RecordingResult.Published(
                                    media = PublishedMedia(MediaUri(uriString), MediaKind.VIDEO),
                                    hasAudio = audioEnabled && hasAudioPermission,
                                ),
                            )
                        } else {
                            val mappedErr = mapVideoError(event.error)
                            val output = if (validContentUri && event.error != VideoRecordEvent.Finalize.ERROR_NO_VALID_DATA) {
                                MediaOutput.Published(PublishedMedia(MediaUri(uriString), MediaKind.VIDEO))
                            } else {
                                MediaOutput.None
                            }
                            onFinalized(RecordingResult.Failed(mappedErr, output))
                        }
                    }
                }
            }
            true
        } catch (_: Exception) {
            activeRecording = null
            onFinalized(RecordingResult.Failed(RecordingError.ENCODER_FAILED, MediaOutput.None))
            false
        }
    }

    fun stopVideoRecording() {
        runCatching { activeRecording?.stop() }
    }

    fun setZoomRatio(ratio: Float) {
        val camera = boundCamera ?: return
        val zs = camera.cameraInfo.zoomState.value
        val clamped = if (zs != null) ratio.coerceIn(zs.minZoomRatio, zs.maxZoomRatio) else ratio.coerceAtLeast(1f)
        camera.cameraControl.setZoomRatio(clamped)
    }

    fun setExposureCompensationIndex(index: Int) {
        val camera = boundCamera ?: return
        val range = camera.cameraInfo.exposureState.exposureCompensationRange
        if (index in range.lower..range.upper) {
            camera.cameraControl.setExposureCompensationIndex(index)
        }
    }

    fun applyFlashOption(option: FlashOption) {
        imageCaptureUseCase?.flashMode = mapFlashMode(option)
        boundCamera?.cameraControl?.enableTorch(option == FlashOption.TORCH)
    }

    fun tapToFocus(previewView: PreviewView, x: Float, y: Float, lockAfAe: Boolean) {
        val camera = boundCamera ?: return
        val point = previewView.meteringPointFactory.createPoint(x, y)
        val builder = FocusMeteringAction.Builder(
            point,
            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE or FocusMeteringAction.FLAG_AWB,
        )
        if (lockAfAe) {
            builder.disableAutoCancel()
        } else {
            builder.setAutoCancelDuration(4, TimeUnit.SECONDS)
        }
        camera.cameraControl.startFocusAndMetering(builder.build())
    }

    fun cancelFocusLock() {
        boundCamera?.cameraControl?.cancelFocusAndMetering()
    }

    fun applyProManualSettings(settings: ProManualSettings, manualAvailable: Boolean, manualFocusAvailable: Boolean) {
        val camera = boundCamera ?: return
        val c2Control = Camera2CameraControl.from(camera.cameraControl)
        val builder = CaptureRequestOptions.Builder()

        if (manualAvailable && settings.manualExposureEnabled) {
            builder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            builder.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, settings.iso)
            builder.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, settings.exposureNanos)
        } else {
            builder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
        }

        if (manualFocusAvailable && settings.manualFocusEnabled) {
            builder.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            builder.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, settings.focusDistanceDiopters)
        } else {
            builder.setCaptureRequestOption(
                CaptureRequest.CONTROL_AF_MODE,
                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE,
            )
        }

        builder.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, settings.whiteBalance.awbMode)
        runCatching { c2Control.setCaptureRequestOptions(builder.build()) }
    }

    fun updateTargetRotation(surfaceRotation: Int) {
        val valid = when (surfaceRotation) {
            Surface.ROTATION_0, Surface.ROTATION_90, Surface.ROTATION_180, Surface.ROTATION_270 -> surfaceRotation
            else -> Surface.ROTATION_0
        }
        imageCaptureUseCase?.targetRotation = valid
        videoCaptureUseCase?.targetRotation = valid
        analysisUseCase?.targetRotation = valid
    }

    fun unbindAll() {
        runCatching { cameraProvider?.unbindAll() }
        boundCamera = null
        imageCaptureUseCase = null
        videoCaptureUseCase = null
        analysisUseCase = null
    }

    fun shutdown() {
        stopVideoRecording()
        unbindAll()
        analysisExecutor.shutdown()
    }

    private fun resolveExtensionSelector(baseSelector: CameraSelector, mode: CaptureMode): CameraSelector {
        val extMgr = extensionsManager ?: return baseSelector
        val extMode = when (mode) {
            CaptureMode.NIGHT -> CameraXExtensionMode.NIGHT
            CaptureMode.PORTRAIT -> CameraXExtensionMode.BOKEH
            else -> return baseSelector
        }
        return if (runCatching { extMgr.isExtensionAvailable(baseSelector, extMode) }.getOrDefault(false)) {
            runCatching { extMgr.getExtensionEnabledCameraSelector(baseSelector, extMode) }.getOrDefault(baseSelector)
        } else {
            baseSelector
        }
    }

    private fun mapFlashMode(option: FlashOption): Int = when (option) {
        FlashOption.OFF, FlashOption.TORCH -> ImageCapture.FLASH_MODE_OFF
        FlashOption.AUTO -> ImageCapture.FLASH_MODE_AUTO
        FlashOption.ON -> ImageCapture.FLASH_MODE_ON
    }

    private fun mapVideoError(error: Int): RecordingError = when (error) {
        VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE -> RecordingError.STORAGE_FULL
        VideoRecordEvent.Finalize.ERROR_ENCODING_FAILED -> RecordingError.ENCODER_FAILED
        VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE -> RecordingError.LIFECYCLE_INTERRUPTED
        VideoRecordEvent.Finalize.ERROR_RECORDER_ERROR -> RecordingError.FINALIZATION_FAILED
        else -> RecordingError.UNKNOWN
    }
}
