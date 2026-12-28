package com.precisioncam.app

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import androidx.core.graphics.scale
import androidx.lifecycle.lifecycleScope
import com.precisioncam.app.media.PhotoThumbnail
import com.precisioncam.core.camera.CameraMode
import com.precisioncam.core.device.Facing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.math.max

/** How somebody came to the camera when it was not through its own icon. */
class Visit(
    /** The phone is locked: taking photos is allowed, seeing earlier ones or changing anything is not. */ val locked: Boolean = false,
    /** Asks for the lock to be opened, and goes on to the gallery or to the camera. */ val unlock: (gallery: Boolean) -> Unit = {},
    /** Another app waits for one photo or one video. */ val asked: Boolean = false,
    val use: (Uri) -> Unit = {}, val again: (Uri) -> Unit = {},
) { /** The gallery and the settings are not part of this visit. */ val narrow get() = locked || asked }

/** The camera over the lock screen. It ends with the screen, and whatever is private leads through the lock. */
class LockedCameraActivity : MainActivity() {
    private var locked by mutableStateOf(true)
    override fun arrival() = Visit(locked, ::unlock)
    override fun onCreate(savedInstanceState: Bundle?) {
        locked = locked(); if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true) else @Suppress("DEPRECATION") window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        super.onCreate(savedInstanceState)
    }
    override fun onStart() { super.onStart(); locked = locked() }
    override fun onStop() { super.onStop(); if (!isChangingConfigurations) finish() }
    private fun keys() = getSystemService(KeyguardManager::class.java)
    private fun locked() = keys().isKeyguardLocked
    private fun unlock(gallery: Boolean) {
        val on = { startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(LIBRARY, gallery)); finish() }
        if (Build.VERSION.SDK_INT >= 26) keys().requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() { override fun onDismissSucceeded() { on() } })
        // Before Android 8 the system asks for the lock by itself when a window that may not stand above it is opened.
        else on()
    }
}

/** One photo or one video for another app. What it gets is what the camera gave: nobody waits here for a finishing in the background. */
class AskedCameraActivity : MainActivity() {
    private val film get() = intent.action == MediaStore.ACTION_VIDEO_CAPTURE
    private val visit by lazy { Visit(asked = true, use = ::use, again = ::again) }
    override fun arrival() = visit
    override fun begin(intent: Intent, fresh: Boolean) {
        val front = intent.getIntExtra("android.intent.extras.CAMERA_FACING", 0) == 1 || intent.getBooleanExtra("android.intent.extra.USE_FRONT_CAMERA", false)
        camera.serve(intent.getLongExtra(MediaStore.EXTRA_SIZE_LIMIT, 0).takeIf { it > 0 }, intent.getIntExtra(MediaStore.EXTRA_DURATION_LIMIT, 0).takeIf { it > 0 }?.times(1_000L))
        if (fresh) camera.startWith(if (film) CameraMode.VIDEO else CameraMode.PHOTO, if (front) Facing.FRONT else Facing.BACK)
    }
    private fun again(own: Uri) { camera.servedAgain(); lifecycleScope.launch(Dispatchers.IO) { runCatching { contentResolver.delete(own, null, null) } } }
    private fun use(own: Uri) {
        val target = IntentCompat.getParcelableExtra(intent, MediaStore.EXTRA_OUTPUT, Uri::class.java)
        lifecycleScope.launch {
            val answer = runCatching { withContext(Dispatchers.IO) {
                if (target != null) { hand(own, target); Intent().setData(target) }
                else if (film) Intent().setData(own).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                else Intent("inline-data").putExtra("data", small(own))
            } }
            answer.onFailure { Toast.makeText(this@AskedCameraActivity, R.string.visit_failed, Toast.LENGTH_LONG).show(); camera.servedAgain() }
                // The other app has the whole file now. Where it only got a small picture or an address, the file stays.
                .onSuccess { if (target != null) withContext(Dispatchers.IO) { runCatching { contentResolver.delete(own, null, null) } }; setResult(RESULT_OK, it); finish() }
        }
    }
    private fun small(own: Uri): Bitmap { val seen = PhotoThumbnail.load(this, own, SMALL) ?: throw IOException("No picture"); val most = max(seen.width, seen.height)
        return if (most <= SMALL) seen else seen.scale(seen.width * SMALL / most, seen.height * SMALL / most) }
    /** The address comes from outside. It must not make this app write over files of its own, for which the other app has no permission. */
    private fun hand(own: Uri, target: Uri) {
        if (target.scheme != "content" || target.authority?.startsWith(packageName) == true) throw IOException("Not a place for it")
        if (Build.VERSION.SDK_INT >= 29 && target.authority == MediaStore.AUTHORITY && runCatching { contentResolver.query(target, arrayOf(MediaStore.MediaColumns.OWNER_PACKAGE_NAME), null, null, null)?.use { it.moveToFirst() && it.getString(0) == packageName } }.getOrNull() == true) throw IOException("Not a place for it")
        val out = contentResolver.openOutputStream(target, "wt") ?: throw IOException("Not a place for it")
        out.use { to -> (contentResolver.openInputStream(own) ?: throw IOException("Gone")).use { it.copyTo(to, 1 shl 16) } }
    }
    private companion object { /** An answer between two apps has to stay well below a megabyte. */ const val SMALL = 400 }
}
