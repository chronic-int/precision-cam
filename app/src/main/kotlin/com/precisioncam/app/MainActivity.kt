package com.precisioncam.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.precisioncam.app.camera.ActiveSheet
import com.precisioncam.app.camera.CameraViewModel
import com.precisioncam.app.ui.screens.CameraScreen
import com.precisioncam.app.ui.sheets.ProfileInspectorSheet
import com.precisioncam.app.ui.sheets.ReviewSheet
import com.precisioncam.app.ui.sheets.SettingsSheet
import com.precisioncam.app.ui.theme.PrecisionCamTheme
import com.precisioncam.core.media.MediaKind

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            PrecisionCamTheme {
                val cameraViewModel: CameraViewModel = viewModel()
                val uiState by cameraViewModel.uiState.collectAsStateWithLifecycle()

                var hasAudioPermission by remember {
                    mutableStateOf(isPermissionGranted(Manifest.permission.RECORD_AUDIO))
                }
                var pendingExportToken by remember { mutableStateOf<String?>(null) }

                val cameraPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    val permanentlyDenied = !granted && !ActivityCompat.shouldShowRequestPermissionRationale(
                        this@MainActivity,
                        Manifest.permission.CAMERA,
                    )
                    cameraViewModel.onCameraPermissionResult(granted, permanentlyDenied)
                }

                val audioPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    hasAudioPermission = granted
                    cameraViewModel.onAudioPermissionResult(granted)
                }

                val photoPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia(),
                ) { uri ->
                    if (uri != null) {
                        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, contentResolver.getType(uri) ?: "image/*")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        runCatching { startActivity(viewIntent) }
                    }
                }

                val exportRetainedLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("image/jpeg"),
                ) { targetUri ->
                    val token = pendingExportToken
                    pendingExportToken = null
                    if (token != null && targetUri != null) {
                        cameraViewModel.exportRetainedMedia(token, targetUri)
                    }
                }

                val exportDiagnosticsLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/json"),
                ) { targetUri ->
                    if (targetUri != null) {
                        val reportJson = cameraViewModel.buildDiagnosticJson()
                        runCatching {
                            contentResolver.openOutputStream(targetUri)?.use { out ->
                                out.write(reportJson.toByteArray(Charsets.UTF_8))
                                out.flush()
                            }
                        }
                    }
                }

                // Request camera permission cleanly once on first foreground entry if not yet granted
                var initialPromptIssued by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    if (!initialPromptIssued && !isPermissionGranted(Manifest.permission.CAMERA)) {
                        initialPromptIssued = true
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                }

                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                    hasAudioPermission = isPermissionGranted(Manifest.permission.RECORD_AUDIO)
                    cameraViewModel.onForeground(
                        cameraPermissionGranted = isPermissionGranted(Manifest.permission.CAMERA),
                    )
                }

                LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
                    cameraViewModel.onBackground()
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    CameraScreen(
                        uiState = uiState,
                        viewModel = cameraViewModel,
                        hasAudioPermission = hasAudioPermission,
                        onRequestCameraPermission = {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        },
                        onRequestAudioPermission = {
                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        onOpenAppSettings = {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", packageName, null)
                            }
                            runCatching { startActivity(intent) }
                        },
                    )

                    when (uiState.activeSheet) {
                        ActiveSheet.PROFILE_INSPECTOR -> {
                            ProfileInspectorSheet(
                                uiState = uiState,
                                onSelectProfile = cameraViewModel::selectPhotoProfile,
                                onSelectOutput = cameraViewModel::selectStillOutput,
                                onClose = cameraViewModel::closeSheet,
                            )
                        }
                        ActiveSheet.REVIEW -> {
                            ReviewSheet(
                                uiState = uiState,
                                mediaRepository = cameraViewModel.mediaRepository,
                                onOpenPhotoPicker = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                                    )
                                },
                                onShareUri = { uriString, kind ->
                                    val mime = if (kind == MediaKind.VIDEO) "video/mp4" else "image/jpeg"
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = mime
                                        putExtra(Intent.EXTRA_STREAM, uriString.toUri())
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    runCatching { startActivity(Intent.createChooser(shareIntent, "Share capture")) }
                                },
                                onExportRetainedToken = { token ->
                                    pendingExportToken = token
                                    exportRetainedLauncher.launch("PrecisionCam_${token}.jpg")
                                },
                                onClose = cameraViewModel::closeSheet,
                            )
                        }
                        ActiveSheet.SETTINGS -> {
                            val reportJson = remember(uiState.capabilities, uiState.thermalState, uiState.photoDecision) {
                                cameraViewModel.buildDiagnosticJson()
                            }
                            SettingsSheet(
                                uiState = uiState,
                                diagnosticJson = reportJson,
                                onUpdatePreferences = cameraViewModel::updatePreferences,
                                onExportDiagnosticReport = {
                                    exportDiagnosticsLauncher.launch("precision_cam_diagnostics_v0.2.json")
                                },
                                onClose = cameraViewModel::closeSheet,
                            )
                        }
                        ActiveSheet.NONE -> Unit
                    }
                }
            }
        }
    }

    private fun isPermissionGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
}
