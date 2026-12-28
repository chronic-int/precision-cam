package com.precisioncam.app.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.precisioncam.app.R
import com.precisioncam.app.feedback.Trail
import com.precisioncam.app.media.Moments
import com.precisioncam.app.media.PhotoThumbnail
import com.precisioncam.core.camera.MomentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** The second around a photo: it runs by itself, stands still where somebody puts it, and can become a photo or a video. */
@Composable internal fun MomentPage(moment: MomentFile, photo: Uri, made: (Uri, photo: Boolean) -> Unit, close: () -> Unit) {
    val context = LocalContext.current.applicationContext; val moments = remember { Moments(context) }; val scope = rememberCoroutineScope()
    var at by remember { mutableIntStateOf(moment.taken) }; var playing by remember { mutableStateOf(true) }; var working by remember { mutableStateOf(false) }; var failed by remember { mutableStateOf(false) }
    // The viewfinder shows more than a photo that was cut to another shape.
    val ratio by produceState<Float?>(null, photo) { value = withContext(Dispatchers.IO) { runCatching { PhotoThumbnail.load(context, photo, 256)?.let { small -> (small.width.toFloat() / small.height).also { small.recycle() } } }.getOrNull() } ?: 0.75f }
    val picture by produceState<Bitmap?>(null, at) { withContext(Dispatchers.IO) { moments.picture(moment, at) }?.let { value = it } }
    LaunchedEffect(playing) { if (playing) { val began = withFrameMillis { it } - moment.times[at]; while (true) { withFrameMillis { at = moment.at(it - began) }; delay(30) } } }
    fun run(photo: Boolean, what: (Float) -> Uri) { val shape = ratio ?: return; working = true; failed = false; playing = false
        scope.launch { val result = withContext(Dispatchers.IO) { runCatching { what(shape) } }; working = false; result.onSuccess { made(it, photo) }.onFailure { Trail.note("MOMENT", it); failed = true } } }
    BackHandler(onBack = { if (!working) close() })
    Column(Modifier.fillMaxSize().background(CamColors.Void).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CamIconButton(stringResource(R.string.close_panel), CameraGlyph.BACK, enabled = !working, action = close)
            Text(stringResource(R.string.moment_title), Modifier.weight(1f).padding(horizontal = 12.dp), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
            ratio?.let { shape -> picture?.let { Image(it.asImageBitmap(), null, Modifier.aspectRatio(shape).clipToBounds(), contentScale = ContentScale.Crop) } }
            if (working) CircularProgressIndicator(color = CamColors.Gold)
        }
        val place = stringResource(R.string.moment_position)
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            CamIconButton(stringResource(if (playing) R.string.video_pause else R.string.video_play), if (playing) CameraGlyph.PAUSE else CameraGlyph.PLAY, enabled = !working) { playing = !playing }
            Slider(at.toFloat(), { playing = false; at = it.roundToInt() }, Modifier.weight(1f).semantics { contentDescription = place }, enabled = !working && moment.pictures.size > 1, valueRange = 0f..moment.pictures.lastIndex.coerceAtLeast(1).toFloat())
        }
        Text(stringResource(if (failed) R.string.moment_failed else R.string.moment_size), Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), color = if (failed) CamColors.Alert else CamColors.Secondary, fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)
        Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp)) {
            OutlinedButton({ run(true) { moments.still(moment, at, it) } }, Modifier.weight(1f).heightIn(min = 52.dp), enabled = !working && ratio != null) { Text(stringResource(R.string.moment_still), color = CamColors.Ink, textAlign = TextAlign.Center) }
            Button({ run(false) { moments.film(moment, it) } }, Modifier.weight(1f).heightIn(min = 52.dp), enabled = !working && ratio != null) { Text(stringResource(R.string.moment_film), textAlign = TextAlign.Center) }
        }
    }
}
