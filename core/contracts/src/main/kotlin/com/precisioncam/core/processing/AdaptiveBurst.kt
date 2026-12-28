package com.precisioncam.core.processing

/**
 * How many photos the ordinary profile takes for one picture. In good light a second one adds nothing that anybody would see, and one is quicker.
 * In a room noise is what separates a good photo from a poor one, and three or four exposures take most of it away.
 */
object AdaptiveBurst {
    private const val SLOW = 50_000_000L
    fun frames(iso: Int?, exposureNanos: Long?, /** Much of the picture is white already. */ burnt: Boolean, /** Something fast is in it, which several photos cannot agree on. */ moving: Boolean): Int = when {
        moving -> 1
        iso != null && (iso >= 800 || iso >= 320 && (exposureNanos ?: 0) >= SLOW) -> 4
        burnt || iso != null && iso >= 320 -> 3
        else -> 1
    }
}
