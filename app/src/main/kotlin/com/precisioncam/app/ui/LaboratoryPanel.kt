package com.precisioncam.app.ui

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.precisioncam.app.BuildConfig
import com.precisioncam.app.R
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.core.camera.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Primitive inputs let Compose skip this telemetry when unrelated controls/notices change. */
@Composable internal fun BoundResolutionTelemetry(width: Int, height: Int) {
    val locale = LocalLocale.current.platformLocale
    val value = remember(width, height, locale) { if (width > 0 && height > 0)
        String.format(locale, "Bound JPEG %.2f MP · %d × %d", width.toLong() * height / 1_000_000.0, width, height) else "JPEG negotiating" }
    Text(value, color = CamColors.Secondary, style = CamTelemetry, fontSize = 11.sp,
        modifier = Modifier.background(CamColors.Glass, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 6.dp))
}

@Composable internal fun LaboratoryPanel(model: CameraUiState, enabled: Boolean, showTelemetry: Boolean,
    enable: (Boolean) -> Unit, telemetry: (Boolean) -> Unit, dismiss: () -> Unit) {
    val context = LocalContext.current
    val enableLabel = stringResource(R.string.lab_enable)
    val telemetryLabel = stringResource(R.string.lab_telemetry)
    var freeDisk by remember { mutableLongStateOf(0) }
    var missingCpuLab by remember { mutableStateOf(false) }
    var missingDenoiserLab by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { freeDisk = withContext(Dispatchers.IO) { runCatching { android.os.StatFs(context.filesDir.path).availableBytes }.getOrDefault(0) } }
    val current = model.camera.generation
    val inventory = model.resolutionInventory?.takeIf { it.generation == current }
    val decision = remember(inventory, model.capabilities, current, model.thermal, model.permission, model.camera.video.busy, freeDisk) {
        current?.let { HighResolutionPolicy.assess(HighResolutionPolicy.candidate(inventory, it), it, model.capabilities, null,
            HighResolutionBudget(0, freeDisk, 0, model.thermal, recording = model.camera.video.busy), null, fileCaptureAdapterImplemented = false,
            permission = model.permission == CameraPermission.GRANTED) }
    }
    AlertDialog(onDismissRequest = dismiss, title = { Text(stringResource(R.string.lab_settings)) }, text = {
        Column(Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("${BuildConfig.APPLICATION_ID}\n${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", style = CamTelemetry)
            Text(stringResource(R.string.lab_disclosure), color = CamColors.Amber)
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { enable(!enabled) }.clearAndSetSemantics {
                contentDescription = enableLabel; role = Role.Switch
                toggleableState = if (enabled) ToggleableState.On else ToggleableState.Off
                onClick { enable(!enabled); true }
            }, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(enableLabel, modifier = Modifier.weight(1f))
                Switch(enabled, onCheckedChange = null)
            }
            val burst = remember(context) { Intent().setClassName(context, "com.precisioncam.app.burst.BurstLabActivity").takeIf { it.resolveActivity(context.packageManager) != null } }
            if (enabled && burst != null) Button(onClick = { dismiss(); context.startActivity(burst) }) { Text(stringResource(R.string.burst_open)) }
            if (enabled) {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { telemetry(!showTelemetry) }.clearAndSetSemantics {
                    contentDescription = telemetryLabel; role = Role.Switch
                    toggleableState = if (showTelemetry) ToggleableState.On else ToggleableState.Off
                    onClick { telemetry(!showTelemetry); true }
                }, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(telemetryLabel, modifier = Modifier.weight(1f))
                    Switch(showTelemetry, onCheckedChange = null)
                }
                Text(stringResource(R.string.lab_resolution_truth), color = CamColors.Secondary)
                fun sizes(values: List<PhotoDimensions>?) = values?.joinToString { "${it.width}×${it.height}" } ?: "not reported"
                Text("Normal Camera2 JPEG: ${sizes(inventory?.normal)}\nSlow Camera2 JPEG: ${sizes(inventory?.slowHighResolution)}\nMaximum sensor map (separate Camera2 route): ${sizes(inventory?.maximumSensorMode)}", style = CamTelemetry.copy(fontSize = 11.sp))
                Text("${stringResource(R.string.lab_high_resolution_blocked)}\n${decision?.blockers?.joinToString() ?: "NO_CURRENT_BINDING"}", color = CamColors.Amber)
                Button(onClick = {}, enabled = false) { Text(stringResource(R.string.lab_high_resolution_capture)) }
                Text(stringResource(R.string.lab_file_port_status), color = CamColors.Secondary)
                TextButton(onClick = {
                    try { context.startActivity(Intent().setComponent(ComponentName("com.precisioncam.neurallab", "com.precisioncam.neurallab.MainActivity"))) }
                    catch (_: ActivityNotFoundException) { missingCpuLab = true }
                }) { Text(stringResource(R.string.lab_open_cpu)) }
                TextButton(onClick = {
                    try { context.startActivity(Intent().setComponent(ComponentName("com.precisioncam.denoiselab", "com.precisioncam.denoiselab.MainActivity"))) }
                    catch (_: ActivityNotFoundException) { missingDenoiserLab = true }
                }) { Text(stringResource(R.string.lab_open_denoiser)) }
                if (missingDenoiserLab) Text("The separate trained denoiser laboratory is not installed or is unavailable on this Android version.", color = CamColors.Secondary)
                if (missingCpuLab) Text(stringResource(R.string.lab_cpu_not_installed), color = CamColors.Secondary)
            }
        }
    }, confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.close_panel)) } })
}
