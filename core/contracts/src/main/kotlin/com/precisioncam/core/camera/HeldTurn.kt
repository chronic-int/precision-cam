package com.precisioncam.core.camera

/** How a phone is held, as the degrees by which upright things have to turn on its screen: 0, 90, 180 or -90. */
object HeldTurn {
    /** Beyond the middle between two positions the phone has to go this much further before the new one counts. */
    private const val STICKY = 12
    /** [sensor] is how far the phone was turned clockwise from upright, or negative while it lies flat. */
    fun next(sensor: Int, now: Int): Int {
        if (sensor !in 0..359) return now
        val from = Math.floorMod(sensor + now + 180, 360) - 180
        if (kotlin.math.abs(from) <= 45 + STICKY) return now
        return when (Math.floorMod(sensor + 45, 360) / 90) { 0 -> 0; 1 -> -90; 2 -> 180; else -> 90 }
    }
    /** The matching android.view.Surface rotation: 0, 1, 2 or 3 quarter turns. */
    fun surface(turn: Int): Int = Math.floorMod(turn, 360) / 90
    fun of(surface: Int): Int = when (surface) { 1 -> 90; 2 -> 180; 3 -> -90; else -> 0 }
}
