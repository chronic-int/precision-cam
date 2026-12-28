package com.precisioncam.app.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.precisioncam.app.R
import com.precisioncam.app.camera.CameraCoordinator
import com.precisioncam.app.camera.CameraNotice
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.app.media.RetainedPhoto
import com.precisioncam.core.camera.*

@Composable fun CameraRecovery(model: CameraUiState, permission: () -> Unit, settings: () -> Unit, retry: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 360.dp).background(CamColors.Elevated.copy(alpha = 0.97f), RoundedCornerShape(20.dp)).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(when {
                model.camera.thermalBlocked -> R.string.cooling_title
                model.permission != CameraPermission.GRANTED -> R.string.permission_title
                model.notice == CameraNotice.NO_CAMERA -> R.string.no_camera_title
                model.reopening -> R.string.reopening_title
                model.camera.preview == PreviewLifecycle.ERROR -> R.string.camera_error_title
                else -> R.string.starting_title
            }), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(when {
                model.camera.thermalBlocked -> R.string.cooling_detail
                model.permission != CameraPermission.GRANTED -> R.string.permission_detail
                model.notice == CameraNotice.NO_CAMERA -> R.string.no_camera_detail
                model.reopening -> R.string.reopening_detail
                model.camera.preview == PreviewLifecycle.ERROR -> R.string.camera_error_detail
                else -> R.string.starting_detail
            }), color = CamColors.Secondary)
            when {
                model.permission == CameraPermission.SETTINGS_REQUIRED -> Button(onClick = settings) { Text(stringResource(R.string.open_settings)) }
                model.permission == CameraPermission.DENIED -> Button(onClick = permission) { Text(stringResource(R.string.grant_camera)) }
                model.camera.preview == PreviewLifecycle.ERROR && !model.reopening && !model.camera.thermalBlocked -> Button(onClick = retry) { Text(stringResource(R.string.retry_camera)) }
                !model.camera.thermalBlocked -> CircularProgressIndicator(Modifier.size(28.dp), color = CamColors.Sage)
            }
        }
    }
}

@Composable fun RetainedMediaPanel(controller: CameraCoordinator, model: CameraUiState, review: (Uri) -> Unit,
    save: (String) -> Unit, export: (RetainedPhoto) -> Unit, dismiss: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text(stringResource(R.string.retained_title)) }, text = {
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.retained_warning), color = CamColors.Amber)
            model.retained.forEach { item ->
                Column(Modifier.fillMaxWidth().border(1.dp, CamColors.Hairline, RoundedCornerShape(8.dp)).padding(8.dp)) {
                    Text(item.displayName, fontSize = 12.sp)
                    if (!item.decodable) Text(stringResource(R.string.interrupted_item), color = CamColors.Amber)
                    TextButton(onClick = { review(controller.privateViewUri(item.token)) }, enabled = item.decodable) { Text(stringResource(R.string.review_photo)) }
                    TextButton(onClick = { if (item.decodable) save(item.token) else controller.retrySave(item.token) }, enabled = !model.ioBusy && !model.captureInFlight && !model.camera.video.busy && !model.recording.storageBusy) {
                        Text(stringResource(if (item.decodable) R.string.retry_gallery else R.string.retry_recovery))
                    }
                    TextButton(onClick = { export(item); dismiss() }, enabled = item.decodable && !model.ioBusy && !model.captureInFlight && !model.camera.video.busy && !model.recording.storageBusy) { Text(stringResource(R.string.export_photo)) }
                }
            }
        }
    }, confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.close_panel)) } })
}

@Composable fun cameraNotice(model: CameraUiState): String = if (model.notice == CameraNotice.SERIES && !model.camera.photo.busy && !model.ioBusy && model.lastSeries != null) stringResource(R.string.series_status, model.lastSeries.photos.size, model.lastSeries.best + 1) else stringResource(when {
    model.camera.photo.exposure == ExposureState.EXPOSING -> R.string.capturing_status
    model.camera.photo.saving == MediaSavingState.WRITING || model.ioBusy -> R.string.saving_status
    model.camera.thermalBlocked -> R.string.cooling_title
    else -> when (model.notice) {
        CameraNotice.STARTING -> R.string.starting_title
        CameraNotice.READY -> R.string.ready_status
        CameraNotice.SAVED, CameraNotice.SERIES -> R.string.saved_status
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
        CameraNotice.FOCUS_HELD -> R.string.focus_held_status
        CameraNotice.METERED -> R.string.metered_status
        CameraNotice.TIMER_MISSED -> R.string.timer_missed_status
        CameraNotice.IMPROVED -> R.string.improved_status
        CameraNotice.IMPROVE_FAILED -> R.string.improve_failed_status
        CameraNotice.SENSOR_FALLBACK -> R.string.sensor_fallback_status
        CameraNotice.NO_PERSON -> R.string.no_person_status
        CameraNotice.VIDEO_FINISHED -> R.string.video_finished_status
        CameraNotice.VIDEO_UNFINISHED -> R.string.video_unfinished_status
    }
})
