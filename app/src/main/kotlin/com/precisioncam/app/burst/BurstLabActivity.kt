package com.precisioncam.app.burst

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.precisioncam.app.BuildConfig
import com.precisioncam.app.R
import com.precisioncam.app.ui.CamColors
import com.precisioncam.app.ui.CamTelemetry
import com.precisioncam.app.ui.ObsidianTheme
import com.precisioncam.core.processing.PhotoProfile

/** Declared only in the lab manifest. The normal application never contains a route to it. */
@SuppressLint("Registered")
class BurstLabActivity : ComponentActivity() {
    lateinit var camera: BurstCamera; private set
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!BuildConfig.EXPERIMENTAL_BUILD || checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) { finish(); return }
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        val view = PreviewView(this).apply { scaleType = PreviewView.ScaleType.FIT_CENTER; implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
        camera = BurstCamera(this, this, view)
        setContent { ObsidianTheme { Surface(Modifier.fillMaxSize(), color = CamColors.Base, contentColor = CamColors.Ink) { BurstScreen(camera, view, ::finish) } } }
    }
    override fun onResume() { super.onResume(); if (::camera.isInitialized) camera.resume() }
    override fun onPause() { if (::camera.isInitialized) camera.pause(); super.onPause() }
    override fun onDestroy() { if (::camera.isInitialized) camera.close(); super.onDestroy() }
}

@Composable private fun BurstScreen(camera: BurstCamera, view: PreviewView, close: () -> Unit) {
    val ui = camera.ui; val locale = LocalLocale.current.platformLocale; val result = ui.result
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.burst_title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = close) { Text(stringResource(R.string.close_panel)) }
        }
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            if (ui.phase == BurstPhase.DONE && result != null) Comparison(result)
            else AndroidView({ view }, Modifier.fillMaxSize())
            if (ui.phase == BurstPhase.PROCESSING || ui.phase == BurstPhase.PREPARING) CircularProgressIndicator()
        }
        Column(Modifier.fillMaxWidth().heightIn(max = 260.dp).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val plan = ui.plan
            Text(when (ui.phase) {
                BurstPhase.PREPARING -> stringResource(R.string.burst_preparing)
                BurstPhase.CAPTURING -> stringResource(R.string.burst_capturing, ui.captured, plan?.frames ?: 0)
                BurstPhase.PROCESSING -> pluralStringResource(R.plurals.burst_processing, plan?.threads ?: 1, plan?.threads ?: 1)
                BurstPhase.FAILED -> stringResource(R.string.burst_failed)
                BurstPhase.DONE -> stringResource(if (result?.report == null) R.string.burst_kept_original else R.string.burst_done)
                BurstPhase.READY -> if (plan == null) stringResource(R.string.burst_unavailable) else stringResource(R.string.burst_plan, plan.frames, String.format(locale, "%.1f", plan.size.pixels / 1e6), plan.threads, ui.cores)
            }, style = MaterialTheme.typography.bodyMedium)
            if (ui.phase == BurstPhase.DONE) {
                result?.report?.let { Text(stringResource(R.string.burst_report, String.format(locale, "%.1f", it.effectiveFrames), it.frames, String.format(locale, "%.1f", it.measuredNoise),
                    String.format(locale, "%.1f", it.millis / 1000.0)), style = CamTelemetry, color = CamColors.Secondary) }
                if ((result?.retained ?: 0) > 0) Text(stringResource(R.string.burst_retained), color = CamColors.Amber)
            }
            if (ui.phase == BurstPhase.DONE || ui.phase == BurstPhase.FAILED) Button(onClick = camera::continueShooting) { Text(stringResource(R.string.burst_again)) }
            else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((profile, label) in listOf(PhotoProfile.PRECISION_ADAPTIVE to R.string.burst_adaptive, PhotoProfile.MAXIMUM_QUALITY to R.string.burst_maximum))
                        FilterChip(ui.profile == profile, { camera.select(profile) }, enabled = ui.phase == BurstPhase.READY, label = { Text(stringResource(label)) })
                }
                Button(onClick = { camera.capture() }, enabled = ui.phase == BurstPhase.READY && plan != null, modifier = Modifier.heightIn(min = 56.dp)) { Text(stringResource(R.string.burst_shoot)) }
            }
            Text(stringResource(R.string.burst_note), style = MaterialTheme.typography.bodySmall, color = CamColors.Secondary)
        }
    }
}

/** Left of the divider is one ordinary frame of the burst, right of it the fused picture; same pixels, same scale. */
@Composable private fun Comparison(result: BurstResult) {
    var split by remember(result) { mutableFloatStateOf(0.5f) }
    val before = remember(result) { result.before.asImageBitmap() }; val after = remember(result) { (result.after ?: result.before).asImageBitmap() }
    val description = stringResource(R.string.burst_compare)
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(stringResource(R.string.burst_before), style = CamTelemetry); Text(stringResource(R.string.burst_after), style = CamTelemetry, color = CamColors.Sage) }
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
            val scale = minOf(size.width / before.width, size.height / before.height)
            val target = IntSize((before.width * scale).toInt(), (before.height * scale).toInt())
            val left = (size.width - target.width) / 2; val top = (size.height - target.height) / 2; val x = left + target.width * split
            val offset = androidx.compose.ui.unit.IntOffset(left.toInt(), top.toInt())
            drawImage(after, dstOffset = offset, dstSize = target)
            clipRect(right = x) { drawImage(before, dstOffset = offset, dstSize = target) }
            drawLine(CamColors.Gold, Offset(x, top), Offset(x, top + target.height), 2.dp.toPx())
        }
        Slider(split, { split = it }, Modifier.fillMaxWidth().semantics { contentDescription = description })
    }
}
