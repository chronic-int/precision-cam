package com.precisioncam.core.video

import com.precisioncam.core.performance.ThermalState
import org.junit.Assert.*
import org.junit.Test

class SoundLevelTest {
    @Test fun `speech stands in the middle silence shows nothing and a shout reaches the end`() {
        assertEquals(0f, SoundLevel.shown(0.0, 0f), 0f); assertEquals(0f, SoundLevel.shown(Double.NaN, 0f), 0f); assertEquals(0f, SoundLevel.shown(-1.0, 0f), 0f)
        assertTrue(SoundLevel.shown(0.05, 0f) in 0.4f..0.7f); assertEquals(1f, SoundLevel.shown(1.0, 0f), 1e-6f); assertEquals(1f, SoundLevel.shown(7.0, 0f), 1e-6f)
        assertTrue(SoundLevel.tooLoud(SoundLevel.shown(0.95, 0f))); assertFalse(SoundLevel.tooLoud(SoundLevel.shown(0.3, 0f)))
    }
    @Test fun `a clap can still be seen afterwards`() {
        var shown = SoundLevel.shown(0.9, 0f); var steps = 0; while (shown > 0f) { val next = SoundLevel.shown(0.0, shown); assertTrue(next < shown); shown = next; steps++ }
        assertTrue("$steps", steps in 5..12)
    }
    @Test fun `a full file is followed by another only on a cool phone with room`() {
        val room = 3 * (1L shl 30) + VideoAdmissionPolicy.DISK_RESERVE
        assertEquals(1L shl 30, VideoAdmissionPolicy.following(room, ThermalState.NOMINAL)!!.maximumBytes)
        for (warm in listOf(ThermalState.MODERATE, ThermalState.SEVERE, ThermalState.CRITICAL, ThermalState.UNKNOWN)) assertNull("$warm", VideoAdmissionPolicy.following(room, warm))
        assertNull(VideoAdmissionPolicy.following(200L * 1024 * 1024, ThermalState.NOMINAL)); assertNull(VideoAdmissionPolicy.following(-5, ThermalState.NOMINAL))
    }
}
