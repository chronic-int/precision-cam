package com.precisioncam.app.ui

import android.graphics.Bitmap
import android.media.MediaPlayer
import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import com.precisioncam.app.R
import com.precisioncam.app.media.CutPlan
import com.precisioncam.app.media.VideoCut
import com.precisioncam.core.library.LibraryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PICTURES = 9
/** The shortest video that can be cut out, in milliseconds. */ private const val LEAST = 1_000f

/** Shortens a video, silences it, plays it slower or faster, or takes one picture out of it. Every result is a new file. */
@OptIn(ExperimentalMaterial3Api::class) @RequiresApi(29) @Composable internal fun VideoEditor(item: LibraryItem, made: (Uri, photo: Boolean) -> Unit, cancel: () -> Unit) {
    val context = LocalContext.current; val resources = LocalResources.current; val uri = remember(item.id) { item.id.toUri() }; val cutter = remember { VideoCut(context.applicationContext) }; val scope = rememberCoroutineScope()
    var view by remember { mutableStateOf<VideoView?>(null) }; var player by remember { mutableStateOf<MediaPlayer?>(null) }; var length by remember { mutableFloatStateOf(item.lengthMillis.toFloat()) }; var range by remember { mutableStateOf(0f..item.lengthMillis.toFloat().coerceAtLeast(1f)) }; var at by remember { mutableFloatStateOf(0f) }; var playing by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }; var sound by remember { mutableStateOf(true) }; var working by remember { mutableStateOf<Float?>(null) }; var trouble by remember { mutableStateOf<String?>(null) }; var stop by remember { mutableStateOf(false) }
    val pictures = remember { mutableStateListOf<Bitmap?>().apply { repeat(PICTURES) { add(null) } } }; val heard by produceState(false, uri) { value = withContext(Dispatchers.IO) { runCatching { cutter.hasSound(uri) }.getOrDefault(false) } }
    LaunchedEffect(uri, length) { if (length > 0) withContext(Dispatchers.IO) { runCatching { cutter.strip(uri, length.toLong(), PICTURES, 160) { i, picture -> scope.launch { pictures[i] = picture } } } } }
    fun seek(to: Float) { at = to; player?.let { runCatching { it.seekTo(to.toLong(), MediaPlayer.SEEK_CLOSEST) } } }
    fun pause() { view?.pause(); playing = false }
    fun play() { if (at < range.start || at >= range.endInclusive - 100) seek(range.start); runCatching { player?.playbackParams = player!!.playbackParams.setSpeed(speed) }; view?.start(); playing = true }
    LaunchedEffect(playing) { while (playing && isActive) { val now = view?.currentPosition?.toFloat() ?: 0f; at = now; if (now >= range.endInclusive - 40) { pause(); seek(range.start) }; delay(40) } }
    LaunchedEffect(sound, speed, player) { val volume = if (sound && speed == 1f) 1f else 0f; runCatching { player?.setVolume(volume, volume) }; if (playing) runCatching { player?.playbackParams = player!!.playbackParams.setSpeed(speed) } }
    val changed = speed != 1f || heard && !sound || range.start > 0f || range.endInclusive < length - 50
    val failed = stringResource(R.string.cut_failed)
    fun run(photo: Boolean, what: () -> Uri) { pause(); working = 0f; trouble = null; stop = false; scope.launch { val result = withContext(Dispatchers.IO) { runCatching { what() } }; working = null; result.onSuccess { made(it, photo) }.onFailure { if (!stop) trouble = failed } } }
    val back = { if (working != null) stop = true else cancel() }; BackHandler(onBack = back)
    Column(Modifier.fillMaxSize().background(CamColors.Base).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(Modifier.fillMaxWidth().padding(8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { CamIconButton(stringResource(R.string.editor_cancel), CameraGlyph.CLOSE, action = back); Text(stringResource(R.string.cut_title), Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Button({ val plan = CutPlan((range.start * 1_000).toLong(), (range.endInclusive * 1_000).toLong(), speed, sound); run(false) { cutter.make(uri, plan, { part -> scope.launch { if (working != null) working = part } }) { stop } } }, enabled = changed && working == null) { Text(stringResource(R.string.cut_save)) } }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            AndroidView({ VideoView(it).apply { setAudioFocusRequest(android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT); setOnPreparedListener { ready -> player = ready; if (length <= 0) { length = ready.duration.toFloat(); range = 0f..length }; seekTo(1) }; setOnCompletionListener { playing = false }; setOnErrorListener { _, _, _ -> trouble = resources.getString(R.string.video_cannot_play); true }; setVideoURI(uri); view = this } }, onRelease = { player = null; view = null; it.stopPlayback() })
            Box(Modifier.matchParentSize().clickable(remember { MutableInteractionSource() }, null) { if (playing) pause() else play() })
            if (!playing && working == null) CamIconButton(stringResource(R.string.video_play), CameraGlyph.PLAY, Modifier.size(68.dp)) { play() }
            working?.let { part -> Column(Modifier.clip(RoundedCornerShape(18.dp)).background(CamColors.Glass).padding(20.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) { CircularProgressIndicator({ part }, color = CamColors.Gold, trackColor = CamColors.Container); Text(stringResource(R.string.cut_working), fontSize = 14.sp) } }
        }
        Column(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 620.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(10.dp)) {
            trouble?.let { Text(it, color = CamColors.Alert, fontSize = 14.sp) }
            Row(Modifier.fillMaxWidth()) { Text(length(range.start.toLong()), style = CamTelemetry.copy(fontSize = 13.sp)); Spacer(Modifier.weight(1f)); Text(length(((range.endInclusive - range.start) / speed).toLong()), color = CamColors.Gold, style = CamTelemetry.copy(fontSize = 13.sp)); Spacer(Modifier.weight(1f)); Text(length(range.endInclusive.toLong()), style = CamTelemetry.copy(fontSize = 13.sp)) }
            val frame = stringResource(R.string.cut_frame)
            Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp).clip(RoundedCornerShape(10.dp))) { for (picture in pictures) Box(Modifier.weight(1f).height(48.dp).background(CamColors.Elevated)) { if (picture != null) Image(remember(picture) { picture.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
                if (length > LEAST) RangeSlider(range, { next -> pause(); val moved = if (next.start != range.start) next.start else next.endInclusive; if (next.endInclusive - next.start >= LEAST) { range = next; seek(moved) } }, Modifier.semantics { contentDescription = frame }, enabled = working == null, valueRange = 0f..length,
                    // The video can only begin at certain pictures, so the handle goes to the one that it will really begin at.
                    onValueChangeFinished = { val from = range.start; scope.launch { val real = withContext(Dispatchers.IO) { runCatching { cutter.begins(uri, (from * 1_000).toLong()) / 1_000f }.getOrDefault(from) }; if (range.start == from) range = real.coerceIn(0f, range.endInclusive)..range.endInclusive } },
                    startThumb = { Handle() }, endThumb = { Handle() }, track = { state -> Box(Modifier.fillMaxWidth().height(48.dp)) { val from = state.activeRangeStart / length; val to = state.activeRangeEnd / length
                        Row(Modifier.fillMaxSize()) { if (from > 0.001f) Box(Modifier.weight(from).fillMaxHeight().background(CamColors.Void.copy(alpha = 0.7f))); Box(Modifier.weight((to - from).coerceAtLeast(0.001f)).fillMaxHeight()); if (to < 0.999f) Box(Modifier.weight(1 - to).fillMaxHeight().background(CamColors.Void.copy(alpha = 0.7f))) } } }) }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { for ((value, name) in listOf(0.5f to R.string.cut_half, 1f to R.string.cut_normal, 2f to R.string.cut_double)) Choice(stringResource(name), speed == value, Modifier.weight(1f)) { if (working == null) speed = value } }
            if (heard) Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(enabled = speed == 1f && working == null, role = Role.Switch) { sound = !sound }, verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(stringResource(R.string.cut_sound), fontSize = 15.sp); if (speed != 1f) Text(stringResource(R.string.cut_sound_note), color = CamColors.Secondary, fontSize = 13.sp, lineHeight = 18.sp) }; Switch(sound && speed == 1f, null, enabled = speed == 1f) }
            ButtonPill(stringResource(R.string.cut_still), working == null) { val now = at.toLong() * 1_000; run(true) { cutter.still(uri, now) } }
        }
    }
}
@Composable private fun Handle() = Box(Modifier.size(20.dp, 56.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(8.dp, 54.dp).background(CamColors.Gold, RoundedCornerShape(4.dp))) }
