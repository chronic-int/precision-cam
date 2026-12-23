package com.precisioncam.app

import android.graphics.Bitmap
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/** Opt-in test evidence only. Never screenshots a physical target or production input. */
internal object EmulatedUiEvidence {
    fun capture(name: String, failureOnly: Boolean = false) {
        if (InstrumentationRegistry.getArguments().getString(if (failureOnly) "captureStabilityFailure" else "captureEmulatorUi") != "true") return
        check(Build.HARDWARE in setOf("ranchu", "goldfish")) { "UI evidence requires the disposable emulator" }
        require(name.matches(Regex("[a-z-]{1,64}")))
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
        Thread.sleep(150) // Allow the acknowledged state to reach the next Compose draw.
        check(instrumentation.uiAutomation.rootInActiveWindow?.packageName?.toString() == instrumentation.targetContext.packageName) {
            "A system/foreign window obstructs the test; do not retain it as successful UI evidence"
        }
        val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            val folder = File(instrumentation.targetContext.getExternalFilesDir(null), "p23-screenshots")
            check(folder.isDirectory || folder.mkdirs())
            File(folder, "$name.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally { bitmap.recycle() }
    }
}
