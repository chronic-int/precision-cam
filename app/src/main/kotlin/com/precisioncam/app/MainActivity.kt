package com.precisioncam.app

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.MotionEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelProvider
import com.precisioncam.app.camera.*
import com.precisioncam.core.camera.*
import com.precisioncam.core.device.Facing
import com.precisioncam.core.device.Feature

class CameraViewModel(application: Application) : AndroidViewModel(application) {
    val camera = CameraCoordinator(application)
    var exportToken: String? = null
    var legacyToken: String? = null
    override fun onCleared() { camera.dispose() }
}

class MainActivity : ComponentActivity() {
    private lateinit var model: CameraViewModel
    private val legacyStoragePermissions = arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        model = ViewModelProvider(this)[CameraViewModel::class.java]
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                model.camera.permissionChanged(shouldShowRequestPermissionRationale(Manifest.permission.CAMERA))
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
            MaterialTheme(colorScheme = darkColorScheme(
                background = Base, surface = Elevated, surfaceVariant = Container,
                primary = Sage, onPrimary = Base, onSurface = Ink, onBackground = Ink,
            )) {
                Surface(color = Base, contentColor = Ink) {
                CameraScreen(model.camera, this,
                    requestPermission = {
                        model.camera.permissionRequested()
                        permission.launch(Manifest.permission.CAMERA)
                    },
                    settings = { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri())) },
                    review = ::review,
                    save = { token ->
                        if (Build.VERSION.SDK_INT < 29 && legacyStoragePermissions.any { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }) {
                            model.legacyToken = token; legacyPermission.launch(legacyStoragePermissions)
                        } else model.camera.retrySave(token)
                    },
                    export = { photo -> model.exportToken = photo.token; export.launch(photo.displayName) },
                )
                }
            }
        }
    }
    override fun onResume() {
        super.onResume()
        if (::model.isInitialized) model.camera.permissionChanged(shouldShowRequestPermissionRationale(Manifest.permission.CAMERA))
    }
    private fun review(uri: Uri) {
        try { startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/jpeg").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
        catch (_: Exception) { Toast.makeText(this, R.string.cannot_open_photo, Toast.LENGTH_LONG).show() }
    }
}

private val Base = Color(0xFF0B0D0C)
private val Elevated = Color(0xFF101412)
private val Container = Color(0xFF1A201D)
private val Ink = Color(0xFFF2F5F3)
private val Secondary = Color(0xFFB5C0BA)
private val Sage = Color(0xFFB4D6BE)
private val Amber = Color(0xFFE5A93C)

@Composable
private fun CameraScreen(
    controller: CameraCoordinator, owner: LifecycleOwner,
    requestPermission: () -> Unit, settings: () -> Unit, review: (Uri) -> Unit,
    save: (String) -> Unit, export: (com.precisioncam.app.media.RetainedPhoto) -> Unit,
) {
    val model = controller.ui
    val locale = LocalLocale.current.platformLocale
    var retainedOpen by remember { mutableStateOf(false) }
    val current = model.camera.generation
    val ready = model.camera.preview == PreviewLifecycle.ACTIVE && model.permission == CameraPermission.GRANTED && !model.camera.thermalBlocked
    val interactive = ready && !model.camera.photo.busy && !model.captureInFlight && !model.ioBusy && !model.controlsBusy
    val zoom = current?.let { model.capabilities?.controls?.zoom?.availableFor(it) }
    val ev = current?.let { model.capabilities?.controls?.exposureCompensation?.availableFor(it) }
    val focus = current?.let { model.capabilities?.controls?.focus?.availableFor(it) }
    val flash = current?.let { model.capabilities?.supports(Feature.FLASH, it) } == true
    BoxWithConstraints(Modifier.fillMaxSize().background(Base).safeDrawingPadding()) {
        val landscape = maxWidth > maxHeight
        val deckMaxHeight = maxHeight * 0.55f
        val header: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth().background(Elevated).padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text(stringResource(R.string.app_title), fontWeight = FontWeight.SemiBold, fontSize = 19.sp)
                Text(stringResource(R.string.alpha_notice), color = Secondary, fontSize = 11.sp, letterSpacing = 1.sp)
                Text(stringResource(R.string.natural_jpeg), color = Sage, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
            }
        }
        val deck: @Composable () -> Unit = {
            Column(Modifier.background(Elevated).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(notice(model), color = if (model.retained.isNotEmpty() || model.camera.thermalBlocked) Amber else Secondary,
                    fontSize = 13.sp, modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite })
                if (zoom != null && zoom.maxRatio > zoom.minRatio) {
                    FlowRow(horizontalArrangement = Arrangement.Center) {
                        TextButton(onClick = { controller.setZoom(model.zoom - 0.1f) }, enabled = interactive && model.zoom > zoom.minRatio) { Text(stringResource(R.string.zoom_out)) }
                        Text(String.format(locale, "%.1f×", model.zoom), fontFamily = FontFamily.Monospace, modifier = Modifier.semantics { contentDescription = "${model.zoom} zoom ratio" })
                        TextButton(onClick = { controller.setZoom(model.zoom + 0.1f) }, enabled = interactive && model.zoom < zoom.maxRatio) { Text(stringResource(R.string.zoom_in)) }
                    }
                }
                if (ev != null) FlowRow(horizontalArrangement = Arrangement.Center) {
                    TextButton(onClick = { controller.setExposure(model.ev - 1) }, enabled = interactive && model.ev > ev.minIndex) { Text(stringResource(R.string.exposure_less)) }
                    Text(String.format(locale, "%+.2f EV", ev.evAt(model.ev)), fontFamily = FontFamily.Monospace)
                    TextButton(onClick = { controller.setExposure(model.ev + 1) }, enabled = interactive && model.ev < ev.maxIndex) { Text(stringResource(R.string.exposure_more)) }
                }
                if (focus != null && (focus.supportsTapAf || focus.supportsTapAe)) TextButton(onClick = controller::centerFocus, enabled = interactive) { Text(stringResource(if (focus.supportsTapAf) R.string.focus_center else R.string.meter_center)) }
                if (flash) TextButton(onClick = controller::toggleFlash, enabled = interactive) { Text(stringResource(if (model.flashOn) R.string.flash_on else R.string.flash_off)) }
                if (model.retained.isNotEmpty()) OutlinedButton(onClick = { retainedOpen = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(pluralStringResource(R.plurals.unexported_count, model.retained.size, model.retained.size), color = Amber)
                }
                }
                Text(stringResource(R.string.photo_mode), color = Sage, letterSpacing = 2.sp, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly) {
                    TextButton(onClick = {
                        val uri = model.lastPublished ?: model.retained.firstOrNull { it.decodable }?.let { controller.privateViewUri(it.token) }
                        if (uri != null) review(uri)
                    }, enabled = model.lastPublished != null || model.retained.any { it.decodable }, modifier = Modifier.sizeIn(minWidth = 56.dp, minHeight = 56.dp)) { Text(stringResource(R.string.review_photo)) }
                    if (!landscape) Shutter(interactive, model.camera.photo.busy || model.captureInFlight, controller::takePhoto)
                    TextButton(onClick = controller::switchCamera, enabled = interactive && model.choices.size > 1, modifier = Modifier.sizeIn(minWidth = 56.dp, minHeight = 56.dp)) { Text(stringResource(R.string.switch_camera)) }
                }
                if (landscape) Shutter(interactive, model.camera.photo.busy || model.captureInFlight, controller::takePhoto)
                val choice = model.choices.firstOrNull { it.id == model.selected }
                if (choice != null) Text(stringResource(when (choice.facing) { Facing.FRONT -> R.string.front_camera; Facing.BACK -> R.string.rear_camera; else -> R.string.other_camera }), color = Secondary, fontSize = 12.sp)
            }
        }
        val viewfinder: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AndroidView(factory = { context ->
                    PreviewView(context).apply {
                        setOnTouchListener { target, event ->
                            if (event.action == MotionEvent.ACTION_UP) { controller.focus(event.x, event.y); target.performClick() }
                            true
                        }
                        controller.attach(owner, this)
                    }
                }, modifier = Modifier.fillMaxSize(), update = { preview ->
                    preview.contentDescription = preview.context.getString(if (ready) R.string.live_viewfinder else R.string.unavailable_viewfinder)
                }, onRelease = { controller.detach(it) })
                if (!ready) {
                    Column(Modifier.align(Alignment.Center).padding(24.dp).fillMaxWidth().background(Elevated.copy(alpha = 0.95f), RoundedCornerShape(18.dp)).padding(24.dp).verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(when {
                            model.camera.thermalBlocked -> R.string.cooling_title
                            model.permission != CameraPermission.GRANTED -> R.string.permission_title
                            model.notice == CameraNotice.NO_CAMERA -> R.string.no_camera_title
                            model.camera.preview == PreviewLifecycle.ERROR -> R.string.camera_error_title
                            else -> R.string.starting_title
                        }), style = MaterialTheme.typography.headlineSmall)
                        Text(stringResource(when {
                            model.camera.thermalBlocked -> R.string.cooling_detail
                            model.permission != CameraPermission.GRANTED -> R.string.permission_detail
                            model.notice == CameraNotice.NO_CAMERA -> R.string.no_camera_detail
                            model.camera.preview == PreviewLifecycle.ERROR -> R.string.camera_error_detail
                            else -> R.string.starting_detail
                        }), color = Secondary)
                        when {
                            model.permission == CameraPermission.SETTINGS_REQUIRED -> Button(onClick = settings) { Text(stringResource(R.string.open_settings)) }
                            model.permission == CameraPermission.DENIED -> Button(onClick = requestPermission) { Text(stringResource(R.string.grant_camera)) }
                            model.camera.preview == PreviewLifecycle.ERROR && !model.camera.thermalBlocked -> Button(onClick = controller::retry) { Text(stringResource(R.string.retry_camera)) }
                            !model.camera.thermalBlocked -> CircularProgressIndicator(color = Sage, modifier = Modifier.size(32.dp))
                        }
                    }
                }
            }
        }
        if (landscape) Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f)) { header(); Box(Modifier.weight(1f)) { viewfinder() } }
            Box(Modifier.width(210.dp).fillMaxHeight()) { deck() }
        } else Column(Modifier.fillMaxSize()) {
            header(); Box(Modifier.weight(1f)) { viewfinder() }
            Box(Modifier.fillMaxWidth().heightIn(max = deckMaxHeight)) { deck() }
        }
    }
    if (retainedOpen) AlertDialog(onDismissRequest = { retainedOpen = false },
        title = { Text(stringResource(R.string.retained_title)) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.retained_warning), color = Amber)
                model.retained.forEach { item ->
                    Column(Modifier.fillMaxWidth().border(1.dp, Secondary.copy(alpha = 0.2f), RoundedCornerShape(8.dp)).padding(8.dp)) {
                        Text(item.displayName, fontSize = 12.sp)
                        if (!item.decodable) Text(stringResource(R.string.interrupted_item), color = Amber)
                        TextButton(onClick = { review(controller.privateViewUri(item.token)) }, enabled = item.decodable) { Text(stringResource(R.string.review_photo)) }
                        TextButton(onClick = { if (item.decodable) save(item.token) else controller.retrySave(item.token) }, enabled = !model.ioBusy && !model.captureInFlight) { Text(stringResource(if (item.decodable) R.string.retry_gallery else R.string.retry_recovery)) }
                        TextButton(onClick = { export(item); retainedOpen = false }, enabled = item.decodable && !model.ioBusy && !model.captureInFlight) { Text(stringResource(R.string.export_photo)) }
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = { retainedOpen = false }) { Text(stringResource(R.string.close_panel)) } })
}

@Composable private fun Shutter(enabled: Boolean, busy: Boolean, capture: () -> Unit) {
    val description = stringResource(if (busy) R.string.capture_busy else R.string.take_photo)
    Box(Modifier.size(80.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = capture)
        .semantics { contentDescription = description; if (!enabled) disabled() }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(3.dp)) {
            drawCircle(if (enabled) Ink else Secondary.copy(alpha = 0.45f), style = Stroke(3.dp.toPx()))
            drawCircle(if (enabled) Ink else Container, radius = size.minDimension / 2 - 8.dp.toPx())
        }
        if (busy) CircularProgressIndicator(Modifier.size(46.dp), color = Sage, strokeWidth = 2.dp)
    }
}

@Composable private fun notice(model: CameraUiState): String = stringResource(when {
    model.camera.photo.exposure == ExposureState.EXPOSING -> R.string.capturing_status
    model.camera.photo.saving == MediaSavingState.WRITING || model.ioBusy -> R.string.saving_status
    model.camera.thermalBlocked -> R.string.cooling_title
    else -> when (model.notice) {
        CameraNotice.STARTING -> R.string.starting_title
        CameraNotice.READY -> R.string.ready_status
        CameraNotice.SAVED -> R.string.saved_status
        CameraNotice.RETAINED -> R.string.retained_status
        CameraNotice.STORAGE_FULL -> R.string.storage_full_status
        CameraNotice.SAVE_FAILED -> R.string.save_failed_status
        CameraNotice.EXPORTED -> R.string.exported_status
        CameraNotice.PERMISSION -> R.string.permission_title
        CameraNotice.NO_CAMERA -> R.string.no_camera_title
        CameraNotice.CAMERA_FAILED -> R.string.camera_error_title
        CameraNotice.COOLING -> R.string.cooling_title
        CameraNotice.CONTROL_FAILED -> R.string.control_failed_status
        CameraNotice.FOCUSED -> R.string.focused_status
        CameraNotice.FOCUS_NOT_LOCKED -> R.string.focus_not_locked_status
        CameraNotice.METERED -> R.string.metered_status
    }
})
