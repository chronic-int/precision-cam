package com.precisioncam.core.library

import kotlin.math.max
import kotlin.math.min

/** A place in a collage or picture, all from 0 to 1. */
data class Cell(val x: Float, val y: Float, val width: Float, val height: Float) { internal val turned get() = Cell(y, x, height, width) }
/** Width divided by height of the finished collage. */
enum class CollageShape(val ratio: Float) { SQUARE(1f), PORTRAIT(0.8f), STORY(9f / 16), WIDE(16f / 9) }

/** Ways to put two to nine photos onto one sheet without a gap. */
object Collage {
    const val FEWEST = 2; const val MOST = 9
    /** So many photos in each row. A row with fewer photos than the others is higher, because its photos are wider. */
    private fun rows(vararg counts: Int): List<Cell> { val weight = counts.map { 1f / (it + 0.6f) }; val sum = weight.sum(); var y = 0f
        return counts.flatMapIndexed { i, n -> val h = weight[i] / sum; val top = y; y += h; List(n) { Cell(it / n.toFloat(), top, 1f / n, h) } } }
    private fun columns(vararg counts: Int) = rows(*counts).map { it.turned }
    fun layouts(count: Int): List<List<Cell>> = when (count) {
        2 -> listOf(rows(2), rows(1, 1)); 3 -> listOf(rows(1, 2), columns(1, 2), rows(2, 1), rows(3), rows(1, 1, 1)); 4 -> listOf(rows(2, 2), rows(1, 3), columns(1, 3), rows(1, 2, 1), columns(3, 1))
        5 -> listOf(rows(2, 3), columns(2, 3), rows(1, 2, 2), rows(1, 4), columns(1, 2, 2)); 6 -> listOf(rows(2, 2, 2), rows(3, 3), rows(1, 2, 3), columns(1, 2, 3), columns(1, 3, 2))
        7 -> listOf(rows(2, 3, 2), rows(1, 3, 3), columns(3, 4), columns(2, 3, 2)); 8 -> listOf(rows(3, 2, 3), rows(2, 3, 3), rows(4, 4), columns(3, 2, 3)); 9 -> listOf(rows(3, 3, 3), rows(2, 3, 4), columns(2, 3, 4))
        else -> emptyList() }
    /**
     * The part of a photo that fills a place whose width is [place] times its height. [photo] is the same for the photo, [atX] and [atY]
     * say what should stand in the middle, and [zoom] is 1 when as much as possible is shown.
     */
    fun part(photo: Float, place: Float, atX: Float, atY: Float, zoom: Float = 1f): Cell { val w = min(1f, place / photo) / max(1f, zoom); val h = min(1f, photo / place) / max(1f, zoom)
        return Cell((atX - w / 2).coerceIn(0f, 1 - w), (atY - h / 2).coerceIn(0f, 1 - h), w, h) }
    /** The middle of the people in a photo, a little below the eyes; without people the middle of the photo. */
    fun middle(faces: List<Cell>): Pair<Float, Float> { if (faces.isEmpty()) return 0.5f to 0.5f; val left = faces.minOf { it.x }; val right = faces.maxOf { it.x + it.width }; val top = faces.minOf { it.y }; val bottom = faces.maxOf { it.y + it.height }
        return ((left + right) / 2).coerceIn(0f, 1f) to ((top + bottom) / 2 + (bottom - top) * 0.15f).coerceIn(0f, 1f) }
}

/** What a film shows at one moment: photo [index] through [view], and over it the next one through [nextView] as far as [mix] says. [light] is 0 in the dark before and after the film. */
class FilmMoment(val index: Int, val view: Cell, val next: Int?, val nextView: Cell?, val mix: Float, val light: Float, /** How visible the title is. */ val title: Float)
/** A film of photos: each is shown for some seconds while the view moves slowly towards or away from what matters in it. */
class FilmPlan(/** Where to look in each photo. */ private val middles: List<Pair<Float, Float>>) {
    val frames = ((middles.size * (SHOWN - MIXED) + MIXED) * RATE).toInt()
    val seconds get() = frames.toFloat() / RATE
    private fun eased(t: Float) = t.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
    /** [t] runs from 0 to 1 while the photo is shown. Every second photo goes the other way. */
    private fun view(index: Int, t: Float): Cell { val (x, y) = middles[index]; val part = if (index % 2 == 0) t else 1 - t; val size = 1 / (1 + NEARER * part)
        val cx = 0.5f + (x - 0.5f) * 0.9f * part; val cy = 0.5f + (y - 0.5f) * 0.9f * part; return Cell((cx - size / 2).coerceIn(0f, 1 - size), (cy - size / 2).coerceIn(0f, 1 - size), size, size) }
    fun at(frame: Int): FilmMoment { val time = frame.toFloat() / RATE; val step = SHOWN - MIXED; val index = (time / step).toInt().coerceIn(0, middles.lastIndex); val into = time - index * step
        // Between two photos the later one fades in over the earlier one.
        val first = if (index > 0 && into < MIXED) index - 1 else index; val next = if (first < index) index else null; val end = frames.toFloat() / RATE
        return FilmMoment(first, view(first, (time - first * step) / SHOWN), next, next?.let { view(it, into / SHOWN) }, if (next == null) 0f else eased(into / MIXED), eased(time / 0.5f) * eased((end - time) / 0.6f), eased(time / 0.6f) * eased((SHOWN - MIXED - time) / 0.5f)) }
    companion object { const val RATE = 30; const val FEWEST = 2; const val MOST = 60; /** Seconds. */ private const val SHOWN = 3.2f; private const val MIXED = 0.7f; private const val NEARER = 0.16f }
}
