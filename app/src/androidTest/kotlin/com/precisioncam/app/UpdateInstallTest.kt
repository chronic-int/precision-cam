package com.precisioncam.app

import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.precisioncam.core.release.ReleaseFile
import com.precisioncam.core.release.ReleaseNumber
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The way to a new version up to Android's own question. `tools/run_app_tests.py` gives the newer APK in the place of the site's,
 * answers the question and looks which version is there afterwards. The answer ends this process, and the test with it.
 */
@RunWith(AndroidJUnit4::class)
class UpdateInstallTest {
    @Test fun aNewerVersionReplacesThisOne() {
        val path = InstrumentationRegistry.getArguments().getString("newer"); assumeTrue("Only the harness has a newer version", path != null)
        val apk = File(path!!); val sum = java.security.MessageDigest.getInstance("SHA-256").digest(apk.readBytes()).joinToString("") { "%02x".format(it) }
        ActivityScenario.launch(MainActivity::class.java).use {
            it.onActivity { shown -> UpdateInstall.start(shown, ReleaseFile.of(ReleaseNumber(9, 9, 9), apk.length(), sum)!!) { apk.inputStream() } }
            val end = SystemClock.elapsedRealtime() + 60_000
            while (UpdateInstall.state != UpdateInstall.State.Asking) { assertFalse("${UpdateInstall.state}", UpdateInstall.state is UpdateInstall.State.Failed || SystemClock.elapsedRealtime() > end); Thread.sleep(50) }
            SystemClock.sleep(90_000); fail("Nobody answered Android's question, or the answer changed nothing")
        }
    }
}
