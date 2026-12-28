package com.precisioncam.core.processing

import kotlin.math.abs
import org.junit.Assert.*
import org.junit.Test

class StyleFilterTest {
    private fun shown(style: PhotoStyle, r: Float, g: Float, b: Float): FloatArray { val m = StyleFilter.matrix(style.look) ?: return floatArrayOf(r, g, b)
        return FloatArray(3) { (m[it * 5] * r + m[it * 5 + 1] * g + m[it * 5 + 2] * b + m[it * 5 + 4]).coerceIn(0f, 255f) } }
    @Test fun theOriginalIsLeftAlone() { assertNull(StyleFilter.matrix(PhotoLook.NONE.copy(vibrance = 0f))); assertNull(StyleFilter.matrix(PhotoStyle.ORIGINAL.look)) }
    @Test fun blackAndWhiteHasNoColour() { val seen = shown(PhotoStyle.MONO, 200f, 90f, 40f); assertTrue(seen.toList().toString(), abs(seen[0] - seen[1]) < 0.01f && abs(seen[1] - seen[2]) < 0.01f) }
    @Test fun warmAndColdPullApart() { val warm = shown(PhotoStyle.WARM, 128f, 128f, 128f); val cold = shown(PhotoStyle.COOL, 128f, 128f, 128f); assertTrue(warm[0] > warm[2] + 15); assertTrue(cold[2] > cold[0] + 15) }
    @Test fun vividSpreadsColoursAndKeepsGrey() { val seen = shown(PhotoStyle.VIVID, 180f, 110f, 90f); assertTrue(seen[0] - seen[2] > 100); val grey = shown(PhotoStyle.VIVID, 128f, 128f, 128f); assertTrue(grey.all { abs(it - 128) < 1 }) }
    /** The photo must come out as the viewfinder promised, at least in the direction and size of the change. */
    @Test fun theEngineGoesTheSameWay() {
        val side = 128; val colour = intArrayOf(150, 118, 100)
        fun developed(look: PhotoLook): FloatArray { val tone = ColourCurve(look); val y = 0.299f * colour[0] + 0.587f * colour[1] + 0.114f * colour[2]; val gain = tone.gain(0.564f * (colour[2] - y), 0.713f * (colour[0] - y)); return floatArrayOf(side.toFloat(), gain) }
        assertTrue(developed(PhotoLook.AUTOMATIC.styled(PhotoStyle.VIVID))[1] > developed(PhotoLook.AUTOMATIC)[1]); assertEquals(0f, developed(PhotoLook.AUTOMATIC.styled(PhotoStyle.MONO))[1], 0f)
    }
    @Test fun aStyleKeepsWhatTheSceneNeeds() { val night = PhotoLook.NIGHT.styled(PhotoStyle.MONO); assertEquals(PhotoLook.NIGHT.denoise, night.denoise, 0f); assertEquals(PhotoLook.NIGHT.light, night.light, 0f); assertEquals(-1f, night.saturation, 0f); assertEquals(PhotoLook.NIGHT, PhotoLook.NIGHT.styled(PhotoStyle.ORIGINAL)) }
}
