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
                "CONTROL_FAILED", "FOCUSED", "FOCUS_NOT_LOCKED", "FOCUS_HELD", "METERED" -> "controls"
                else -> "camera"
            }).put("status_code", photoFailure?.let { "PHOTO_${it.error.name}" } ?: model.notice.name).put("description", description.take(2_000))
        if (includeMeasurements) model.measurements?.let { value ->
            val metrics = JSONObject().put("requested_jpeg_quality", value.jpegQualityRequested)
                .put("facing", value.facing.name).put("capture_mode", "MINIMIZE_LATENCY")
                .put("negotiated_dimensions", value.negotiated?.let { "${it.width}x${it.height}" } ?: "unknown")
                .put("requested_dimensions", value.requested?.let { "${it.width}x${it.height}" } ?: "unknown")
                .put("acquired_dimensions", "${value.acquired.width}x${value.acquired.height}")
                .put("rotation_degrees", value.rotationDegrees).put("shutter_to_callback_ms", value.shutterToCallbackMillis)
                .put("shutter_to_exposure_ms", value.shutterToExposureMillis ?: JSONObject.NULL)
                .put("shutter_to_storage_result_ms", value.shutterToStorageResultMillis ?: JSONObject.NULL)
                .put("capture_result_match", if (value.exactFrame == null) "unavailable" else "exact_sensor_timestamp_and_generation")
                .put("af_state", afState(value.exactFrame?.afState)).put("ae_state", aeState(value.exactFrame?.aeState))
                .put("sensor_exposure_ns", value.exactFrame?.exposureNanos ?: JSONObject.NULL)
                .put("sensor_iso", value.exactFrame?.iso ?: JSONObject.NULL)
            value.advertised?.let { inventory ->
                fun sizes(values: List<com.precisioncam.core.camera.PhotoDimensions>?): Any =
                    values?.let { org.json.JSONArray(it.map { size -> "${size.width}x${size.height}" }) } ?: JSONObject.NULL
                metrics.put("advertised_normal_jpeg", sizes(inventory.normal))
                    .put("advertised_slow_jpeg", sizes(inventory.slowHighResolution))
                    .put("advertised_maximum_sensor_jpeg", sizes(inventory.maximumSensorMode))
                    .put("maximum_sensor_capability_advertised", inventory.maximumSensorCapabilityAdvertised)
            }
            value.saved?.let { saved ->
                metrics.put("saved_dimensions", "${saved.width}x${saved.height}").put("saved_bytes", saved.bytes)
                    .put("exif_exposure_seconds", saved.exposureSeconds ?: JSONObject.NULL).put("exif_iso", saved.iso ?: JSONObject.NULL)
                    .put("exif_orientation", saved.orientation).put("encoded_jpeg_preserved", saved.encodedPayloadPreserved)
            }
            metrics.put("jpeg_copy_ms", value.jpegCopyMillis ?: JSONObject.NULL)
                .put("managed_used_bytes_after_copy", value.managedUsedBytesAfterCopy ?: JSONObject.NULL)
                .put("native_allocated_bytes_after_copy", value.nativeAllocatedBytesAfterCopy ?: JSONObject.NULL)
            value.storageTimings?.let { timings ->
                metrics.put("repository_private_write_ms", timings.privateWriteMillis ?: JSONObject.NULL)
                    .put("repository_render_validate_ms", timings.renderValidateMillis ?: JSONObject.NULL)
                    .put("repository_publication_ms", timings.publicationMillis ?: JSONObject.NULL)
                    .put("repository_total_ms", timings.totalMillis)
            }
            value.responsiveness?.let { observed ->
                metrics.put("preview_responsiveness", previewCadence(observed))
            }
            report.put("last_capture_measurements", metrics)
        }
        if (includeMeasurements && model.recording.timings != null)
            report.put("last_video_measurements", VideoDiagnostics.create(model.recording))
        if (includeMeasurements) Trail.report().takeIf { it.length() > 0 }?.let { report.put("recent_problems", it) }
        return report.toString(2)
    }

    fun previewCadence(observed: com.precisioncam.app.camera.PreviewResponsiveness): JSONObject {
        fun cadence(value: com.precisioncam.core.performance.CadenceSnapshot) = JSONObject()
            .put("intervals", value.intervals).put("rejected_timestamps", value.rejectedTimestamps)
            .put("median_gap_ms", value.medianNanos?.let { it / 1_000_000.0 } ?: JSONObject.NULL)
            .put("p95_gap_ms", value.p95Nanos?.let { it / 1_000_000.0 } ?: JSONObject.NULL)
            .put("max_gap_ms", value.maxNanos?.let { it / 1_000_000.0 } ?: JSONObject.NULL)
        return JSONObject().put("ui_callback_cadence", cadence(observed.uiCallbackGaps))
            .put("preview_result_cadence", cadence(observed.previewResultGaps))
            .put("given_up_for_flow", org.json.JSONArray(observed.reliefs.map { it.name }))
            .apply { observed.delivery?.let { value -> put("callback_delivery", JSONObject()
                .put("samples", value.samples).put("rejected", value.rejected)
                .put("p95_dispatch_lag_ms", value.p95DispatchLagNanos?.let { it / 1_000_000.0 } ?: JSONObject.NULL)
                .put("max_callback_gap_ms", value.maxCallbackGapNanos?.let { it / 1_000_000.0 } ?: JSONObject.NULL)
                .put("cpu_during_max_gap_ms", value.cpuDuringMaxGapNanos?.let { it / 1_000_000.0 } ?: JSONObject.NULL)
                .put("dispatch_lag_at_max_gap_ms", value.dispatchLagAtMaxGapNanos?.let { it / 1_000_000.0 } ?: JSONObject.NULL)
                .put("max_gap_scope", "since_session_monitor_reset")) } }
    }

    fun afState(value: Int?): String = when (value) {
        0 -> "INACTIVE"; 1 -> "PASSIVE_SCAN"; 2 -> "PASSIVE_FOCUSED"; 3 -> "ACTIVE_SCAN"
        4 -> "FOCUSED_LOCKED"; 5 -> "NOT_FOCUSED_LOCKED"; 6 -> "PASSIVE_UNFOCUSED"; else -> "UNKNOWN"
    }
    fun aeState(value: Int?): String = when (value) {
        0 -> "INACTIVE"; 1 -> "SEARCHING"; 2 -> "CONVERGED"; 3 -> "LOCKED"; 4 -> "FLASH_REQUIRED"; 5 -> "PRECAPTURE"; else -> "UNKNOWN"
    }
}
