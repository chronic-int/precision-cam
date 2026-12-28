package com.precisioncam.app

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.precisioncam.core.release.ReleaseFile
import com.precisioncam.core.release.ReleaseNumber
import org.junit.After
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** What the site may answer is given here directly; no test asks the network. */
@RunWith(AndroidJUnit4::class)
class UpdateCheckTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val saved = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private val notes = context.getSystemService(NotificationManager::class.java)
    private val installed = ReleaseNumber(0, 7, 0)
    private fun titles(): List<String> { Thread.sleep(500); return notes.activeNotifications.mapNotNull { it.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() } }
    private fun title(version: String) = context.getString(R.string.update_available, version)
    @After fun cleanup() { saved.edit().remove("newest").remove("told").commit(); notes.activeNotifications.filter { it.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() == title("0.8.0") }.forEach { notes.cancel(it.id) } }

    @Test fun aNewVersionIsAnnouncedOnce() {
        assumeTrue(UpdateCheck.allowed(context))
        UpdateCheck.offer(context, """{"version":"0.8.0","minimum_sdk":23}""", installed)
        assertTrue(title("0.8.0") in titles())
        notes.cancelAll(); UpdateCheck.offer(context, """{"version":"0.8.0","minimum_sdk":23}""", installed)
        assertFalse("The same version is told only once", title("0.8.0") in titles())
    }
    @Test fun nothingElseIsAnnounced() {
        for (answer in listOf("", "<html>404</html>", "{}", """{"version":"0.7.0"}""", """{"version":"0.6.9"}""", """{"version":"latest"}""", """{"version":"0.8.0","minimum_sdk":999}"""))
            UpdateCheck.offer(context, answer, installed)
        assertTrue(titles().none { it.startsWith(title("").trim().substringBefore(" ")) && "0." in it })
        assertNull(saved.getString("told", null))
    }
    @Test fun thePageBelongsToTheProject() {
        val page = UpdateCheck.page(); assertEquals(Intent.ACTION_VIEW, page.action); assertEquals("https://chronic-int.github.io/precision-cam/descarregar/", page.dataString)
    }

    private fun until(what: String, met: () -> Boolean) { val end = SystemClock.elapsedRealtime() + 15_000; while (!met()) { if (SystemClock.elapsedRealtime() > end) fail("$what; now ${UpdateInstall.state}"); Thread.sleep(50) } }
    private fun start(file: ReleaseFile, data: ByteArray) { InstrumentationRegistry.getInstrumentation().runOnMainSync { UpdateInstall.start(context, file) { data.inputStream() } }; until("It should end") { UpdateInstall.state is UpdateInstall.State.Failed } }
    private fun failed() = (UpdateInstall.state as UpdateInstall.State.Failed).why
    private fun sum(of: ByteArray) = java.security.MessageDigest.getInstance("SHA-256").digest(of).joinToString("") { "%02x".format(it) }

    @Test fun onlyTheRightFileGoesOnToAndroid() {
        val version = ReleaseNumber(0, 8, 0); val junk = ByteArray(5_000) { it.toByte() }; val file = ReleaseFile.of(version, 5_000, sum(junk))!!
        start(file, junk.clone().also { it[7] = 0 }); assertEquals(UpdateInstall.Trouble.WRONG_FILE, failed())
        start(file, junk.copyOf(4_000)); assertEquals(UpdateInstall.Trouble.CONNECTION, failed())
        // The right checksum does not make an app out of it.
        start(file, junk); assertEquals(UpdateInstall.Trouble.WRONG_FILE, failed())
        // This app itself has the right signature, but nothing is gained by installing it again.
        val own = java.io.File(context.applicationInfo.sourceDir).readBytes(); start(ReleaseFile.of(version, own.size.toLong(), sum(own))!!, own); assertEquals(UpdateInstall.Trouble.WRONG_FILE, failed())
        assertFalse("Nothing may stay behind", java.io.File(context.cacheDir, "update").exists())
        UpdateInstall.stop(); assertEquals(UpdateInstall.State.Idle, UpdateInstall.state)
    }
    /** Up to Android's own question, which nobody answers here. */
    @Test fun androidAsksTheOwnerBeforeItInstalls() {
        val installer = context.packageManager.packageInstaller
        try { UpdateInstall.offer(context, java.io.File(context.applicationInfo.sourceDir)) { true }; until("Android should ask") { UpdateInstall.state == UpdateInstall.State.Asking } }
        finally { Thread.sleep(1_000); InstrumentationRegistry.getInstrumentation().uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
            installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }; Thread.sleep(500); InstrumentationRegistry.getInstrumentation().runOnMainSync { UpdateInstall.stop() } }
    }
}
