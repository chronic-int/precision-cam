package com.precisioncam.app.ui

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.precisioncam.app.camera.CameraCoordinator
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.app.media.RetainedVideo
import com.precisioncam.core.camera.*
import com.precisioncam.core.video.*
import java.util.Locale

@Composable internal fun VideoCaptureDeck(model: CameraUiState, controller: CameraCoordinator, landscape: Boolean,
    ready: Boolean, review: () -> Unit) {
    val phase = model.camera.video.phase
    if (phase == RecordingState.FINALIZED && model.recording.timings?.savedCompositionNanos == null) {
        model.recording.timings?.requestNanos?.let { request -> SideEffect { controller.videoSavedComposition(request) } }
    }
    val recording = phase in setOf(RecordingState.RECORDING, RecordingState.PAUSED)
    val start = ready && !model.controlsBusy && !model.camera.video.busy && !model.recording.storageBusy
    val stop = phase in setOf(RecordingState.STARTING, RecordingState.RECORDING, RecordingState.PAUSED)
    val button: @Composable () -> Unit = { VideoShutter(stop, start, model.recording.audioRequested, phase == RecordingState.STARTING, phase == RecordingState.FINALIZING,
        phase == RecordingState.FINALIZING || model.recording.storageBusy, controller::startVideo, controller::stopVideo) }
    val secondary: @Composable () -> Unit = {
        if (recording) key(phase) {
            CamIconButton(if (phase == RecordingState.PAUSED) "Resume" else "Pause",
                if (phase == RecordingState.PAUSED) CameraGlyph.PLAY else CameraGlyph.PAUSE,
                enabled = !model.recording.controlPending) { if (phase == RecordingState.PAUSED) controller.resumeVideo() else controller.pauseVideo() }
        } else CamIconButton("Switch", CameraGlyph.SWITCH, enabled = start && model.choices.size > 1) { controller.switchCamera() }
    }
    val gallery: @Composable () -> Unit = {
        CamIconButton("Review video", CameraGlyph.GALLERY, enabled = !model.camera.video.busy && !model.recording.storageBusy &&
            (model.recording.lastPublished != null || model.recording.retained.isNotEmpty()), action = review)
    }
    if (landscape) Column(Modifier.width(104.dp).fillMaxHeight().background(CamColors.Base).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) { secondary(); button(); gallery() }
    else Row(Modifier.fillMaxWidth().height(112.dp).padding(horizontal = 16.dp).background(CamColors.Base),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) { gallery(); button(); secondary() }
}

/** Primitive state and a fresh action node across start/stop; pointer and TalkBack use the same live action. */
@Composable private fun VideoShutter(stop: Boolean, start: Boolean, audio: Boolean, preparing: Boolean, finalizing: Boolean, working: Boolean,
    record: () -> Unit, finish: () -> Unit) {
    val action by rememberUpdatedState(if (stop) finish else record)
    val label = when { preparing -> "Cancel video preparation"; stop -> "Stop recording"; finalizing -> "Finalizing video"; working -> "Video storage busy"; audio -> "Record video with audio"; else -> "Record silent video" }
    key(stop, preparing, finalizing) {
        Box(Modifier.size(CamMetrics.Shutter).border(3.dp, if (stop && !preparing) CamColors.RecordingRed else CamColors.Ink, CircleShape)
            .clickable(enabled = start || stop, role = Role.Button, onClick = { action() })
            .clearAndSetSemantics {
                contentDescription = label; role = Role.Button
                if (!start && !stop) disabled()
                onClick { if (start || stop) { action(); true } else false }
            }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(if (stop) 32.dp else 58.dp).background(if (start || stop) CamColors.RecordingRed else CamColors.Secondary,
                if (stop) RoundedCornerShape(6.dp) else CircleShape))
            if (working) CircularProgressIndicator(Modifier.size(50.dp), color = CamColors.Ink)
        }
    }
}

@Composable internal fun VideoStatus(model: CameraUiState, modifier: Modifier = Modifier) {
    val video = model.recording; val phase = model.camera.video.phase
    val seconds = video.elapsedNanos / 1_000_000_000
    val elapsed = String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
    val message = when {
        phase == RecordingState.STARTING -> "Preparing video — not recording yet"
        phase == RecordingState.FINALIZING -> "Finalizing video — not yet saved"
        phase == RecordingState.RECORDING -> "REC $elapsed · ${if (video.audioRequested) "Audio requested" else "Silent"}${if (video.error != null) " · Control issue: ${video.error}" else ""}"
        phase == RecordingState.PAUSED -> "PAUSED $elapsed${if (video.error != null) " · Control issue: ${video.error}" else ""}"
        video.storageBusy -> "Checking video storage"
        video.blockers.isNotEmpty() -> "Recording blocked: ${video.blockers.joinToString()}"
        video.error != null -> "Recording: ${video.error}. ${if (video.retained.isNotEmpty()) "Private output retained; review before retrying." else "No saved recording confirmed."}"
        phase == RecordingState.FINALIZED -> "Video saved · $elapsed"
        video.mediaNotice == com.precisioncam.app.camera.VideoMediaNotice.PUBLISHED -> "Video saved to gallery"
        video.mediaNotice == com.precisioncam.app.camera.VideoMediaNotice.EXPORTED -> "Video exported to the chosen destination"
        else -> "Video · ${video.selectedQuality ?: "Negotiating"} · ${if (video.audioRequested) "Audio requested" else "Silent"}"
    }
    Text(message, color = if (phase == RecordingState.RECORDING) CamColors.Alert else CamColors.Ink, fontSize = 12.sp,
        modifier = modifier.padding(horizontal = 12.dp, vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }
            )
}

@Composable internal fun RetainedVideoPanel(model: CameraUiState, controller: CameraCoordinator,
    review: (android.net.Uri) -> Unit, export: (RetainedVideo) -> Unit, dismiss: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text("Private video recovery") }, text = {
        Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Private files can be lost on uninstall. Interrupted MP4 files may be unplayable; originals are preserved. No recording is published just because recording stopped.")
            model.recording.retained.forEach { item ->
                Text("${item.displayName}\n${item.error ?: "Interrupted recording"}${if (!item.decodable) " · Not playable" else ""}", fontSize = 12.sp)
                TextButton(onClick = { review(controller.privateVideoUri(item.token)) }, enabled = item.decodable) { Text("Review retained video") }
                TextButton(onClick = { controller.retryVideo(item.token) }, enabled = item.decodable && item.error != RecordingError.AUDIO_CAPTURE_FAILED && !model.recording.storageBusy && android.os.Build.VERSION.SDK_INT >= 29) { Text("Retry video publication") }
                TextButton(onClick = { export(item); dismiss() }, enabled = item.decodable && !model.recording.storageBusy) { Text("Export video") }
            }
        }
    }, confirmButton = { TextButton(onClick = dismiss) { Text("Close") } })
}
