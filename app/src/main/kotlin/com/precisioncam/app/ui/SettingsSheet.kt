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
import com.precisioncam.app.BuildConfig
import com.precisioncam.app.R
import com.precisioncam.app.UpdateCheck
import com.precisioncam.app.camera.CameraCoordinator
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.core.camera.*
import com.precisioncam.app.camera.VolumeKeys
import com.precisioncam.core.device.Facing
import com.precisioncam.core.device.Feature
import com.precisioncam.core.processing.PhotoProfile
import com.precisioncam.core.video.QualitySelectionReason
import com.precisioncam.core.video.Steadiness
import com.precisioncam.core.video.SteadyChoice

/** Things that belong together share one surface. */
@Composable private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(CamMetrics.CardRadius)).background(CamColors.Container).animateContentSize().padding(horizontal = 16.dp, vertical = 6.dp), content = content)

@Composable private fun SettingTitle(text: String) = Text(text, Modifier.padding(top = 10.dp), color = CamColors.Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
@Composable private fun SettingNote(text: String) = Text(text, Modifier.padding(bottom = 8.dp), color = CamColors.Secondary, fontSize = 12.sp, lineHeight = 17.sp)

/** One choice out of a few. They share the width while they fit; many of them go on in the next line. */
@Composable private fun <T> SettingChoice(title: String, choices: List<T>, chosen: T, name: @Composable (T) -> String, enabled: Boolean, offered: (T) -> Boolean = { true }, choose: (T) -> Unit) {
    SettingTitle(title)
    val perRow = if (LocalDensity.current.fontScale > 1.4f) 2 else if (choices.size <= 4) choices.size.coerceAtLeast(1) else 4
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp).semantics { contentDescription = title }) {
        choices.chunked(perRow).forEach { line ->
            val at = line.indexOf(chosen); val place by animateFloatAsState(at.coerceAtLeast(0).toFloat(), spring(dampingRatio = 0.85f, stiffness = 700f), label = "Choice")
            Row(Modifier.fillMaxWidth().drawBehind {
                val inset = 5.dp.toPx(); val gap = 2.dp.toPx(); val part = size.width / perRow; val high = size.height - 2 * inset; val round = CornerRadius(12.dp.toPx())
                drawRoundRect(CamColors.Elevated, Offset(0f, inset), Size(part * line.size, high), round)
                if (at >= 0) drawRoundRect(CamColors.Muted, Offset(part * place + gap, inset + gap), Size(part - 2 * gap, high - 2 * gap), CornerRadius(10.dp.toPx()))
            }) {
                line.forEach { value -> val active = value == chosen; val usable = enabled && offered(value)
                    val ink by animateColorAsState(if (active) CamColors.Ink else if (offered(value)) CamColors.Secondary else CamColors.Muted, label = "Choice ink")
                    Box(Modifier.weight(1f).heightIn(min = 48.dp).selectable(active, interactionSource = null, indication = null, enabled = usable, role = Role.RadioButton) { if (!active) choose(value) }, contentAlignment = Alignment.Center) {
                        Text(name(value), Modifier.padding(horizontal = 6.dp), color = ink, fontSize = 13.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (line.size < perRow) Spacer(Modifier.weight((perRow - line.size).toFloat()))
            }
        }
    }
}

@Composable private fun SettingSwitch(label: String, checked: Boolean, enabled: Boolean = true, glyph: CameraGlyph? = null, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(enabled = enabled) { change(!checked) }.clearAndSetSemantics {
        contentDescription = label; role = Role.Switch; toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
        if (enabled) onClick { change(!checked); true } else disabled()
    }, verticalAlignment = Alignment.CenterVertically) {
        if (glyph != null) { CamIcon(glyph, Modifier.size(22.dp)); Spacer(Modifier.width(14.dp)) }
        Text(label, Modifier.weight(1f).padding(vertical = 8.dp), fontSize = 15.sp, lineHeight = 20.sp)
        Spacer(Modifier.width(12.dp)); Switch(checked, null, enabled = enabled)
    }
}

@Composable private fun SettingLink(label: String, glyph: CameraGlyph, open: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button, onClick = open), verticalAlignment = Alignment.CenterVertically) {
        CamIcon(glyph, Modifier.size(22.dp)); Spacer(Modifier.width(14.dp))
        Text(label, Modifier.weight(1f).padding(vertical = 8.dp), fontSize = 15.sp, lineHeight = 20.sp)
        CamIcon(CameraGlyph.NEXT, Modifier.size(16.dp), CamColors.Secondary)
    }
}

/** [title] is what a screen reader says; [short] fits below the icon. */
internal class Tile(val title: String, val short: String, val state: String, val active: Boolean, val glyph: CameraGlyph, val enabled: Boolean = true, val touch: () -> Unit)
/** What is changed often, one touch each: the icon says what it is, the word below says how it stands. */
@Composable internal fun SettingTiles(tiles: List<Tile>, most: Int = if (tiles.size == 4) 4 else 3, /** For a panel that must not hide the picture. */ low: Boolean = false) {
    val perRow = if (LocalDensity.current.fontScale > 1.4f) 2 else most
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(perRow).forEach { line -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            line.forEach { tile -> val back by animateColorAsState(if (tile.active) CamColors.Gold else CamColors.Container, label = "Tile"); val ink = (if (tile.active) CamColors.Void else CamColors.Ink).copy(alpha = if (tile.enabled) 1f else 0.4f)
                Column(Modifier.weight(1f).fillMaxHeight().heightIn(min = if (low) 72.dp else 88.dp).clip(RoundedCornerShape(CamMetrics.CardRadius)).background(back).clickable(enabled = tile.enabled, onClick = tile.touch)
                    .clearAndSetSemantics { contentDescription = tile.title; stateDescription = tile.state; role = Role.Button; if (tile.enabled) onClick { tile.touch(); true } else disabled() }
                    .padding(horizontal = if (low) 3.dp else 6.dp, vertical = if (low) 8.dp else 11.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                    CamIcon(tile.glyph, Modifier.size(24.dp), ink); Spacer(Modifier.height(if (low) 5.dp else 7.dp))
                    Text(tile.short, color = ink, fontSize = badgeText(12, 1.6f), lineHeight = badgeText(15, 1.6f), fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (tile.state.isNotEmpty()) Text(tile.state, color = ink.copy(alpha = ink.alpha * 0.72f), fontSize = 11.sp, lineHeight = 14.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                } }
            repeat(perRow - line.size) { Spacer(Modifier.weight(1f)) }
        } }
    }
}

/** What the quick bar and the settings both offer, one touch each. */
@Composable internal fun sharedTiles(model: CameraUiState, controller: CameraCoordinator, enabled: Boolean, guides: Guides, openEv: (() -> Unit)?): List<Tile> {
    val photo = model.camera.mode == CameraMode.PHOTO
    val on = stringResource(R.string.settings_on); val off = stringResource(R.string.settings_off); val onShe = stringResource(R.string.settings_on_she); val offShe = stringResource(R.string.settings_off_she)
    return buildList {
        if (model.flashOffered)
            add(Tile(stringResource(R.string.flash_label), stringResource(R.string.flash_label), stringResource(when (model.flash) { FlashSetting.OFF -> R.string.flash_option_off; FlashSetting.AUTO -> R.string.flash_option_auto; FlashSetting.ON -> R.string.flash_option_on }), model.flash != FlashSetting.OFF,
                when (model.flash) { FlashSetting.OFF -> CameraGlyph.FLASH_OFF; FlashSetting.AUTO -> CameraGlyph.FLASH_AUTO; FlashSetting.ON -> CameraGlyph.FLASH }, enabled && !model.torchOn) { controller.selectFlash(FlashSetting.entries[(model.flash.ordinal + 1) % FlashSetting.entries.size]) })
        if (photo) add(Tile(stringResource(R.string.timer_label), stringResource(R.string.settings_timer), if (model.selfTimer == SelfTimer.OFF) off else stringResource(R.string.timer_seconds, model.selfTimer.seconds), model.selfTimer != SelfTimer.OFF, CameraGlyph.TIMER) {
            controller.setSelfTimer(SelfTimer.entries[(model.selfTimer.ordinal + 1) % SelfTimer.entries.size]) })
        if (torchAvailable(model)) add(Tile(stringResource(R.string.torch_label), stringResource(R.string.torch_label), if (model.torchOn) onShe else offShe, model.torchOn, CameraGlyph.TORCH, enabled) { controller.toggleTorch() })
        // Thirds, then the cross, then nothing again.
        add(Tile(stringResource(R.string.grid_label), stringResource(R.string.settings_grid), if (!guides.grid) offShe else stringResource(if (guides.cross) R.string.grid_cross else R.string.grid_thirds), guides.grid, CameraGlyph.GRID) {
            when { !guides.grid -> { guides.setCross(false); guides.setGrid(true) }; !guides.cross -> guides.setCross(true); else -> { guides.setGrid(false); guides.setCross(false) } } })
        guides.setLevel?.let { set -> add(Tile(stringResource(R.string.level_label), stringResource(R.string.settings_level), if (guides.level) on else off, guides.level, CameraGlyph.WIDE) { set(!guides.level) }) }
        if (openEv != null) add(Tile(stringResource(R.string.ev_control), stringResource(R.string.settings_exposure), if (model.ev > 0) "+${model.ev}" else "${model.ev}", model.ev != 0, CameraGlyph.SUN, enabled) { openEv() })
    }
}

/** Only the rear camera is expected to see wider than 1×. */
private fun widelyMissing(model: CameraUiState): Boolean { val token = model.camera.generation ?: return false; val zoom = model.capabilities?.controls?.zoom?.availableFor(token) ?: return false
    return model.capabilities.facing == Facing.BACK && model.wideLens == null && model.lensScale == 1f && model.shownMode in setOf(CameraMode.PHOTO, CameraMode.PRO_PHOTO, CameraMode.NIGHT) && zoom.minRatio >= 0.95 }

@Composable private fun PhotoCard(model: CameraUiState, controller: CameraCoordinator, enabled: Boolean) = SettingsCard {
    val ordinary = model.photoDimensions?.let(model::kept)
    val sizes = listOf<ResolutionOption?>(null) + model.resolutionOptions
    if (ordinary != null || model.resolutionOptions.isNotEmpty()) SettingChoice(stringResource(R.string.resolution_label), if (ordinary == null) sizes.drop(1) else sizes, model.resolution, { "${it?.size?.let(model::kept) ?: ordinary} MP" }, enabled) { controller.selectResolution(it) }
    val withheld = model.withheldMegapixels
    SettingNote(if (withheld != null) stringResource(R.string.resolution_withheld, withheld) else stringResource(if (model.resolutionOptions.isEmpty()) R.string.resolution_only else R.string.resolution_note))
    if (widelyMissing(model)) SettingNote(stringResource(R.string.wide_missing))
    if (model.shownMode != CameraMode.DOCUMENT) {
        SettingChoice(stringResource(R.string.format_label), PhotoFormat.entries, model.format, { formatName(it) }, !model.captureInFlight && model.countdown == null) { controller.selectFormat(it) }
        SettingNote(stringResource(R.string.format_note))
    }
    SettingChoice(stringResource(R.string.profile_label), photoProfiles, photoProfiles.first { it.first == model.profile }, { stringResource(it.second) }, true) { controller.selectProfile(it.first) }
    SettingNote(stringResource(when (model.profile) { PhotoProfile.NATURAL -> R.string.profile_natural_note; PhotoProfile.PRECISION_ADAPTIVE -> R.string.profile_adaptive_note; PhotoProfile.MAXIMUM_QUALITY -> R.string.profile_maximum_note }))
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
    }
    SettingsCard { SettingSwitch(stringResource(R.string.video_record_audio), video.audioRequested, enabled, if (video.audioRequested) CameraGlyph.MIC else CameraGlyph.MIC_OFF) { if (it) requestAudio() else controller.setVideoAudio(false) } }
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

/** There is a newer version: the page to download it is one touch away. */
@Composable private fun UpdateCard(version: String) {
    val context = LocalContext.current; val title = stringResource(R.string.update_available, version); val open = { runCatching { context.startActivity(UpdateCheck.page()) }; Unit }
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

@Composable internal fun UnifiedSettingsSheet(model: CameraUiState, controller: CameraCoordinator,
    guides: Guides, openEv: (() -> Unit)?, requestAudio: () -> Unit,
    info: () -> Unit, feedback: () -> Unit, laboratory: () -> Unit, retained: () -> Unit, dismiss: () -> Unit, test: () -> Unit = {}) {
    val enabled = navigationEnabled(model) && model.camera.preview == PreviewLifecycle.ACTIVE
    val photo = model.camera.mode == CameraMode.PHOTO
    val tiles = sharedTiles(model, controller, enabled, guides, openEv?.let { open -> { dismiss(); open() } })
    TacticalSheet(stringResource(R.string.quick_settings), dismiss) {
        UpdateCheck.available?.let { UpdateCard(it) }
        SettingTiles(tiles)
        if (photo) PhotoCard(model, controller, enabled) else VideoCard(model, controller, enabled, requestAudio)
        if (photo && model.makersOffered.isNotEmpty()) MakerCard(model, controller)
        SettingsCard {
            if (photo && model.choices.any { it.facing == Facing.FRONT }) SettingSwitch(stringResource(R.string.mirror_selfies_label), model.mirrorSelfies, glyph = CameraGlyph.MIRROR) { controller.setMirrorSelfies(it) }
            if (model.retained.isNotEmpty() || model.recording.retained.isNotEmpty())
                SettingLink(if (photo && model.retained.isNotEmpty()) pluralStringResource(R.plurals.unexported_count, model.retained.size, model.retained.size) else stringResource(R.string.video_private_media), CameraGlyph.ARCHIVE) { dismiss(); retained() }
            SettingChoice(stringResource(R.string.volume_keys), VolumeKeys.entries, model.volumeKeys, { stringResource(when (it) { VolumeKeys.SHUTTER -> R.string.volume_keys_shutter; VolumeKeys.ZOOM -> R.string.volume_keys_zoom; VolumeKeys.SOUND -> R.string.volume_keys_sound }) }, true) { controller.setVolumeKeys(it) }
            SettingSwitch(stringResource(R.string.keep_setup), model.keepSetup, glyph = CameraGlyph.RESTORE) { controller.setKeepSetup(it) }
            SettingNote(stringResource(R.string.keep_setup_note))
            UpdateSwitch()
            SettingLink(stringResource(R.string.phone_test), CameraGlyph.SPARK) { dismiss(); test() }
            SettingLink(stringResource(R.string.technical_info), CameraGlyph.INFO) { dismiss(); info() }
            SettingLink(stringResource(R.string.feedback_title), CameraGlyph.FLAG) { dismiss(); feedback() }
            if (BuildConfig.EXPERIMENTAL_BUILD) SettingLink(stringResource(R.string.lab_settings), CameraGlyph.SPARK) { dismiss(); laboratory() }
        }
    }
}
