package com.precisioncam.neurallab

import android.widget.Button
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CpuLabUiTest {
    @Test fun launchDoesNotInferUntilExplicitSessionOptInAndRun() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertFalse(activity.findViewById<Button>(R.id.lab_run_identity).isEnabled)
                assertFalse(activity.findViewById<Button>(R.id.lab_run_gaussian).isEnabled)
                assertFalse(activity.findViewById<Button>(R.id.lab_cancel).isEnabled)
                activity.findViewById<Button>(R.id.lab_enable).performClick()
                assertTrue(activity.findViewById<Button>(R.id.lab_run_identity).isEnabled)
                activity.findViewById<Button>(R.id.lab_run_identity).performClick()
            }
            val end = android.os.SystemClock.elapsedRealtime() + 10_000
            var result = ""
            while (!result.contains("PASS_CONTROL") && android.os.SystemClock.elapsedRealtime() < end) {
                scenario.onActivity { result = it.findViewById<TextView>(R.id.lab_status).text.toString() }
                Thread.sleep(100)
            }
            assertTrue(result, result.contains("PASS_CONTROL"))
            scenario.onActivity { activity ->
                val status = activity.findViewById<TextView>(R.id.lab_status)
                status.text = "Long diagnostic output\n".repeat(200)
            }
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                val cancel = activity.findViewById<Button>(R.id.lab_cancel)
                val bounds = android.graphics.Rect()
                assertTrue(cancel.getGlobalVisibleRect(bounds))
                assertEquals(cancel.height, bounds.height())
                val position = IntArray(2); activity.findViewById<TextView>(R.id.lab_status).getLocationOnScreen(position)
                @Suppress("DEPRECATION")
                val topInset = activity.window.decorView.rootWindowInsets?.systemWindowInsetTop ?: 0
                assertTrue(position[1] >= topInset)
            }
            scenario.recreate()
            scenario.onActivity { assertFalse(it.findViewById<Button>(R.id.lab_run_identity).isEnabled) }
        }
    }
}
