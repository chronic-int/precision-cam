package com.precisioncam.app.ui

import android.os.Build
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
import androidx.compose.ui.res.stringResource
import com.precisioncam.app.R
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.app.media.RetainedVideo
import com.precisioncam.core.camera.*
import com.precisioncam.core.video.*
import java.util.Locale

@Composable internal fun VideoCaptureDeck(model: CameraUiState, controller: CameraCoordinator, owner: androidx.lifecycle.LifecycleOwner, landscape: Boolean,
    ready: Boolean, review: () -> Unit, recovery: () -> Unit) {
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
            CamIconButton(stringResource(if (phase == RecordingState.PAUSED) R.string.video_resume else R.string.video_pause),
                if (phase == RecordingState.PAUSED) CameraGlyph.PLAY else CameraGlyph.PAUSE,
                enabled = !model.recording.controlPending) { if (phase == RecordingState.PAUSED) controller.resumeVideo() else controller.pauseVideo() }
        } else CamIconButton(stringResource(R.string.video_switch), CameraGlyph.SWITCH, Modifier.size(52.dp).background(CamColors.Elevated, CircleShape), enabled = start && model.choices.size > 1) { controller.switchCamera() }
    }
    // While recording there is nothing to look at yet, so the gallery gives its place to the photo in between.
    val gallery: @Composable () -> Unit = { if (recording && Build.VERSION.SDK_INT >= 29) MomentButton(model.recording.stills, phase == RecordingState.RECORDING && !model.recording.controlPending) { controller.stillWhileFilming() } else if (!recording) VideoGallery(model, owner, review, recovery) else Spacer(Modifier.size(56.dp)) }
    if (landscape) Column(Modifier.width(104.dp).fillMaxHeight().padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) { secondary(); button(); gallery() }
    else Row(Modifier.fillMaxWidth().height(96.dp).padding(horizontal = 28.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) { gallery(); button(); secondary() }
}

/** Primitive state and a fresh action node across start/stop; pointer and TalkBack use the same live action. */
@Composable private fun VideoShutter(stop: Boolean, start: Boolean, audio: Boolean, preparing: Boolean, finalizing: Boolean, working: Boolean,
    record: () -> Unit, finish: () -> Unit) {
    val action by rememberUpdatedState(if (stop) finish else record)
    val label = stringResource(when { preparing -> R.string.video_shutter_cancel; stop -> R.string.video_shutter_stop; finalizing -> R.string.video_shutter_finalizing; working -> R.string.video_shutter_busy; audio -> R.string.video_shutter_audio; else -> R.string.video_shutter_silent })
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
        phase == RecordingState.STARTING -> stringResource(R.string.video_status_preparing)
        phase == RecordingState.FINALIZING -> stringResource(R.string.video_status_finalizing)
        phase == RecordingState.RECORDING -> "REC $elapsed · ${if (video.audioRequested) "Audio requested" else "Silent"}${if (video.error != null) " · Control issue: ${video.error}" else ""}"
        phase == RecordingState.PAUSED -> "PAUSED $elapsed${if (video.error != null) " · Control issue: ${video.error}" else ""}"
        video.storageBusy -> stringResource(R.string.video_status_storage)
        video.blockers.isNotEmpty() -> stringResource(R.string.video_status_blocked, video.blockers.joinToString())
        video.error != null -> stringResource(if (video.retained.isNotEmpty()) R.string.video_status_error_kept else R.string.video_status_error, video.error)
        phase == RecordingState.FINALIZED -> stringResource(R.string.video_status_saved, elapsed)
        video.mediaNotice == com.precisioncam.app.camera.VideoMediaNotice.PUBLISHED -> stringResource(R.string.video_status_gallery)
        video.mediaNotice == com.precisioncam.app.camera.VideoMediaNotice.EXPORTED -> stringResource(R.string.video_status_exported)
        else -> "Video · ${video.selectedQuality ?: "Negotiating"} · ${if (video.audioRequested) "Audio requested" else "Silent"}"
    }
    Text(message, color = if (phase == RecordingState.RECORDING) CamColors.Alert else CamColors.Ink, fontSize = 12.sp,
        modifier = modifier.padding(horizontal = 12.dp, vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }
            )
}

@Composable internal fun RetainedVideoPanel(model: CameraUiState, controller: CameraCoordinator,
    review: (android.net.Uri) -> Unit, export: (RetainedVideo) -> Unit, dismiss: () -> Unit) {
    val interrupted = stringResource(R.string.video_recovery_interrupted); val broken = stringResource(R.string.video_recovery_broken)
    AlertDialog(onDismissRequest = dismiss, title = { Text(stringResource(R.string.video_recovery)) }, text = {
        Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.video_recovery_note))
            model.recording.retained.forEach { item ->
                Text("${item.displayName}\n${item.error ?: interrupted}${if (!item.decodable) " · $broken" else ""}", fontSize = 12.sp)
                TextButton(onClick = { review(controller.privateVideoUri(item.token)) }, enabled = item.decodable) { Text(stringResource(R.string.video_review)) }
                TextButton(onClick = { controller.retryVideo(item.token) }, enabled = item.decodable && item.error != RecordingError.AUDIO_CAPTURE_FAILED && !model.recording.storageBusy) { Text(stringResource(R.string.video_recovery_retry)) }
                TextButton(onClick = { export(item); dismiss() }, enabled = item.decodable && !model.recording.storageBusy) { Text(stringResource(R.string.video_recovery_export)) }
            }
        }
    }, confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.close_panel)) } })
}
