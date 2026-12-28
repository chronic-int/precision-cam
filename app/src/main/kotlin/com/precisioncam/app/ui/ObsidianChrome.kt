package com.precisioncam.app.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.precisioncam.app.R
import com.precisioncam.app.UpdateCheck
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.core.video.SteadyChoice
import com.precisioncam.core.video.FrameRate
import com.precisioncam.core.video.Steadiness
import com.precisioncam.core.camera.*
import com.precisioncam.core.processing.PhotoProfile
import com.precisioncam.core.video.RecordingState
import java.util.Locale
import kotlin.math.abs

internal fun navigationEnabled(model: CameraUiState) = !model.camera.photo.busy && !model.camera.video.busy &&
    model.countdown == null && !model.captureInFlight && !model.ioBusy && !model.recording.storageBusy && !model.controlsBusy &&
    model.camera.preview in setOf(PreviewLifecycle.ACTIVE, PreviewLifecycle.ERROR) && model.camera.foreground && model.camera.permissionGranted && !model.camera.thermalBlocked

internal fun flashDescription(value: FlashSetting) = when (value) {
    FlashSetting.OFF -> R.string.flash_off; FlashSetting.AUTO -> R.string.flash_auto; FlashSetting.ON -> R.string.flash_on
}

@Composable internal fun TopInstrumentCapsule(model: CameraUiState, interactive: Boolean, flash: Boolean,
    toggleFlash: () -> Unit, cycleTimer: () -> Unit, cycleResolution: () -> Unit, cycleFormat: () -> Unit, filming: FilmChoices, level: () -> Float, /** Null where there is nothing to be set. */ settings: (() -> Unit)?) {
    if (model.camera.mode == CameraMode.VIDEO && model.camera.video.busy && model.camera.preview != PreviewLifecycle.ERROR) { VideoRecordingHud(model, level); return }
    val active = model.camera.preview == PreviewLifecycle.ACTIVE
    val telemetry = when {
        model.sensor != null -> "${model.sensor.megapixels} MP"
        model.reopening -> stringResource(R.string.session_connecting)
        model.camera.preview == PreviewLifecycle.ERROR -> stringResource(R.string.session_error)
        model.camera.preview == PreviewLifecycle.AWAITING_PERMISSION -> stringResource(R.string.session_permission)
        model.camera.preview in setOf(PreviewLifecycle.BINDING, PreviewLifecycle.DISCOVERING) -> stringResource(R.string.session_connecting)
        !active -> stringResource(R.string.session_not_ready)
        else -> ""
    }
    // What was chosen stays in sight while the camera opens again for it.
    val choosing = model.camera.mode == CameraMode.VIDEO && model.recording.qualities.isNotEmpty() && !model.reopening && model.camera.preview in setOf(PreviewLifecycle.ACTIVE, PreviewLifecycle.BINDING, PreviewLifecycle.DISCOVERING)
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).heightIn(min = CamMetrics.TouchTarget), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (flash) CamIconButton(stringResource(flashDescription(model.flash)),
                when (model.flash) { FlashSetting.OFF -> CameraGlyph.FLASH_OFF; FlashSetting.AUTO -> CameraGlyph.FLASH_AUTO; FlashSetting.ON -> CameraGlyph.FLASH },
                enabled = interactive, color = if (model.flash == FlashSetting.OFF) CamColors.Ink else CamColors.Gold, action = toggleFlash)
            // Only what differs from the usual stands here. The bar that a swipe upwards opens has all of it.
            if (active && model.camera.mode == CameraMode.PHOTO && model.selfTimer != SelfTimer.OFF) TimerButton(model.selfTimer, interactive, cycleTimer)
            if (choosing && !model.recording.audioRequested) SoundButton(model.recording.audioRequested, interactive, filming.sound)
        }
        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            if (active && model.camera.mode == CameraMode.PHOTO) ResolutionChip(model, interactive, cycleResolution)
            else if (choosing) FilmCapsule(model, interactive, filming)
            else Text(telemetry, color = CamColors.Secondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            if (active && model.camera.mode == CameraMode.PHOTO && model.shownMode != CameraMode.DOCUMENT && model.format != PhotoFormat.CLASSIC) FormatButton(model, !model.captureInFlight && model.countdown == null, cycleFormat)
            // A dot says that something waits in the settings: there is a newer version.
            val news = UpdateCheck.available?.let { stringResource(R.string.update_available, it) }
            if (settings != null) Box { CamIconButton(stringResource(R.string.quick_settings), CameraGlyph.ADJUST, if (news == null) Modifier else Modifier.semantics { stateDescription = news },
                enabled = !model.camera.video.busy && !model.captureInFlight && model.countdown == null, action = settings)
                if (news != null) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(8.dp).background(CamColors.Gold, CircleShape)) }
        }
    }
}

/** One touch goes from no delay to the next one; the seconds stand inside the clock's place while it is set. */
@Composable private fun TimerButton(timer: SelfTimer, enabled: Boolean, cycle: () -> Unit) {
    val title = stringResource(R.string.timer_label); val state = if (timer == SelfTimer.OFF) stringResource(R.string.timer_off) else stringResource(R.string.timer_seconds, timer.seconds)
    Box(Modifier.size(48.dp).clip(CircleShape).background(CamColors.Glass).clickable(enabled = enabled, role = Role.Button, onClick = cycle)
        .semantics(mergeDescendants = true) { contentDescription = title; stateDescription = state; if (!enabled) disabled() }, contentAlignment = Alignment.Center) {
        val shade = if (enabled) 1f else 0.4f
        if (timer == SelfTimer.OFF) CamIcon(CameraGlyph.TIMER, Modifier.upright(), color = CamColors.Ink.copy(alpha = shade))
        else Text("${timer.seconds}s", Modifier.upright().clearAndSetSemantics {}, color = CamColors.Gold.copy(alpha = shade), fontSize = badgeText(15), fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** The shape of the next photo; a touch goes to the next one. */
@Composable private fun FormatButton(model: CameraUiState, enabled: Boolean, next: () -> Unit) {
    val title = stringResource(R.string.format_label); val state = formatName(model.format); val ink = (if (model.format == PhotoFormat.CLASSIC) CamColors.Ink else CamColors.Gold).copy(alpha = if (enabled) 1f else 0.4f)
    Box(Modifier.size(48.dp).clip(CircleShape).background(CamColors.Glass).clickable(enabled = enabled, role = Role.Button, onClick = next)
        .semantics(mergeDescendants = true) { contentDescription = title; stateDescription = state; if (!enabled) disabled() }, contentAlignment = Alignment.Center) {
        val numbers = formatNumbers(model.format)
        if (numbers == null) FormatGlyph(model.format.ratio(model.screenRatio), ink) else Text(numbers, Modifier.upright().clearAndSetSemantics {}, color = ink, fontSize = badgeText(13), fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** What the top line does with the next video. */
internal class FilmChoices(val sound: () -> Unit, val quality: (String) -> Unit, val rate: (FrameRate) -> Unit, val steady: (SteadyChoice) -> Unit)
/** Names that people know from the shop, not from the format. */
internal fun qualityName(label: String) = if (label == "UHD") "4K" else label
internal fun steadyName(choice: SteadyChoice) = when (choice) { SteadyChoice.OFF -> R.string.video_steady_choice_off; SteadyChoice.NORMAL -> R.string.video_steady_choice_normal; SteadyChoice.STRONG -> R.string.video_steady_choice_strong }
/** Scenes with a speed of their own leave no choice of it. */
internal fun ownSpeed(mode: CameraMode) = mode in setOf(CameraMode.SLOW_MOTION, CameraMode.TIME_LAPSE, CameraMode.PANORAMA)

@Composable private fun SoundButton(on: Boolean, enabled: Boolean, change: () -> Unit) {
    val title = stringResource(R.string.video_microphone); val state = stringResource(if (on) R.string.video_word_audio else R.string.video_word_silent)
    CamIconButton(title, if (on) CameraGlyph.MIC else CameraGlyph.MIC_OFF, Modifier.semantics { stateDescription = state }, enabled, if (on) CamColors.Ink else CamColors.Amber, change)
}

/** Size, frames per second and steadiness of the next video in one line. A touch goes to the next choice, and gold is what goes beyond the ordinary. */
@Composable private fun FilmCapsule(model: CameraUiState, enabled: Boolean, choices: FilmChoices) {
    val video = model.recording; val still = ownSpeed(model.shownMode)
    var known by remember { mutableStateOf(video.selectedQuality) }; video.selectedQuality?.let { if (known != it) SideEffect { known = it } }
    val quality = video.selectedQuality ?: known
    Row(Modifier.drawBehind { val inset = 8.dp.toPx(); val high = size.height - 2 * inset; drawRoundRect(CamColors.Glass, Offset(0f, inset), Size(size.width, high), CornerRadius(high / 2)) }, verticalAlignment = Alignment.CenterVertically) {
        if (quality != null) FilmPart(stringResource(R.string.video_quality_label), quality, enabled && video.eligibleQualities.size > 1, { choices.quality(video.eligibleQualities[(video.eligibleQualities.indexOf(quality) + 1) % video.eligibleQualities.size]) }) { color ->
            FilmWord(qualityName(quality), if (quality == "UHD") CamColors.Gold else color) }
        if (still) video.fast?.let { fast -> FilmPart(stringResource(R.string.video_rate_label), "$fast", false, {}) { FilmWord("$fast", CamColors.Gold) } }
        else {
            val fps = video.rate.fps
            FilmPart(stringResource(R.string.video_rate_label), stringResource(R.string.video_rate_value, fps), enabled && video.rates.size > 1, { choices.rate(video.rates[(video.rates.indexOf(video.rate) + 1) % video.rates.size]) }) { color ->
                FilmWord("$fps", if (video.rate == FrameRate.SMOOTH) CamColors.Gold else color) }
            FilmPart(stringResource(R.string.video_steady_label), stringResource(steadyName(video.steady)), enabled, { choices.steady(SteadyChoice.entries[(video.steady.ordinal + 1) % SteadyChoice.entries.size]) }) { color ->
                CamIcon(if (video.steady == SteadyChoice.OFF) CameraGlyph.STEADY_OFF else CameraGlyph.STEADY, Modifier.size(20.dp), if (video.steady == SteadyChoice.OFF) color.copy(alpha = color.alpha * 0.6f) else CamColors.Gold)
                if (video.steady == SteadyChoice.STRONG) FilmWord("+", CamColors.Gold)
            }
        }
    }
}
@Composable private fun FilmPart(title: String, state: String, enabled: Boolean, next: () -> Unit, content: @Composable RowScope.(Color) -> Unit) =
    Row(Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = next)
        .clearAndSetSemantics { contentDescription = title; stateDescription = state; role = Role.Button; if (enabled) onClick { next(); true } else disabled() }.padding(horizontal = 8.dp),
        Arrangement.Center, Alignment.CenterVertically) { content(CamColors.Ink) }
@Composable private fun FilmWord(text: String, color: Color) = Text(text, color = color, fontSize = badgeText(13, 1.6f), fontWeight = FontWeight.SemiBold, maxLines = 1, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))

@Composable private fun ResolutionChip(model: CameraUiState, enabled: Boolean, cycle: () -> Unit) {
    val megapixels = (model.activeResolution?.size ?: model.photoDimensions)?.let(model::kept) ?: return
    val choice = model.resolutionOptions.isNotEmpty() && model.scene in setOf(CameraMode.PHOTO, CameraMode.PRO_PHOTO, CameraMode.HIGH_RESOLUTION)
    val label = stringResource(R.string.resolution_state, megapixels)
    val change = stringResource(R.string.resolution_change)
    val high = model.activeResolution != null
    Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).background(CamColors.Glass).clickable(enabled = enabled && choice, onClickLabel = change, role = Role.Button, onClick = cycle)
        .semantics { contentDescription = label }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
        Text("$megapixels MP", maxLines = 1,
            color = if (high) CamColors.Gold else CamColors.Ink, fontSize = badgeText(13, 1.6f), fontWeight = FontWeight.SemiBold)
    }
}

internal val photoProfiles = listOf(PhotoProfile.NATURAL to R.string.profile_natural, PhotoProfile.PRECISION_ADAPTIVE to R.string.profile_adaptive, PhotoProfile.MAXIMUM_QUALITY to R.string.profile_maximum)
/** How much processing the next photo gets. [compact] is one button that steps through the choices. */
@Composable internal fun ProfileSelector(profile: PhotoProfile, enabled: Boolean, compact: Boolean, select: (PhotoProfile) -> Unit) {
    val title = stringResource(R.string.profile_label)
    if (compact) {
        val index = photoProfiles.indexOfFirst { it.first == profile }.coerceAtLeast(0); val name = stringResource(photoProfiles[index].second)
        Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button) { select(photoProfiles[(index + 1) % photoProfiles.size].first) }
            .semantics { contentDescription = title; stateDescription = name }, contentAlignment = Alignment.Center) {
            Text(name, Modifier.background(CamColors.Elevated, CircleShape).padding(horizontal = 12.dp, vertical = 7.dp), color = CamColors.Gold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    } else {
        val chosen = photoProfiles.indexOfFirst { it.first == profile }.coerceAtLeast(0); val place by animateFloatAsState(chosen.toFloat(), spring(dampingRatio = 0.85f, stiffness = 700f), label = "Profile")
        // One track and one thumb that slides: the parts are equally wide, so nothing can overlap whatever the language.
        Row(Modifier.padding(horizontal = 12.dp).widthIn(max = 340.dp).semantics { contentDescription = title }.drawBehind {
            val inset = 7.dp.toPx(); val gap = 2.dp.toPx(); val part = size.width / photoProfiles.size; val high = size.height - 2 * inset
            drawRoundRect(CamColors.Elevated, Offset(0f, inset), Size(size.width, high), CornerRadius(high / 2))
            drawRoundRect(CamColors.Muted, Offset(part * place + gap, inset + gap), Size(part - 2 * gap, high - 2 * gap), CornerRadius(high / 2 - gap))
        }, verticalAlignment = Alignment.CenterVertically) {
            for ((value, name) in photoProfiles) { val active = value == profile
                Box(Modifier.weight(1f).heightIn(min = 48.dp).selectable(active, interactionSource = null, indication = null, enabled = enabled, role = Role.RadioButton) { select(value) }, contentAlignment = Alignment.Center) {
                    Text(stringResource(name), Modifier.padding(horizontal = 8.dp), color = if (active) CamColors.Ink else CamColors.Secondary, fontSize = 13.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** The pulse is a small layer invalidation; it never writes camera state or rebinds a surface. */
@Composable private fun RecordingDot(recording: Boolean) {
    if (recording) {
        val transition = rememberInfiniteTransition(label = "Recorder indicator")
        val pulse by transition.animateFloat(.4f, 1f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "Recording pulse")
        Box(Modifier.size(10.dp).graphicsLayer { alpha = pulse }.background(CamColors.RecordingRed, CircleShape))
    } else Box(Modifier.size(10.dp).background(CamColors.Amber, CircleShape))
}

@Composable private fun VideoRecordingHud(model: CameraUiState, level: () -> Float) {
    val phase = model.camera.video.phase
    val seconds = model.recording.elapsedNanos / 1_000_000_000
    val time = if (seconds >= 3600) String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60) else String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
    // What the app itself adds afterwards is not promised for a recording that it leaves as it is.
    val asRecorded = model.recording.radiantOn; val rate = if (asRecorded && model.recording.smoothMade) FrameRate.STEADY else model.recording.rate
    val title = when (phase) {
        RecordingState.STARTING -> stringResource(R.string.video_word_preparing)
        RecordingState.FINALIZING -> stringResource(R.string.video_word_finalizing)
        RecordingState.PAUSED -> stringResource(R.string.video_word_paused, time)
        else -> stringResource(R.string.video_word_rec, time)
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.Center) {
        Row(Modifier.widthIn(max = 420.dp).heightIn(min = 48.dp)
            .background(CamColors.Glass, RoundedCornerShape(CamMetrics.CapsuleRadius))
            .border(1.dp, CamColors.Hairline, RoundedCornerShape(CamMetrics.CapsuleRadius))
            .padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RecordingDot(phase == RecordingState.RECORDING)
            Column(Modifier.weight(1f, fill = false)) {
                Text(title, style = CamTelemetry.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold), color = CamColors.Ink)
                Text(listOfNotNull(model.recording.selectedQuality?.let(::qualityName), if (ownSpeed(model.shownMode)) model.recording.fast?.toString() else "${rate.fps} fps", if (model.recording.radiantOn) "HDR" else null, if (model.recording.part > 1) stringResource(R.string.video_part, model.recording.part) else null).joinToString("  "), color = CamColors.Secondary, fontSize = 11.sp, lineHeight = 14.sp)
            }
            if (!ownSpeed(model.shownMode) && model.recording.steady != SteadyChoice.OFF && (!asRecorded || (model.recording.stream?.steadiness ?: Steadiness.NONE) != Steadiness.NONE)) { val steady = stringResource(R.string.video_steady_on); CamIcon(CameraGlyph.STEADY, Modifier.size(20.dp).semantics { contentDescription = steady }, CamColors.Gold) }
            val sound = stringResource(if (model.recording.audioRequested) R.string.video_word_audio else R.string.video_word_silent)
            CamIcon(if (model.recording.audioRequested) CameraGlyph.MIC else CameraGlyph.MIC_OFF, Modifier.size(20.dp).semantics { contentDescription = sound }, if (model.recording.audioRequested) CamColors.Ink else CamColors.Amber)
            if (model.recording.audioRequested && !ownSpeed(model.shownMode)) SoundMeter(level)
            // Keep the disabled action discoverable without allowing a sheet to cover Stop.
            CamIconButton(stringResource(R.string.quick_settings), CameraGlyph.CHEVRON, enabled = false) {}
        }
    }
}

/** The modes in the order in which a swipe goes through them. */
internal fun carouselModes(model: CameraUiState): List<CameraMode> = ModeBand.shown(model.wishes.band, model.shownMode)
/** Names that fit under the viewfinder; screen readers get the full one. */
@Composable private fun modeShort(mode: CameraMode) = when (mode) {
    CameraMode.DOCUMENT -> stringResource(R.string.mode_short_document); CameraMode.TIME_LAPSE -> stringResource(R.string.mode_short_time_lapse); CameraMode.SLOW_MOTION -> stringResource(R.string.mode_short_slow_motion)
    CameraMode.HIGH_RESOLUTION -> stringResource(R.string.mode_short_high_resolution); CameraMode.RAW_DNG -> stringResource(R.string.mode_short_raw); CameraMode.PANORAMA -> stringResource(R.string.mode_short_panorama)
    CameraMode.PRO_VIDEO -> stringResource(R.string.mode_short_pro_video); else -> modeTitle(mode)
}
@Composable internal fun modeTitle(mode: CameraMode) = stringResource(when (mode) {
    CameraMode.PHOTO -> R.string.mode_photo; CameraMode.VIDEO -> R.string.mode_video; CameraMode.PORTRAIT -> R.string.mode_portrait; CameraMode.NIGHT -> R.string.mode_night
    CameraMode.PRO_PHOTO -> R.string.mode_pro_photo; CameraMode.PRO_VIDEO -> R.string.mode_pro_video; CameraMode.PANORAMA -> R.string.mode_panorama; CameraMode.TIME_LAPSE -> R.string.mode_time_lapse
    CameraMode.SLOW_MOTION -> R.string.mode_slow_motion; CameraMode.MACRO -> R.string.mode_macro; CameraMode.RAW_DNG -> R.string.mode_raw; CameraMode.HIGH_RESOLUTION -> R.string.mode_high_resolution
    CameraMode.DOCUMENT -> R.string.mode_document
})

/** Modes snap to the middle, above the shutter. The full list always has its own complete target beside them. */
@Composable internal fun ModeCarousel(model: CameraUiState, select: (CameraMode) -> Unit, library: () -> Unit) {
    val enabled = navigationEnabled(model); val carouselModes = remember(model.shownMode, model.wishes.band) { carouselModes(model) }; val modesLatest by rememberUpdatedState(carouselModes)
    val libraryEnabled = model.countdown == null && !model.camera.video.busy && !model.camera.photo.busy && !model.captureInFlight && !model.ioBusy && !model.recording.storageBusy
    val state = rememberLazyListState(carouselModes.indexOf(model.shownMode).coerceAtLeast(0))
    val view = LocalView.current
    val selectLatest by rememberUpdatedState(select)
    val current by rememberUpdatedState(model.shownMode)
    val enabledLatest by rememberUpdatedState(enabled)
    var programmatic by remember { mutableStateOf(false) }
    val large = LocalDensity.current.fontScale > 1.4f
    val title = stringResource(R.string.mode_carousel); val open = stringResource(R.string.mode_open_library)
    val switches = carouselModes.map { mode -> mode to stringResource(R.string.mode_switch_to, modeTitle(mode)) }
    BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = if (large) 64.dp else 48.dp)
        .semantics {
            contentDescription = title
            customActions = (if (enabled) switches.map { (mode, label) -> CustomAccessibilityAction(label) { select(mode); true } } else emptyList()) +
                if (libraryEnabled) listOf(CustomAccessibilityAction(open) { library(); true }) else emptyList()
        }) {
        val itemWidth = if (large) 120.dp else 76.dp
        val moreWidth = if (large) 80.dp else 64.dp
        val row = maxWidth - moreWidth
        // The middle of the screen when the neighbours still fit beside the last button, otherwise the middle of the row.
        val start = (if (maxWidth / 2 + itemWidth * 1.5f <= row) (maxWidth - itemWidth) / 2 else (row - itemWidth) / 2).coerceAtLeast(0.dp)
        LaunchedEffect(model.shownMode) {
            programmatic = true
            try { state.animateScrollToItem(modesLatest.indexOf(model.shownMode).coerceAtLeast(0)) } finally { programmatic = false }
        }
        LaunchedEffect(state) {
            var dragged = false
            snapshotFlow { state.isScrollInProgress }.collect { scrolling ->
                if (scrolling && !programmatic) dragged = true
                if (!scrolling && dragged) {
                    dragged = false
                    // Offsets are counted from the place where the selected item rests.
                    val item = state.layoutInfo.visibleItemsInfo.minByOrNull { abs(it.offset) } ?: return@collect
                    val mode = modesLatest.getOrNull(item.index) ?: return@collect
                    if (mode != current && enabledLatest) { view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK); selectLatest(mode) }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            // A name that does not fit fades out instead of being cut in the middle of a letter.
            LazyRow(Modifier.width(row).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                drawContent(); val edge = (36.dp.toPx() / size.width).coerceAtMost(0.4f)
                drawRect(Brush.horizontalGradient(0f to Color.Transparent, edge to Color.Black, 1 - edge to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
            }, state = state, flingBehavior = rememberSnapFlingBehavior(state), userScrollEnabled = enabled,
                contentPadding = PaddingValues(start = start, end = (row - start - itemWidth).coerceAtLeast(0.dp)), verticalAlignment = Alignment.CenterVertically) {
                items(carouselModes.size, key = { index -> "$index-$enabledLatest" }) { index ->
                    val mode = carouselModes[index]
                    ModeTab(modeTitle(mode), modeShort(mode), mode == current, enabledLatest, itemWidth) { view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK); select(mode) }
                }
            }
            ModeTab(stringResource(R.string.mode_library_short), stringResource(R.string.more_modes), false, libraryEnabled, moreWidth, quiet = true) { view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK); library() }
        }
    }
}
@Composable private fun ModeTab(label: String, shown: String, active: Boolean, enabled: Boolean, width: androidx.compose.ui.unit.Dp, quiet: Boolean = false, action: () -> Unit) {
    Column(Modifier.width(width).heightIn(min = 48.dp).clickable(enabled = enabled, role = Role.Tab, onClick = action)
        .semantics { selected = active; contentDescription = label; if (!enabled) disabled() }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(shown.uppercase(LocalLocale.current.platformLocale), fontSize = badgeText(12, if (width > 100.dp) 1.6f else 1.15f), letterSpacing = 0.6.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1,
            color = if (active) CamColors.Gold else if (quiet) CamColors.Secondary else CamColors.Ink)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun TacticalSheet(title: String, dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CamColors.Elevated, dragHandle = null) {
        Column(Modifier.fillMaxWidth().heightIn(max = 620.dp).padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            // The fixed header must precede scrolled children in accessibility's
            // paint-order occlusion calculation, including a partially scrolled row.
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).background(CamColors.Elevated).zIndex(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                CamIconButton(stringResource(R.string.close_panel), CameraGlyph.CLOSE, action = dismiss)
            }
            HorizontalDivider(color = CamColors.Hairline)
            // Keep off-screen child semantics inside the body as well as its drawing.
            // Otherwise an upstream scrolled row can occlude the fixed Close action
            // in Android's accessibility bounds even while the header paints correctly.
            Column(Modifier.weight(1f, fill = false).clipToBounds().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }
}

private fun modeNote(mode: CameraMode) = when (mode) {
    CameraMode.PHOTO, CameraMode.VIDEO -> null; CameraMode.PORTRAIT -> R.string.mode_portrait_note; CameraMode.NIGHT -> R.string.mode_night_note; CameraMode.PRO_PHOTO -> R.string.mode_pro_note
    CameraMode.PRO_VIDEO -> R.string.mode_pro_video_note; CameraMode.PANORAMA -> R.string.mode_panorama_note; CameraMode.TIME_LAPSE -> R.string.mode_time_lapse_note; CameraMode.SLOW_MOTION -> R.string.mode_slow_motion_note
    CameraMode.MACRO -> R.string.mode_macro_note; CameraMode.RAW_DNG -> R.string.mode_raw_note; CameraMode.HIGH_RESOLUTION -> R.string.mode_high_resolution_note; CameraMode.DOCUMENT -> R.string.mode_document_note
}
@Composable internal fun ModeLibrarySheet(model: CameraUiState, select: (CameraMode) -> Unit, arrange: () -> Unit, dismiss: () -> Unit) {
    var explanation by remember { mutableStateOf<CameraMode?>(null) }
    TacticalSheet(stringResource(R.string.mode_library), dismiss) {
        Text(stringResource(R.string.mode_library_note), color = CamColors.Secondary)
        SettingLink(stringResource(R.string.band_title), CameraGlyph.GRID, arrange)
        CameraMode.entries.sortedBy { !model.offered(it) }.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { mode ->
                    val offered = model.offered(mode)
                    val readiness = ModeReadinessPolicy.resolve(mode, model.camera, model.controlsBusy || model.ioBusy || model.captureInFlight || model.recording.storageBusy, model.shownMode, offered)
                    val about = stringResource(R.string.mode_about, modeTitle(mode))
                    val readinessLabel = stringResource(if (!offered) R.string.mode_missing else when (readiness) {
                        ModeReadiness.ACTIVE -> R.string.mode_active; ModeReadiness.BINDING -> R.string.mode_binding
                        ModeReadiness.READY_TO_SWITCH -> R.string.mode_switch; ModeReadiness.BLOCKED -> R.string.mode_blocked
                        ModeReadiness.UNAVAILABLE -> R.string.mode_unavailable
                    })
                    Column(Modifier.weight(1f).heightIn(min = 96.dp)
                        .background(CamColors.Container, RoundedCornerShape(CamMetrics.CardRadius))
                        .border(1.dp, if (readiness == ModeReadiness.ACTIVE) CamColors.Gold else CamColors.Hairline, RoundedCornerShape(CamMetrics.CardRadius))
                        .clickable(enabled = if (offered) navigationEnabled(model) else true, role = Role.Button) {
                            if (offered) { select(mode); dismiss() } else explanation = mode
                        }.semantics { stateDescription = readinessLabel; if (!offered) contentDescription = about }
                        .padding(14.dp)) {
                        Text(modeTitle(mode), fontWeight = FontWeight.SemiBold, color = if (offered) CamColors.Ink else CamColors.Secondary)
                        Spacer(Modifier.height(6.dp))
                        Text(readinessLabel, style = MaterialTheme.typography.bodySmall, color = if (offered) CamColors.Sage else CamColors.Secondary)
                        modeNote(mode)?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = CamColors.Secondary) }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    explanation?.let { mode -> AlertDialog(onDismissRequest = { explanation = null }, title = { Text(modeTitle(mode)) },
        text = { Text(stringResource(if (mode == CameraMode.RAW_DNG && android.os.Build.VERSION.SDK_INT >= 29) R.string.mode_missing_raw else R.string.mode_missing_old)) },
        confirmButton = { TextButton(onClick = { explanation = null }) { Text(stringResource(R.string.mode_back)) } }) }
}
