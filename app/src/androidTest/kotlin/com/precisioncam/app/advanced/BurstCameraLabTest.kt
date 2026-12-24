package com.precisioncam.app

import android.content.Intent
import android.graphics.BitmapFactory
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.precisioncam.app.burst.BurstLabActivity
import com.precisioncam.app.burst.BurstPhase
import com.precisioncam.app.burst.BurstUiState
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Virtual camera only: proves the capture, fusion and storage path, never photographic quality. */
@RunWith(AndroidJUnit4::class)
class BurstCameraLabTest {
    @Test fun burstIsCapturedProcessedAndBothPhotosArePublished() {
        val context = advancedLabContext(); val published = mutableListOf<android.net.Uri>()
        try {
            ActivityScenario.launch<BurstLabActivity>(Intent(context, BurstLabActivity::class.java)).use { scenario ->
                fun state(): BurstUiState { var value: BurstUiState? = null; scenario.onActivity { value = it.camera.ui }; return value!! }
                fun await(phase: BurstPhase): BurstUiState {
                    val end = SystemClock.elapsedRealtime() + 60_000
                    while (SystemClock.elapsedRealtime() < end) { val now = state(); if (now.phase == phase) return now; assertNotEquals("Burst failed before $phase", BurstPhase.FAILED, now.phase); Thread.sleep(100) }
                    throw AssertionError("Burst stopped at ${state().phase} before $phase")
                }
                val plan = checkNotNull(await(BurstPhase.READY).plan)
                scenario.onActivity { assertTrue(it.camera.capture()); assertFalse("One burst at a time", it.camera.capture()) }
                val result = checkNotNull(await(BurstPhase.DONE).result); published += result.saved
                assertEquals(0, result.retained); assertEquals(if (result.report == null) 1 else 2, result.saved.size)
                for (uri in result.saved) {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
                    assertEquals(result.size.width to result.size.height, bounds.outWidth to bounds.outHeight)
                }
                val report = result.report
                advancedLabLog(org.json.JSONObject().put("kind", "BURST").put("camera_ordinal", 0).put("status", if (report == null) "ORIGINAL_KEPT" else "FUSED")
                    .put("width", result.size.width).put("height", result.size.height).put("frames", report?.frames ?: plan.frames).put("threads", report?.threads ?: plan.threads)
                    .put("effective_hundredths", ((report?.effectiveFrames ?: 1.0) * 100).toInt()).put("noise_hundredths", ((report?.measuredNoise ?: 0.0) * 100).toInt()).put("processing_ms", (report?.millis ?: 0).toInt()))
                scenario.onActivity { it.camera.continueShooting() }
                await(BurstPhase.READY)
            }
        } finally { published.forEach { context.contentResolver.delete(it, null, null) } }
    }
}
