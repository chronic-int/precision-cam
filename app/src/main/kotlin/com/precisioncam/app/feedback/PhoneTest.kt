package com.precisioncam.app.feedback

import android.app.ActivityManager
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.util.Size
import com.precisioncam.app.BuildConfig
import com.precisioncam.core.camera.OemExtension
import com.precisioncam.core.processing.PhotoProfile
import com.precisioncam.core.video.FrameRate
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/** What a test of this phone measured. Null means that this part gave no answer. */
data class PhoneTest(val step: Step, /** Pictures per second in the viewfinder, and the longest wait between two. */ val flow: Double? = null, val longestGap: Double? = null,
    /** From the request until a photo has arrived, in milliseconds. */ val shutter: Long? = null, val shutterNext: Long? = null,
    /** Work of the engine on one twelve-megapixel picture out of four photos, in milliseconds. */ val engine: Long? = null,
    /** What the app uses from now on, after the measurements and the owner's own choices. */ val started: Pair<PhotoProfile, FrameRate>? = null,
    /** Everything above and what the cameras say about themselves, ready to be shared. */ val report: String? = null) {
    enum class Step { VIEWFINDER, SHUTTER, ENGINE, DONE, FAILED }
    val running: Boolean get() = step != Step.DONE && step != Step.FAILED
    companion object {
        private fun Size.text() = "${width}x$height"
        /** Lists only what bears on photos and videos. Neither maker nor model is in it, and cameras are numbered anew. */
        fun report(context: Context, test: PhoneTest, extensions: Set<OemExtension>, video: JSONObject): String {
            val manager = context.getSystemService(CameraManager::class.java); val memory = context.getSystemService(ActivityManager::class.java)
            val cameras = JSONArray(manager.cameraIdList.toList().mapIndexed { index, id -> runCatching { camera(index, manager.getCameraCharacteristics(id)) }.getOrElse { JSONObject().put("camera", index).put("error", it.javaClass.simpleName) } })
            fun number(value: Number?) = value ?: JSONObject.NULL
            return JSONObject().put("schema", 1).put("kind", "phone_test").put("app_version", BuildConfig.VERSION_NAME).put("android_api", Build.VERSION.SDK_INT)
                .put("cores", Runtime.getRuntime().availableProcessors()).put("app_memory_mb", memory.largeMemoryClass)
                .put("viewfinder_fps", number(test.flow?.let { (it * 10).roundToInt() / 10.0 })).put("viewfinder_longest_gap_ms", number(test.longestGap?.roundToInt()))
                .put("shutter_first_ms", number(test.shutter)).put("shutter_next_ms", number(test.shutterNext)).put("engine_12mp_4_frames_ms", number(test.engine))
                .put("maker_modes", JSONArray(extensions.map { it.name })).put("video", video).put("cameras", cameras).put("recent_problems", Trail.report()).toString(2)
        }
        private fun camera(index: Int, facts: CameraCharacteristics): JSONObject {
            val map = facts.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            fun largest(sizes: Array<Size>?) = JSONArray(sizes.orEmpty().sortedByDescending { it.width.toLong() * it.height }.take(4).map { it.text() })
            val result = JSONObject().put("camera", index).put("faces", when (facts.get(CameraCharacteristics.LENS_FACING)) { CameraCharacteristics.LENS_FACING_FRONT -> "front"; CameraCharacteristics.LENS_FACING_BACK -> "back"; else -> "other" })
                .put("level", when (facts.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)) { 0 -> "LIMITED"; 1 -> "FULL"; 2 -> "LEGACY"; 3 -> "LEVEL_3"; 4 -> "EXTERNAL"; else -> "UNKNOWN" })
                .put("abilities", JSONArray(facts.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)?.toList().orEmpty()))
                .put("sensor", facts.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)?.text() ?: JSONObject.NULL).put("sensor_mm", facts.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)?.toString() ?: JSONObject.NULL)
                .put("focal_mm", JSONArray(facts.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.map { it.toDouble() }.orEmpty()))
                .put("photos", largest(map?.getOutputSizes(android.graphics.ImageFormat.JPEG))).put("frames", largest(map?.getOutputSizes(android.graphics.ImageFormat.YUV_420_888))).put("raw", largest(map?.getOutputSizes(android.graphics.ImageFormat.RAW_SENSOR)))
                .put("photos_slow", largest(map?.getHighResolutionOutputSizes(android.graphics.ImageFormat.JPEG))).put("rates", JSONArray(facts.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)?.map { "${it.lower}-${it.upper}" }.orEmpty()))
                .put("iso", facts.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)?.toString() ?: JSONObject.NULL).put("longest_exposure_ns", facts.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)?.upper ?: JSONObject.NULL)
                .put("video_steady", JSONArray(facts.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)?.toList().orEmpty())).put("lens_steady", JSONArray(facts.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)?.toList().orEmpty()))
            if (Build.VERSION.SDK_INT >= 28) result.put("lenses_inside", facts.physicalCameraIds.size)
            // Where a large sensor says what it can do beyond its everyday size.
            if (Build.VERSION.SDK_INT >= 31) { val full = facts.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP_MAXIMUM_RESOLUTION)
                result.put("full_sensor", facts.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE_MAXIMUM_RESOLUTION)?.text() ?: JSONObject.NULL)
                    .put("full_photos", largest(full?.getOutputSizes(android.graphics.ImageFormat.JPEG))).put("full_frames", largest(full?.getOutputSizes(android.graphics.ImageFormat.YUV_420_888))).put("full_photos_slow", largest(full?.getHighResolutionOutputSizes(android.graphics.ImageFormat.JPEG))) }
            return result
        }
    }
}
