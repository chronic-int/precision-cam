package com.precisioncam.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.precisioncam.app.R
import com.precisioncam.app.camera.CameraCoordinator
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.core.camera.ZoomRange
import com.precisioncam.core.device.ZoomCapability

/** Thumb represents intent; the numeric feedback remains the repeating-request-confirmed ratio. */
@Composable internal fun FluidZoomControl(model: CameraUiState, bounds: ZoomCapability, enabled: Boolean, controller: CameraCoordinator) {
    val range = remember(bounds) { ZoomRange(bounds.minRatio, bounds.maxRatio) }
    val control = model.zoomControl
    var drag by remember(model.camera.generation) { mutableStateOf<Float?>(null) }
    val label = stringResource(R.string.zoom_control)
    val locale = LocalLocale.current.platformLocale
    val confirmed = stringResource(R.string.zoom_confirmed, String.format(locale, "%.1f", model.zoom * model.lensScale))
    val pending = if (control?.pending == true) stringResource(R.string.zoom_requested,
        String.format(locale, "%.1f", control.requestedRatio * model.lensScale)) else null
    val failure = stringResource(R.string.zoom_request_failed)
    val decrease = stringResource(R.string.zoom_decrease)
    val increase = stringResource(R.string.zoom_increase)
    Column(Modifier.fillMaxWidth().heightIn(max = 176.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Text(stringResource(R.string.zoom_truth), style = MaterialTheme.typography.bodySmall)
        Text(if (control?.failure != null) failure else pending ?: confirmed,
            color = if (control?.failure != null) CamColors.Amber else CamColors.Secondary,
            style = MaterialTheme.typography.bodySmall)
        Canvas(Modifier.fillMaxWidth().height(10.dp)) {
            repeat(21) { i ->
                val x = size.width * i / 20
                drawLine(CamColors.Secondary, Offset(x, size.height), Offset(x, if (i % 5 == 0) 0f else size.height / 2), 1.dp.toPx())
            }
        }
        Slider(value = drag ?: range.linear(control?.requestedRatio ?: model.zoom.toDouble()).toFloat(),
            onValueChange = { drag = it; controller.setLinearZoom(it) }, onValueChangeFinished = { drag = null },
            enabled = enabled, valueRange = 0f..1f,
            modifier = Modifier.heightIn(min = 48.dp).clearAndSetSemantics {
                contentDescription = label; stateDescription = confirmed + (pending?.let { "; $it" } ?: "")
                progressBarRangeInfo = ProgressBarRangeInfo(range.linear(control?.requestedRatio ?: model.zoom.toDouble()).toFloat(), 0f..1f)
                setProgress { if (enabled) controller.setLinearZoom(it.coerceIn(0f, 1f), true); enabled }
            })
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { controller.stepZoom(-0.1f) }, enabled = enabled,
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).semantics { contentDescription = decrease; stateDescription = confirmed }) { Text("−") }
            Text(confirmed, style = CamTelemetry, modifier = Modifier.weight(1f), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            TextButton(onClick = { controller.stepZoom(0.1f) }, enabled = enabled,
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).semantics { contentDescription = increase; stateDescription = confirmed }) { Text("+") }
        }
    }
}
