package com.precisioncam.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.precisioncam.app.R
import com.precisioncam.app.camera.FocusReticleState
import com.precisioncam.app.camera.GridOverlayMode
import com.precisioncam.app.ui.theme.PrecisionCamColors
import com.precisioncam.app.ui.theme.PrecisionCamType
import com.precisioncam.core.device.ExposureCompensation
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Ultra-fine optical framing grid matching iOS Camera subtle white hairline precision.
 */
@Composable
fun ViewfinderGridOverlay(
    mode: GridOverlayMode,
    modifier: Modifier = Modifier,
) {
    if (mode == GridOverlayMode.OFF) return
    Canvas(modifier = modifier.fillMaxSize()) {
        val lineColor = Color.White.copy(alpha = 0.28f)
        val shadowColor = Color.Black.copy(alpha = 0.22f)
        val strokeWidth = 0.75.dp.toPx()
        val shadowWidth = 1.5.dp.toPx()

        fun drawCriskLine(start: Offset, end: Offset) {
            drawLine(shadowColor, start, end, shadowWidth)
            drawLine(lineColor, start, end, strokeWidth)
        }

        when (mode) {
            GridOverlayMode.THIRDS -> {
                val thirdW = size.width / 3f
                val thirdH = size.height / 3f
                drawCriskLine(Offset(thirdW, 0f), Offset(thirdW, size.height))
                drawCriskLine(Offset(thirdW * 2f, 0f), Offset(thirdW * 2f, size.height))
                drawCriskLine(Offset(0f, thirdH), Offset(size.width, thirdH))
                drawCriskLine(Offset(0f, thirdH * 2f), Offset(size.width, thirdH * 2f))
            }
            GridOverlayMode.CROSSHAIR -> {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val arm = 18.dp.toPx()
                val gap = 6.dp.toPx()
                drawCriskLine(Offset(cx - arm, cy), Offset(cx - gap, cy))
                drawCriskLine(Offset(cx + gap, cy), Offset(cx + arm, cy))
                drawCriskLine(Offset(cx, cy - arm), Offset(cx, cy - gap))
                drawCriskLine(Offset(cx, cy + gap), Offset(cx, cy + arm))
            }
            GridOverlayMode.OFF -> Unit
        }
    }
}

/**
 * iPhone-inspired minimalist horizontal horizon level: only appears prominently when slightly tilted,
 * snaps cleanly into a unified glowing golden-green horizon line within ±1.0°.
 */
@Composable
fun ElectronicSpiritLevelOverlay(
    rollDegrees: Float,
    modifier: Modifier = Modifier,
) {
    val absRoll = abs(rollDegrees)
    // Stay unobtrusive when upright/flat or dramatically tilted; show cleanly within ±22°
    if (absRoll > 22f) return
    val isLevel = absRoll <= 1.0f
    val activeColor = if (isLevel) PrecisionCamColors.OpticalGold else Color.White.copy(alpha = 0.85f)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(width = 144.dp, height = 32.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val centerHalf = 22.dp.toPx()
            val sideGap = 6.dp.toPx()
            val sideLen = 14.dp.toPx()
            val strokePx = 1.25.dp.toPx()

            // Fixed left & right horizon ticks
            drawLine(
                color = Color.Black.copy(alpha = 0.35f),
                start = Offset(cx - centerHalf - sideGap - sideLen, cy),
                end = Offset(cx - centerHalf - sideGap, cy),
                strokeWidth = strokePx + 1.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = if (isLevel) PrecisionCamColors.OpticalGold else Color.White.copy(alpha = 0.7f),
                start = Offset(cx - centerHalf - sideGap - sideLen, cy),
                end = Offset(cx - centerHalf - sideGap, cy),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = Color.Black.copy(alpha = 0.35f),
                start = Offset(cx + centerHalf + sideGap, cy),
                end = Offset(cx + centerHalf + sideGap + sideLen, cy),
                strokeWidth = strokePx + 1.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = if (isLevel) PrecisionCamColors.OpticalGold else Color.White.copy(alpha = 0.7f),
                start = Offset(cx + centerHalf + sideGap, cy),
                end = Offset(cx + centerHalf + sideGap + sideLen, cy),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )

            // Rotating center horizon line
            rotate(degrees = -rollDegrees.coerceIn(-22f, 22f), pivot = Offset(cx, cy)) {
                drawLine(
                    color = Color.Black.copy(alpha = 0.35f),
                    start = Offset(cx - centerHalf, cy),
                    end = Offset(cx + centerHalf, cy),
                    strokeWidth = strokePx + 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = activeColor,
                    start = Offset(cx - centerHalf, cy),
                    end = Offset(cx + centerHalf, cy),
                    strokeWidth = if (isLevel) 1.75.dp.toPx() else strokePx,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

/**
 * Compact frosted obsidian 32-bin real-time luminance curve.
 */
@Composable
fun LumaHistogramOverlay(
    bins: List<Float>,
    modifier: Modifier = Modifier,
) {
    if (bins.isEmpty()) return
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(PrecisionCamColors.GlassSurface)
            .border(0.75.dp, PrecisionCamColors.GlassBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = "LUMA",
            style = PrecisionCamType.TelemetryLabel.copy(fontSize = 8.5.sp),
            color = PrecisionCamColors.InkSecondary,
        )
        Canvas(modifier = Modifier.width(82.dp).height(30.dp)) {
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
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.42f),
                        Color.White.copy(alpha = 0.06f),
                    ),
                ),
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
                color = Color.White.copy(alpha = 0.85f),
                style = Stroke(width = 1.dp.toPx()),
            )
        }
    }
}

/**
 * Crisp 90ms optical frame pulse emitted on CameraEvent.ExposureCompleted (zero blackout).
 */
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
                color = Color.White.copy(alpha = alphaAnim.value),
                topLeft = Offset(stroke / 2f, stroke / 2f),
                size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(width = stroke),
            )
        }
    }
}

/**
 * Iconic iPhone Camera golden focus square (spring scale-in with inward midpoint ticks)
 * paired with a direct vertical Sun Exposure Scrub Slider + accessible tap increments.
 */
@Composable
fun FocusReticleAndEvOverlay(
    reticle: FocusReticleState,
    evIndex: Int,
    evCap: ExposureCompensation?,
    onEvSetIndex: (Int) -> Unit,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!reticle.visible) return
    val density = LocalDensity.current

    // Spring-in animation each time reticle repositions or locks
    val scaleAnim = remember { Animatable(1.38f) }
    LaunchedEffect(reticle.xFraction, reticle.yFraction, reticle.locked) {
        scaleAnim.snapTo(1.36f)
        scaleAnim.animateTo(
            targetValue = 1.0f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val reticleSizePx = with(density) { 74.dp.toPx() }
        val cx = (reticle.xFraction * widthPx - reticleSizePx / 2f)
            .coerceIn(12f, (widthPx - reticleSizePx - 12f).coerceAtLeast(12f))
        val cy = (reticle.yFraction * heightPx - reticleSizePx / 2f)
            .coerceIn(12f, (heightPx - reticleSizePx - 12f).coerceAtLeast(12f))

        val reticleColor = PrecisionCamColors.OpticalGold
        val alphaVal = if (reticle.dimmed && !reticle.locked) 0.38f else 1f
        val placeSliderLeft = reticle.xFraction > 0.74f

        // Iconic top-center AE/AF LOCK golden pill when locked
        AnimatedVisibility(
            visible = reticle.locked,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(140)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(PrecisionCamColors.OpticalGold)
                    .clickable(onClick = onUnlock)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("af_ae_lock_badge"),
            ) {
                Text(
                    text = stringResource(R.string.status_af_ae_locked),
                    style = PrecisionCamType.TelemetryLabel.copy(letterSpacing = 1.1.sp),
                    color = PrecisionCamColors.PureBlack,
                )
            }
        }

        // Reticle + adjacent vertical Sun Exposure Scrub Bar
        Row(
            modifier = Modifier
                .offset {
                    val xShift = if (placeSliderLeft && evCap != null) -(42.dp.roundToPx()) else 0
                    IntOffset((cx + xShift).roundToInt(), (cy - 22.dp.roundToPx()).roundToInt())
                }
                .alpha(alphaVal),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (placeSliderLeft && evCap != null) {
                VerticalSunEvScrubber(
                    evIndex = evIndex,
                    evCap = evCap,
                    onEvSetIndex = onEvSetIndex,
                )
            }

            // Iconic thin golden square with 4 crisp inward ticks
            Canvas(
                modifier = Modifier
                    .size(74.dp)
                    .scale(scaleAnim.value),
            ) {
                val w = size.width
                val h = size.height
                val tick = 5.5.dp.toPx()
                val strokeShadow = 2.2.dp.toPx()
                val strokeMain = 1.25.dp.toPx()

                fun drawSquare(color: Color, stroke: Float) {
                    drawRect(
                        color = color,
                        topLeft = Offset(0f, 0f),
                        size = Size(w, h),
                        style = Stroke(width = stroke),
                    )
                    // 4 inward midpoint ticks
                    drawLine(color, Offset(w / 2f, 0f), Offset(w / 2f, tick), stroke)
                    drawLine(color, Offset(w / 2f, h), Offset(w / 2f, h - tick), stroke)
                    drawLine(color, Offset(0f, h / 2f), Offset(tick, h / 2f), stroke)
                    drawLine(color, Offset(w, h / 2f), Offset(w - tick, h / 2f), stroke)
                }

                drawSquare(PrecisionCamColors.FocusKeyline, strokeShadow)
                drawSquare(reticleColor, strokeMain)
            }

            if (!placeSliderLeft && evCap != null) {
                VerticalSunEvScrubber(
                    evIndex = evIndex,
                    evCap = evCap,
                    onEvSetIndex = onEvSetIndex,
                )
            }
        }
    }
}

@Composable
private fun VerticalSunEvScrubber(
    evIndex: Int,
    evCap: ExposureCompensation,
    onEvSetIndex: (Int) -> Unit,
) {
    val span = (evCap.maxIndex - evCap.minIndex).coerceAtLeast(1)
    val clamped = evIndex.coerceIn(evCap.minIndex, evCap.maxIndex)
    val fractionFromBottom = (clamped - evCap.minIndex).toFloat() / span.toFloat()
    val latestClamped by rememberUpdatedState(clamped)
    val latestOnEvSetIndex by rememberUpdatedState(onEvSetIndex)

    Box(
        modifier = Modifier
            .width(36.dp)
            .height(118.dp)
            .pointerInput(evCap) {
                var dragAccumPx = 0f
                detectVerticalDragGestures(
                    onDragStart = { dragAccumPx = 0f },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        dragAccumPx -= dragAmount // Upward drag increases EV
                        val pxPerStep = (size.height.toFloat() / span.toFloat()).coerceIn(6f, 22f)
                        val deltaSteps = (dragAccumPx / pxPerStep).toInt()
                        if (deltaSteps != 0) {
                            dragAccumPx -= deltaSteps * pxPerStep
                            latestOnEvSetIndex(
                                (latestClamped + deltaSteps).coerceIn(evCap.minIndex, evCap.maxIndex),
                            )
                        }
                    },
                )
            }
            .testTag("vertical_sun_ev_scrubber")
            .semantics { contentDescription = "Exposure compensation slider" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val topY = 10.dp.toPx()
            val bottomY = size.height - 10.dp.toPx()
            val trackH = bottomY - topY
            val sunY = bottomY - fractionFromBottom * trackH
            val gap = 13.dp.toPx()

            // Upper track segment
            if (sunY - gap > topY) {
                drawLine(
                    color = PrecisionCamColors.OpticalGold.copy(alpha = 0.72f),
                    start = Offset(cx, topY),
                    end = Offset(cx, sunY - gap),
                    strokeWidth = 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            // Lower track segment
            if (sunY + gap < bottomY) {
                drawLine(
                    color = PrecisionCamColors.OpticalGold.copy(alpha = 0.72f),
                    start = Offset(cx, sunY + gap),
                    end = Offset(cx, bottomY),
                    strokeWidth = 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
        // Sun icon riding along the rail
        val railTravelDp = 96f
        val offsetYDp = (0.5f - fractionFromBottom) * railTravelDp
        Icon(
            imageVector = Icons.Filled.WbSunny,
            contentDescription = null,
            tint = PrecisionCamColors.OpticalGold,
            modifier = Modifier
                .offset(y = offsetYDp.dp)
                .size(18.dp),
        )
    }
}

/**
 * Precision iPhone-style expandable optical zoom ruler dial with graduated ticks,
 * center golden needle, real-time focal readout, and horizontal drag scrubbing.
 */
@Composable
fun PrecisionZoomDialOverlay(
    zoomRatio: Float,
    minZoom: Float,
    maxZoom: Float,
    onZoomChange: (Float) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeMax = maxZoom.coerceAtLeast(minZoom + 0.1f)
    val latestZoom by rememberUpdatedState(zoomRatio)
    val latestOnZoomChange by rememberUpdatedState(onZoomChange)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(PrecisionCamColors.GlassSurfaceActive)
            .border(0.75.dp, PrecisionCamColors.GlassBorder, RoundedCornerShape(22.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag("precision_zoom_dial"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                IconButton(
                    onClick = { onZoomChange((zoomRatio - 0.5f).coerceIn(minZoom, safeMax)) },
                    modifier = Modifier.size(36.dp).testTag("zoom_out_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Remove,
                        contentDescription = stringResource(R.string.cd_zoom_out),
                        tint = PrecisionCamColors.InkPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Text(
                    text = String.format(Locale.US, "%.1fx", zoomRatio),
                    style = PrecisionCamType.TelemetryValue.copy(fontSize = 15.sp),
                    color = PrecisionCamColors.OpticalGold,
                )
                IconButton(
                    onClick = { onZoomChange((zoomRatio + 0.5f).coerceIn(minZoom, safeMax)) },
                    modifier = Modifier.size(36.dp).testTag("zoom_in_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.cd_zoom_in),
                        tint = PrecisionCamColors.InkPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Text(
                text = "DONE",
                style = PrecisionCamType.TelemetryLabel,
                color = PrecisionCamColors.InkPrimary,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }

        // Graduated horizontal scrub ruler
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .pointerInput(minZoom, safeMax) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        val sensitivity = (safeMax - minZoom) / (size.width.toFloat() * 0.85f).coerceAtLeast(1f)
                        val next = (latestZoom - dragAmount * sensitivity).coerceIn(minZoom, safeMax)
                        latestOnZoomChange(next)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val tickCount = 41
                val spacing = size.width / (tickCount - 1)
                val norm = ((zoomRatio - minZoom) / (safeMax - minZoom)).coerceIn(0f, 1f)
                val centerX = size.width / 2f
                val activeIndex = norm * (tickCount - 1)

                for (i in 0 until tickCount) {
                    val x = centerX + (i - activeIndex) * spacing
                    if (x < 4f || x > size.width - 4f) continue
                    val distRatio = (abs(x - centerX) / (size.width / 2f)).coerceIn(0f, 1f)
                    val fadeAlpha = (1f - distRatio * 0.85f).coerceIn(0.12f, 1f)
                    val isMajor = i % 5 == 0
                    val tickH = if (isMajor) 18.dp.toPx() else 10.dp.toPx()
                    val topY = (size.height - tickH) / 2f
                    drawLine(
                        color = Color.White.copy(alpha = fadeAlpha * if (isMajor) 0.9f else 0.45f),
                        start = Offset(x, topY),
                        end = Offset(x, topY + tickH),
                        strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                // Fixed center optical gold needle
                drawLine(
                    color = PrecisionCamColors.OpticalGold,
                    start = Offset(centerX, 2.dp.toPx()),
                    end = Offset(centerX, size.height - 2.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}
