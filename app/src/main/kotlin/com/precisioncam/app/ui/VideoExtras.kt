package com.precisioncam.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.precisioncam.app.R
import com.precisioncam.app.camera.CameraCoordinator
import com.precisioncam.app.camera.VideoUiState
import com.precisioncam.app.media.FilmFormat
import com.precisioncam.core.video.SoundLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val BARS = 7

/** How loud the recording is. Read while it is drawn, because it changes many times a second and nothing else on the screen does. */
@Composable internal fun SoundMeter(level: () -> Float, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.video_sound_level)
    Canvas(modifier.size(30.dp, 18.dp).semantics { contentDescription = label }) {
        val now = level(); val gap = 2.dp.toPx(); val width = (size.width - gap * (BARS - 1)) / BARS
        for (i in 0 until BARS) { val on = now * BARS > i + 0.35f; val height = size.height * (0.34f + 0.66f * i / (BARS - 1))
            drawRoundRect(if (!on) CamColors.Hairline else if (i == BARS - 1 && SoundLevel.tooLoud(now)) CamColors.RecordingRed else if (i >= BARS - 2) CamColors.Gold else CamColors.Ink, Offset(i * (width + gap), size.height - height), Size(width, height), CornerRadius(1.dp.toPx())) }
    }
}
/** Keeps the present moment of a recording as a photo. The number says how many there will be, because they only arrive when the recording is stored. */
@Composable internal fun MomentButton(count: Int, enabled: Boolean, take: () -> Unit) {
    val pulse = remember { Animatable(1f) }; LaunchedEffect(count) { if (count > 0) { pulse.snapTo(1.25f); pulse.animateTo(1f, tween(220)) } }
    Box {
        CamIconButton(stringResource(R.string.video_still), CameraGlyph.CAMERA, Modifier.size(52.dp).background(CamColors.Elevated, CircleShape), enabled = enabled, action = take)
        if (count > 0) Text(count.toString(), Modifier.align(Alignment.TopEnd).graphicsLayer { scaleX = pulse.value; scaleY = pulse.value }.background(CamColors.Gold, CircleShape).border(1.dp, CamColors.Void, CircleShape).defaultMinSize(20.dp, 20.dp).padding(horizontal = 5.dp, vertical = 1.dp).clearAndSetSemantics {}, color = CamColors.Void, fontSize = badgeText(12), lineHeight = badgeText(18), fontWeight = FontWeight.Bold)
    }
}
/** What only some phones, or only a plugged-in microphone, bring with them. */
@Composable internal fun VideoSourceChoices(video: VideoUiState, controller: CameraCoordinator, enabled: Boolean) {
    if (video.radiantOffered) { SettingSwitch(stringResource(R.string.video_radiant_label), video.radiant, enabled, CameraGlyph.SUN, controller::setVideoRadiant); SettingNote(stringResource(if (video.radiant && !video.radiantOn) R.string.video_radiant_refused else R.string.video_radiant_note)) }
}
@Composable internal fun MicrophoneChoice(video: VideoUiState, controller: CameraCoordinator, enabled: Boolean) {
    val name = video.microphone ?: return; if (!video.audioRequested) return
    SettingChoice(stringResource(R.string.video_microphone_label), listOf(true, false), video.outside, { if (it) name else stringResource(R.string.video_microphone_phone) }, enabled) { controller.setMicrophone(it) }
}
@Composable internal fun FilmFormatCard() {
    val context = LocalContext.current; LaunchedEffect(Unit) { withContext(Dispatchers.Default) { FilmFormat.load(context) } }
    if (FilmFormat.offered != true) return
    SettingsCard { SettingChoice(stringResource(R.string.video_light_label), listOf(false, true), FilmFormat.light, { stringResource(if (it) R.string.video_light_small else R.string.video_light_usual) }, true) { FilmFormat.choose(context, it) }
        SettingNote(stringResource(R.string.video_light_note)) }
}
