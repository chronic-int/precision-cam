package com.precisioncam.app

import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import com.precisioncam.app.media.RestJob
import com.precisioncam.app.media.Arrivals
import androidx.lifecycle.viewModelScope
import androidx.core.content.IntentCompat
import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import android.view.KeyEvent
import com.precisioncam.core.camera.CameraMode
import com.precisioncam.core.device.Facing
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import com.precisioncam.app.camera.CameraCoordinator
import com.precisioncam.app.media.Processing
import com.precisioncam.app.ui.CamColors
import com.precisioncam.app.ui.CameraScreen
import com.precisioncam.app.ui.ObsidianTheme

class CameraViewModel(application: Application) : AndroidViewModel(application) {
    val camera = CameraCoordinator(application)
    var exportToken: String? = null
    var legacyToken: String? = null
    var videoExportToken: String? = null
    /** A notification asked for the gallery. */ var library by mutableStateOf(false)
    /** The photo that another app has just shared, to be shown first. */ var arrived by mutableStateOf<Uri?>(null)
    fun arrive(from: List<Uri>) { val app = getApplication<Application>(); viewModelScope.launch { val taken = withContext(Dispatchers.IO) { from.take(Arrivals.AT_ONCE).mapNotNull { runCatching { Arrivals(app).take(it) }.getOrNull() } }
        if (taken.isEmpty()) Toast.makeText(app, R.string.cannot_open_photo, Toast.LENGTH_LONG).show() else { arrived = taken.first(); library = true } } }
    override fun onCleared() { camera.dispose() }
}

open class MainActivity : ComponentActivity() {
    private lateinit var model: CameraViewModel
    internal val camera get() = model.camera
    /** Read while the screen is composed, so it follows what changes. */ internal open fun arrival() = Visit()
    /** What was asked for. A [fresh] start is the first one and not the return after the process was ended. */
    protected open fun begin(intent: Intent, fresh: Boolean) { if (fresh) { model.camera.startAsLeft(); asked(intent) } }
    internal val guard by lazy { WindowGuard(this) }
    private val legacyStoragePermissions = arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mayTurn(false)
        model = ViewModelProvider(this)[CameraViewModel::class.java]; begin(intent, savedInstanceState == null)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            // Before Android 10 a photo reaches the gallery only with the storage permission, so both are asked for at once.
            val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                model.camera.permissionChanged(shouldShowRequestPermissionRationale(Manifest.permission.CAMERA))
            }
            val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> model.camera.setVideoAudio(granted) }
            // The app asked by itself, so a no is an answer and not a fault.
            val firstMicrophone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) model.camera.setVideoAudio(true) }
            val videoExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) { uri ->
                val token = model.videoExportToken; model.videoExportToken = null
                if (uri != null && token != null) {
                    runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
                    model.camera.exportVideo(token, uri)
                }
            }
            val legacyPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                val token = model.legacyToken; model.legacyToken = null
                if (token != null && legacyStoragePermissions.all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }) model.camera.retrySave(token)
            }
            val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { uri ->
                val token = model.exportToken; model.exportToken = null
                if (uri != null && token != null) {
                    runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
                    model.camera.export(token, uri)
                }
            }
            ObsidianTheme {
                Surface(color = CamColors.Base, contentColor = CamColors.Ink) {
                CameraScreen(model.camera, this,
                    requestPermission = {
                        model.camera.permissionRequested()
                        permission.launch(if (Build.VERSION.SDK_INT < 29) arrayOf(Manifest.permission.CAMERA) + legacyStoragePermissions else arrayOf(Manifest.permission.CAMERA))
                    },
                    settings = { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri())) },
                    review = ::review,
                    share = ::share,
                    shareFeedback = { report ->
                        try {
                            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report), getString(R.string.feedback_share)))
                        } catch (_: android.content.ActivityNotFoundException) {
                            Toast.makeText(this, R.string.no_share_target, Toast.LENGTH_LONG).show()
                        }
                    },
                    save = { token ->
                        if (Build.VERSION.SDK_INT < 29 && legacyStoragePermissions.any { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }) {
                            model.legacyToken = token; legacyPermission.launch(legacyStoragePermissions)
                        } else model.camera.retrySave(token)
                    },
                    export = { photo -> model.exportToken = photo.token; export.launch(photo.displayName) },
                    requestAudioPermission = { microphone.launch(Manifest.permission.RECORD_AUDIO) },
                    firstMicrophone = { firstMicrophone.launch(Manifest.permission.RECORD_AUDIO) },
                    exportVideo = { video -> model.videoExportToken = video.token; videoExport.launch(video.displayName) },
                    shareAll = ::shareAll, library = model.library, libraryOpened = { model.library = false }, arrived = model.arrived, arrivalSeen = { model.arrived = null },
                    turnable = ::mayTurn, visit = arrival(),
                )
                }
            }
        }
    }
    /** On a phone the camera stays where it is and only its icons turn, so the picture never jumps while somebody frames it. Tablets are held either way. */
    @SuppressLint("SourceLockedOrientationActivity") // Only narrow phones, only the camera itself, and every icon follows the hand.
    private fun mayTurn(free: Boolean) { if (resources.configuration.smallestScreenWidthDp < 600) requestedOrientation = if (free) ActivityInfo.SCREEN_ORIENTATION_USER else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
    override fun onStart() { super.onStart(); guard.start(); Processing.seen(this); UpdateCheck.opened(this); Shortcuts.offer(this); RestJob.schedule(this) }
    override fun onStop() { guard.stop(); if (!isChangingConfigurations) Processing.leaving(this); UpdateCheck.closed(); super.onStop() }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); asked(intent) }
    /** What a notification or a shortcut on the launcher's icon wants to see. */
    private fun asked(intent: Intent) {
        if (intent.getBooleanExtra(LIBRARY, false)) model.library = true
        if (intent.getBooleanExtra(NEWS, false)) UpdateCheck.opening = true
        // The button of the phone that opens the camera, and other apps that only want it opened.
        when (intent.action) { MediaStore.INTENT_ACTION_VIDEO_CAMERA -> { model.library = false; model.camera.startWith(CameraMode.VIDEO) }; MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA -> { model.library = false; if (!model.camera.ui.keepSetup) model.camera.startWith(CameraMode.PHOTO) } }
        // Only addresses of other apps' providers: a plain path could name a file of this app itself.
        val shared = when (intent.action) { Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)); Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty(); else -> emptyList() }.filter { it.scheme == "content" && it.authority?.startsWith(packageName) != true }
        if (shared.isNotEmpty()) model.arrive(shared)
        intent.getStringExtra(Shortcuts.MODE)?.let { name -> CameraMode.entries.firstOrNull { it.name == name } }?.let { model.library = false; model.camera.startWith(it, if (intent.getBooleanExtra(Shortcuts.SELFIE, false)) Facing.FRONT else Facing.BACK) }
    }
    /** Only while the camera itself is in front: the gallery and the panels are windows of their own, and there the keys keep their usual meaning. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val up = keyCode == KeyEvent.KEYCODE_VOLUME_UP
        if (up || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) { keyTaken = (event.repeatCount == 0 || keyTaken) && model.camera.volumeKey(up, event.repeatCount > 0); if (keyTaken) return true }
        if (keyCode == KeyEvent.KEYCODE_CAMERA) { if (event.repeatCount == 0) model.camera.press(); return true }
        return super.onKeyDown(keyCode, event)
    }
    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean = if (keyTaken && (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)) { keyTaken = false; true } else super.onKeyUp(keyCode, event)
    private var keyTaken = false
    override fun onResume() {
        super.onResume()
        if (::model.isInitialized) model.camera.permissionChanged(shouldShowRequestPermissionRationale(Manifest.permission.CAMERA))
    }
    private fun share(uri: Uri) {
        try { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(contentResolver.getType(uri) ?: "image/jpeg").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null)) }
        catch (_: Exception) { Toast.makeText(this, R.string.cannot_open_photo, Toast.LENGTH_LONG).show() }
    }
    private fun shareAll(uris: List<Uri>) {
        if (uris.size < 2) { uris.firstOrNull()?.let(::share); return }
        val types = uris.map { contentResolver.getType(it) ?: "image/jpeg" }.distinct(); val type = types.singleOrNull() ?: if (types.all { it.startsWith("image/") }) "image/*" else if (types.all { it.startsWith("video/") }) "video/*" else "*/*"
        val clip = android.content.ClipData.newRawUri(null, uris[0]).apply { uris.drop(1).forEach { addItem(android.content.ClipData.Item(it)) } }
        try { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND_MULTIPLE).setType(type).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).also { it.clipData = clip }, null)) }
        catch (_: Exception) { Toast.makeText(this, R.string.cannot_open_photo, Toast.LENGTH_LONG).show() }
    }
    private fun review(uri: Uri) {
        try { startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, contentResolver.getType(uri) ?: "image/jpeg").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
        catch (_: Exception) { Toast.makeText(this, R.string.cannot_open_photo, Toast.LENGTH_LONG).show() }
    }
    companion object { const val LIBRARY = "library"; const val NEWS = "news" }
}
