package com.precisioncam.app.ui.sheets

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.precisioncam.app.R
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.app.ui.theme.PrecisionCamColors
import com.precisioncam.app.ui.theme.PrecisionCamType
import com.precisioncam.core.camera.FallbackReason
import com.precisioncam.core.camera.PhotoDecision
import com.precisioncam.core.camera.StillOutput
import com.precisioncam.core.camera.UnavailableReason
import com.precisioncam.core.processing.PhotoProfile

@Composable
fun ProfileInspectorSheet(
    uiState: CameraUiState,
    onSelectProfile: (PhotoProfile) -> Unit,
    onSelectOutput: (StillOutput) -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PrecisionCamColors.ScrimHeavy)
            .safeDrawingPadding()
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 10.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(PrecisionCamColors.SurfaceElevated)
                .border(0.75.dp, PrecisionCamColors.GlassBorder, RoundedCornerShape(24.dp))
                .padding(horizontal = 20.dp, vertical = 14.dp)
                .verticalScroll(rememberScrollState())
                .testTag("profile_inspector_sheet"),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 38.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(PrecisionCamColors.GlassBorder),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = "CONTRACT v0.2 POLICY",
                        style = PrecisionCamType.TelemetryLabel,
                        color = PrecisionCamColors.OpticalGold,
                    )
                    Text(
                        text = stringResource(R.string.sheet_profile_title),
                        style = PrecisionCamType.DisplayHero,
                        color = PrecisionCamColors.InkPrimary,
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(48.dp).testTag("close_profile_sheet"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.cd_close_sheet),
                        tint = PrecisionCamColors.InkPrimary,
                    )
                }
            }

            // StillOutput selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "STILL OUTPUT FORMAT",
                    style = PrecisionCamType.TelemetryLabel,
                    color = PrecisionCamColors.InkSecondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StillOutput.entries.forEach { out ->
                        val selected = uiState.stillOutput == out
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) PrecisionCamColors.SurfaceContainer else PrecisionCamColors.SurfaceBase)
                                .border(
                                    1.dp,
                                    if (selected) PrecisionCamColors.AccentVerified else PrecisionCamColors.BorderHairline,
                                    RoundedCornerShape(10.dp),
                                )
                                .clickable { onSelectOutput(out) }
                                .testTag("output_option_${out.name}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (out == StillOutput.JPEG) "JPEG" else "RAW / DNG",
                                style = PrecisionCamType.TitleMode,
                                color = if (selected) PrecisionCamColors.AccentVerified else PrecisionCamColors.InkSecondary,
                            )
                        }
                    }
                }
            }

            // PhotoProfile selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "REQUESTED PHOTO PROFILE",
                    style = PrecisionCamType.TelemetryLabel,
                    color = PrecisionCamColors.InkSecondary,
                )
                ProfileOptionCard(
                    title = "Natural (NAT)",
                    subtitle = "Verified 2-output OEM/Camera2 baseline route with zero custom multi-frame post-processing.",
                    selected = uiState.requestedProfile == PhotoProfile.NATURAL,
                    onClick = { onSelectProfile(PhotoProfile.NATURAL) },
                    testTag = "profile_option_natural",
                )
                ProfileOptionCard(
                    title = "Precision Adaptive (ADP)",
                    subtitle = "Balanced multi-frame pipeline when an implemented, device-qualified recipe fits active thermal and memory budgets.",
                    selected = uiState.requestedProfile == PhotoProfile.PRECISION_ADAPTIVE,
                    onClick = { onSelectProfile(PhotoProfile.PRECISION_ADAPTIVE) },
                    testTag = "profile_option_adaptive",
                )
                ProfileOptionCard(
                    title = "Maximum Quality (MAX)",
                    subtitle = "Highest qualified recipe rank distinct from Precision Adaptive; never overrides thermal or verification gates.",
                    selected = uiState.requestedProfile == PhotoProfile.MAXIMUM_QUALITY,
                    onClick = { onSelectProfile(PhotoProfile.MAXIMUM_QUALITY) },
                    testTag = "profile_option_max",
                )
            }

            // Live PhotoDecision Result Box
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(PrecisionCamColors.SurfaceBase)
                    .border(1.dp, PrecisionCamColors.BorderHairline, RoundedCornerShape(12.dp))
                    .padding(14.dp)
                    .testTag("photo_decision_readout"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "LIVE PHOTOPOLICY.SELECT(...) EVALUATION",
                    style = PrecisionCamType.TelemetryLabel,
                    color = PrecisionCamColors.InkSecondary,
                )

                when (val decision = uiState.photoDecision) {
                    is PhotoDecision.Available -> {
                        val hasFallback = decision.fallbackReasons.isNotEmpty()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = if (hasFallback) Icons.Filled.WarningAmber else Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = if (hasFallback) PrecisionCamColors.AccentOverride else PrecisionCamColors.AccentPrecision,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Planned: ${decision.plannedProfile.name} (${decision.pipeline.name})",
                                style = PrecisionCamType.TelemetryValue,
                                color = if (hasFallback) PrecisionCamColors.AccentOverride else PrecisionCamColors.AccentVerified,
                            )
                        }
                        if (hasFallback) {
                            decision.fallbackReasons.forEach { reason ->
                                Text(
                                    text = "• ${reason.name}: ${explainFallbackReason(reason)}",
                                    style = PrecisionCamType.BodyCaption,
                                    color = PrecisionCamColors.InkSecondary,
                                )
                            }
                        } else {
                            Text(
                                text = "Running verified baseline capture route directly with empty fallbackReasons.",
                                style = PrecisionCamType.BodyCaption,
                                color = PrecisionCamColors.InkSecondary,
                            )
                        }
                    }
                    is PhotoDecision.Unavailable -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = PrecisionCamColors.AccentRecording,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Unavailable: ${decision.reason.name}",
                                style = PrecisionCamType.TelemetryValue,
                                color = PrecisionCamColors.AccentRecording,
                            )
                        }
                        Text(
                            text = explainUnavailableReason(decision.reason),
                            style = PrecisionCamType.BodyCaption,
                            color = PrecisionCamColors.InkSecondary,
                        )
                    }
                    null -> {
                        Text(
                            text = "Awaiting verified camera session generation…",
                            style = PrecisionCamType.BodyCaption,
                            color = PrecisionCamColors.InkSecondary,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun ProfileOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) PrecisionCamColors.SurfaceContainer else PrecisionCamColors.SurfaceBase)
            .border(
                width = 1.dp,
                color = if (selected) PrecisionCamColors.AccentVerified else PrecisionCamColors.BorderHairline,
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag(testTag),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            style = PrecisionCamType.TitleMode,
            color = if (selected) PrecisionCamColors.AccentVerified else PrecisionCamColors.InkPrimary,
        )
        Text(
            text = subtitle,
            style = PrecisionCamType.BodyCaption,
            color = PrecisionCamColors.InkSecondary,
        )
    }
}

fun explainFallbackReason(reason: FallbackReason): String = when (reason) {
    FallbackReason.PROFILE_NOT_QUALIFIED,
    FallbackReason.PIPELINE_NOT_IMPLEMENTED,
    FallbackReason.ENGINE_UNAVAILABLE,
    -> "Capturing via Natural baseline. Multi-frame Precision Engine is not active or qualified on this camera."
    FallbackReason.SYNTHETIC_QUALIFICATION,
    FallbackReason.QUALIFICATION_MISMATCH,
    FallbackReason.RUNTIME_UNAVAILABLE,
    -> "Capturing via Natural baseline. Recipe qualification or runtime/model version does not match current camera state."
    FallbackReason.PROFILE_RECIPE_IDENTICAL -> "Maximum Quality requires a distinct qualified recipe from Precision Adaptive."
    FallbackReason.YUV_SESSION_NOT_VERIFIED -> "This camera has not verified the required Preview + YUV multi-frame stream combination."
    FallbackReason.MEMORY_LIMIT,
    FallbackReason.TIME_LIMIT,
    FallbackReason.FRAME_LIMIT,
    -> "Capturing via Natural baseline to stay within safe memory, frame-count, or latency budgets."
    FallbackReason.THERMAL_UNKNOWN -> "OS thermal telemetry is unavailable on this Android version."
    FallbackReason.THERMAL_UNQUALIFIED -> "This multi-frame recipe is not qualified for the current thermal state."
    FallbackReason.THERMAL_THROTTLED -> "Capturing via Natural baseline while device thermal status is Severe."
    FallbackReason.RAW_BYPASSES_PROCESSING -> "Capturing unmerged sensor RAW/DNG; multi-frame processing is bypassed."
}

fun explainUnavailableReason(reason: UnavailableReason): String = when (reason) {
    UnavailableReason.CAMERA_PERMISSION -> "Camera permission is required before capturing."
    UnavailableReason.CRITICAL_THERMAL -> "Device temperature is critical. Capture paused until cooled."
    UnavailableReason.RECORDING_ACTIVE -> "Still capture is locked while video recording is active."
    UnavailableReason.STALE_GENERATION -> "Camera session generation is updating after a lifecycle or lens switch."
    UnavailableReason.OUTPUT_NOT_VERIFIED -> "The requested output format (e.g. RAW_DNG) is not verified on this camera."
}
