package com.precisioncam.app.camera

import android.content.Context
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.util.Size
import com.precisioncam.core.device.*
import com.precisioncam.core.camera.HiddenCamera
import com.precisioncam.core.camera.JpegResolutionInventory
import com.precisioncam.core.camera.SensorRoute
import com.precisioncam.core.camera.UnlistedSize
import com.precisioncam.core.camera.UnlistedSizes
import com.precisioncam.core.camera.PhotoDimensions
import com.precisioncam.core.camera.ProfessionalCameraInventory
import com.precisioncam.core.camera.WhiteBalancePreset
import com.precisioncam.core.camera.FocusCalibration

data class CameraDescription(
    val capabilities: CameraCapabilities, val logical: Boolean,
    val previewSizes: List<Size>, val jpegSizes: List<Size>,
    val realtimeTimestamps: Boolean,
    val resolutions: JpegResolutionInventory,
    val professional: ProfessionalCameraInventory,
    /** Full-size uncompressed frames for the burst engine. */ val burstSizes: List<PhotoDimensions> = emptyList(),
    /** Degrees across the long side of the picture without zoom. */ val viewAngle: Double = 65.0,
    /** Below 1 when this camera reaches the ultrawide lens with its own zoom. */ val leastZoom: Float = 1f,
)

/** Real Camera2 API inspection; advertised individual outputs are never invented combinations. */
class AndroidCapabilityProbe(context: Context) : CapabilityProbe {
    private val manager = context.getSystemService(CameraManager::class.java)
    override suspend fun inspect(generation: SessionGeneration): CameraCapabilities = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { describe(generation).capabilities }

    fun describe(generation: SessionGeneration): CameraDescription {
        check(android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) { "Capability discovery must run off main" }
        val characteristics = manager.getCameraCharacteristics(generation.cameraId)
        val requests = (characteristics.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: intArrayOf()).toSet()
        fun advertised(present: Boolean, source: String) = CapabilityEvidence(
            if (present) Support.ADVERTISED else Support.UNSUPPORTED, source,
            EvidenceOrigin.DEVICE_OBSERVATION, generation,
        )
        val facing = when (characteristics.get(CameraCharacteristics.LENS_FACING)) {
            CameraCharacteristics.LENS_FACING_BACK -> Facing.BACK
            CameraCharacteristics.LENS_FACING_FRONT -> Facing.FRONT
            CameraCharacteristics.LENS_FACING_EXTERNAL -> Facing.EXTERNAL
            else -> Facing.UNKNOWN
        }
        val level = when (characteristics.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)) {
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> HardwareLevel.LEGACY
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> HardwareLevel.LIMITED
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> HardwareLevel.FULL
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> HardwareLevel.LEVEL_3
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> HardwareLevel.EXTERNAL
            else -> HardwareLevel.UNKNOWN
        }
        val afModes = characteristics.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES) ?: intArrayOf()
        val af = CameraCharacteristics.CONTROL_AF_MODE_AUTO in afModes &&
            (characteristics.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AF) ?: 0) > 0
        val ae = (characteristics.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AE) ?: 0) > 0
        val distance = characteristics.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)?.toDouble()
        val focus = when {
            af || (distance != null && distance > 0) -> FocusCapability(FocusType.VARIABLE, distance?.takeIf { it > 0 && it.isFinite() }, af, ae)
            distance == 0.0 -> FocusCapability(FocusType.FIXED, 0.0, false, ae)
            else -> null
        }
        val iso = characteristics.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        val exposure = characteristics.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        val manual = if (CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR in requests && iso != null && exposure != null)
            runCatching { ManualExposure(iso.lower, iso.upper, exposure.lower, exposure.upper) }.getOrNull() else null
        val evidence = advertised(true, "Live Camera2 characteristics read; control execution not yet verified")
        val outputs = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        fun dimensions(values: Array<Size>?) = values?.map { PhotoDimensions(it.width, it.height) }
        val maximum = if (Build.VERSION.SDK_INT >= 31) characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP_MAXIMUM_RESOLUTION) else null
        val yuv = runCatching { dimensions(outputs?.getOutputSizes(ImageFormat.YUV_420_888)).orEmpty() + dimensions(outputs?.getHighResolutionOutputSizes(ImageFormat.YUV_420_888)).orEmpty() }.getOrDefault(emptyList())
            .distinct().filter { it.width % 2 == 0 && it.height % 2 == 0 && minOf(it.width, it.height) >= 480 }
        val inventory = JpegResolutionInventory(generation,
            dimensions(outputs?.getOutputSizes(ImageFormat.JPEG)).orEmpty(),
            dimensions(outputs?.getHighResolutionOutputSizes(ImageFormat.JPEG)),
            maximum?.let { dimensions(it.getOutputSizes(ImageFormat.JPEG)).orEmpty() + dimensions(it.getHighResolutionOutputSizes(ImageFormat.JPEG)).orEmpty() },
            Build.VERSION.SDK_INT >= 31 && CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_ULTRA_HIGH_RESOLUTION_SENSOR in requests,
            ((if (Build.VERSION.SDK_INT >= 31) characteristics.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE_MAXIMUM_RESOLUTION) else null)
                ?: characteristics.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE))?.let { it.width.toLong() * it.height }, yuv, unlisted(generation.cameraId, characteristics))
        val capabilities = CameraCapabilities(generation.cameraId, facing, level, generation,
            physicalCameraIds = if (Build.VERSION.SDK_INT >= 28) characteristics.physicalCameraIds.toSet() else emptySet(),
            features = mapOf(
                Feature.RAW to advertised(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW in requests, "Camera2 RAW capability key"),
                Feature.MANUAL_EXPOSURE to advertised(manual != null, "Camera2 manual sensor ranges"),
                Feature.MANUAL_FOCUS to advertised(distance != null && distance > 0, "Camera2 focus range"),
                Feature.FLASH to advertised(characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true, "Camera2 flash presence"),
            ),
            controls = ControlCapabilities(focus = focus?.let { VerifiedControl(it, evidence) }, manualExposure = manual?.let { VerifiedControl(it, evidence) }),
        )
        val keys = characteristics.availableCaptureRequestKeys.orEmpty().toSet()
        val aeModes = (characteristics.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES) ?: intArrayOf()).toSet()
        val wbModes = (characteristics.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES) ?: intArrayOf()).toSet()
        val professional = ProfessionalCameraInventory(generation, manual,
            CameraCharacteristics.CONTROL_AE_MODE_OFF in aeModes,
            setOf(android.hardware.camera2.CaptureRequest.CONTROL_AE_MODE, android.hardware.camera2.CaptureRequest.SENSOR_SENSITIVITY,
                android.hardware.camera2.CaptureRequest.SENSOR_EXPOSURE_TIME, android.hardware.camera2.CaptureRequest.SENSOR_FRAME_DURATION).all { it in keys },
            characteristics.get(CameraCharacteristics.SENSOR_INFO_MAX_FRAME_DURATION)?.takeIf { it > 0 },
            CameraCharacteristics.CONTROL_AF_MODE_OFF in afModes, distance?.takeIf { it.isFinite() && it >= 0 },
            when (characteristics.get(CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION)) {
                CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_APPROXIMATE -> FocusCalibration.APPROXIMATE
                CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_CALIBRATED -> FocusCalibration.CALIBRATED
                else -> FocusCalibration.UNKNOWN
            }, mapOf(
                CameraCharacteristics.CONTROL_AWB_MODE_OFF to WhiteBalancePreset.OFF,
                CameraCharacteristics.CONTROL_AWB_MODE_AUTO to WhiteBalancePreset.AUTO,
                CameraCharacteristics.CONTROL_AWB_MODE_INCANDESCENT to WhiteBalancePreset.INCANDESCENT,
                CameraCharacteristics.CONTROL_AWB_MODE_FLUORESCENT to WhiteBalancePreset.FLUORESCENT,
                CameraCharacteristics.CONTROL_AWB_MODE_WARM_FLUORESCENT to WhiteBalancePreset.WARM_FLUORESCENT,
                CameraCharacteristics.CONTROL_AWB_MODE_DAYLIGHT to WhiteBalancePreset.DAYLIGHT,
                CameraCharacteristics.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT to WhiteBalancePreset.CLOUDY_DAYLIGHT,
                CameraCharacteristics.CONTROL_AWB_MODE_TWILIGHT to WhiteBalancePreset.TWILIGHT,
                CameraCharacteristics.CONTROL_AWB_MODE_SHADE to WhiteBalancePreset.SHADE,
            ).filterKeys { it in wbModes }.values.toSet(),
            characteristics.get(CameraCharacteristics.CONTROL_AWB_LOCK_AVAILABLE) == true,
            characteristics.get(CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE) == true,
            CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW in requests,
            runCatching { dimensions(outputs?.getOutputSizes(ImageFormat.RAW_SENSOR)).orEmpty() }.getOrDefault(emptyList()),
            EvidenceOrigin.DEVICE_OBSERVATION)
        return CameraDescription(capabilities,
            Build.VERSION.SDK_INT >= 28 && CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA in requests,
            outputs?.getOutputSizes(SurfaceTexture::class.java)?.toList().orEmpty(),
            outputs?.getOutputSizes(ImageFormat.JPEG)?.toList().orEmpty(),
            characteristics.get(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE) == CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME,
            inventory, professional,
            yuv, viewAngle(characteristics) ?: 65.0, (if (Build.VERSION.SDK_INT >= 30) characteristics.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)?.lower else null) ?: 1f,
        )
    }
    private fun viewAngle(facts: CameraCharacteristics): Double? {
        val sensor = facts.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE) ?: return null; val focal = facts.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.minOrNull() ?: return null
        return if (focal <= 0) null else Math.toDegrees(2 * kotlin.math.atan(maxOf(sensor.width, sensor.height) / (2.0 * focal))).takeIf { it in 5.0..170.0 }
    }
    /** Some makers give apps a small picture in the standard lists and mention larger ones elsewhere. Reading is harmless; taking one is tried separately. */
    private fun unlisted(id: String, facts: CameraCharacteristics): List<UnlistedSize> = runCatching {
        val own = facts.keys.filter { it.name.contains("streamconfigurations", ignoreCase = true) }.flatMap { key -> (runCatching { facts.get(key) }.getOrNull() as? IntArray)?.let { UnlistedSizes.fromTable(key.name, it) }.orEmpty() }
        val facing = facts.get(CameraCharacteristics.LENS_FACING)
        (own + UnlistedSizes.fromCameras(viewAngle(facts) ?: 0.0, hidden().filter { it.first != id }.map { (other, its) -> HiddenCamera(other, its.get(CameraCharacteristics.LENS_FACING) == facing, viewAngle(its) ?: 0.0, still(its)) })).distinct()
    }.getOrDefault(emptyList())
    private fun still(facts: CameraCharacteristics): List<UnlistedSize> { val map = facts.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP) ?: return emptyList()
        return (map.getOutputSizes(ImageFormat.JPEG)?.toList().orEmpty() + map.getHighResolutionOutputSizes(ImageFormat.JPEG)?.toList().orEmpty()).map { UnlistedSize(PhotoDimensions(it.width, it.height), SensorRoute.STANDARD) } }
    /** Cameras that answer although the phone leaves them out of its list. Lenses inside a combined camera are none of them. */
    private fun hidden(): List<Pair<String, CameraCharacteristics>> = synchronized(AndroidCapabilityProbe) { found ?: run {
        val listed = manager.cameraIdList.toSet(); val inside = if (Build.VERSION.SDK_INT >= 28) listed.flatMapTo(mutableSetOf()) { id -> runCatching { manager.getCameraCharacteristics(id).physicalCameraIds }.getOrDefault(emptySet()) } else emptySet()
        (0..HIDDEN).map(Int::toString).filter { it !in listed && it !in inside }.mapNotNull { id -> runCatching { id to manager.getCameraCharacteristics(id) }.getOrNull() }.also { found = it } } }
    private companion object { const val HIDDEN = 24; var found: List<Pair<String, CameraCharacteristics>>? = null }
}
