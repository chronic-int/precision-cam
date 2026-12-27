package com.precisioncam.core.camera

/**
 * Tells a window that has nothing to draw from one that can no longer draw. Told once a second whether the window waits to be drawn and how
 * often it was drawn so far.
 */
class WindowPulse {
    private var drawn = -1L
    private var waiting = 0
    /** True when the window has waited for two whole beats without a single drawing. It then gets as long again before the next attempt. */
    fun beat(waits: Boolean, draws: Long): Boolean {
        waiting = if (waits && draws == drawn) waiting + 1 else 0
        drawn = draws
        if (waiting < 2) return false
        waiting = 0
        return true
    }
    fun reset() { drawn = -1; waiting = 0 }
}
