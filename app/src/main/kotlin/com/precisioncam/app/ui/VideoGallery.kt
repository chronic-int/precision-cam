package com.precisioncam.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.precisioncam.app.R
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.app.media.VideoThumbnail
import kotlinx.coroutines.withTimeoutOrNull

private enum class ThumbnailState { EMPTY, LOADING, READY, FAILED }
@Composable internal fun VideoGallery(model: CameraUiState, owner: LifecycleOwner, review: () -> Unit, recovery: () -> Unit) {
    var foreground by remember(owner) { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, _ -> foreground = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val context = LocalContext.current.applicationContext
    val busy = model.camera.video.busy || model.recording.storageBusy
    val uri = model.recording.lastPublished
    var image by remember(uri, foreground, busy) { mutableStateOf<Bitmap?>(null) }
    var state by remember(uri, foreground, busy) { mutableStateOf(ThumbnailState.EMPTY) }
    LaunchedEffect(uri, foreground, busy) {
        image = null; state = ThumbnailState.EMPTY
        if (uri != null && foreground && !busy) {
            state = ThumbnailState.LOADING
            image = withTimeoutOrNull(5_000) { VideoThumbnail.load(context, uri) }
            state = if (image != null) ThumbnailState.READY else ThumbnailState.FAILED
        }
    }
    // At most one displayed bitmap; no retained/global bitmap cache. A displayed bitmap
    // is left to GC rather than recycled while a render node may still reference it.
    val description = stringResource(when {
        busy -> R.string.video_working
        uri == null && model.recording.retained.isNotEmpty() -> R.string.video_private
        uri == null -> R.string.video_empty
        state == ThumbnailState.LOADING -> R.string.video_thumbnail_loading
        state == ThumbnailState.FAILED -> R.string.video_thumbnail_failed
        else -> R.string.video_published
    })
    val reviewLabel = stringResource(R.string.video_review)
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(CamColors.Container)
            .border(1.dp, CamColors.Hairline, RoundedCornerShape(12.dp))
            .clickable(enabled = uri != null && !busy && foreground, role = Role.Button, onClick = review)
            .clearAndSetSemantics {
                contentDescription = reviewLabel; stateDescription = description; role = Role.Button
                if (uri == null || busy || !foreground) disabled()
                onClick { if (uri != null && !busy && foreground) { review(); true } else false }
            }, contentAlignment = Alignment.Center) {
            val frame = image
            if (frame != null && !busy) Image(frame.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else CamIcon(CameraGlyph.GALLERY, Modifier.size(24.dp), CamColors.Secondary)
            if (busy || state == ThumbnailState.LOADING) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp, color = CamColors.Amber)
        }
        if (model.recording.retained.isNotEmpty()) CamIconButton(stringResource(R.string.video_recovery), CameraGlyph.ARCHIVE,
            enabled = !busy && foreground, color = CamColors.Amber, action = recovery)
    }
}
