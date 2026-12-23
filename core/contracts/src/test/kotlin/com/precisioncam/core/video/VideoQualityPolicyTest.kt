package com.precisioncam.core.video

import com.precisioncam.core.performance.ThermalState
import org.junit.Assert.*
import org.junit.Test

class VideoQualityPolicyTest {
    private val all = RecordingQuality.entries.toSet()
    @Test fun balancedPrefersFhdButNeverInventsIt() {
        assertEquals(RecordingQuality.FHD, VideoQualityPolicy.select(all, null, ThermalState.NOMINAL, Long.MAX_VALUE).selected)
        assertEquals(RecordingQuality.HD, VideoQualityPolicy.select(setOf(RecordingQuality.HD, RecordingQuality.SD), null, ThermalState.LIGHT, Long.MAX_VALUE).selected)
        assertNull(VideoQualityPolicy.select(setOf(RecordingQuality.UHD), null, ThermalState.NOMINAL, Long.MAX_VALUE).selected)
    }
    @Test fun unknownThermalAndMemoryCannotBeBypassedByExplicitSelection() {
        for (thermal in ThermalState.entries) for (memory in listOf(Long.MIN_VALUE, 0L, 16L shl 20, 48L shl 20, Long.MAX_VALUE)) {
            val result = VideoQualityPolicy.select(all, RecordingQuality.UHD, thermal, memory)
            assertTrue(result.selected == null || result.selected in result.eligible)
            if (thermal in setOf(ThermalState.SEVERE, ThermalState.CRITICAL) || memory < 16L shl 20) assertNull(result.selected)
            if (thermal in setOf(ThermalState.UNKNOWN, ThermalState.MODERATE) && result.selected != null) assertTrue(result.selected in setOf(RecordingQuality.HD, RecordingQuality.SD))
        }
    }
    @Test fun explicitHighProfileNeedsAdvertisedProfileAndExtraHeadroom() {
        assertEquals(RecordingQuality.UHD, VideoQualityPolicy.select(all, RecordingQuality.UHD, ThermalState.NOMINAL, 96L shl 20).selected)
        assertEquals(RecordingQuality.FHD, VideoQualityPolicy.select(all, RecordingQuality.UHD, ThermalState.NOMINAL, 95L shl 20).selected)
        assertEquals(QualitySelectionReason.REQUEST_UNAVAILABLE, VideoQualityPolicy.select(setOf(RecordingQuality.SD), RecordingQuality.FHD, ThermalState.NOMINAL, Long.MAX_VALUE).reason)
        assertNull(VideoQualityPolicy.select(emptySet(), null, ThermalState.UNKNOWN, Long.MAX_VALUE).selected)
    }
}
