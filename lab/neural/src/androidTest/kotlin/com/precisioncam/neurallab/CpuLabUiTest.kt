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
            scenario.recreate()
            scenario.onActivity { assertFalse(it.findViewById<Button>(R.id.lab_run_identity).isEnabled) }
        }
    }
}
