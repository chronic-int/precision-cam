package com.precisioncam.app

import android.graphics.Bitmap
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.precisioncam.app.media.*
import com.precisioncam.core.camera.CaptureOutcome
import com.precisioncam.core.camera.HighResolutionPolicy
import com.precisioncam.core.media.TransferReceipt
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/** Generated metadata-heavy 8x8 JPEGs, NOT camera or high-resolution image evidence. */
@RunWith(AndroidJUnit4::class)
class LabFileFirstTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private class Fixture {
        private val jpeg = ByteArrayOutputStream().also { out ->
            val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
            try { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)) } finally { bitmap.recycle() }
        }.toByteArray()
        private val padding = 520L * 65537 // >32MiB; APP15 blocks, no full payload allocation.
        val length = jpeg.size + padding
        var maxRead = 0
        fun stream(onRead: (Long) -> Unit = {}): InputStream = object : InputStream() {
            var position = 0L
            override fun read(): Int {
                if (position >= length) return -1
                val p = position++
                return when {
                    p < 2 -> jpeg[p.toInt()].toInt() and 255
                    p < padding + 2 -> when ((p - 2) % 65537) { 0L -> 255; 1L -> 239; 2L, 3L -> 255; else -> 0 }
                    else -> jpeg[(p - padding).toInt()].toInt() and 255
                }
            }
            override fun read(buffer: ByteArray, offset: Int, count: Int): Int {
                maxRead = maxOf(maxRead, count)
                if (position == length) return -1
                val n = minOf(count.toLong(), length - position).toInt()
                for (i in 0 until n) buffer[offset + i] = read().toByte()
                onRead(position)
                return n
            }
        }
        fun receipt(): TransferReceipt {
            val digest = MessageDigest.getInstance("SHA-256")
            stream().use { input -> val b = ByteArray(4096); while (true) { val n = input.read(b); if (n < 0) break; digest.update(b, 0, n) } }
            return TransferReceipt(length, digest.digest().joinToString("") { "%02x".format(it) })
        }
    }
    private fun cleanup(token: String) {
        check(token.matches(Regex("[a-f0-9]{32}")))
        for ((directory, suffix) in listOf("captures" to ".jpg", "capture-originals" to ".jpg", "photo-journal" to ".json"))
            for (extra in listOf("", ".bak", ".new")) File(context.filesDir, "$directory/$token$suffix$extra").delete()
    }
    @Test fun packageProviderAndExperimentalGateAreVariantSpecific() {
        val expectedPackage = when (BuildConfig.BUILD_TYPE) {
            "lab" -> "com.precisioncam.app.lab"
            "labP23" -> "com.precisioncam.app.lab.p23"
            else -> "com.precisioncam.app"
        }
        assertEquals(expectedPackage, context.packageName)
        assertEquals(when (BuildConfig.BUILD_TYPE) {
            "lab" -> "Precision Cam Lab"
            "labP23" -> "Precision Cam P2.3 Lab"
            else -> "Precision Cam"
        }, BuildConfig.MEDIA_ALBUM)
        assertTrue(context.applicationInfo.dataDir.endsWith(context.packageName))
        val repo = PhotoRepository(context)
        assertEquals("${context.packageName}.retained", repo.privateViewUri("ab".repeat(16)).authority)
        if (!BuildConfig.EXPERIMENTAL_BUILD) {
            var opened = false
            assertEquals(FileFirstFailure.DISABLED, repo.importLabJpeg({ opened = true; error("must not open") }, TransferReceipt(4, "ab".repeat(32)), 0).failure)
            assertFalse(opened)
        } else {
            val wrongPackage = object : android.content.ContextWrapper(context) { override fun getPackageName() = "com.precisioncam.app" }
            var opened = false
            assertEquals(FileFirstFailure.DISABLED, PhotoRepository(wrongPackage).importLabJpeg({ opened = true; error("must not open") }, TransferReceipt(4, "ab".repeat(32)), 0).failure)
            assertFalse(opened)
        }
    }
    @Test fun largeOriginalIsStreamedDurablyAndPublishedAfterRestartWithoutRecompression() {
        assumeTrue(BuildConfig.EXPERIMENTAL_BUILD && Build.VERSION.SDK_INT >= 29)
        val fixture = Fixture(); val receipt = fixture.receipt()
        assertTrue(receipt.length > 32L * 1024 * 1024)
        val started = android.os.SystemClock.elapsedRealtime()
        val result = PhotoRepository(context).importLabJpeg({ fixture.stream() }, receipt, 90)
        val retained = result.write.outcome as? CaptureOutcome.Retained
        assertNotNull("${result.failure}: ${result.write.failure}", retained)
        val token = retained!!.media.token
        var published: android.net.Uri? = null
        try {
            assertNull(result.failure); assertTrue(retained.media.decodable)
            assertEquals(receipt.length, File(context.filesDir, "capture-originals/$token.jpg").length())
            assertEquals(65536, fixture.maxRead)
            val measurement = result.write.measurement!!
            assertTrue(measurement.encodedPayloadPreserved)
            assertEquals(8, measurement.width)
            assertEquals(6, measurement.orientation)
            val reopened = PhotoRepository(context); reopened.reconcile()
            val retry = reopened.retry(token)
            val outcome = retry.outcome as CaptureOutcome.Published
            published = android.net.Uri.parse(outcome.media.uri.value)
            assertTrue(context.contentResolver.openInputStream(published)!!.use { it.read() == 255 })
            assertFalse(File(context.filesDir, "capture-originals/$token.jpg").exists())
            android.util.Log.i("P112File", org.json.JSONObject().put("fixture", "generated 8x8 JPEG with APP15 padding; NOT a camera sample")
                .put("source_bytes", receipt.length).put("maximum_read_bytes", fixture.maxRead).put("elapsed_ms", android.os.SystemClock.elapsedRealtime() - started)
                .put("coded_jpeg_preserved", true).put("restart_and_publication", "PASS").toString())
        } finally { published?.let { context.contentResolver.delete(it, null, null) }; cleanup(token) }
    }
    @Test fun partialCancelledOriginalCanNeverBecomeCompleteOrPublished() {
        assumeTrue(BuildConfig.EXPERIMENTAL_BUILD)
        val fixture = Fixture(); val receipt = fixture.receipt(); val cancel = AtomicBoolean(false)
        val result = PhotoRepository(context).importLabJpeg({ fixture.stream { if (it > 128 * 1024) cancel.set(true) } }, receipt, 0, cancelled = cancel::get)
        assertEquals(FileFirstFailure.CANCELLED, result.failure)
        val retained = result.write.outcome as CaptureOutcome.Retained
        try {
            assertFalse(retained.media.decodable)
            val reopened = PhotoRepository(context); reopened.reconcile()
            assertFalse(reopened.retained().single { it.token == retained.media.token }.decodable)
            assertFalse(reopened.retry(retained.media.token).outcome is CaptureOutcome.Published)
        } finally { cleanup(retained.media.token) }
    }
    @Test fun fileLimitsAndExpiredWorkNeverOpenTheSource() {
        assumeTrue(BuildConfig.EXPERIMENTAL_BUILD)
        var opened = false
        val repo = PhotoRepository(context)
        assertEquals(FileFirstFailure.LIMIT, repo.importLabJpeg({ opened = true; error("must not open") }, TransferReceipt(Long.MAX_VALUE, "ab".repeat(32)), 0).failure)
        assertEquals(FileFirstFailure.LIMIT, repo.importLabJpeg({ opened = true; error("must not open") }, TransferReceipt(HighResolutionPolicy.MAX_LAB_FILE_BYTES + 1, "ab".repeat(32)), 0).failure)
        assertEquals(FileFirstFailure.DEADLINE, repo.importLabJpeg({ opened = true; error("must not open") }, TransferReceipt(4, "ab".repeat(32)), 0, deadlineMillis = 0).failure)
        assertFalse(opened)
    }
    @Test fun aTruncatedJpegWithAMatchingReceiptStillCannotRecoverAsComplete() {
        assumeTrue(BuildConfig.EXPERIMENTAL_BUILD)
        val bytes = ByteArrayOutputStream().also { out ->
            val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
            try { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)) } finally { bitmap.recycle() }
        }.toByteArray().dropLast(2).toByteArray()
        val receipt = TransferReceipt(bytes.size.toLong(), MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) })
        val result = PhotoRepository(context).importLabJpeg({ bytes.inputStream() }, receipt, 0)
        val retained = result.write.outcome as CaptureOutcome.Retained
        try {
            assertEquals(FileFirstFailure.PREPARATION, result.failure); assertFalse(retained.media.decodable)
            val reopened = PhotoRepository(context); reopened.reconcile()
            assertFalse(reopened.retained().single { it.token == retained.media.token }.decodable)
            assertFalse(reopened.retry(retained.media.token).outcome is CaptureOutcome.Published)
        } finally { cleanup(retained.media.token) }
    }
}
