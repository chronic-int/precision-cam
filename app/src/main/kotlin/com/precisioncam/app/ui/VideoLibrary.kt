package com.precisioncam.app.ui

import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.precisioncam.app.R
import com.precisioncam.app.media.FinishingState
import com.precisioncam.app.media.PublishedVideo
import com.precisioncam.core.video.VideoFinish
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable internal fun finishingText(kind: VideoFinish?): String = stringResource(when (kind) {
    VideoFinish.TIME_LAPSE -> R.string.video_finishing_lapse; VideoFinish.SLOW_MOTION -> R.string.video_finishing_slow; VideoFinish.PANORAMA -> R.string.video_finishing_panorama; VideoFinish.STEADY, null -> R.string.video_finishing_steady })

/** Plays one video. The phone's own player does the work, so everything that the phone can play is played. */
@Composable internal fun VideoViewer(video: PublishedVideo, finishing: FinishingState, steadyOffered: Boolean, actions: GalleryActions, delete: () -> Unit, back: () -> Unit) {
    var player by remember(video.uri) { mutableStateOf<VideoView?>(null) }; var playing by remember(video.uri) { mutableStateOf(false) }; var chrome by remember(video.uri) { mutableStateOf(true) }
    var at by remember(video.uri) { mutableIntStateOf(0) }; var length by remember(video.uri) { mutableIntStateOf(0) }; var failed by remember(video.uri) { mutableStateOf(false) }; var asked by remember(video.uri) { mutableStateOf(false) }
    BackHandler(onBack = back)
    LaunchedEffect(player, playing) { while (playing) { player?.let { at = it.currentPosition }; delay(100) } }
    // A film that runs is looked at, not operated.
    LaunchedEffect(playing, chrome) { if (playing && chrome) { delay(2_500); chrome = false } }
    fun toggle() { val view = player ?: return; if (view.isPlaying) { view.pause(); playing = false; chrome = true } else if (length > 0) { view.start(); playing = true } }
    val seek = stringResource(R.string.video_position); val playLabel = stringResource(if (playing) R.string.video_pause else R.string.video_play)
    Box(Modifier.fillMaxSize().background(CamColors.Void)) {
        key(video.uri) { AndroidView({ context -> VideoView(context).apply {
            setOnPreparedListener { length = it.duration.coerceAtLeast(1); seekTo(1) }; setOnCompletionListener { playing = false; chrome = true }; setOnErrorListener { _, _, _ -> failed = true; playing = false; true }
            setVideoURI(video.uri); player = this } }, Modifier.align(Alignment.Center), onRelease = { it.stopPlayback() }) }
        Box(Modifier.matchParentSize().clickable(remember { MutableInteractionSource() }, null) { chrome = !chrome })
        if (failed) Text(stringResource(R.string.video_cannot_play), Modifier.align(Alignment.Center).padding(24.dp), color = CamColors.Secondary)
        AnimatedVisibility(chrome, Modifier.align(Alignment.TopCenter), enter = fadeIn(), exit = fadeOut()) {
            Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(CamColors.Void.copy(alpha = 0.75f), Color.Transparent))).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                CamIconButton(stringResource(R.string.gallery_grid), CameraGlyph.GRID, action = back)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Text(stringResource(videoKind(video.finish)), fontWeight = FontWeight.SemiBold, fontSize = 15.sp); Text(clock(video.createdMillis), color = CamColors.Secondary, fontSize = 12.sp) }
                Spacer(Modifier.width(48.dp))
            }
        }
        if (!failed && (chrome || !playing)) CamIconButton(playLabel, if (playing) CameraGlyph.PAUSE else CameraGlyph.PLAY, Modifier.align(Alignment.Center).size(68.dp)) { toggle() }
        AnimatedVisibility(chrome, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
            Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, CamColors.Void.copy(alpha = 0.85f), CamColors.Void)))) {
                if (length > 1) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    Text(minutes(at), style = CamTelemetry.copy(fontSize = 12.sp)); Slider(at.toFloat().coerceAtMost(length.toFloat()), { at = it.toInt(); player?.seekTo(at) }, Modifier.weight(1f).semantics { contentDescription = seek }, valueRange = 0f..length.toFloat()); Text(minutes(length), style = CamTelemetry.copy(fontSize = 12.sp)) }
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)) {
                    ViewerAction(stringResource(R.string.gallery_share), CameraGlyph.SHARE, Modifier.weight(1f)) { actions.share(video.uri) }
                    if (finishing.active == video.uri) ViewerAction("${(finishing.progress * 100).roundToInt()}%", CameraGlyph.SPARK, Modifier.weight(1f), false, CamColors.Gold, finishing.progress, finishingText(finishing.kind)) {}
                    else if (steadyOffered) ViewerAction(stringResource(if (asked) R.string.video_waiting else R.string.video_make_steady), CameraGlyph.SPARK, Modifier.weight(1f), !asked, CamColors.Gold) { asked = true; actions.steady(video.uri) }
                    ViewerAction(stringResource(R.string.gallery_open_short), CameraGlyph.GALLERY, Modifier.weight(1f), spoken = stringResource(R.string.gallery_open)) { actions.open(video.uri) }
                    ViewerAction(stringResource(R.string.gallery_delete), CameraGlyph.TRASH, Modifier.weight(1f), enabled = finishing.active != video.uri) { player?.pause(); playing = false; delete() }
                }
            }
        }
    }
}
private fun minutes(millis: Int) = "%d:%02d".format(java.util.Locale.ROOT, millis / 60_000, millis / 1_000 % 60)
