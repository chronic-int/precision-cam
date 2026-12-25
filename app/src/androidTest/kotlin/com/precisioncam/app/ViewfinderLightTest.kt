package com.precisioncam.app

import android.graphics.Color
import android.view.View
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import com.precisioncam.app.camera.ViewfinderLight
import com.precisioncam.core.camera.ViewfinderBalance
import org.junit.Test
import org.junit.runner.RunWith

/** The program runs on the phone's own graphics and is only read there, so a mistake in it would otherwise be noticed by nobody. */
@RunWith(AndroidJUnit4::class)
class ViewfinderLightTest {
    @SdkSuppress(minSdkVersion = 33)
    @Test fun thePhoneAcceptsTheProgram() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario -> scenario.onActivity { activity ->
            val view = View(activity).apply { setBackgroundColor(Color.GRAY); layout(0, 0, 90, 160) }
            ViewfinderLight().show(view, FloatArray(ViewfinderBalance.SIDE * ViewfinderBalance.SIDE) { 1.2f })
        } }
    }
}
