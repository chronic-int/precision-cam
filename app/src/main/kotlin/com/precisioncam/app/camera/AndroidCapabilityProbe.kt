package com.precisioncam.app.camera

import android.content.Context
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.util.Size
import com.precisioncam.core.device.*
import com.precisioncam.core.camera.JpegResolutionInventory
import com.precisioncam.core.camera.PhotoDimensions

data class CameraDescription(
    val capabilities: CameraCapabilities, val logical: Boolean,
    val previewSizes: List<Size>, val jpegSizes: List<Size>,
    val realtimeTimestamps: Boolean,
    val resolutions: JpegResolutionInventory,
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
        val inventory = JpegResolutionInventory(generation,
            dimensions(outputs?.getOutputSizes(ImageFormat.JPEG)).orEmpty(),
            dimensions(outputs?.getHighResolutionOutputSizes(ImageFormat.JPEG)),
            maximum?.let { dimensions(it.getOutputSizes(ImageFormat.JPEG)).orEmpty() + dimensions(it.getHighResolutionOutputSizes(ImageFormat.JPEG)).orEmpty() },
            Build.VERSION.SDK_INT >= 31 && CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_ULTRA_HIGH_RESOLUTION_SENSOR in requests)
        val capabilities = CameraCapabilities(generation.cameraId, facing, level, generation,
            physicalCameraIds = if (Build.VERSION.SDK_INT >= 28) characteristics.physicalCameraIds.toSet() else emptySet(),
            features = mapOf(
                Feature.RAW to advertised(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW in requests, "Camera2 RAW capability key; no P1 RAW implementation"),
                Feature.MANUAL_EXPOSURE to advertised(manual != null, "Camera2 manual sensor ranges"),
                Feature.MANUAL_FOCUS to advertised(distance != null && distance > 0, "Camera2 focus range"),
                Feature.FLASH to advertised(characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true, "Camera2 flash presence"),
            ),
            controls = ControlCapabilities(focus = focus?.let { VerifiedControl(it, evidence) }, manualExposure = manual?.let { VerifiedControl(it, evidence) }),
        )
        return CameraDescription(capabilities,
            Build.VERSION.SDK_INT >= 28 && CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA in requests,
            outputs?.getOutputSizes(SurfaceTexture::class.java)?.toList().orEmpty(),
            outputs?.getOutputSizes(ImageFormat.JPEG)?.toList().orEmpty(),
            characteristics.get(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE) == CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME,
            inventory,
        )
    }
}
