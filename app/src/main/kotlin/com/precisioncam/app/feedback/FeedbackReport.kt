package com.precisioncam.app.feedback

import android.os.Build
import com.precisioncam.app.BuildConfig
import com.precisioncam.app.camera.CameraUiState
import org.json.JSONObject

/** Explicit allowlist. No raw logs, URIs, camera/device IDs, absolute times, image hashes or photographs. */
object FeedbackReport {
    fun create(model: CameraUiState, description: String, includeMeasurements: Boolean, tablet: Boolean): String {
        val photoFailure = model.camera.photo.outcome as? com.precisioncam.core.camera.CaptureOutcome.Failed
        val report = JSONObject().put("schema", 1).put("app_version", BuildConfig.VERSION_NAME)
            .put("version_code", BuildConfig.VERSION_CODE).put("android_api", Build.VERSION.SDK_INT)
            .put("device_category", if (tablet) "large_screen" else "handheld")
            .put("stage", if (photoFailure != null) "capture" else when (model.notice.name) {
                "PERMISSION" -> "permission"
                "SAVE_FAILED", "STORAGE_FULL", "RETAINED" -> "storage"
                "CONTROL_FAILED", "FOCUSED", "FOCUS_NOT_LOCKED", "METERED" -> "controls"
                else -> "camera"
            }).put("status_code", photoFailure?.let { "PHOTO_${it.error.name}" } ?: model.notice.name).put("description", description.take(2_000))
        if (includeMeasurements) model.measurements?.let { value ->
            val metrics = JSONObject().put("requested_jpeg_quality", value.jpegQualityRequested)
                .put("facing", value.facing.name).put("capture_mode", "MINIMIZE_LATENCY")
                .put("negotiated_dimensions", value.negotiated?.let { "${it.width}x${it.height}" } ?: "unknown")
                .put("acquired_dimensions", "${value.acquired.width}x${value.acquired.height}")
                .put("rotation_degrees", value.rotationDegrees).put("shutter_to_callback_ms", value.shutterToCallbackMillis)
                .put("shutter_to_exposure_ms", value.shutterToExposureMillis ?: JSONObject.NULL)
                .put("shutter_to_storage_result_ms", value.shutterToStorageResultMillis ?: JSONObject.NULL)
                .put("capture_result_match", if (value.exactFrame == null) "unavailable" else "exact_sensor_timestamp_and_generation")
                .put("af_state", afState(value.exactFrame?.afState)).put("ae_state", aeState(value.exactFrame?.aeState))
                .put("sensor_exposure_ns", value.exactFrame?.exposureNanos ?: JSONObject.NULL)
                .put("sensor_iso", value.exactFrame?.iso ?: JSONObject.NULL)
            value.saved?.let { saved ->
                metrics.put("saved_dimensions", "${saved.width}x${saved.height}").put("saved_bytes", saved.bytes)
                    .put("exif_exposure_seconds", saved.exposureSeconds ?: JSONObject.NULL).put("exif_iso", saved.iso ?: JSONObject.NULL)
                    .put("exif_orientation", saved.orientation).put("encoded_jpeg_preserved", saved.encodedPayloadPreserved)
            }
            report.put("last_capture_measurements", metrics)
        }
        return report.toString(2)
    }

    fun afState(value: Int?): String = when (value) {
        0 -> "INACTIVE"; 1 -> "PASSIVE_SCAN"; 2 -> "PASSIVE_FOCUSED"; 3 -> "ACTIVE_SCAN"
        4 -> "FOCUSED_LOCKED"; 5 -> "NOT_FOCUSED_LOCKED"; 6 -> "PASSIVE_UNFOCUSED"; else -> "UNKNOWN"
    }
    fun aeState(value: Int?): String = when (value) {
        0 -> "INACTIVE"; 1 -> "SEARCHING"; 2 -> "CONVERGED"; 3 -> "LOCKED"; 4 -> "FLASH_REQUIRED"; 5 -> "PRECAPTURE"; else -> "UNKNOWN"
    }
}
