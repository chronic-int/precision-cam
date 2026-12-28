package com.precisioncam.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt

/** Where the picture of an upright phone stands, in pixels from the top. */
internal data class StagePlace(val width: Int, val height: Int, val top: Int)
/**
 * The picture always reaches both sides of the screen. Where it leaves room it stands between the two groups of controls;
 * a longer one goes behind them, first behind the lower group and then behind the upper one. Only a picture longer
 * than the whole screen, as on a tablet, has to become narrower.
 */
internal fun stagePlace(width: Int, height: Int, ratio: Float, above: Int, below: Int): StagePlace {
    val w = minOf(width, (height / ratio).roundToInt()); val h = minOf(height, (w * ratio).roundToInt()); val free = height - above - below - h
    return StagePlace(w, h, if (free >= 0) above + free / 2 else if (above + h <= height && h <= height - above - below / 2) above else maxOf(0, height - below - h))
}

/** [floating] stands over the visible part of the picture, so that nothing in it hides behind the controls. */
@Composable internal fun UprightStage(ratio: Float, above: @Composable () -> Unit, below: @Composable () -> Unit, floating: @Composable () -> Unit, stage: @Composable () -> Unit) =
    Layout(listOf(stage, { Box(Modifier.fillMaxSize().background(CamColors.Shade)) }, floating, above, below), Modifier.fillMaxSize().background(CamColors.Void)) { (stages, shades, floatings, aboves, belows), constraints ->
        val width = constraints.maxWidth; val height = constraints.maxHeight; val free = Constraints(minWidth = width, maxWidth = width, maxHeight = height)
        val upper = aboves.map { it.measure(free) }; val lower = belows.map { it.measure(free) }
        val top = upper.maxOfOrNull { it.height } ?: 0; val bottom = lower.maxOfOrNull { it.height } ?: 0
        val place = stagePlace(width, height, ratio, top, bottom); val start = maxOf(top, place.top); val end = minOf(height - bottom, place.top + place.height)
        val picture = stages.map { it.measure(Constraints.fixed(place.width, place.height)) }
        val hidden = place.top + place.height - (height - bottom)
        // What stands on the picture has to be readable on snow as well.
        val shade = if (hidden > 0) shades.map { it.measure(Constraints.fixed(width, bottom)) } else emptyList()
        val over = floatings.map { it.measure(Constraints.fixed(place.width, (end - start).coerceAtLeast(0))) }
        layout(width, height) {
            picture.forEach { it.place((width - place.width) / 2, place.top) }; shade.forEach { it.place(0, height - bottom) }
            over.forEach { it.place((width - place.width) / 2, start) }; upper.forEach { it.place(0, 0) }; lower.forEach { it.place(0, height - it.height) }
        }
    }
