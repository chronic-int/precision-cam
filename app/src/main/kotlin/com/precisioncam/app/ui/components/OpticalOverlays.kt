package com.precisioncam.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.precisioncam.app.R
import com.precisioncam.app.camera.FocusReticleState
import com.precisioncam.app.camera.GridOverlayMode
import com.precisioncam.app.ui.theme.PrecisionCamColors
import com.precisioncam.app.ui.theme.PrecisionCamType
import com.precisioncam.core.device.ExposureCompensation
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ViewfinderGridOverlay(
    mode: GridOverlayMode,
    modifier: Modifier = Modifier,
) {
    if (mode == GridOverlayMode.OFF) return
    Canvas(modifier = modifier.fillMaxSize()) {
        val lineColor = PrecisionCamColors.BorderHairline
        val strokeWidth = 1.dp.toPx()
        when (mode) {
            GridOverlayMode.THIRDS -> {
                val thirdW = size.width / 3f
                val thirdH = size.height / 3f
                drawLine(lineColor, Offset(thirdW, 0f), Offset(thirdW, size.height), strokeWidth)
                drawLine(lineColor, Offset(thirdW * 2f, 0f), Offset(thirdW * 2f, size.height), strokeWidth)
                drawLine(lineColor, Offset(0f, thirdH), Offset(size.width, thirdH), strokeWidth)
                drawLine(lineColor, Offset(0f, thirdH * 2f), Offset(size.width, thirdH * 2f), strokeWidth)
            }
            GridOverlayMode.CROSSHAIR -> {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val arm = 22.dp.toPx()
                val gap = 8.dp.toPx()
                drawLine(lineColor, Offset(cx - arm, cy), Offset(cx - gap, cy), strokeWidth * 1.2f)
                drawLine(lineColor, Offset(cx + gap, cy), Offset(cx + arm, cy), strokeWidth * 1.2f)
                drawLine(lineColor, Offset(cx, cy - arm), Offset(cx, cy - gap), strokeWidth * 1.2f)
                drawLine(lineColor, Offset(cx, cy + gap), Offset(cx, cy + arm), strokeWidth * 1.2f)
                // Corner optical framing brackets
                val margin = 16.dp.toPx()
                val bracket = 14.dp.toPx()
                drawLine(lineColor, Offset(margin, margin), Offset(margin + bracket, margin), strokeWidth)
                drawLine(lineColor, Offset(margin, margin), Offset(margin, margin + bracket), strokeWidth)
                drawLine(lineColor, Offset(size.width - margin, margin), Offset(size.width - margin - bracket, margin), strokeWidth)
                drawLine(lineColor, Offset(size.width - margin, margin), Offset(size.width - margin, margin + bracket), strokeWidth)
                drawLine(lineColor, Offset(margin, size.height - margin), Offset(margin + bracket, size.height - margin), strokeWidth)
                drawLine(lineColor, Offset(margin, size.height - margin), Offset(margin, size.height - margin - bracket), strokeWidth)
                drawLine(lineColor, Offset(size.width - margin, size.height - margin), Offset(size.width - margin - bracket, size.height - margin), strokeWidth)
                drawLine(lineColor, Offset(size.width - margin, size.height - margin), Offset(size.width - margin, size.height - margin - bracket), strokeWidth)
            }
            GridOverlayMode.OFF -> Unit
        }
    }
}

@Composable
fun ElectronicSpiritLevelOverlay(
    rollDegrees: Float,
    modifier: Modifier = Modifier,
) {
    val isLevel = abs(rollDegrees) <= 1.2f
    val activeColor = if (isLevel) PrecisionCamColors.AccentPrecision else PrecisionCamColors.InkPrimary.copy(alpha = 0.72f)
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(width = 160.dp, height = 36.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val fixedGap = 24.dp.toPx()
            val fixedLen = 14.dp.toPx()
            val strokePx = 1.5.dp.toPx()

            // Fixed horizon reference ticks
            drawLine(
                color = PrecisionCamColors.InkSecondary.copy(alpha = 0.55f),
                start = Offset(cx - fixedGap - fixedLen, cy),
                end = Offset(cx - fixedGap, cy),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = PrecisionCamColors.InkSecondary.copy(alpha = 0.55f),
                start = Offset(cx + fixedGap, cy),
                end = Offset(cx + fixedGap + fixedLen, cy),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )

            // Rotating horizon bar
            val clampedRoll = rollDegrees.coerceIn(-35f, 35f)
            rotate(degrees = -clampedRoll, pivot = Offset(cx, cy)) {
                drawLine(
                    color = activeColor,
                    start = Offset(cx - 20.dp.toPx(), cy),
                    end = Offset(cx + 20.dp.toPx(), cy),
                    strokeWidth = if (isLevel) 2.2.dp.toPx() else strokePx,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

@Composable
fun LumaHistogramOverlay(
    bins: List<Float>,
    modifier: Modifier = Modifier,
) {
    if (bins.isEmpty()) return
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(PrecisionCamColors.ScrimTranslucent)
            .border(1.dp, PrecisionCamColors.BorderHairline, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = "LUMA",
            style = PrecisionCamType.TelemetryLabel,
            color = PrecisionCamColors.InkSecondary,
        )
        Canvas(modifier = Modifier.width(88.dp).height(34.dp)) {
            val w = size.width
            val h = size.height
            val step = w / (bins.size - 1).coerceAtLeast(1)
            val fillPath = Path().apply {
                moveTo(0f, h)
                bins.forEachIndexed { idx, value ->
                    lineTo(idx * step, h - (value.coerceIn(0f, 1f) * h))
                }
                lineTo(w, h)
                close()
            }
            drawPath(
                path = fillPath,
                color = PrecisionCamColors.AccentVerified.copy(alpha = 0.35f),
            )
            val strokePath = Path().apply {
                bins.forEachIndexed { idx, value ->
                    val x = idx * step
                    val y = h - (value.coerceIn(0f, 1f) * h)
                    if (idx == 0) moveTo(x, y) else lineTo(x, y)
                }
            }
            drawPath(
                path = strokePath,
                color = PrecisionCamColors.AccentVerified,
                style = Stroke(width = 1.2.dp.toPx()),
            )
        }
    }
}

@Composable
fun ExposureBorderPulseOverlay(
    pulseTick: Long,
    modifier: Modifier = Modifier,
) {
    val alphaAnim = remember { Animatable(0f) }
    LaunchedEffect(pulseTick) {
        if (pulseTick > 0L) {
            alphaAnim.snapTo(0.85f)
            alphaAnim.animateTo(0f, animationSpec = tween(durationMillis = 90))
        }
    }
    if (alphaAnim.value > 0.01f) {
        Canvas(modifier = modifier.fillMaxSize()) {
            val stroke = 2.dp.toPx()
            drawRect(
                color = PrecisionCamColors.AccentVerified.copy(alpha = alphaAnim.value),
                topLeft = Offset(stroke / 2f, stroke / 2f),
                size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(width = stroke),
            )
        }
    }
}

@Composable
fun FocusReticleAndEvOverlay(
    reticle: FocusReticleState,
    evIndex: Int,
    evCap: ExposureCompensation?,
    onEvStepDelta: (Int) -> Unit,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!reticle.visible) return
    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val reticleSizePx = with(density) { 64.dp.toPx() }
        val cx = (reticle.xFraction * widthPx - reticleSizePx / 2f)
            .coerceIn(8f, (widthPx - reticleSizePx - 8f).coerceAtLeast(8f))
        val cy = (reticle.yFraction * heightPx - reticleSizePx / 2f)
            .coerceIn(8f, (heightPx - reticleSizePx - 8f).coerceAtLeast(8f))

        val reticleColor = if (reticle.locked) PrecisionCamColors.AccentPrecision else PrecisionCamColors.FocusActive
        val alphaVal = if (reticle.dimmed && !reticle.locked) 0.32f else 1f

        Column(
            modifier = Modifier
                .offset { IntOffset(cx.roundToInt(), cy.roundToInt()) }
                .alpha(alphaVal),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (reticle.locked) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(PrecisionCamColors.ScrimTranslucent)
                        .border(1.dp, reticleColor, RoundedCornerShape(4.dp))
                        .clickable(onClick = onUnlock)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .testTag("af_ae_lock_badge"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = reticleColor,
                        modifier = Modifier.size(11.dp),
                    )
                    Text(
                        text = stringResource(R.string.status_af_ae_locked),
                        style = PrecisionCamType.TelemetryLabel,
                        color = reticleColor,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Optical focus reticle box with 1dp black keyline for bright-sky visibility
                Canvas(modifier = Modifier.size(64.dp)) {
                    val corner = 12.dp.toPx()
                    val strokeOuter = 3.dp.toPx()
                    val strokeInner = 1.5.dp.toPx()
                    fun drawCorners(color: Color, stroke: Float) {
                        val w = size.width
                        val h = size.height
                        drawLine(color, Offset(0f, 0f), Offset(corner, 0f), stroke)
                        drawLine(color, Offset(0f, 0f), Offset(0f, corner), stroke)
                        drawLine(color, Offset(w, 0f), Offset(w - corner, 0f), stroke)
                        drawLine(color, Offset(w, 0f), Offset(w, corner), stroke)
                        drawLine(color, Offset(0f, h), Offset(corner, h), stroke)
                        drawLine(color, Offset(0f, h), Offset(0f, h - corner), stroke)
                        drawLine(color, Offset(w, h), Offset(w - corner, h), stroke)
                        drawLine(color, Offset(w, h), Offset(w, h - corner), stroke)
                        // Center optical dot
                        drawCircle(color = color, radius = 2.dp.toPx(), center = Offset(w / 2f, h / 2f))
                    }
                    drawCorners(PrecisionCamColors.FocusKeyline, strokeOuter)
                    drawCorners(reticleColor, strokeInner)
                }

                // Adjacent single-tap EV step buttons (accessible alternative to drag)
                if (evCap != null) {
                    val evValue = evCap.evAt(evIndex.coerceIn(evCap.minIndex, evCap.maxIndex))
                    val evFormatted = String.format(Locale.US, "%+.1f", evValue)
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(PrecisionCamColors.ScrimTranslucent)
                            .border(1.dp, PrecisionCamColors.BorderHairline, RoundedCornerShape(8.dp))
                            .padding(2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        IconButton(
                            onClick = { onEvStepDelta(1) },
                            enabled = evIndex < evCap.maxIndex,
                            modifier = Modifier.size(32.dp).minimumInteractiveComponentSize().testTag("ev_increase_btn"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Increase exposure",
                                tint = PrecisionCamColors.InkPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Text(
                            text = "${evFormatted}EV",
                            style = PrecisionCamType.TelemetryLabel,
                            color = if (evIndex != 0) PrecisionCamColors.AccentOverride else PrecisionCamColors.InkSecondary,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        IconButton(
                            onClick = { onEvStepDelta(-1) },
                            enabled = evIndex > evCap.minIndex,
                            modifier = Modifier.size(32.dp).minimumInteractiveComponentSize().testTag("ev_decrease_btn"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Remove,
                                contentDescription = "Decrease exposure",
                                tint = PrecisionCamColors.InkPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
