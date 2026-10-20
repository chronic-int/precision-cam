package com.precisioncam.neurallab

import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class CpuControlLabTest {
    private fun run(block: (CpuControlLab) -> org.json.JSONObject): org.json.JSONObject {
        val worker = Executors.newSingleThreadExecutor()
        return try { worker.submit<org.json.JSONObject> { assertNotEquals(Looper.getMainLooper(), Looper.myLooper()); block(CpuControlLab(InstrumentationRegistry.getInstrumentation().targetContext)) }.get(30, TimeUnit.SECONDS) }
        finally { worker.shutdownNow() }
    }
    @Test fun identityExecutesOnAndroidAndPreservesRegisteredPixels() {
        val report = run { it.run(Control.IDENTITY) }
        assertEquals(LabStatus.PASS_CONTROL.name, report.getString("status"))
        assertEquals(0.0, report.getDouble("max_reference_error"), 0.0)
        assertEquals(0.0, report.getDouble("max_input_change"), 0.0)
        assertFalse(report.getBoolean("photographic_enhancement"))
        android.util.Log.i("P112Cpu", report.toString())
    }
    @Test fun gaussianExecutesAndMatchesReferenceButFailsTextureQualification() {
        val report = run { it.run(Control.GAUSSIAN, width = 41, height = 33) }
        assertEquals(LabStatus.PASS_CONTROL.name, report.getString("status"))
        assertTrue(report.getDouble("max_reference_error") <= 0.00001)
        assertTrue(report.getDouble("max_input_change") >= 0.49)
        assertTrue(report.getString("texture_qualification").startsWith("FAIL"))
        android.util.Log.i("P112Cpu", report.toString())
    }
    @Test fun integrityMemorySizeDeadlineAndCancellationRejectSafely() {
        assertEquals("MODEL_INTEGRITY", run { it.run(Control.IDENTITY, modelOverride = byteArrayOf(0, 1)) }.getString("status"))
        assertEquals("MEMORY", run { it.run(Control.IDENTITY, budgetBytes = 1) }.getString("status"))
        assertEquals("INPUT_LIMIT", run { it.run(Control.IDENTITY, width = Int.MAX_VALUE, height = Int.MAX_VALUE) }.getString("status"))
        assertEquals("DEADLINE", run { it.run(Control.IDENTITY, deadlineMillis = 0) }.getString("status"))
        assertEquals("CANCELLED", run { it.run(Control.IDENTITY, cancelled = { true }) }.getString("status"))
        var checks = 0
        assertEquals("CANCELLED", run { it.run(Control.IDENTITY, height = 1, width = 65, cancelled = { ++checks >= 6 }) }.getString("status"))
        assertTrue(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir.listFiles().orEmpty().none { it.name.startsWith("cpu-control-") })
    }
    @Test fun mainThreadNeverRunsInference() {
        var result: String? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync { result = CpuControlLab(InstrumentationRegistry.getInstrumentation().targetContext).run(Control.IDENTITY).getString("status") }
        assertEquals("WORKER_REQUIRED", result)
    }
}
