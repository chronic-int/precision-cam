package com.precisioncam.app.ui

import android.graphics.Bitmap
import android.net.Uri
import android.text.format.DateUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.precisioncam.app.R
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.app.media.PublishedVideo
import com.precisioncam.app.media.VideoThumbnail
import com.precisioncam.core.video.VideoFinish
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable internal fun finishingText(kind: VideoFinish?): String = stringResource(when (kind) {
    VideoFinish.TIME_LAPSE -> R.string.video_finishing_lapse; VideoFinish.SLOW_MOTION -> R.string.video_finishing_slow; VideoFinish.PANORAMA -> R.string.video_finishing_panorama; VideoFinish.STEADY, null -> R.string.video_finishing_steady })

/** This app's videos, newest first, and what is being done with them. Steadying always makes a new video. */
@Composable internal fun VideoLibrary(model: CameraUiState, videos: () -> List<PublishedVideo>, steady: (Uri) -> Unit, share: (Uri) -> Unit, open: (Uri) -> Unit, dismiss: () -> Unit) {
    var list by remember { mutableStateOf<List<PublishedVideo>?>(null) }; val finishing = model.finishing
    LaunchedEffect(model.recording.lastPublished, finishing.done) { list = withContext(Dispatchers.IO) { runCatching(videos).getOrDefault(emptyList()) } }
    Dialog(dismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(CamColors.Base).safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                CamIconButton(stringResource(R.string.close_panel), CameraGlyph.CLOSE, action = dismiss)
                Text(stringResource(R.string.video_library), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
            }
            if (finishing.active != null) Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(finishingText(finishing.kind), fontSize = 14.sp); LinearProgressIndicator({ finishing.progress }, Modifier.fillMaxWidth().padding(vertical = 8.dp), color = CamColors.Gold, trackColor = CamColors.Muted)
                Text(stringResource(R.string.video_progress, (finishing.progress * 100).roundToInt()), color = CamColors.Secondary, fontSize = 12.sp)
            }
            val items = list
            if (items == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = CamColors.Ink) }
            else if (items.isEmpty()) Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { Text(stringResource(R.string.video_library_empty), color = CamColors.Secondary) }
            else LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val steadied = items.filter { it.finish == VideoFinish.STEADY }.mapNotNull { it.source }.toSet()
                items(items, key = { it.uri.toString() }) { video -> VideoRow(video, video.finish == null && video.uri !in steadied && android.os.Build.VERSION.SDK_INT >= 29, video.uri == finishing.active, steady, share, open) }
                item { Text(stringResource(R.string.video_library_note), Modifier.padding(8.dp), color = CamColors.Secondary, fontSize = 12.sp) }
            }
        }
    }
}
@Composable private fun VideoRow(video: PublishedVideo, steadyOffered: Boolean, active: Boolean, steady: (Uri) -> Unit, share: (Uri) -> Unit, open: (Uri) -> Unit) {
    val context = LocalContext.current.applicationContext; var asked by remember(video.uri) { mutableStateOf(false) }
    val image by produceState<Bitmap?>(null, video.uri) {
        // One small decoder serves the whole list, so a busy one is asked again.
        for (attempt in 0 until 6) { value = VideoThumbnail.load(context, video.uri); if (value != null) break; delay(400L + 200 * attempt) }
    }
    Row(Modifier.fillMaxWidth().background(CamColors.Container, RoundedCornerShape(CamMetrics.CardRadius)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        val kind = stringResource(when (video.finish) { VideoFinish.STEADY -> R.string.video_kind_steady; VideoFinish.TIME_LAPSE -> R.string.video_kind_lapse; VideoFinish.SLOW_MOTION -> R.string.video_kind_slow; else -> R.string.video_kind_recording })
        Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { open(video.uri) }.heightIn(min = 72.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)).background(CamColors.Muted), contentAlignment = Alignment.Center) {
                image?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
            Column(Modifier.padding(start = 12.dp)) {
                Text(kind, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(DateUtils.formatDateTime(context, video.createdMillis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_ALL), color = CamColors.Secondary, fontSize = 12.sp)
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            if (steadyOffered) TextButton({ asked = true; steady(video.uri) }, enabled = !asked && !active) { Text(stringResource(if (asked && !active) R.string.video_waiting else R.string.video_make_steady)) }
            TextButton({ share(video.uri) }) { Text(stringResource(R.string.gallery_share)) }
        }
    }
}
