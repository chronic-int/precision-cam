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
import androidx.compose.runtime.Composable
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

@Composable internal fun ModeNavigation(model: CameraUiState, select: (CameraMode) -> Unit, library: () -> Unit) {
    val enabled = !model.camera.photo.busy && !model.camera.video.busy && !model.captureInFlight && !model.ioBusy && !model.recording.storageBusy &&
        model.camera.foreground && model.camera.permissionGranted && !model.camera.thermalBlocked
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        for (mode in listOf(CameraMode.PHOTO, CameraMode.VIDEO)) TextButton(onClick = { select(mode) }, enabled = enabled,
            modifier = Modifier.heightIn(min = 48.dp).semantics { selected = model.camera.mode == mode }) {
            Text(if (mode == CameraMode.PHOTO) "Photo" else "Video", color = if (model.camera.mode == mode) CamColors.Gold else CamColors.Secondary)
        }
        TextButton(onClick = library, modifier = Modifier.heightIn(min = 48.dp)) { Text("Modes") }
    }
}

@Composable internal fun ModeLibrary(dismiss: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text("Camera modes") }, text = {
        Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Photo and Video are implemented. Availability still depends on the selected camera and a successful session. Other modes cannot capture in this build.")
            ModeCatalog.modes.forEach { mode -> Text("${mode.identity.name.replace('_', ' ')} · ${if (mode.implementation == ModeImplementation.IMPLEMENTED) "Available route; session required" else "Planned — not active"}") }
        }
    }, confirmButton = { TextButton(onClick = dismiss) { Text("Close") } })
}

@Composable internal fun VideoCaptureDeck(model: CameraUiState, controller: CameraCoordinator, landscape: Boolean,
    ready: Boolean, review: () -> Unit) {
    val phase = model.camera.video.phase
    val recording = phase in setOf(RecordingState.RECORDING, RecordingState.PAUSED)
    val start = ready && !model.controlsBusy && !model.camera.video.busy && !model.recording.storageBusy
    val stop = phase in setOf(RecordingState.STARTING, RecordingState.RECORDING, RecordingState.PAUSED)
    val button: @Composable () -> Unit = {
        val label = if (stop) "Stop recording" else if (model.recording.audioRequested) "Record video with audio" else "Record silent video"
        Box(Modifier.size(76.dp).border(3.dp, CamColors.Ink, CircleShape)
            .clickable(enabled = start || stop, role = Role.Button, onClick = { if (stop) controller.stopVideo() else controller.startVideo() })
            .semantics { contentDescription = label; if (!start && !stop) disabled() }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(if (stop) 28.dp else 58.dp).background(if (start || stop) CamColors.Alert else CamColors.Secondary,
                if (stop) RoundedCornerShape(6.dp) else CircleShape))
            if (phase == RecordingState.FINALIZING || model.recording.storageBusy) CircularProgressIndicator(Modifier.size(50.dp), color = CamColors.Ink)
        }
    }
    val secondary: @Composable () -> Unit = {
        if (recording) TextButton(onClick = { if (phase == RecordingState.PAUSED) controller.resumeVideo() else controller.pauseVideo() },
            enabled = !model.recording.controlPending, modifier = Modifier.sizeIn(minWidth = 56.dp, minHeight = 48.dp)) {
            Text(if (phase == RecordingState.PAUSED) "Resume" else "Pause")
        } else CamIconButton("Switch", CameraGlyph.SWITCH, enabled = start && model.choices.size > 1) { controller.switchCamera() }
    }
    val gallery: @Composable () -> Unit = {
        CamIconButton("Review video", CameraGlyph.GALLERY, enabled = !model.camera.video.busy && !model.recording.storageBusy &&
            (model.recording.lastPublished != null || model.recording.retained.isNotEmpty()), action = review)
    }
    if (landscape) Column(Modifier.width(104.dp).fillMaxHeight().background(CamColors.Base).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) { Text("VIDEO", color = CamColors.Alert); secondary(); button(); gallery() }
    else Row(Modifier.fillMaxWidth().height(112.dp).padding(horizontal = 30.dp).background(CamColors.Base),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) { gallery(); button(); secondary() }
}

@Composable internal fun VideoStatus(model: CameraUiState, modifier: Modifier = Modifier) {
    val video = model.recording; val phase = model.camera.video.phase
    val seconds = video.elapsedNanos / 1_000_000_000
    val elapsed = String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
    val message = when {
        video.blockers.isNotEmpty() -> "Recording blocked: ${video.blockers.joinToString()}"
        video.error != null -> "Recording: ${video.error}. ${if (video.retained.isNotEmpty()) "Private output retained; review before retrying." else "No saved recording confirmed."}"
        phase == RecordingState.STARTING -> "Preparing video — not recording yet"
        phase == RecordingState.FINALIZING -> "Finalizing video — not yet saved"
        video.storageBusy -> "Checking video storage"
        phase == RecordingState.RECORDING -> "REC $elapsed · ${if (video.audioRequested) "Audio requested" else "Silent"}"
        phase == RecordingState.PAUSED -> "PAUSED $elapsed"
        phase == RecordingState.FINALIZED -> "Video saved · $elapsed"
        video.mediaNotice == com.precisioncam.app.camera.VideoMediaNotice.PUBLISHED -> "Video saved to gallery"
        video.mediaNotice == com.precisioncam.app.camera.VideoMediaNotice.EXPORTED -> "Video exported to the chosen destination"
        else -> "Video · ${video.selectedQuality ?: "Negotiating"} · ${if (video.audioRequested) "Audio requested" else "Silent"}"
    }
    Text(message, color = if (phase == RecordingState.RECORDING) CamColors.Alert else CamColors.Ink, fontSize = 12.sp,
        modifier = modifier.background(CamColors.Glass, RoundedCornerShape(14.dp)).padding(12.dp)
            )
}

@Composable internal fun VideoSettings(model: CameraUiState, controller: CameraCoordinator, requestAudio: () -> Unit, dismiss: () -> Unit) {
    val enabled = !model.camera.video.busy && !model.recording.storageBusy
    AlertDialog(onDismissRequest = dismiss, title = { Text("Video settings") }, text = {
        Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("SDR · device-advertised qualities. Changing quality reopens preview. No frame rate or stabilization guarantee.")
            model.recording.qualities.forEach { quality -> TextButton(onClick = { controller.selectVideoQuality(quality); dismiss() }, enabled = enabled) { Text("$quality${if (quality == model.recording.selectedQuality) " · Selected" else ""}") } }
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Microphone", Modifier.weight(1f))
                Switch(model.recording.audioRequested, { value -> if (value) requestAudio() else controller.setVideoAudio(false) }, enabled = enabled,
                    modifier = Modifier.semantics { contentDescription = "Record audio" })
            }
            Text("Audio is off by default. Enabling asks for microphone permission and does not start recording. Unknown/moderate thermal information limits clips to60s/64MiB; severe/critical blocks start. These are conservative experimental limits, not thermal qualification.")
            Text("API23–28 recordings stay private; use Export. Preview and recorded framing/orientation require device validation.")
        }
    }, confirmButton = { TextButton(onClick = dismiss) { Text("Close") } })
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
