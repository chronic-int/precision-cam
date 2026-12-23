package com.precisioncam.denoiselab

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class DenoiseLabTest {
    private val instrument = InstrumentationRegistry.getInstrumentation()
    private val context = instrument.targetContext
    @Test fun trainedCpuMatchesIndependentReferenceAndRegisteredChartGates() {
        val executor = Executors.newSingleThreadExecutor()
        try {
            val report = executor.submit<org.json.JSONObject> { DenoiseLab(context).run() }.get(150, TimeUnit.SECONDS)
            android.util.Log.i("P23Denoise", report.toString())
            assertEquals(report.toString(), "PASS_REFERENCE", report.getString("status"))
            assertTrue(report.getDouble("max_reference_error") <= .0002)
            assertTrue(report.toString(), report.getBoolean("chart_gates_passed"))
            assertFalse(report.getBoolean("photographic_qualification"))
            assertFalse(report.getBoolean("camera_pipeline_enabled"))
            assertEquals(DenoiseLab.MODEL_HASH, report.getString("model_sha256"))
        } finally { executor.shutdown() }
    }
    @Test fun integrityCancellationDeadlineAndMemoryRejectBeforeInference() {
        val lab = DenoiseLab(context)
        assertEquals("INTEGRITY", lab.run(modelOverride = byteArrayOf(1, 2, 3)).getString("status"))
        assertEquals("CANCELLED", lab.run(cancelled = { true }).getString("status"))
        assertEquals("DEADLINE", lab.run(deadlineMillis = 0).getString("status"))
        assertEquals("MEMORY", lab.run(budgetBytes = Long.MIN_VALUE).getString("status"))
        var main: org.json.JSONObject? = null
        instrument.runOnMainSync { main = lab.run() }
        assertEquals("WORKER_REQUIRED", main!!.getString("status"))
        assertFalse(context.cacheDir.listFiles().orEmpty().any { it.name.startsWith("dncnn-reviewed-") })
    }
    @Test fun sessionOptInAndCancelStayOutsideLongDiagnosticScroll() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val run = activity.findViewById<android.widget.Button>(R.id.denoise_run)
                val enable = activity.findViewById<android.widget.Button>(R.id.denoise_enable)
                val cancel = activity.findViewById<android.widget.Button>(R.id.denoise_cancel)
                assertFalse(run.isEnabled); assertFalse(cancel.isEnabled)
                activity.findViewById<android.widget.TextView>(R.id.denoise_status).text = "Long diagnostics\n".repeat(1000)
                enable.performClick(); assertTrue(run.isEnabled)
            }
            instrument.waitForIdleSync()
            scenario.onActivity { activity ->
                val cancel = activity.findViewById<android.widget.Button>(R.id.denoise_cancel)
                val visible = android.graphics.Rect()
                assertTrue(cancel.getGlobalVisibleRect(visible))
                assertEquals(cancel.height, visible.height())
            }
        }
    }
}
