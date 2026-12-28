package com.precisioncam.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.precisioncam.app.BuildConfig
import com.precisioncam.app.media.LibraryReader
import com.precisioncam.app.media.MediaNotes
import com.precisioncam.app.media.VideoFinishQueue
import com.precisioncam.app.R
import com.precisioncam.app.UpdateCheck
import com.precisioncam.app.UpdateInstall
import com.precisioncam.app.camera.CameraCoordinator
import com.precisioncam.app.camera.compareMakers
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.app.camera.ProAid
import com.precisioncam.app.media.Whereabouts
import com.precisioncam.core.camera.*
import com.precisioncam.app.camera.VolumeKeys
import com.precisioncam.core.device.Facing
import com.precisioncam.core.device.Feature
import com.precisioncam.core.processing.PhotoProfile
import com.precisioncam.core.release.ReleaseFile
import com.precisioncam.core.video.QualitySelectionReason
import com.precisioncam.core.video.Steadiness
import com.precisioncam.core.video.SteadyChoice

/** Only the rear camera is expected to see wider than 1×. */
private fun widelyMissing(model: CameraUiState): Boolean { val token = model.camera.generation ?: return false; val zoom = model.capabilities?.controls?.zoom?.availableFor(token) ?: return false
    return model.capabilities.facing == Facing.BACK && model.wideLens == null && model.lensScale == 1f && model.shownMode in setOf(CameraMode.PHOTO, CameraMode.PRO_PHOTO, CameraMode.NIGHT) && zoom.minRatio >= 0.95 }

@Composable private fun PhotoCard(model: CameraUiState, controller: CameraCoordinator, enabled: Boolean) = SettingsCard {
    val ordinary = model.photoDimensions?.let(model::kept)
    val sizes = listOf<ResolutionOption?>(null) + model.resolutionOptions
    if (model.camera.mode == CameraMode.PHOTO && (ordinary != null || model.resolutionOptions.isNotEmpty())) SettingChoice(stringResource(R.string.resolution_label), if (ordinary == null) sizes.drop(1) else sizes, model.resolution, { "${it?.size?.let(model::kept) ?: ordinary} MP" }, enabled) { controller.selectResolution(it) }
    val withheld = model.withheldMegapixels
    if (model.camera.mode == CameraMode.PHOTO) SettingNote(if (withheld != null) stringResource(R.string.resolution_withheld, withheld) else stringResource(if (model.resolutionOptions.isEmpty()) R.string.resolution_only else R.string.resolution_note))
    if (widelyMissing(model)) SettingNote(stringResource(R.string.wide_missing))
    if (model.shownMode != CameraMode.DOCUMENT) {
        SettingChoice(stringResource(R.string.format_label), PhotoFormat.entries, model.format, { formatName(it) }, !model.captureInFlight && model.countdown == null) { controller.selectFormat(it) }
        SettingNote(stringResource(R.string.format_note))
    }
    SettingChoice(stringResource(R.string.profile_label), photoProfiles, photoProfiles.first { it.first == model.profile }, { stringResource(it.second) }, true) { controller.selectProfile(it.first) }
    SettingNote(stringResource(when (model.profile) { PhotoProfile.NATURAL -> R.string.profile_natural_note; PhotoProfile.PRECISION_ADAPTIVE -> R.string.profile_adaptive_note; PhotoProfile.MAXIMUM_QUALITY -> R.string.profile_maximum_note }))
    if (model.profile != PhotoProfile.NATURAL) model.workMillis?.let { SettingNote(stringResource(R.string.profile_measured, it / 1000f)) }
    if (model.profile != PhotoProfile.NATURAL) SettingSwitch(stringResource(R.string.keep_originals), model.keepOriginals) { controller.setKeepOriginals(it) }
}

@Composable private fun VideoCard(model: CameraUiState, controller: CameraCoordinator, enabled: Boolean, requestAudio: () -> Unit) {
    val video = model.recording
    SettingsCard {
        if (video.qualities.isNotEmpty()) SettingChoice(stringResource(R.string.video_quality_label), video.qualities, video.selectedQuality ?: "", { qualityName(it) }, enabled, { it in video.eligibleQualities }) { controller.selectVideoQuality(it) }
        // Only what the reader would not expect is explained.
        when (video.qualityReason) { QualitySelectionReason.RESOURCE_FALLBACK -> R.string.video_quality_resource; QualitySelectionReason.REQUEST_UNAVAILABLE -> R.string.video_quality_fallback; QualitySelectionReason.NO_SAFE_CANDIDATE -> R.string.video_quality_none; else -> null }?.let { SettingNote(stringResource(it)) }
        if (video.rates.size > 1 && !ownSpeed(model.shownMode)) {
            SettingChoice(stringResource(R.string.video_rate_label), video.rates, video.rate, { stringResource(R.string.video_rate_value, it.fps) }, enabled) { controller.selectFrameRate(it) }
            if (video.smoothMade) SettingNote(stringResource(R.string.video_rate_made))
        }
        if (!ownSpeed(model.shownMode)) {
            SettingChoice(stringResource(R.string.video_steady_label), SteadyChoice.entries, video.steady, { stringResource(steadyName(it)) }, enabled) { controller.setVideoSteady(it) }
            SettingNote(stringResource(when { video.steady == SteadyChoice.OFF -> R.string.video_steady_off; (video.stream?.steadiness ?: Steadiness.NONE) != Steadiness.NONE -> R.string.video_steady_active
                video.steady == SteadyChoice.STRONG -> R.string.video_steady_strong; else -> R.string.video_steady_own }))
        }
        VideoSourceChoices(video, controller, enabled)
    }
    SettingsCard { SettingSwitch(stringResource(R.string.video_record_audio), video.audioRequested, enabled, if (video.audioRequested) CameraGlyph.MIC else CameraGlyph.MIC_OFF) { if (it) requestAudio() else controller.setVideoAudio(false) }; MicrophoneChoice(video, controller, enabled) }
    FilmFormatCard()
}

/** The phone maker's own ways of taking a photo. The app can find out by itself which way does better on this phone. */
@Composable private fun MakerCard(model: CameraUiState, controller: CameraCoordinator) = SettingsCard {
    SettingTitle(stringResource(R.string.maker_title)); SettingNote(stringResource(R.string.maker_note))
    for (mode in model.makersOffered) SettingSwitch(stringResource(when (mode) { CameraMode.NIGHT -> R.string.maker_night; CameraMode.PORTRAIT -> R.string.maker_portrait; else -> R.string.maker_hdr }), mode in model.makers) { controller.setMaker(mode, it) }
    val mode = model.shownMode.takeIf { it in model.makersOffered && it != CameraMode.PORTRAIT }; val now = model.comparison
    if (now?.running == true) SettingNote(stringResource(R.string.maker_comparing))
    else if (mode != null) { TextButton({ controller.compareMakers(mode) }, enabled = model.camera.preview == PreviewLifecycle.ACTIVE && !model.captureInFlight) { Text(stringResource(R.string.maker_compare)) }
        if (now != null) SettingNote(stringResource(when (now.maker) { true -> R.string.maker_better; false -> R.string.maker_worse; null -> R.string.maker_failed })) }
    else if (model.makersOffered.any { it != CameraMode.PORTRAIT }) SettingNote(stringResource(R.string.maker_where))
}

/** There is a newer version: it can be fetched right here, and what is new in it is one touch away. */
@Composable internal fun UpdateCard(version: String, file: ReleaseFile? = UpdateCheck.file, state: UpdateInstall.State = UpdateInstall.state) {
    val context = LocalContext.current; val title = stringResource(R.string.update_available, version); val open = { runCatching { context.startActivity(UpdateCheck.page()) }; Unit }
    if (file != null) {
        val said = when (state) { UpdateInstall.State.Idle -> stringResource(R.string.update_how); is UpdateInstall.State.Loading -> if (state.share < 1f) stringResource(R.string.update_loading, (state.share * 100).toInt()) else stringResource(R.string.update_checking)
            UpdateInstall.State.Asking -> stringResource(R.string.update_asking); is UpdateInstall.State.Failed -> stringResource(when (state.why) { UpdateInstall.Trouble.CONNECTION -> R.string.update_failed_connection; UpdateInstall.Trouble.WRONG_FILE -> R.string.update_failed_file; UpdateInstall.Trouble.ROOM -> R.string.update_failed_room; UpdateInstall.Trouble.REFUSED -> R.string.update_failed_refused }) }
        val (act, tap) = when (state) { is UpdateInstall.State.Loading -> stringResource(R.string.update_stop) to UpdateInstall::stop; UpdateInstall.State.Asking -> stringResource(R.string.update_confirm) to { UpdateInstall.ask(context) }
            is UpdateInstall.State.Failed -> stringResource(R.string.update_again) to { UpdateInstall.start(context, file) }; UpdateInstall.State.Idle -> stringResource(R.string.update_install, android.text.format.Formatter.formatShortFileSize(context, file.bytes)) to { UpdateInstall.start(context, file) } }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(CamMetrics.CardRadius)).background(CamColors.Gold).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) { Text(title, color = CamColors.Void, fontSize = 15.sp, fontWeight = FontWeight.SemiBold); Text(said, color = CamColors.Void.copy(alpha = 0.78f), fontSize = 13.sp, lineHeight = 18.sp) }
            if (state is UpdateInstall.State.Loading) LinearProgressIndicator({ state.share }, Modifier.fillMaxWidth(), color = CamColors.Void, trackColor = CamColors.Void.copy(alpha = 0.2f), drawStopIndicator = {})
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(tap, Modifier.heightIn(min = 48.dp), colors = ButtonDefaults.buttonColors(containerColor = CamColors.Void, contentColor = CamColors.Ink)) { Text(act) }
                TextButton(open, Modifier.heightIn(min = 48.dp), colors = ButtonDefaults.textButtonColors(contentColor = CamColors.Void)) { Text(stringResource(R.string.about_site)) }
            }
        }
        return
    }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(CamMetrics.CardRadius)).background(CamColors.Gold).clickable(role = Role.Button, onClick = open).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, color = CamColors.Void, fontSize = 15.sp, fontWeight = FontWeight.SemiBold); Text(stringResource(R.string.update_open), color = CamColors.Void.copy(alpha = 0.72f), fontSize = 13.sp) }
        CamIcon(CameraGlyph.NEXT, color = CamColors.Void)
    }
}
@Composable private fun UpdateSwitch() {
    if (!UpdateCheck.possible) return
    val context = LocalContext.current; var allowed by remember { mutableStateOf(UpdateCheck.allowed(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    SettingSwitch(stringResource(R.string.update_switch), UpdateCheck.enabled, glyph = CameraGlyph.RESTORE) { UpdateCheck.choose(context, it) }
    SettingNote(stringResource(R.string.update_note))
    if (UpdateCheck.enabled && !allowed && android.os.Build.VERSION.SDK_INT >= 33) SettingLink(stringResource(R.string.update_allow), CameraGlyph.FLAG) { ask.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
}

/** Everything the owner can decide, sorted by what it is about. */
internal enum class SettingsPart(val title: Int, val glyph: CameraGlyph, /** Longer words get more of the narrow row. */ val share: Float) { PHOTO(R.string.part_photo, CameraGlyph.CAMERA, 1.05f), VIDEO(R.string.part_video, CameraGlyph.FILM, 0.85f), GALLERY(R.string.part_gallery, CameraGlyph.ALBUMS, 0.95f), PRIVACY(R.string.part_privacy, CameraGlyph.LOCK, 1.3f), ABOUT(R.string.part_about, CameraGlyph.INFO, 0.85f) }
/** What the page can open besides itself. */
internal class SettingsWays(val requestAudio: () -> Unit = {}, val info: () -> Unit = {}, val feedback: () -> Unit = {}, val laboratory: () -> Unit = {}, val retained: () -> Unit = {}, val test: () -> Unit = {}, val modes: () -> Unit = {}, val storage: () -> Unit = {}, val welcome: () -> Unit = {}, val system: () -> Unit = {})

/** A page of its own instead of one long panel. It opens on the part that belongs to the mode in use. */
@Composable internal fun SettingsPage(model: CameraUiState, controller: CameraCoordinator, guides: Guides, openEv: (() -> Unit)?, ways: SettingsWays, first: SettingsPart = if (model.camera.mode == CameraMode.VIDEO) SettingsPart.VIDEO else SettingsPart.PHOTO, dismiss: () -> Unit) {
    var part by remember { mutableStateOf(first) }; val scrolls = remember { SettingsPart.entries.associateWith { ScrollState(0) } }; val close = stringResource(R.string.close_panel)
    val leave: (() -> Unit) -> () -> Unit = { way -> { dismiss(); way() } }
    Dialog(dismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(CamColors.Base).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
            // On a wide screen the parts stand beside their page, so that a phone lying down keeps its height for it.
            val beside = maxWidth >= 600.dp
            val body: @Composable () -> Unit = {
                Column(Modifier.fillMaxSize().clipToBounds().verticalScroll(checkNotNull(scrolls[part])).padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 24.dp).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)), horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(Modifier.widthIn(max = 620.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        UpdateCheck.available?.let { UpdateCard(it) }
                        when (part) { SettingsPart.PHOTO -> PhotoPart(model, controller, guides, openEv?.let(leave), ways, leave); SettingsPart.VIDEO -> VideoPart(model, controller, guides, openEv?.let(leave), ways, leave)
                            SettingsPart.GALLERY -> GalleryPart(model, ways, leave); SettingsPart.PRIVACY -> PrivacyPart(model, controller, ways); SettingsPart.ABOUT -> AboutPart(ways, leave) }
                    }
                }
            }
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 20.dp, end = 8.dp).background(CamColors.Base).zIndex(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.settings_title), Modifier.weight(1f).semantics { heading() }, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold)
                    CamIconButton(close, CameraGlyph.CLOSE, action = dismiss)
                }
                if (beside) Row(Modifier.weight(1f)) { Column(Modifier.width(192.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(4.dp)) { SettingsPart.entries.forEach { PartTab(it, it == part, true) { part = it } } }; Box(Modifier.weight(1f)) { body() } }
                else { Row(Modifier.fillMaxWidth().background(CamColors.Base).zIndex(1f).padding(horizontal = 8.dp).padding(bottom = 6.dp)) { SettingsPart.entries.forEach { PartTab(it, it == part, false, Modifier.weight(it.share)) { part = it } } }
                    HorizontalDivider(color = CamColors.Hairline); Box(Modifier.weight(1f)) { body() } }
            }
        }
    }
}
@Composable private fun PartTab(part: SettingsPart, active: Boolean, beside: Boolean, modifier: Modifier = Modifier, open: () -> Unit) {
    val name = stringResource(part.title); val ink = if (active) CamColors.Gold else CamColors.Secondary; val base = modifier.clip(RoundedCornerShape(14.dp)).selectable(active, role = Role.Tab, onClick = open).semantics(mergeDescendants = true) { contentDescription = name }
    if (beside) Row(base.fillMaxWidth().background(if (active) CamColors.Elevated else CamColors.Base).heightIn(min = 48.dp).padding(horizontal = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { CamIcon(part.glyph, Modifier.size(20.dp), ink); Text(name, Modifier.clearAndSetSemantics {}, color = if (active) CamColors.Ink else CamColors.Secondary, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    else Column(base.heightIn(min = 56.dp).padding(vertical = 6.dp), Arrangement.Center, Alignment.CenterHorizontally) { CamIcon(part.glyph, Modifier.size(22.dp), ink); Text(name, Modifier.padding(top = 4.dp).clearAndSetSemantics {}, color = ink, fontSize = badgeText(11, 1.1f), lineHeight = badgeText(14, 1.1f), fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

@Composable private fun PhotoPart(model: CameraUiState, controller: CameraCoordinator, guides: Guides, openEv: (() -> Unit)?, ways: SettingsWays, leave: (() -> Unit) -> () -> Unit) {
    val photo = model.camera.mode == CameraMode.PHOTO; val enabled = navigationEnabled(model) && model.camera.preview == PreviewLifecycle.ACTIVE; val wishes = model.wishes
    if (photo) SettingTiles(sharedTiles(model, controller, enabled, guides, openEv))
    else if (navigationEnabled(model)) SettingsCard { SettingLink(stringResource(R.string.part_photo_open), CameraGlyph.CAMERA, leave { controller.selectMode(CameraMode.PHOTO) }) }
    PhotoCard(model, controller, enabled)
    SettingsCard { SettingTitle(stringResource(R.string.style_label)); Spacer(Modifier.height(8.dp)); StyleRow(wishes.style, !model.captureInFlight) { style -> controller.wish { it.copy(style = style) } }; SettingNote(stringResource(R.string.style_note)) }
    if (photo && model.radiantOffered) SettingsCard { SettingSwitch(stringResource(R.string.radiant_switch), wishes.radiant, enabled, CameraGlyph.SUN, controller::setRadiant); SettingNote(stringResource(if (wishes.radiant && !model.radiantOn && enabled) R.string.radiant_refused else R.string.radiant_note)) }
    SettingsCard { SettingSwitch(stringResource(R.string.moment_switch), wishes.moment, glyph = CameraGlyph.SLOW) { on -> controller.wish { it.copy(moment = on) } }; SettingNote(stringResource(R.string.moment_note, com.precisioncam.app.media.Moments.MOST)) }
    if (photo && model.makersOffered.isNotEmpty()) MakerCard(model, controller)
    AidsCard(model, controller)
    if (android.os.Build.VERSION.SDK_INT >= 24) SettingsCard { SettingSwitch(stringResource(R.string.codes_switch), wishes.codes, glyph = CameraGlyph.CODE) { on -> controller.wish { it.copy(codes = on) } }; SettingNote(stringResource(R.string.codes_note)) }
    SettingsCard {
        if (model.choices.any { it.facing == Facing.FRONT }) SettingSwitch(stringResource(R.string.mirror_selfies_label), model.mirrorSelfies, glyph = CameraGlyph.MIRROR) { controller.setMirrorSelfies(it) }
        SettingSwitch(stringResource(R.string.click_switch), wishes.click, glyph = CameraGlyph.CAMERA) { on -> controller.wish { it.copy(click = on) } }
    }
    ControlsCard(model, controller, ways)
}
@Composable private fun VideoPart(model: CameraUiState, controller: CameraCoordinator, guides: Guides, openEv: (() -> Unit)?, ways: SettingsWays, leave: (() -> Unit) -> () -> Unit) {
    val video = model.camera.mode == CameraMode.VIDEO; val enabled = navigationEnabled(model) && model.camera.preview == PreviewLifecycle.ACTIVE
    if (video) SettingTiles(sharedTiles(model, controller, enabled, guides, openEv))
    else SettingsCard { SettingNote(stringResource(R.string.part_video_note)); if (navigationEnabled(model)) SettingLink(stringResource(R.string.part_video_open), CameraGlyph.FILM, leave { controller.selectMode(CameraMode.VIDEO) }) }
    if (video) VideoCard(model, controller, enabled, ways.requestAudio)
    if (android.os.Build.VERSION.SDK_INT >= 29) BatteryCard()
    ControlsCard(model, controller, ways)
}
@Composable private fun BatteryCard() = SettingsCard { val context = LocalContext.current; val queue = remember { VideoFinishQueue.of(context) }; var on by remember { mutableStateOf(queue.onlyCharging) }
    SettingSwitch(stringResource(R.string.charging_switch), on, glyph = CameraGlyph.FILM) { on = it; queue.onlyCharging = it }; SettingNote(stringResource(R.string.charging_note)) }
@Composable private fun AidsCard(model: CameraUiState, controller: CameraCoordinator) = SettingsCard { SettingTitle(stringResource(R.string.aids_title)); SettingNote(stringResource(R.string.aids_note))
    for (aid in ProAid.entries) SettingSwitch(stringResource(aidName(aid)), aid in model.wishes.aids) { controller.wish { it.copy(aids = turned(it.aids, aid)) } } }
/** The same in every mode, so it stands in both parts. */
@Composable private fun ControlsCard(model: CameraUiState, controller: CameraCoordinator, ways: SettingsWays) = SettingsCard {
    SettingChoice(stringResource(R.string.volume_keys), VolumeKeys.entries, model.volumeKeys, { stringResource(when (it) { VolumeKeys.SHUTTER -> R.string.volume_keys_shutter; VolumeKeys.ZOOM -> R.string.volume_keys_zoom; VolumeKeys.SOUND -> R.string.volume_keys_sound }) }, true) { controller.setVolumeKeys(it) }
    SettingSwitch(stringResource(R.string.keep_setup), model.keepSetup, glyph = CameraGlyph.RESTORE) { controller.setKeepSetup(it) }
    SettingNote(stringResource(R.string.keep_setup_note))
    SettingLink(stringResource(R.string.band_title), CameraGlyph.GRID, ways.modes)
}
@Composable private fun GalleryPart(model: CameraUiState, ways: SettingsWays, leave: (() -> Unit) -> () -> Unit) {
    val context = LocalContext.current; val notes = remember { MediaNotes.of(context) }; val reader = remember { LibraryReader.of(context) }; var days by remember { mutableIntStateOf(notes.tidyDays) }; var reading by remember { mutableStateOf(reader.on) }
    if (model.retained.isNotEmpty() || model.recording.retained.isNotEmpty()) SettingsCard { SettingLink(if (model.retained.isNotEmpty()) pluralStringResource(R.plurals.unexported_count, model.retained.size, model.retained.size) else stringResource(R.string.video_private_media), CameraGlyph.ARCHIVE, leave(ways.retained)) }
    SettingsCard { SettingLink(stringResource(R.string.storage_title), CameraGlyph.DISK, leave(ways.storage)); SettingNote(stringResource(R.string.part_storage_note)) }
    SettingsCard { val never = stringResource(R.string.storage_never); SettingChoice(stringResource(R.string.storage_tidy), listOf(0, 7, 30), days, { if (it == 0) never else pluralStringResource(R.plurals.storage_days, it, it) }, true) { days = it; notes.tidyDays = it }; SettingNote(stringResource(R.string.storage_tidy_note)) }
    SettingsCard { SettingSwitch(stringResource(R.string.people_switch), reading, glyph = CameraGlyph.PEOPLE) { reading = it; reader.turn(it) }; SettingNote(stringResource(R.string.people_private)) }
}
@Composable private fun PrivacyPart(model: CameraUiState, controller: CameraCoordinator, ways: SettingsWays) {
    SettingsCard { SettingTitle(stringResource(R.string.privacy_title)); SettingNote(stringResource(R.string.privacy_note)) }
    if (UpdateCheck.possible) SettingsCard { UpdateSwitch() }
    // Asked for at the moment it is wanted. A no leaves the switch off and says where that can be changed.
    val context = LocalContext.current; var denied by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { denied = !Whereabouts.allowed(context); if (!denied) { controller.wish { it.copy(place = true) }; controller.placed() } }
    SettingsCard { SettingSwitch(stringResource(R.string.place_switch), model.wishes.place && Whereabouts.allowed(context), glyph = CameraGlyph.PLACE) { on -> denied = false
        if (!on) controller.wish { it.copy(place = false) } else if (Whereabouts.allowed(context)) { controller.wish { it.copy(place = true) }; controller.placed() } else ask.launch(Whereabouts.asked) }
        SettingNote(stringResource(if (denied) R.string.place_denied else R.string.place_note)) }
    SettingsCard { SettingLink(stringResource(R.string.privacy_system), CameraGlyph.LOCK, ways.system); SettingNote(stringResource(R.string.privacy_system_note)) }
}
@Composable private fun AboutPart(ways: SettingsWays, leave: (() -> Unit) -> () -> Unit) {
    val context = LocalContext.current
    SettingsCard { SettingTitle(stringResource(R.string.app_name)); SettingNote(stringResource(R.string.about_version, BuildConfig.VERSION_NAME.substringBefore('-')))
        SettingLink(stringResource(R.string.about_site), CameraGlyph.NEXT) { runCatching { context.startActivity(UpdateCheck.page()) } }
        SettingLink(stringResource(R.string.about_welcome), CameraGlyph.SPARK, leave(ways.welcome)) }
    SettingsCard {
        SettingLink(stringResource(R.string.phone_test), CameraGlyph.SPARK, leave(ways.test))
        SettingLink(stringResource(R.string.technical_info), CameraGlyph.INFO, leave(ways.info))
        SettingLink(stringResource(R.string.feedback_title), CameraGlyph.FLAG, leave(ways.feedback))
        if (BuildConfig.EXPERIMENTAL_BUILD) SettingLink(stringResource(R.string.lab_settings), CameraGlyph.SPARK, leave(ways.laboratory))
    }
}
