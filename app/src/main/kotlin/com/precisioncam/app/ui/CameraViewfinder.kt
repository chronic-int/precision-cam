package com.precisioncam.app.ui

import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.LifecycleOwner
import com.precisioncam.app.R
import com.precisioncam.app.camera.CameraCoordinator
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.core.camera.ExposureState
import com.precisioncam.core.camera.FocusFeedback
import com.precisioncam.core.device.ExposureCompensation
import com.precisioncam.core.device.ZoomCapability
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private data class MeteringPointUi(val generation: com.precisioncam.core.device.SessionGeneration?, val offset: Offset)

@Composable fun CameraViewfinder(controller: CameraCoordinator, owner: LifecycleOwner, model: CameraUiState,
    landscape: Boolean, ready: Boolean, interactive: Boolean, grid: Boolean, gridCross: Boolean, level: Boolean, zoom: ZoomCapability?,
    ev: ExposureCompensation?, /** Long side of the photo divided by its short one. */ shape: Float, zoomRequest: (Float) -> Unit, /** Told how far the fingers want to go, also beyond this lens; true when another one takes over. */ beyondLens: (Float) -> Boolean, evRequest: (Int) -> Unit,
    openSettings: () -> Unit, openQuick: () -> Unit, swipeMode: (Int) -> Unit,
    recovery: @Composable () -> Unit, overlay: @Composable BoxScope.() -> Unit) {
    val latestModel = rememberUpdatedState(model)
    val locale = LocalLocale.current.platformLocale
    val meteringLabel = stringResource(if (model.camera.generation?.let { model.capabilities?.controls?.focus?.availableFor(it)?.supportsTapAf } == true) R.string.focus_center else R.string.meter_center)
    val latestMeteringLabel = rememberUpdatedState(meteringLabel)
    val exposureLabel = stringResource(R.string.ev_control)
    val latestZoom = rememberUpdatedState(zoomRequest)
    val latestBeyond = rememberUpdatedState(beyondLens)
    val latestQuick = rememberUpdatedState(openQuick)
    val latestInteractive = rememberUpdatedState(interactive)
    val latestZoomRange = rememberUpdatedState(zoom)
    val latestSettings = rememberUpdatedState(openSettings)
    val latestSwipe = rememberUpdatedState(swipeMode)
    // AndroidView's factory/listeners outlive a camera generation. Keep listener
    // state references stable and stamp the visual point with the live generation.
    var meteringPoint by remember { mutableStateOf<MeteringPointUi?>(null) }
    val point = meteringPoint?.takeIf { it.generation == model.camera.generation }?.offset
    var reticleVisible by remember { mutableStateOf(false) }
    var pointerActive by remember { mutableStateOf(false) }
    var tapSequence by remember { mutableIntStateOf(0) }
    var evDraft by remember { mutableIntStateOf(model.ev) }
    LaunchedEffect(model.ev) { evDraft = model.ev }
    LaunchedEffect(model.camera.generation) { meteringPoint = null; reticleVisible = false; pointerActive = false }
    var pulse by remember { mutableStateOf(false) }
    LaunchedEffect(model.camera.photo.id, model.camera.photo.exposure) {
        if (model.camera.photo.exposure == ExposureState.COMPLETE) { pulse = true; delay(90); pulse = false }
    }
    LaunchedEffect(model.camera.generation, tapSequence, model.focusFeedback, pointerActive) {
        if (point != null) {
            reticleVisible = true
            if (!pointerActive) { delay(4_500); reticleVisible = false }
        }
    }
    val alpha by animateFloatAsState(if (reticleVisible) 1f else 0f, tween(200), label = "Reticle fade")
    val edge by animateFloatAsState(if (model.focusFeedback == FocusFeedback.WORKING) 56f else 44f, tween(140), label = "Reticle focus")
    val description = stringResource(if (ready) R.string.live_viewfinder else R.string.unavailable_viewfinder)
    BoxWithConstraints(Modifier.fillMaxSize().background(CamColors.Void), contentAlignment = Alignment.Center) {
        val ratio = if (landscape) shape else 1f / shape
        val stageWidth = minOf(maxWidth, maxHeight * ratio)
        val stageHeight = stageWidth / ratio
        val density = LocalDensity.current
        Box(Modifier.width(stageWidth).height(stageHeight)) {
            AndroidView(factory = { context ->
                PreviewView(context).apply {
                    importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_YES
                    isFocusable = true
                    accessibilityDelegate = object : android.view.View.AccessibilityDelegate() {
                        override fun onInitializeAccessibilityNodeInfo(host: android.view.View, info: android.view.accessibility.AccessibilityNodeInfo) {
                            super.onInitializeAccessibilityNodeInfo(host, info)
                            val current = latestModel.value
                            val focus = current.camera.generation?.let { current.capabilities?.controls?.focus?.availableFor(it) }
                            if (focus?.let { it.supportsTapAf || it.supportsTapAe } == true) {
                                info.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK, latestMeteringLabel.value))
                                info.isClickable = true
                            }
                        }
                        override fun performAccessibilityAction(host: android.view.View, action: Int, arguments: android.os.Bundle?): Boolean {
                            if (action == android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK) {
                                if (latestInteractive.value && controller.focus(width / 2f, height / 2f)) {
                                    meteringPoint = MeteringPointUi(latestModel.value.camera.generation, Offset(width / 2f, height / 2f)); tapSequence++; return true
                                }
                                return false
                            }
                            return super.performAccessibilityAction(host, action, arguments)
                        }
                    }
                    var pinchRatio = 1f
                    var multiTouch = false; var handedOver = false
                    val scale = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                        override fun onScaleBegin(detector: ScaleGestureDetector): Boolean { pinchRatio = controller.zoomPosition() ?: latestModel.value.zoom; handedOver = false; return latestZoomRange.value != null }
                        override fun onScale(detector: ScaleGestureDetector): Boolean {
                            val range = latestZoomRange.value ?: return false
                            if (handedOver) return true
                            // A little further than the lens goes, so that another one can take over.
                            pinchRatio = (pinchRatio * detector.scaleFactor).coerceIn(range.minRatio.toFloat() * 0.8f, range.maxRatio.toFloat())
                            if (latestBeyond.value(pinchRatio)) handedOver = true else latestZoom.value(pinchRatio.coerceAtLeast(range.minRatio.toFloat()))
                            return true
                        }
                    })
                    val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
                        override fun onDown(event: MotionEvent) = true
                        override fun onSingleTapUp(event: MotionEvent): Boolean {
                            if (latestInteractive.value && controller.focus(event.x, event.y)) {
                                meteringPoint = MeteringPointUi(latestModel.value.camera.generation, Offset(event.x, event.y)); tapSequence++
                            }
                            return true
                        }
                        override fun onLongPress(event: MotionEvent) {
                            if (latestInteractive.value && controller.focus(event.x, event.y, hold = true)) {
                                performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                                meteringPoint = MeteringPointUi(latestModel.value.camera.generation, Offset(event.x, event.y)); tapSequence++
                            }
                        }
                        override fun onFling(first: MotionEvent?, last: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                            if (first != null && first.y < height / 2 && last.y - first.y > 80 * resources.displayMetrics.density && kotlin.math.abs(last.x - first.x) < last.y - first.y) {
                                latestSettings.value(); return true
                            }
                            if (first != null && first.y - last.y > 56 * resources.displayMetrics.density && kotlin.math.abs(last.x - first.x) < first.y - last.y) { latestQuick.value(); return true }
                            if (first != null && kotlin.math.abs(last.x - first.x) > 96 * resources.displayMetrics.density && kotlin.math.abs(last.x - first.x) > 2 * kotlin.math.abs(last.y - first.y)) {
                                latestSwipe.value(if (last.x < first.x) 1 else -1); return true
                            }
                            return false
                        }
                    })
                    setOnTouchListener { target, event ->
                        if (event.actionMasked == MotionEvent.ACTION_DOWN) pointerActive = true
                        if (event.actionMasked == MotionEvent.ACTION_DOWN) multiTouch = false
                        if (event.pointerCount > 1) multiTouch = true
                        scale.onTouchEvent(event)
                        if (!multiTouch) gestures.onTouchEvent(event)
                        if (event.action == MotionEvent.ACTION_UP && !multiTouch) target.performClick()
                        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                            pointerActive = false; tapSequence++
                        }
                        true
                    }
                    controller.attach(owner, this)
                }
            }, modifier = Modifier.fillMaxSize().clipToBounds(), update = { it.contentDescription = description; wear(it, shownStyle(model)) }, onRelease = { controller.detach(it) })
            // The other lens needs a moment to open. Until then its predecessor's last view stays, darkened.
            if (!ready) model.crossing?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = 0.6f, colorFilter = styleFilter(shownStyle(model))) }
            if (ready) AidMarks(controller.extras.aids)
            Canvas(Modifier.fillMaxSize()) {
                if (pulse) drawRect(CamColors.Void.copy(alpha = 0.7f)) // The blink of a shutter.
                if (grid && gridCross) {
                    val gap = 6.dp.toPx(); val arm = 18.dp.toPx()
                    for (direction in listOf(Offset(-1f, 0f), Offset(1f, 0f), Offset(0f, -1f), Offset(0f, 1f)))
                        drawLine(CamColors.Ink.copy(alpha = 0.6f), center + direction * gap, center + direction * arm, 1.dp.toPx())
                } else if (grid) {
                    for (i in 1..2) {
                        drawLine(CamColors.Ink.copy(alpha = 0.2f), Offset(size.width * i / 3, 0f), Offset(size.width * i / 3, size.height), 0.75.dp.toPx())
                        drawLine(CamColors.Ink.copy(alpha = 0.2f), Offset(0f, size.height * i / 3), Offset(size.width, size.height * i / 3), 0.75.dp.toPx())
                    }
                }
                point?.takeIf { ready }?.let { target ->
                    val width = edge.dp.toPx()
                    val x = target.x.coerceIn(width / 2, maxOf(width / 2, size.width - width / 2))
                    val y = target.y.coerceIn(width / 2, maxOf(width / 2, size.height - width / 2))
                    val color = when (model.focusFeedback) {
                        FocusFeedback.AF_REPORTED_SUCCESS -> CamColors.Sage
                        FocusFeedback.FAILED, FocusFeedback.AF_NOT_CONFIRMED -> CamColors.Amber
                        else -> CamColors.Gold
                    }.copy(alpha = alpha)
                    val position = Offset(x - width / 2, y - width / 2)
                    for (corner in listOf(Offset(0f, 0f), Offset(width, 0f), Offset(0f, width), Offset(width, width))) {
                        val start = position + corner
                        val horizontal = Offset(if (corner.x == 0f) 10.dp.toPx() else -10.dp.toPx(), 0f)
                        val vertical = Offset(0f, if (corner.y == 0f) 10.dp.toPx() else -10.dp.toPx())
                        drawLine(Color.Black.copy(alpha = alpha * 0.6f), start, start + horizontal, 3.5.dp.toPx())
                        drawLine(Color.Black.copy(alpha = alpha * 0.6f), start, start + vertical, 3.5.dp.toPx())
                        drawLine(color, start, start + horizontal, 1.5.dp.toPx())
                        drawLine(color, start, start + vertical, 1.5.dp.toPx())
                    }
                    drawCircle(color, 1.5.dp.toPx(), Offset(x, y))
                }
            }
            if (level && ready) HorizonLevelOverlay(owner, Modifier.align(Alignment.Center))
            model.countdown?.let { CountdownOverlay(it, Modifier.align(Alignment.Center)) }
            if (reticleVisible && point != null && ev != null && ready) {
                val x = with(density) { point.x.toDp() + 32.dp }.coerceIn(0.dp, maxOf(0.dp, stageWidth - 56.dp))
                val y = with(density) { point.y.toDp() - 42.dp }.coerceIn(0.dp, maxOf(0.dp, stageHeight - 110.dp))
                Column(Modifier.offset(x, y).width(56.dp).height(110.dp).background(CamColors.Glass, RoundedCornerShape(20.dp))
                    .clearAndSetSemantics {
                        contentDescription = exposureLabel
                        progressBarRangeInfo = ProgressBarRangeInfo(evDraft.toFloat(), ev.minIndex.toFloat()..ev.maxIndex.toFloat(),
                            (ev.maxIndex.toLong() - ev.minIndex - 1).coerceIn(0, Int.MAX_VALUE.toLong()).toInt())
                        setProgress { value -> evDraft = value.roundToInt().coerceIn(ev.minIndex, ev.maxIndex); tapSequence++; evRequest(evDraft); true }
                    }
                    .pointerInput(model.camera.generation) {
                        awaitPointerEventScope {
                            while (true) {
                                val pressed = awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed }
                                if (pointerActive != pressed) {
                                    pointerActive = pressed
                                    if (!pressed) tapSequence++
                                }
                            }
                        }
                    }
                    .pointerInput(ev) { detectVerticalDragGestures { change, _ ->
                        change.consume()
                        evDraft = (ev.maxIndex - (change.position.y / size.height).coerceIn(0f, 1f) * (ev.maxIndex - ev.minIndex)).roundToInt().coerceIn(ev.minIndex, ev.maxIndex)
                        evRequest(evDraft)
                    } }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) {
                    CamIcon(CameraGlyph.SUN, Modifier.size(20.dp), color = CamColors.Gold)
                    Text(String.format(locale, "%+.1f", ev.evAt(evDraft)), color = CamColors.Gold, fontSize = 12.sp, style = CamTelemetry)
                    Canvas(Modifier.width(20.dp).height(48.dp)) {
                        drawLine(CamColors.Hairline, Offset(center.x, 0f), Offset(center.x, size.height), 2.dp.toPx())
                        val fraction = if (ev.maxIndex == ev.minIndex) 0.5f else (ev.maxIndex - evDraft).toFloat() / (ev.maxIndex - ev.minIndex)
                        drawCircle(CamColors.Gold, 3.dp.toPx(), Offset(center.x, size.height * fraction))
                    }
                }
            }
            // Inside the picture's own bounds, so nothing straddles its edge.
            overlay()
        }
        if (!ready) recovery()
    }
}
