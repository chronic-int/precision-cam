package com.precisioncam.core.video

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Movement of every small field between two frames, seen from the moment halfway between them. A picture for that moment takes each
 * place from the first frame half a movement back and from the second half a movement ahead, so nothing in it is left without a source.
 */
class BetweenFlow(val width: Int, val height: Int) {
    val columns = (width + CELL - 1) / CELL; val lines = (height + CELL - 1) / CELL
    /** Movement from the first frame to the second in parts of the width, two values for each field. */ val movement = FloatArray(columns * lines * 2)
    /** 1 where both frames show the same there, 0 where something was covered or uncovered. */ val trust = FloatArray(columns * lines)
    private val dx = IntArray(columns * lines); private val dy = IntArray(columns * lines); private val cost = IntArray(columns * lines)

    /** [globalX] and [globalY] are the camera's own movement in pixels of these small pictures. */
    fun measure(a: GreyFrame, b: GreyFrame, globalX: Int = 0, globalY: Int = 0) {
        require(a.width == width && a.height == height && b.width == width && b.height == height)
        val half = IntArray(2); half[0] = globalX; half[1] = globalY
        dx.fill(globalX); dy.fill(globalY)
        for (at in cost.indices) cost[at] = difference(a, b, at, dx[at], dy[at], Int.MAX_VALUE)
        // Good guesses spread from field to field, first downwards and then back, and each is refined by ever smaller steps.
        for (pass in 0..3) { val back = pass % 2 == 1
            for (n in cost.indices) { val at = if (back) cost.size - 1 - n else n; val x = at % columns; val y = at / columns
                fun attempt(mx: Int, my: Int) { if (mx == dx[at] && my == dy[at] || abs(mx) > FAR || abs(my) > FAR) return
                    val value = difference(a, b, at, mx, my, cost[at]) ; if (value < cost[at]) { cost[at] = value; dx[at] = mx; dy[at] = my } }
                val sx = if (back) x + 1 else x - 1; val sy = if (back) y + 1 else y - 1
                if (sx in 0 until columns) attempt(dx[y * columns + sx], dy[y * columns + sx]); if (sy in 0 until lines) attempt(dx[sy * columns + x], dy[sy * columns + x])
                if (pass == 0) attempt(0, 0)
                var step = if (pass < 2) 8 else 2
                while (step > 0) { val cx = dx[at]; val cy = dy[at]; attempt(cx - step, cy); attempt(cx + step, cy); attempt(cx, cy - step); attempt(cx, cy + step); step /= 2 } } }
        val nearX = IntArray(9); val nearY = IntArray(9)
        for (y in 0 until lines) for (x in 0 until columns) { var n = 0
            for (j in max(0, y - 1)..min(lines - 1, y + 1)) for (i in max(0, x - 1)..min(columns - 1, x + 1)) { nearX[n] = dx[j * columns + i]; nearY[n++] = dy[j * columns + i] }
            nearX.sort(0, n); nearY.sort(0, n); val at = y * columns + x; val mx = nearX[n / 2]; val my = nearY[n / 2]
            movement[at * 2] = mx.toFloat() / width; movement[at * 2 + 1] = my.toFloat() / width
            val miss = difference(a, b, at, mx, my, Int.MAX_VALUE).toFloat() / (WINDOW * WINDOW); trust[at] = ((14 - miss) / 8).coerceIn(0f, 1f) }
    }
    /** Mean difference of one field, with its surroundings, when the movement is shared between both frames. */
    private fun difference(a: GreyFrame, b: GreyFrame, at: Int, mx: Int, my: Int, limit: Int): Int {
        val x0 = at % columns * CELL + CELL / 2 - WINDOW / 2; val y0 = at / columns * CELL + CELL / 2 - WINDOW / 2; val ax = -(mx shr 1); val ay = -(my shr 1); val bx = mx + ax; val by = my + ay
        // Two equal explanations: the one that moves less is taken.
        var sum = (abs(mx) + abs(my)) * 2; var y = 0
        while (y < WINDOW) { val ra = (y0 + y + ay).coerceIn(0, height - 1) * width; val rb = (y0 + y + by).coerceIn(0, height - 1) * width
            for (x in 0 until WINDOW) sum += abs((a.data[ra + (x0 + x + ax).coerceIn(0, width - 1)].toInt() and 255) - (b.data[rb + (x0 + x + bx).coerceIn(0, width - 1)].toInt() and 255))
            if (sum >= limit) return sum; y++ }
        return sum
    }
    companion object { const val CELL = 8; private const val WINDOW = 14; private const val FAR = 80 }
}
