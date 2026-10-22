package com.precisioncam.app

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.precisioncam.app.camera.*
import com.precisioncam.app.feedback.FeedbackReport
import com.precisioncam.core.camera.PhotoDimensions
import com.precisioncam.core.device.SessionGeneration
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FeedbackReportTest {
    @Test fun recoveredPreviewDoesNotReportAFailedPhotoAsReady() {
        val model = CameraUiState(camera = com.precisioncam.core.camera.CameraState(photo = com.precisioncam.core.camera.PhotoState(
            outcome = com.precisioncam.core.camera.CaptureOutcome.Failed(com.precisioncam.core.camera.CameraError.CAPTURE_FAILED))), notice = CameraNotice.READY)
        val report = JSONObject(FeedbackReport.create(model, "", false, false))
        assertEquals("capture", report.getString("stage"))
        assertEquals("PHOTO_CAPTURE_FAILED", report.getString("status_code"))
    }
    @Test fun automaticFieldsAreAllowlistedAndMeasurementsRequireOptIn() {
        val model = CameraUiState(selected = "private-camera-id", lastPublished = Uri.parse("content://private/path"),
            measurements = CaptureMeasurements(PhotoDimensions(4000, 3000), PhotoDimensions(4000, 3000), 90, 95, 100.0, null,
                FrameMeasurement(918273645, 8_000_000, 100, 4, 2, 1, 0.5f),
                requested = PhotoDimensions(4096, 3072),
                advertised = com.precisioncam.core.camera.JpegResolutionInventory(SessionGeneration("private-camera-id", "private-process", 1),
                    listOf(PhotoDimensions(4096, 3072)), emptyList(), null, false)))
        val withVideo = model.copy(recording = com.precisioncam.app.camera.VideoUiState(
            timings = com.precisioncam.core.video.RecordingTimings(918273645, publicationNanos = 918274645),
            storageProfile = com.precisioncam.core.video.VideoStorageProfile(2.0, emptyMap(), 918274645)))
        val report = JSONObject(FeedbackReport.create(withVideo, "A controlled test", false, false))
        assertEquals(setOf("schema", "app_version", "version_code", "android_api", "device_category", "stage", "status_code", "description"), report.keys().asSequence().toSet())
        assertFalse(report.toString().contains("private"))
        assertFalse(report.has("last_capture_measurements"))
        val optedIn = FeedbackReport.create(withVideo, "", true, false)
        assertTrue(JSONObject(optedIn).has("last_video_measurements"))
        assertFalse(optedIn.contains("918274645"))
        assertTrue(JSONObject(optedIn).has("last_capture_measurements"))
        assertFalse(optedIn.contains("918273645"))
        assertFalse(optedIn.contains("content://"))
        assertFalse(optedIn.contains("private-camera-id"))
        assertFalse(optedIn.contains("private-process"))
        val metrics = JSONObject(optedIn).getJSONObject("last_capture_measurements")
        assertEquals("4096x3072", metrics.getString("requested_dimensions"))
        assertEquals("4096x3072", metrics.getJSONArray("advertised_normal_jpeg").getString(0))
        assertTrue(metrics.isNull("advertised_maximum_sensor_jpeg"))
    }
    @Test fun frameMatchingIsExactAndNeverCrossesGeneration() {
        val frames = FrameMeasurements()
        val first = SessionGeneration("camera-A", "test-process", 1)
        val next = first.copy(number = 2)
        frames.reset(first)
        frames.add(first, FrameMeasurement(123, null, null, null, null, null, null))
        assertNull(frames.exact(first, 124))
        assertNotNull(frames.exact(first, 123))
        assertNull(frames.exact(next, 123))
        frames.reset(next)
        frames.add(next, FrameMeasurement(-123, null, null, null, null, null, null))
        assertNull(frames.exact(next, -123))
        frames.add(first, FrameMeasurement(123, null, null, null, null, null, null))
        assertNull(frames.exact(next, 123))
        repeat(100) { frames.add(next, FrameMeasurement(it.toLong(), null, null, null, null, null, null)) }
        assertNull(frames.exact(next, 0))
        assertNotNull(frames.exact(next, 99))
    }
}
