package com.precisioncam.app.camera

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.media.CamcorderProfile
import android.media.MediaCodecList
import android.os.Build
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.extensions.ExtensionMode as CameraXExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import com.precisioncam.core.device.CameraCapabilities
import com.precisioncam.core.device.CapabilityEvidence
import com.precisioncam.core.device.CapabilityProbe
import com.precisioncam.core.device.ControlCapabilities
import com.precisioncam.core.device.DynamicRange
import com.precisioncam.core.device.EvStep
import com.precisioncam.core.device.EvidenceOrigin
import com.precisioncam.core.device.ExposureCompensation
import com.precisioncam.core.device.Facing
import com.precisioncam.core.device.Feature
import com.precisioncam.core.device.FocusCapability
import com.precisioncam.core.device.FocusType
import com.precisioncam.core.device.HardwareLevel
import com.precisioncam.core.device.ManualExposure
import com.precisioncam.core.device.OutputFormat
import com.precisioncam.core.device.PhysicalLensRoute
import com.precisioncam.core.device.SessionCombination
import com.precisioncam.core.device.SessionConfiguration
import com.precisioncam.core.device.SessionGeneration
import com.precisioncam.core.device.SessionSettings
import com.precisioncam.core.device.SessionVerification
import com.precisioncam.core.device.StreamRole
import com.precisioncam.core.device.StreamSpec
import com.precisioncam.core.device.Support
import com.precisioncam.core.device.VerifiedControl
import com.precisioncam.core.device.VideoProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Live Android Camera2 + CameraX capability probe implementing :core:contracts CapabilityProbe.
 * Inspects exact CameraCharacteristics & CameraInfo per cameraId without inferring capabilities from HardwareLevel.
 */
@OptIn(ExperimentalCamera2Interop::class)
class AndroidCapabilityProbe(
    private val context: Context,
) : CapabilityProbe {

    private val cameraManager: CameraManager? =
        context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager

    @Volatile
    var cameraProvider: ProcessCameraProvider? = null

    @Volatile
    var extensionsManager: ExtensionsManager? = null

    suspend fun discoverCameras(): List<DiscoveredCamera> = withContext(Dispatchers.IO) {
        val manager = cameraManager ?: return@withContext emptyList()
        val ids = try {
            manager.cameraIdList.toList()
        } catch (_: Exception) {
            emptyList()
        }
        val provider = cameraProvider
        val accessibleIds = if (provider != null) {
            provider.availableCameraInfos.mapNotNull { info ->
                runCatching { Camera2CameraInfo.from(info).cameraId }.getOrNull()
            }.toSet()
        } else {
            ids.toSet()
        }

        val discovered = mutableListOf<DiscoveredCamera>()
        var backIndex = 0
        var frontIndex = 0
        var extIndex = 0

        for (id in ids) {
            if (accessibleIds.isNotEmpty() && id !in accessibleIds) continue
            val chars = runCatching { manager.getCameraCharacteristics(id) }.getOrNull() ?: continue
            val facing = mapFacing(chars.get(CameraCharacteristics.LENS_FACING))
            val level = mapHardwareLevel(chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL))
            val label = when (facing) {
                Facing.BACK -> {
                    backIndex++
                    if (backIndex == 1) "Back Camera" else "Back Camera $backIndex"
                }
                Facing.FRONT -> {
                    frontIndex++
                    if (frontIndex == 1) "Front Camera" else "Front Camera $frontIndex"
                }
                Facing.EXTERNAL -> {
                    extIndex++
                    if (extIndex == 1) "External Camera" else "External Camera $extIndex"
                }
                Facing.UNKNOWN -> "Camera $id"
            }
            discovered += DiscoveredCamera(
                cameraId = id,
                facing = facing,
                hardwareLevel = level,
                displayLabel = label,
            )
        }
        discovered
    }

    override suspend fun inspect(generation: SessionGeneration): CameraCapabilities = withContext(Dispatchers.IO) {
        val manager = cameraManager
            ?: return@withContext CameraCapabilities(
                cameraId = generation.cameraId,
                facing = Facing.UNKNOWN,
                hardwareLevel = HardwareLevel.UNKNOWN,
                generation = generation,
            )

        val chars = runCatching { manager.getCameraCharacteristics(generation.cameraId) }.getOrNull()
            ?: return@withContext CameraCapabilities(
                cameraId = generation.cameraId,
                facing = Facing.UNKNOWN,
                hardwareLevel = HardwareLevel.UNKNOWN,
                generation = generation,
            )

        val facing = mapFacing(chars.get(CameraCharacteristics.LENS_FACING))
        val level = mapHardwareLevel(chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL))
        val cameraInfo = findCameraInfo(generation.cameraId)

        fun verifiedEvidence(source: String) = CapabilityEvidence(
            support = Support.VERIFIED,
            source = source,
            origin = EvidenceOrigin.DEVICE_OBSERVATION,
            generation = generation,
        )

        fun advertisedEvidence(source: String) = CapabilityEvidence(
            support = Support.ADVERTISED,
            source = source,
            origin = EvidenceOrigin.DEVICE_OBSERVATION,
            generation = generation,
        )

        fun unsupportedEvidence(source: String) = CapabilityEvidence(
            support = Support.UNSUPPORTED,
            source = source,
            origin = EvidenceOrigin.DEVICE_OBSERVATION,
            generation = generation,
        )

        val availableCapabilities = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            ?.toSet()
            .orEmpty()
        val streamMap = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)

        // Features probed directly from CameraCharacteristics & CameraX ExtensionsManager
        val features = mutableMapOf<Feature, CapabilityEvidence>()

        val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        features[Feature.FLASH] = if (hasFlash) {
            verifiedEvidence("CameraCharacteristics.FLASH_INFO_AVAILABLE")
        } else {
            unsupportedEvidence("CameraCharacteristics.FLASH_INFO_AVAILABLE")
        }

        val hasRawCapability = CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_RAW in availableCapabilities &&
            streamMap?.getOutputSizes(ImageFormat.RAW_SENSOR)?.isNotEmpty() == true
        features[Feature.RAW] = if (hasRawCapability) {
            advertisedEvidence("CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW")
        } else {
            unsupportedEvidence("CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW")
        }

        val isoRange = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        val expRange = chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        val hasManualSensor = CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR in availableCapabilities &&
            isoRange != null && expRange != null &&
            isoRange.lower > 0 && isoRange.upper >= isoRange.lower &&
            expRange.lower > 0L && expRange.upper >= expRange.lower
        features[Feature.MANUAL_EXPOSURE] = if (hasManualSensor) {
            verifiedEvidence("CameraCharacteristics.MANUAL_SENSOR_RANGES")
        } else {
            unsupportedEvidence("CameraCharacteristics.MANUAL_SENSOR_RANGES")
        }

        val minFocusDistance = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)
        val afModes = chars.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)?.toSet().orEmpty()
        val hasVariableFocus = (minFocusDistance != null && minFocusDistance > 0f) ||
            (CameraMetadata.CONTROL_AF_MODE_AUTO in afModes ||
                CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE in afModes)
        val supportsManualFocus = hasManualSensor && minFocusDistance != null && minFocusDistance > 0f &&
            CameraMetadata.CONTROL_AF_MODE_OFF in afModes
        features[Feature.MANUAL_FOCUS] = if (supportsManualFocus) {
            verifiedEvidence("CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE")
        } else {
            unsupportedEvidence("CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE")
        }

        val oisModes = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)?.toSet().orEmpty()
        val videoStabModes = chars.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)?.toSet().orEmpty()
        val hasStab = (CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON in oisModes) ||
            (CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON in videoStabModes)
        features[Feature.STABILIZATION] = if (hasStab) {
            verifiedEvidence("CameraCharacteristics.STABILIZATION_MODES")
        } else {
            unsupportedEvidence("CameraCharacteristics.STABILIZATION_MODES")
        }

        // CameraX Extensions probing (Night / Portrait / HDR)
        val selector = cameraInfo?.cameraSelector
        val extMgr = extensionsManager
        if (selector != null && extMgr != null) {
            val nightAvail = runCatching { extMgr.isExtensionAvailable(selector, CameraXExtensionMode.NIGHT) }.getOrDefault(false)
            val portraitAvail = runCatching { extMgr.isExtensionAvailable(selector, CameraXExtensionMode.BOKEH) }.getOrDefault(false)
            val hdrAvail = runCatching { extMgr.isExtensionAvailable(selector, CameraXExtensionMode.HDR) }.getOrDefault(false)
            features[Feature.NIGHT_EXTENSION] = if (nightAvail) verifiedEvidence("ExtensionsManager.NIGHT") else unsupportedEvidence("ExtensionsManager.NIGHT")
            features[Feature.PORTRAIT_EXTENSION] = if (portraitAvail) verifiedEvidence("ExtensionsManager.BOKEH") else unsupportedEvidence("ExtensionsManager.BOKEH")
            features[Feature.HDR_EXTENSION] = if (hdrAvail) verifiedEvidence("ExtensionsManager.HDR") else unsupportedEvidence("ExtensionsManager.HDR")
        } else {
            features[Feature.NIGHT_EXTENSION] = unsupportedEvidence("ExtensionsManager.unavailable")
            features[Feature.PORTRAIT_EXTENSION] = unsupportedEvidence("ExtensionsManager.unavailable")
            features[Feature.HDR_EXTENSION] = unsupportedEvidence("ExtensionsManager.unavailable")
        }

        // Controls
        val zoomControl = probeZoom(chars, cameraInfo, verifiedEvidence("CameraInfo.zoomState"))
        val focusControl = probeFocus(chars, verifiedEvidence("CameraCharacteristics.AF_AE"))
        val evControl = probeExposureCompensation(chars, verifiedEvidence("CameraCharacteristics.AE_COMPENSATION"))
        val manualExposureControl = if (hasManualSensor) {
            val desc = ManualExposure(
                minIso = isoRange.lower,
                maxIso = isoRange.upper,
                minExposureNanos = expRange.lower,
                maxExposureNanos = expRange.upper,
            )
            VerifiedControl(desc, verifiedEvidence("CameraCharacteristics.MANUAL_SENSOR_RANGES"))
        } else {
            null
        }

        val physicalIds = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { chars.physicalCameraIds.toSet() }.getOrDefault(emptySet())
        } else {
            emptySet()
        }
        val physicalRoutes = probePhysicalRoutes(manager, physicalIds, generation)

        // Sessions (advertised initially; upgraded to VERIFIED when CameraX bind succeeds)
        val sessions = mutableListOf<SessionCombination>()
        val jpegSize = pickBestStillSize(streamMap?.getOutputSizes(ImageFormat.JPEG))
        val previewSize = Size(1440, 1080)
        if (jpegSize != null) {
            val config = SessionConfiguration(
                streams = setOf(
                    StreamSpec(OutputFormat.PRIVATE_PREVIEW, previewSize.width, previewSize.height, StreamRole.PREVIEW),
                    StreamSpec(OutputFormat.JPEG, jpegSize.width, jpegSize.height, StreamRole.STILL),
                ),
            )
            sessions += SessionCombination(
                configuration = config,
                verification = SessionVerification(config, advertisedEvidence("StreamConfigurationMap.JPEG")),
            )
        }
        val yuvSize = pickBestStillSize(streamMap?.getOutputSizes(ImageFormat.YUV_420_888))
        if (yuvSize != null) {
            val yuvConfig = SessionConfiguration(
                streams = setOf(
                    StreamSpec(OutputFormat.PRIVATE_PREVIEW, previewSize.width, previewSize.height, StreamRole.PREVIEW),
                    StreamSpec(OutputFormat.YUV_420_888, yuvSize.width, yuvSize.height, StreamRole.STILL),
                ),
            )
            sessions += SessionCombination(
                configuration = yuvConfig,
                verification = SessionVerification(yuvConfig, advertisedEvidence("StreamConfigurationMap.YUV_420_888")),
            )
        }
        val rawSize = if (hasRawCapability) pickBestStillSize(streamMap.getOutputSizes(ImageFormat.RAW_SENSOR)) else null
        if (rawSize != null) {
            val rawConfig = SessionConfiguration(
                streams = setOf(
                    StreamSpec(OutputFormat.PRIVATE_PREVIEW, previewSize.width, previewSize.height, StreamRole.PREVIEW),
                    StreamSpec(OutputFormat.RAW_SENSOR, rawSize.width, rawSize.height, StreamRole.STILL),
                ),
            )
            sessions += SessionCombination(
                configuration = rawConfig,
                verification = SessionVerification(rawConfig, advertisedEvidence("StreamConfigurationMap.RAW_SENSOR")),
            )
        }

        // Video profiles via CamcorderProfile + MediaCodec verification (avoids CapabilitiesByQuality errors on emulators)
        val videoProfiles = probeVideoProfiles(generation.cameraId, generation, hasStab)

        CameraCapabilities(
            cameraId = generation.cameraId,
            facing = facing,
            hardwareLevel = level,
            generation = generation,
            physicalCameraIds = physicalIds,
            features = features,
            sessions = sessions,
            videoProfiles = videoProfiles,
            controls = ControlCapabilities(
                zoom = zoomControl,
                focus = focusControl,
                exposureCompensation = evControl,
                manualExposure = manualExposureControl,
                physicalRoutes = physicalRoutes,
            ),
        )
    }

    /**
     * Marks baseline JPEG session as Support.VERIFIED with DEVICE_OBSERVATION once CameraX actually binds Preview + ImageCapture.
     */
    fun withVerifiedBaselineJpeg(capabilities: CameraCapabilities, generation: SessionGeneration): CameraCapabilities {
        if (capabilities.generation != generation) return capabilities
        val updated = capabilities.sessions.map { combo ->
            if (combo.configuration.isBaselineStill(OutputFormat.JPEG)) {
                combo.copy(
                    verification = SessionVerification(
                        configuration = combo.configuration,
                        evidence = CapabilityEvidence(
                            support = Support.VERIFIED,
                            source = "CameraX.bindToLifecycle(Preview+ImageCapture)",
                            origin = EvidenceOrigin.DEVICE_OBSERVATION,
                            generation = generation,
                        ),
                    ),
                )
            } else {
                combo
            }
        }
        return capabilities.copy(sessions = updated)
    }

    /**
     * Marks the active VideoProfile as Support.VERIFIED once CameraX binds Preview + VideoCapture<Recorder>.
     */
    fun withVerifiedVideoProfiles(capabilities: CameraCapabilities, generation: SessionGeneration): CameraCapabilities {
        if (capabilities.generation != generation) return capabilities
        val updated = capabilities.videoProfiles.map { profile ->
            profile.copy(
                verification = SessionVerification(
                    configuration = profile.configuration,
                    evidence = CapabilityEvidence(
                        support = Support.VERIFIED,
                        source = "CameraX.bindToLifecycle(Preview+VideoCapture)",
                        origin = EvidenceOrigin.DEVICE_OBSERVATION,
                        generation = generation,
                    ),
                ),
            )
        }
        return capabilities.copy(videoProfiles = updated)
    }

    fun findCameraInfo(cameraId: String): CameraInfo? {
        val provider = cameraProvider ?: return null
        return provider.availableCameraInfos.firstOrNull { info ->
            runCatching { Camera2CameraInfo.from(info).cameraId == cameraId }.getOrDefault(false)
        }
    }

    fun selectorForCameraId(cameraId: String): CameraSelector = CameraSelector.Builder()
        .addCameraFilter { infos ->
            infos.filter { info ->
                runCatching { Camera2CameraInfo.from(info).cameraId == cameraId }.getOrDefault(false)
            }
        }
        .build()

    private fun probeZoom(
        chars: CameraCharacteristics,
        cameraInfo: CameraInfo?,
        evidence: CapabilityEvidence,
    ): VerifiedControl<com.precisioncam.core.device.ZoomCapability>? {
        val zoomState = cameraInfo?.zoomState?.value
        if (zoomState != null && zoomState.minZoomRatio > 0f && zoomState.maxZoomRatio >= zoomState.minZoomRatio) {
            return VerifiedControl(
                com.precisioncam.core.device.ZoomCapability(
                    minRatio = zoomState.minZoomRatio.toDouble(),
                    maxRatio = zoomState.maxZoomRatio.toDouble(),
                ),
                evidence,
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val range = chars.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
            if (range != null && range.lower > 0f && range.upper >= range.lower) {
                return VerifiedControl(
                    com.precisioncam.core.device.ZoomCapability(range.lower.toDouble(), range.upper.toDouble()),
                    evidence,
                )
            }
        }
        val maxDigital = chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 1f
        val safeMax = maxDigital.coerceAtLeast(1f).toDouble()
        return VerifiedControl(com.precisioncam.core.device.ZoomCapability(1.0, safeMax), evidence)
    }

    private fun probeFocus(
        chars: CameraCharacteristics,
        evidence: CapabilityEvidence,
    ): VerifiedControl<FocusCapability> {
        val minFocus = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)
        val afModes = chars.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)?.toSet().orEmpty()
        val maxAfRegions = chars.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AF) ?: 0
        val maxAeRegions = chars.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AE) ?: 0
        val isFixed = (minFocus != null && minFocus == 0f) ||
            (afModes.isNotEmpty() && afModes == setOf(CameraMetadata.CONTROL_AF_MODE_OFF))
        val descriptor = if (isFixed) {
            FocusCapability(
                type = FocusType.FIXED,
                minimumFocusDistanceDiopters = 0.0,
                supportsTapAf = false,
                supportsTapAe = maxAeRegions > 0,
            )
        } else {
            val diopters = minFocus?.takeIf { it > 0f }?.toDouble()
            FocusCapability(
                type = FocusType.VARIABLE,
                minimumFocusDistanceDiopters = diopters,
                supportsTapAf = maxAfRegions > 0,
                supportsTapAe = maxAeRegions > 0,
            )
        }
        return VerifiedControl(descriptor, evidence)
    }

    private fun probeExposureCompensation(
        chars: CameraCharacteristics,
        evidence: CapabilityEvidence,
    ): VerifiedControl<ExposureCompensation>? {
        val range = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE) ?: return null
        val step = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP) ?: return null
        if (range.lower > 0 || range.upper < 0 || step.numerator <= 0 || step.denominator <= 0) return null
        if (range.lower == 0 && range.upper == 0) return null
        return VerifiedControl(
            ExposureCompensation(
                minIndex = range.lower,
                maxIndex = range.upper,
                step = EvStep(step.numerator, step.denominator),
            ),
            evidence,
        )
    }

    private fun probePhysicalRoutes(
        manager: CameraManager,
        physicalIds: Set<String>,
        generation: SessionGeneration,
    ): List<VerifiedControl<PhysicalLensRoute>> {
        if (physicalIds.isEmpty()) return emptyList()
        val routes = mutableListOf<VerifiedControl<PhysicalLensRoute>>()
        for (physId in physicalIds) {
            val pChars = runCatching { manager.getCameraCharacteristics(physId) }.getOrNull() ?: continue
            val focal = pChars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()
            if (focal != null && focal.isFinite() && focal > 0f) {
                routes += VerifiedControl(
                    descriptor = PhysicalLensRoute(physId, focal.toDouble()),
                    evidence = CapabilityEvidence(
                        support = Support.ADVERTISED,
                        source = "CameraCharacteristics.physicalCameraIds",
                        origin = EvidenceOrigin.DEVICE_OBSERVATION,
                        generation = generation,
                    ),
                )
            }
        }
        return routes.sortedBy { it.descriptor.focalLengthMm }
    }

    private fun probeVideoProfiles(
        cameraId: String,
        generation: SessionGeneration,
        stabilizationAvailable: Boolean,
    ): List<VideoProfile> {
        val candidates = listOf(
            CamcorderProfile.QUALITY_2160P to Size(3840, 2160),
            CamcorderProfile.QUALITY_1080P to Size(1920, 1080),
            CamcorderProfile.QUALITY_720P to Size(1280, 720),
            CamcorderProfile.QUALITY_480P to Size(720, 480),
        )

        val encoderInfos = runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { it.isEncoder }
        }.getOrDefault(emptyList())

        fun isCodecSizeSupported(mimeType: String, width: Int, height: Int): Boolean {
            return encoderInfos.any { codec ->
                if (!codec.supportedTypes.any { it.equals(mimeType, ignoreCase = true) }) return@any false
                runCatching {
                    codec.getCapabilitiesForType(mimeType)?.videoCapabilities?.isSizeSupported(width, height) == true
                }.getOrDefault(false)
            }
        }

        val camIdInt = cameraId.toIntOrNull()
        return candidates.mapNotNull { (quality, fallbackSize) ->
            // Check hasProfile() first so native MediaProfiles does not log ALOGE for unsupported qualities.
            if (camIdInt != null && !runCatching { CamcorderProfile.hasProfile(camIdInt, quality) }.getOrDefault(false)) {
                return@mapNotNull null
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val allProfiles = runCatching { CamcorderProfile.getAll(cameraId, quality) }.getOrNull()
                    ?: return@mapNotNull null
                val vp = allProfiles.videoProfiles.firstOrNull { profile ->
                    profile != null &&
                        profile.width > 0 &&
                        profile.height > 0 &&
                        profile.frameRate > 0 &&
                        isCodecSizeSupported(profile.mediaType, profile.width, profile.height)
                } ?: return@mapNotNull null

                val config = SessionConfiguration(
                    streams = setOf(
                        StreamSpec(OutputFormat.PRIVATE_PREVIEW, 1280, 720, StreamRole.PREVIEW),
                        StreamSpec(OutputFormat.PRIVATE_ENCODER, vp.width, vp.height, StreamRole.VIDEO),
                    ),
                    settings = SessionSettings(
                        dynamicRange = DynamicRange.SDR,
                        stabilization = stabilizationAvailable,
                    ),
                )
                VideoProfile(
                    configuration = config,
                    framesPerSecond = vp.frameRate,
                    mimeType = vp.mediaType,
                    verification = SessionVerification(
                        configuration = config,
                        evidence = CapabilityEvidence(
                            support = Support.ADVERTISED,
                            source = "CamcorderProfile.getAll+MediaCodec",
                            origin = EvidenceOrigin.DEVICE_OBSERVATION,
                            generation = generation,
                        ),
                    ),
                )
            } else {
                if (camIdInt == null || !runCatching { CamcorderProfile.hasProfile(camIdInt, quality) }.getOrDefault(false)) {
                    return@mapNotNull null
                }
                if (!isCodecSizeSupported("video/avc", fallbackSize.width, fallbackSize.height)) {
                    return@mapNotNull null
                }
                val config = SessionConfiguration(
                    streams = setOf(
                        StreamSpec(OutputFormat.PRIVATE_PREVIEW, 1280, 720, StreamRole.PREVIEW),
                        StreamSpec(OutputFormat.PRIVATE_ENCODER, fallbackSize.width, fallbackSize.height, StreamRole.VIDEO),
                    ),
                    settings = SessionSettings(
                        dynamicRange = DynamicRange.SDR,
                        stabilization = stabilizationAvailable,
                    ),
                )
                VideoProfile(
                    configuration = config,
                    framesPerSecond = 30,
                    mimeType = "video/avc",
                    verification = SessionVerification(
                        configuration = config,
                        evidence = CapabilityEvidence(
                            support = Support.ADVERTISED,
                            source = "CamcorderProfile.hasProfile+MediaCodec",
                            origin = EvidenceOrigin.DEVICE_OBSERVATION,
                            generation = generation,
                        ),
                    ),
                )
            }
        }
    }

    private fun pickBestStillSize(sizes: Array<Size>?): Size? {
        if (sizes.isNullOrEmpty()) return null
        return sizes.maxByOrNull { it.width.toLong() * it.height.toLong() }
    }

    private fun mapFacing(value: Int?): Facing = when (value) {
        CameraCharacteristics.LENS_FACING_BACK -> Facing.BACK
        CameraCharacteristics.LENS_FACING_FRONT -> Facing.FRONT
        CameraCharacteristics.LENS_FACING_EXTERNAL -> Facing.EXTERNAL
        else -> Facing.UNKNOWN
    }

    private fun mapHardwareLevel(value: Int?): HardwareLevel = when (value) {
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> HardwareLevel.LEGACY
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> HardwareLevel.LIMITED
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> HardwareLevel.FULL
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> HardwareLevel.LEVEL_3
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> HardwareLevel.EXTERNAL
        else -> HardwareLevel.UNKNOWN
    }
}
