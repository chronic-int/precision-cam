package com.precisioncam.app

import android.os.Build
import android.os.SystemClock
import android.view.Surface
import android.view.View
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.precisioncam.core.camera.CameraMode
import com.precisioncam.core.camera.PreviewLifecycle
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Takes the window's surface away, as Android's renderer does when a busy phone keeps it waiting too long. */
@RunWith(AndroidJUnit4::class)
class WindowSurfaceTest {
    @Test fun aWindowThatLostItsSurfaceIsDrawnAgainAndTheCameraOpens() {
        advancedLabContext()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun <T> on(read: (MainActivity) -> T): T { var value: T? = null; scenario.onActivity { value = read(it) }; @Suppress("UNCHECKED_CAST") return value as T }
            fun camera(activity: MainActivity) = ViewModelProvider(activity)[CameraViewModel::class.java].camera
            fun await(what: String, check: (MainActivity) -> Boolean) {
                val until = SystemClock.elapsedRealtime() + 40_000
                while (!on(check)) { assertTrue(what, SystemClock.elapsedRealtime() < until); Thread.sleep(100) }
            }
            fun open(activity: MainActivity) = camera(activity).ui.let { it.camera.preview == PreviewLifecycle.ACTIVE && !it.controlsBusy }
            await("Camera opens", ::open)
            var draws = 0
            scenario.onActivity { it.window.decorView.viewTreeObserver.addOnDrawListener { draws++ }; it.guard.stop(); surface(it.window.decorView).release(); it.window.decorView.invalidate() }
            Thread.sleep(300); val frozen = on { draws }; Thread.sleep(3_000)
            // Since Android 17 this object is only a copy: the window goes on drawing without it, and gets a new surface by itself when the real one is lost.
            val real = Build.VERSION.SDK_INT < 37
            if (real) { assertEquals("Without the guard the window stays frozen", frozen, on { draws }); assertFalse(on { surface(it.window.decorView).isValid }) }
            scenario.onActivity { it.guard.start() }
            await("The window is drawn again") { draws > frozen && (!real || surface(it.window.decorView).isValid) }
            scenario.onActivity { camera(it).selectMode(CameraMode.VIDEO) }
            await("Video opens in the recovered window") { camera(it).ui.camera.mode == CameraMode.VIDEO && open(it) }
        }
    }
    private fun surface(root: View): Surface { val owner = root.parent; return owner.javaClass.getDeclaredField("mSurface").apply { isAccessible = true }.get(owner) as Surface }
}
