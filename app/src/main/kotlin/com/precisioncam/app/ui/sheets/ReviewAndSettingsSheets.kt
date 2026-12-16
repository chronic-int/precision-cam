package com.precisioncam.app.ui.sheets

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.precisioncam.app.R
import com.precisioncam.app.camera.AspectRatioOption
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.app.camera.GridOverlayMode
import com.precisioncam.app.camera.UserPreferences
import com.precisioncam.app.media.MediaRepository
import com.precisioncam.app.ui.theme.PrecisionCamColors
import com.precisioncam.app.ui.theme.PrecisionCamType
import com.precisioncam.core.media.MediaKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ReviewSheet(
    uiState: CameraUiState,
    mediaRepository: MediaRepository,
    onOpenPhotoPicker: () -> Unit,
    onShareUri: (String, MediaKind) -> Unit,
    onExportRetainedToken: (String) -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)

    var selectedIndex by remember(uiState.recentCaptures.size) { mutableIntStateOf(0) }
    val selected = uiState.recentCaptures.getOrNull(selectedIndex)
    var previewBitmap by remember(selected?.mediaUri?.value, selected?.retainedToken) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(selected?.mediaUri?.value, selected?.retainedToken) {
        val uriStr = selected?.mediaUri?.value
        val retainedTok = selected?.retainedToken
        previewBitmap = if (uriStr != null && selected.kind == MediaKind.PHOTO) {
            withContext(Dispatchers.IO) {
                mediaRepository.loadThumbnailBitmap(uriStr.toUri(), 1080)
            }
        } else if (retainedTok != null && selected.kind == MediaKind.PHOTO) {
            withContext(Dispatchers.IO) {
                mediaRepository.loadRetainedThumbnailBitmap(retainedTok, 1080)
            }
        } else {
            null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PrecisionCamColors.PureBlack)
            .safeDrawingPadding()
            .navigationBarsPadding()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
            .testTag("review_sheet"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "LOCAL CAPTURE REVIEW",
                    style = PrecisionCamType.TelemetryLabel,
                    color = PrecisionCamColors.OpticalGold,
                )
                Text(
                    text = stringResource(R.string.sheet_review_title),
                    style = PrecisionCamType.DisplayHero,
                    color = PrecisionCamColors.InkPrimary,
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(48.dp).testTag("close_review_sheet"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.cd_close_sheet),
                    tint = PrecisionCamColors.InkPrimary,
                )
            }
        }

        // Unexported Private Retained Captures Section
        if (uiState.privateInventory.retained.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(PrecisionCamColors.AccentOverride.copy(alpha = 0.12f))
                    .border(1.dp, PrecisionCamColors.AccentOverride, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Inventory2,
                        contentDescription = null,
                        tint = PrecisionCamColors.AccentOverride,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Private App Storage (${uiState.privateInventory.retained.size} unexported)",
                        style = PrecisionCamType.TitleMode,
                        color = PrecisionCamColors.AccentOverride,
                    )
                }
                Text(
                    text = "These captures were retained in private app storage because shared gallery storage was unavailable. Export them to permanent device storage before uninstalling.",
                    style = PrecisionCamType.BodyCaption,
                    color = PrecisionCamColors.InkSecondary,
                )
                uiState.privateInventory.retained.forEach { rec ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${rec.kind.name} · ${rec.token}",
                            style = PrecisionCamType.TelemetryValue,
                            color = PrecisionCamColors.InkPrimary,
                        )
                        Button(
                            onClick = { onExportRetainedToken(rec.token) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PrecisionCamColors.AccentOverride,
                                contentColor = PrecisionCamColors.SurfaceBase,
                            ),
                            modifier = Modifier.testTag("export_retained_${rec.token}"),
                        ) {
                            Text(stringResource(R.string.action_export_saf))
                        }
                    }
                }
            }
        }

        // Active Capture Preview & EXIF Readout
        if (selected != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(PrecisionCamColors.SurfaceElevated)
                    .border(1.dp, PrecisionCamColors.BorderHairline, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (previewBitmap != null) {
                    Image(
                        bitmap = previewBitmap!!.asImageBitmap(),
                        contentDescription = "Captured photograph preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (selected.kind == MediaKind.VIDEO) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Videocam,
                            contentDescription = null,
                            tint = PrecisionCamColors.AccentVerified,
                            modifier = Modifier.size(48.dp),
                        )
                        Text(
                            text = if (selected.hasAudio == true) "Video Clip (Audio Track)" else "Silent Video Clip",
                            style = PrecisionCamType.TitleMode,
                            color = PrecisionCamColors.InkPrimary,
                        )
                    }
                } else {
                    Text(
                        text = "Retained Private Capture",
                        style = PrecisionCamType.BodyCaption,
                        color = PrecisionCamColors.AccentOverride,
                    )
                }
            }

            // Metadata & EXIF Telemetry Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(PrecisionCamColors.SurfaceElevated)
                    .border(1.dp, PrecisionCamColors.BorderHairline, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val timeStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(selected.timestampMillis))
                Text(
                    text = "OPTICAL TELEMETRY & PROVENANCE",
                    style = PrecisionCamType.TelemetryLabel,
                    color = PrecisionCamColors.InkSecondary,
                )
                KeyValueRow("Timestamp", timeStr)
                KeyValueRow("Kind", selected.kind.name)
                selected.applied?.let { ap ->
                    KeyValueRow("Applied Profile", ap.profile.name)
                }
                if (selected.exifSummary.resolutionText.isNotBlank()) {
                    KeyValueRow("Resolution", selected.exifSummary.resolutionText)
                }
                selected.exifSummary.isoText?.let { KeyValueRow("ISO", it) }
                selected.exifSummary.exposureText?.let { KeyValueRow("Shutter", it) }
                selected.exifSummary.apertureText?.let { KeyValueRow("Aperture", it) }
                selected.exifSummary.focalLengthText?.let { KeyValueRow("Focal Length", it) }
                KeyValueRow("Location / GPS", "Stripped (Privacy Default)")
                KeyValueRow(
                    "Publication",
                    if (selected.mediaUri != null) "Published to MediaStore" else "Retained Privately",
                )
            }

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                selected.mediaUri?.let { uri ->
                    Button(
                        onClick = { onShareUri(uri.value, selected.kind) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrecisionCamColors.AccentVerified,
                            contentColor = PrecisionCamColors.SurfaceBase,
                        ),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("share_capture_button"),
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(stringResource(R.string.action_share_media), style = PrecisionCamType.TitleMode)
                    }
                }
                OutlinedButton(
                    onClick = onOpenPhotoPicker,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("open_photo_picker_button"),
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = PrecisionCamColors.InkPrimary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(stringResource(R.string.action_open_photo_picker), style = PrecisionCamType.BodyCaption, color = PrecisionCamColors.InkPrimary)
                }
            }

            // Session Strip
            if (uiState.recentCaptures.size > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    uiState.recentCaptures.forEachIndexed { idx, item ->
                        val active = idx == selectedIndex
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) PrecisionCamColors.SurfaceContainer else PrecisionCamColors.SurfaceElevated)
                                .border(
                                    1.dp,
                                    if (active) PrecisionCamColors.AccentVerified else PrecisionCamColors.BorderHairline,
                                    RoundedCornerShape(8.dp),
                                )
                                .clickable { selectedIndex = idx }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = "#${idx + 1} ${item.kind.name}",
                                style = PrecisionCamType.TelemetryValue,
                                color = if (active) PrecisionCamColors.AccentVerified else PrecisionCamColors.InkSecondary,
                            )
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(PrecisionCamColors.SurfaceElevated)
                    .border(1.dp, PrecisionCamColors.BorderHairline, RoundedCornerShape(12.dp))
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.PhotoLibrary,
                    contentDescription = null,
                    tint = PrecisionCamColors.InkSecondary,
                    modifier = Modifier.size(40.dp),
                )
                Text(
                    text = "No captures in this session yet",
                    style = PrecisionCamType.TitleMode,
                    color = PrecisionCamColors.InkPrimary,
                )
                Text(
                    text = "Captured photos and videos will appear here with full optical EXIF telemetry and verified publication provenance.",
                    style = PrecisionCamType.BodyCaption,
                    color = PrecisionCamColors.InkSecondary,
                )
                Button(
                    onClick = onOpenPhotoPicker,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrecisionCamColors.AccentVerified,
                        contentColor = PrecisionCamColors.SurfaceBase,
                    ),
                    modifier = Modifier.height(48.dp).testTag("empty_open_photo_picker_button"),
                ) {
                    Text(stringResource(R.string.action_open_photo_picker), style = PrecisionCamType.TitleMode)
                }
            }
        }
    }
}

@Composable
fun SettingsSheet(
    uiState: CameraUiState,
    diagnosticJson: String,
    onUpdatePreferences: ((UserPreferences) -> UserPreferences) -> Unit,
    onExportDiagnosticReport: () -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)

    val prefs = uiState.preferences
    val caps = uiState.capabilities
    val gen = uiState.cameraState.generation

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PrecisionCamColors.PureBlack)
            .safeDrawingPadding()
            .navigationBarsPadding()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
            .testTag("settings_sheet"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "PRECISION CAM INSTRUMENT",
                    style = PrecisionCamType.TelemetryLabel,
                    color = PrecisionCamColors.OpticalGold,
                )
                Text(
                    text = stringResource(R.string.sheet_settings_title),
                    style = PrecisionCamType.DisplayHero,
                    color = PrecisionCamColors.InkPrimary,
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(48.dp).testTag("close_settings_sheet"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.cd_close_sheet),
                    tint = PrecisionCamColors.InkPrimary,
                )
            }
        }

        // Local-Only Privacy Banner
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(PrecisionCamColors.SurfaceContainer)
                .border(1.dp, PrecisionCamColors.BorderStrong, RoundedCornerShape(10.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = PrecisionCamColors.AccentPrecision,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.privacy_assurance_badge),
                style = PrecisionCamType.BodyCaption,
                color = PrecisionCamColors.AccentVerified,
            )
        }

        // Instrument Preferences Section
        SettingsSectionCard(title = "OPTICAL VIEWFINDER & CAPTURE") {
            SettingsToggleRow(
                label = "Electronic Spirit Level",
                description = "Hardware gravity horizon indicator in viewfinder",
                checked = prefs.spiritLevelEnabled,
                onCheckedChange = { v -> onUpdatePreferences { it.copy(spiritLevelEnabled = v) } },
                testTag = "pref_spirit_level",
            )
            HorizontalDivider(color = PrecisionCamColors.BorderHairline)
            SettingsToggleRow(
                label = "Live Luminance Histogram",
                description = "Real-time Y-plane brightness curve (pauses in Video or Severe thermal)",
                checked = prefs.histogramEnabled,
                onCheckedChange = { v -> onUpdatePreferences { it.copy(histogramEnabled = v) } },
                testTag = "pref_histogram",
            )
            HorizontalDivider(color = PrecisionCamColors.BorderHairline)
            SettingsToggleRow(
                label = "Save Mirrored Selfies",
                description = "Off saves true un-flipped orientation so text reads naturally",
                checked = prefs.saveMirroredSelfies,
                onCheckedChange = { v -> onUpdatePreferences { it.copy(saveMirroredSelfies = v) } },
                testTag = "pref_mirror_selfies",
            )
            HorizontalDivider(color = PrecisionCamColors.BorderHairline)
            SettingsToggleRow(
                label = "Tactile Haptics",
                description = "Hardware haptic ticks for shutter, acquisition, and optical detents",
                checked = prefs.hapticsEnabled,
                onCheckedChange = { v -> onUpdatePreferences { it.copy(hapticsEnabled = v) } },
                testTag = "pref_haptics",
            )
            HorizontalDivider(color = PrecisionCamColors.BorderHairline)

            // Framing Grid Selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Framing Grid", style = PrecisionCamType.BodyPrimary, color = PrecisionCamColors.InkPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GridOverlayMode.entries.forEach { mode ->
                        val active = prefs.gridMode == mode
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) PrecisionCamColors.AccentVerified else PrecisionCamColors.SurfaceBase)
                                .border(1.dp, PrecisionCamColors.BorderHairline, RoundedCornerShape(8.dp))
                                .clickable { onUpdatePreferences { it.copy(gridMode = mode) } }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = mode.label,
                                style = PrecisionCamType.BodyCaption,
                                color = if (active) PrecisionCamColors.SurfaceBase else PrecisionCamColors.InkPrimary,
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = PrecisionCamColors.BorderHairline)

            // Aspect Ratio & Video Resolution
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Photo Aspect Ratio", style = PrecisionCamType.BodyPrimary, color = PrecisionCamColors.InkPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AspectRatioOption.entries.forEach { ar ->
                        val active = prefs.aspectRatio == ar
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) PrecisionCamColors.AccentVerified else PrecisionCamColors.SurfaceBase)
                                .border(1.dp, PrecisionCamColors.BorderHairline, RoundedCornerShape(8.dp))
                                .clickable { onUpdatePreferences { it.copy(aspectRatio = ar) } }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = ar.label,
                                style = PrecisionCamType.TelemetryValue,
                                color = if (active) PrecisionCamColors.SurfaceBase else PrecisionCamColors.InkPrimary,
                            )
                        }
                    }
                }
            }

            // Verified Video Profiles
            val videoHeights = caps?.videoProfiles
                ?.mapNotNull { profile ->
                    profile.configuration.streams.firstOrNull { it.role == com.precisioncam.core.device.StreamRole.VIDEO }?.height
                }
                ?.distinct()
                ?.sortedDescending()
                .orEmpty()
            if (videoHeights.isNotEmpty()) {
                HorizontalDivider(color = PrecisionCamColors.BorderHairline)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Verified SDR Video Resolution", style = PrecisionCamType.BodyPrimary, color = PrecisionCamColors.InkPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        videoHeights.forEach { h ->
                            val active = prefs.preferredVideoHeight == h
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) PrecisionCamColors.AccentVerified else PrecisionCamColors.SurfaceBase)
                                    .border(1.dp, PrecisionCamColors.BorderHairline, RoundedCornerShape(8.dp))
                                    .clickable { onUpdatePreferences { it.copy(preferredVideoHeight = h) } }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = if (h >= 2160) "4K" else "${h}p",
                                    style = PrecisionCamType.TelemetryValue,
                                    color = if (active) PrecisionCamColors.SurfaceBase else PrecisionCamColors.InkPrimary,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Live Verified Hardware Capabilities Section
        SettingsSectionCard(title = "LIVE VERIFIED HARDWARE CAPABILITIES") {
            KeyValueRow("Thermal Telemetry", uiState.thermalState.name)
            KeyValueRow("Cameras Discovered", "${uiState.discoveredCameras.size}")
            if (caps != null && gen != null) {
                KeyValueRow("Active Facing", caps.facing.name)
                KeyValueRow("Hardware Level (Info Only)", caps.hardwareLevel.name)
                KeyValueRow("Session Generation", "#${gen.number}")
                caps.controls.zoom?.availableFor(gen)?.let { z ->
                    KeyValueRow("Zoom Ratio Bounds", String.format(Locale.US, "%.1fx – %.1fx", z.minRatio, z.maxRatio))
                }
                caps.controls.focus?.availableFor(gen)?.let { f ->
                    KeyValueRow("Focus System", "${f.type.name} (Tap AF: ${f.supportsTapAf})")
                }
                caps.controls.exposureCompensation?.availableFor(gen)?.let { e ->
                    KeyValueRow("EV Range", "${e.minIndex}..${e.maxIndex} (step ${e.step.numerator}/${e.step.denominator})")
                }
                caps.controls.manualExposure?.availableFor(gen)?.let { m ->
                    KeyValueRow("Manual ISO Range", "${m.minIso} – ${m.maxIso}")
                }
                HorizontalDivider(color = PrecisionCamColors.BorderHairline)
                caps.features.forEach { (feature, evidence) ->
                    KeyValueRow(feature.name, evidence.support.name)
                }
            } else {
                Text(
                    text = "Grant camera permission to inspect live hardware capabilities.",
                    style = PrecisionCamType.BodyCaption,
                    color = PrecisionCamColors.InkSecondary,
                )
            }
        }

        // Redacted v0.2 Diagnostic Export
        SettingsSectionCard(title = "REDACTED DIAGNOSTIC REPORT (SCHEMA v0.2)") {
            Text(
                text = "Contains coarse camera capability status, stream sizes, thermal category, and fallback reasons. Strictly excludes EXIF, GPS, serials, processNonce, raw camera IDs, and images.",
                style = PrecisionCamType.BodyCaption,
                color = PrecisionCamColors.InkSecondary,
            )
            var expandDiagnostics by remember { mutableStateOf(false) }
            val previewJson = if (expandDiagnostics || diagnosticJson.length <= 900) {
                diagnosticJson
            } else {
                diagnosticJson.take(900) + "\n… (tap to expand full report)"
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(PrecisionCamColors.SurfaceBase)
                    .border(1.dp, PrecisionCamColors.BorderHairline, RoundedCornerShape(8.dp))
                    .clickable { expandDiagnostics = !expandDiagnostics }
                    .padding(10.dp),
            ) {
                Text(
                    text = previewJson,
                    style = PrecisionCamType.TelemetryValue,
                    color = PrecisionCamColors.InkSecondary,
                )
            }
            Button(
                onClick = onExportDiagnosticReport,
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrecisionCamColors.AccentVerified,
                    contentColor = PrecisionCamColors.SurfaceBase,
                ),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("export_diagnostics_button"),
            ) {
                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(8.dp))
                Text(stringResource(R.string.action_export_diagnostics), style = PrecisionCamType.TitleMode)
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(PrecisionCamColors.SurfaceElevated)
            .border(1.dp, PrecisionCamColors.BorderHairline, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = title,
            style = PrecisionCamType.TelemetryLabel,
            color = PrecisionCamColors.AccentVerified,
        )
        content()
    }
}

@Composable
private fun SettingsToggleRow(
    label: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = label, style = PrecisionCamType.BodyPrimary, color = PrecisionCamColors.InkPrimary)
            Text(text = description, style = PrecisionCamType.BodyCaption, color = PrecisionCamColors.InkSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = PrecisionCamColors.PureBlack,
                checkedTrackColor = PrecisionCamColors.OpticalGold,
                uncheckedThumbColor = PrecisionCamColors.InkSecondary,
                uncheckedTrackColor = PrecisionCamColors.SurfaceContainer,
            ),
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun KeyValueRow(key: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = key, style = PrecisionCamType.BodyCaption, color = PrecisionCamColors.InkSecondary)
        Text(text = value, style = PrecisionCamType.TelemetryValue, color = PrecisionCamColors.InkPrimary)
    }
}
