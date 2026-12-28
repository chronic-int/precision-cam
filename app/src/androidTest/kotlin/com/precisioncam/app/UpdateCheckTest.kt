package com.precisioncam.app

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
}
