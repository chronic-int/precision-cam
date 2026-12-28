package com.precisioncam.app

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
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
    override fun onCleared() { camera.dispose() }
}

class MainActivity : ComponentActivity() {
    private lateinit var model: CameraViewModel
    internal val guard by lazy { WindowGuard(this) }
    private val legacyStoragePermissions = arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        model = ViewModelProvider(this)[CameraViewModel::class.java]; if (savedInstanceState == null && intent.getBooleanExtra(LIBRARY, false)) model.library = true
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                model.camera.permissionChanged(shouldShowRequestPermissionRationale(Manifest.permission.CAMERA))
            }
            val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> model.camera.setVideoAudio(granted) }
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
                        permission.launch(Manifest.permission.CAMERA)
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
                    exportVideo = { video -> model.videoExportToken = video.token; videoExport.launch(video.displayName) },
                    shareAll = ::shareAll, library = model.library, libraryOpened = { model.library = false },
                )
                }
            }
        }
    }
    override fun onStart() { super.onStart(); guard.start(); Processing.seen(this); UpdateCheck.opened(this) }
    override fun onStop() { guard.stop(); if (!isChangingConfigurations) Processing.leaving(this); UpdateCheck.closed(); super.onStop() }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); if (intent.getBooleanExtra(LIBRARY, false)) model.library = true }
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
    companion object { const val LIBRARY = "library" }
}
