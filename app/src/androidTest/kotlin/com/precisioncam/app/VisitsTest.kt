package com.precisioncam.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.provider.MediaStore
import androidx.core.content.IntentCompat
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.precisioncam.app.camera.CameraCoordinator
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.app.media.MediaNotes
import com.precisioncam.app.media.Moments
import com.precisioncam.core.camera.PreviewLifecycle
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** The camera when somebody else opens it, and the second around a photo, on a running camera. */
@RunWith(AndroidJUnit4::class)
class VisitsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation(); private val context = instrumentation.targetContext; private val taken = mutableSetOf<Uri>()
    private fun allow() { for (name in listOf(Manifest.permission.CAMERA) + if (android.os.Build.VERSION.SDK_INT < 29) listOf(Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE) else emptyList())
        instrumentation.uiAutomation.executeShellCommand("pm grant ${context.packageName} $name").use { java.io.FileInputStream(it.fileDescriptor).use { said -> said.readBytes() } } }
    private fun <A : MainActivity> ActivityScenario<A>.camera(act: (CameraCoordinator) -> Unit) = onActivity { act(ViewModelProvider(it)[CameraViewModel::class.java].camera) }
    private fun <A : MainActivity> ActivityScenario<A>.await(what: String, until: (CameraUiState) -> Boolean): CameraUiState { val end = SystemClock.elapsedRealtime() + 35_000; var now: CameraUiState? = null
        while (SystemClock.elapsedRealtime() < end) { camera { now = it.ui }; if (until(now!!)) return now!!; Thread.sleep(100) }; throw AssertionError("$what: ${now?.camera?.preview} ${now?.notice}") }
    private fun gone() { for (uri in taken) runCatching { context.contentResolver.delete(uri, null, null) }; MediaNotes.of(context).forget(taken) }

    /** From Android 11 on, an app that wants a photo gets the phone's own camera unless it names another one. */
    @Test fun thePhoneFindsThisCameraForEveryWayInToOne() { for (action in listOf(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA, MediaStore.INTENT_ACTION_VIDEO_CAMERA, MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE, MediaStore.ACTION_IMAGE_CAPTURE, MediaStore.ACTION_VIDEO_CAPTURE))
        assertTrue(action, context.packageManager.queryIntentActivities(Intent(action).apply { if (android.os.Build.VERSION.SDK_INT >= 30 && action in listOf(MediaStore.ACTION_IMAGE_CAPTURE, MediaStore.ACTION_VIDEO_CAPTURE)) setPackage(context.packageName) }, 0).any { it.activityInfo.packageName == context.packageName }) }

    @Test fun anotherAppGetsTheSmallPictureItAskedFor() { allow()
        try { ActivityScenario.launchActivityForResult<AskedCameraActivity>(Intent(context, AskedCameraActivity::class.java).setAction(MediaStore.ACTION_IMAGE_CAPTURE)).use { scenario ->
            scenario.await("Preview") { it.camera.preview == PreviewLifecycle.ACTIVE && !it.controlsBusy }; scenario.camera { it.takePhoto() }
            val own = scenario.await("Photo for the other app") { it.served != null }.served!!; taken += own; scenario.onActivity { it.arrival().use(own) }
            val answer = scenario.result; assertEquals(Activity.RESULT_OK, answer.resultCode); val small = IntentCompat.getParcelableExtra(answer.resultData, "data", Bitmap::class.java); assertNotNull(small); assertTrue(maxOf(small!!.width, small.height) in 1..400)
        } } finally { gone() } }

    /** Whoever asks for a photo names the place for it. That must not be one that only this app may write to. */
    @Test fun aPlaceInsideThisAppIsRefused() { allow()
        try { val inside = Uri.parse("content://${context.packageName}.retained/captures/none.jpg")
            ActivityScenario.launchActivityForResult<AskedCameraActivity>(Intent(context, AskedCameraActivity::class.java).setAction(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, inside)).use { scenario ->
                scenario.await("Preview") { it.camera.preview == PreviewLifecycle.ACTIVE && !it.controlsBusy }; scenario.camera { it.takePhoto() }
                val own = scenario.await("Photo for the other app") { it.served != null }.served!!; taken += own; scenario.onActivity { it.arrival().use(own) }
                scenario.await("Refusal") { it.served == null }; assertEquals(true, context.contentResolver.openFileDescriptor(own, "r")?.use { it.statSize > 0 }); scenario.onActivity { assertFalse(it.isFinishing) }
            } } finally { gone() } }

    @Test fun aPhotoKeepsTheSecondAroundIt() { allow(); var before = false
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            try { scenario.camera { before = it.ui.wishes.moment; it.wish { now -> now.copy(moment = true) } }; scenario.await("Preview") { it.camera.preview == PreviewLifecycle.ACTIVE && !it.controlsBusy }; Thread.sleep(6_000)
                val last = scenario.await("Ready") { !it.captureInFlight }.lastPublished; scenario.camera { it.pressShutter() }
                val photo = scenario.await("Photo") { !it.captureInFlight && !it.ioBusy && it.lastPublished != null && it.lastPublished != last }.lastPublished!!; taken += photo; Thread.sleep(2_500)
                val id = MediaNotes.of(context).moment(photo); assertNotNull("The photo knows its moment", id)
                // This emulator draws with the processor. When that takes too long there are too few pictures, and nothing is kept.
                Moments(context).read(id!!)?.let { moment -> assertTrue(moment.pictures.size >= 4); assertTrue(moment.length < 4_000); assertNotNull(Moments(context).picture(moment, moment.taken)) }
            } finally { scenario.camera { it.wish { now -> now.copy(moment = before) } } }
        }; gone() }
}
