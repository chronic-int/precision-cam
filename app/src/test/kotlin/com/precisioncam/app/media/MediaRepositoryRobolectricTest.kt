package com.precisioncam.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import com.precisioncam.core.camera.PhotoDecision
import com.precisioncam.core.camera.UnavailableReason
import com.precisioncam.core.device.CameraCapabilities
import com.precisioncam.core.device.Facing
import com.precisioncam.core.device.HardwareLevel
import com.precisioncam.core.device.SessionGeneration
import com.precisioncam.core.media.MediaKind
import com.precisioncam.core.performance.ThermalState
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MediaRepositoryRobolectricTest {

    private fun createTempJpegWithExif(context: Context): File {
        val file = File(context.cacheDir, "test_capture_${System.nanoTime()}.jpg")
        val bmp = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.DKGRAY)
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 95, out)
        }
        bmp.recycle()

        val exif = ExifInterface(file.absolutePath)
        exif.setAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, "400")
        exif.setAttribute(ExifInterface.TAG_F_NUMBER, "1.8")
        exif.setAttribute(ExifInterface.TAG_EXPOSURE_TIME, "0.008")
        exif.setAttribute(ExifInterface.TAG_FOCAL_LENGTH, "24/1")
        exif.setAttribute(ExifInterface.TAG_MAKE, "PrecisionOptics")
        exif.setAttribute(ExifInterface.TAG_MODEL, "TestSensor")
        exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE, "37/1,46/1,29/1")
        exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "N")
        exif.setAttribute(ExifInterface.TAG_BODY_SERIAL_NUMBER, "SECRET-SERIAL-999")
        exif.setAttribute(ExifInterface.TAG_CAMERA_OWNER_NAME, "Jane Doe")
        exif.saveAttributes()
        return file
    }

    @Test
    fun `sanitizeExifAndExtractSummary strips GPS and serials while keeping photographic telemetry`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = MediaRepository(context)
        val jpeg = createTempJpegWithExif(context)
        try {
            val summary = repo.sanitizeExifAndExtractSummary(jpeg)
            assertEquals("ISO 400", summary.isoText)
            assertEquals("f/1.8", summary.apertureText)
            assertEquals("1/125s", summary.exposureText)
            assertEquals("24.0mm", summary.focalLengthText)

            val after = ExifInterface(jpeg.absolutePath)
            assertNull(after.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
            assertNull(after.getAttribute(ExifInterface.TAG_GPS_LATITUDE_REF))
            assertNull(after.getAttribute(ExifInterface.TAG_BODY_SERIAL_NUMBER))
            assertNull(after.getAttribute(ExifInterface.TAG_CAMERA_OWNER_NAME))
            assertEquals("400", after.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY))
        } finally {
            jpeg.delete()
        }
    }

    @Test
    fun `applyHorizontalMirrorPreservingExif preserves photographic EXIF tags`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = MediaRepository(context)
        val jpeg = createTempJpegWithExif(context)
        try {
            repo.applyHorizontalMirrorPreservingExif(jpeg)
            val after = ExifInterface(jpeg.absolutePath)
            assertEquals("400", after.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY))
            assertEquals("1.8", after.getAttribute(ExifInterface.TAG_F_NUMBER))
            assertEquals("PrecisionOptics", after.getAttribute(ExifInterface.TAG_MAKE))
            assertEquals("TestSensor", after.getAttribute(ExifInterface.TAG_MODEL))
        } finally {
            jpeg.delete()
        }
    }

    @Test
    fun `retained private storage persists journal and decodes thumbnail safely`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = MediaRepository(context)
        val jpeg = createTempJpegWithExif(context)
        try {
            val retained = repo.retainInDurablePrivateStorage(jpeg, MediaKind.PHOTO)
            assertNotNull(retained)
            assertEquals(1, repo.privateInventory.value.unexportedPrivateMediaCount)

            val thumb = repo.loadRetainedThumbnailBitmap(retained!!.token, 128)
            assertNotNull(thumb)
            thumb?.recycle()

            // Path traversal tokens must be rejected
            assertNull(repo.loadRetainedThumbnailBitmap("../secret", 128))
            assertNull(repo.loadRetainedThumbnailBitmap("", 128))

            // Fresh repository instance reconciles durable journal cleanly
            val reloaded = MediaRepository(context)
            assertTrue(reloaded.privateInventory.value.retained.any { it.token == retained.token })
        } finally {
            jpeg.delete()
        }
    }

    @Test
    fun `buildRedactedDiagnosticJson omits raw cameraId and processNonce`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = MediaRepository(context)
        val gen = SessionGeneration(cameraId = "secret_cam_42", processNonce = "nonce-secret-xyz", number = 3L)
        val caps = CameraCapabilities(
            cameraId = "secret_cam_42",
            facing = Facing.BACK,
            hardwareLevel = HardwareLevel.FULL,
            generation = gen,
        )
        val json = repo.buildRedactedDiagnosticJson(
            appVersion = "0.0.1-p0-dev",
            capabilities = caps,
            thermalState = ThermalState.NOMINAL,
            lastDecision = PhotoDecision.Unavailable(UnavailableReason.OUTPUT_NOT_VERIFIED),
        )
        assertFalse(json.contains("secret_cam_42"))
        assertFalse(json.contains("nonce-secret-xyz"))
        val parsed = JSONObject(json)
        assertEquals("0.2", parsed.getString("schemaVersion"))
        assertEquals("NOMINAL", parsed.getString("thermalState"))
        assertEquals("back_primary", parsed.getJSONObject("activeCamera").getString("cameraAlias"))
    }
}
