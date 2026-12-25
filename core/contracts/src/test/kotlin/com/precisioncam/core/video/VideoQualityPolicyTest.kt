package com.precisioncam.core.video

import com.precisioncam.core.performance.ThermalState
import org.junit.Assert.*
import org.junit.Test

class VideoQualityPolicyTest {
    private val all = RecordingQuality.entries.toSet()
    @Test fun theBestAdvertisedQualityIsChosenAndNeverInvented() {
        assertEquals(RecordingQuality.UHD, VideoQualityPolicy.select(all, null, ThermalState.NOMINAL, Long.MAX_VALUE).selected)
        assertEquals(RecordingQuality.FHD, VideoQualityPolicy.select(all, null, ThermalState.NOMINAL, 64L shl 20).selected)
        assertEquals(RecordingQuality.HD, VideoQualityPolicy.select(all, null, ThermalState.NOMINAL, 32L shl 20).selected)
        assertEquals(RecordingQuality.HD, VideoQualityPolicy.select(setOf(RecordingQuality.HD, RecordingQuality.SD), null, ThermalState.LIGHT, Long.MAX_VALUE).selected)
        assertNull(VideoQualityPolicy.select(emptySet(), null, ThermalState.NOMINAL, Long.MAX_VALUE).selected)
    }
    @Test fun failedProfilesAreAvoidedWhileASafeAlternativeExists() {
        fun next(failed: Set<RecordingQuality>, advertised: Set<RecordingQuality>) =
            VideoQualityPolicy.selectAvoiding(failed, advertised, null, ThermalState.NOMINAL, Long.MAX_VALUE).selected
        val two = setOf(RecordingQuality.FHD, RecordingQuality.HD)
        assertEquals(RecordingQuality.FHD, next(emptySet(), two))
        assertEquals(RecordingQuality.HD, next(setOf(RecordingQuality.FHD), two))
    }
    @Test fun aFailedBindNeverRemovesTheLastSafeProfile() {
        fun next(failed: Set<RecordingQuality>, advertised: Set<RecordingQuality>, thermal: ThermalState = ThermalState.NOMINAL) =
            VideoQualityPolicy.selectAvoiding(failed, advertised, null, thermal, Long.MAX_VALUE).selected
        val hd = setOf(RecordingQuality.HD)
        assertEquals(RecordingQuality.HD, next(hd, hd))
        assertEquals("A phone that cannot open its largest size records in the next one", RecordingQuality.HD, next(setOf(RecordingQuality.UHD), setOf(RecordingQuality.HD, RecordingQuality.UHD)))
        assertNull("Resource limits still apply", next(hd, hd, ThermalState.CRITICAL))
        assertNull(next(emptySet(), emptySet()))
    }
    @Test fun unknownThermalAndMemoryCannotBeBypassedByExplicitSelection() {
        for (thermal in ThermalState.entries) for (memory in listOf(Long.MIN_VALUE, 0L, 16L shl 20, 48L shl 20, Long.MAX_VALUE)) {
            val result = VideoQualityPolicy.select(all, RecordingQuality.UHD, thermal, memory)
            assertTrue(result.selected == null || result.selected in result.eligible)
            if (thermal in setOf(ThermalState.SEVERE, ThermalState.CRITICAL) || memory < 16L shl 20) assertNull(result.selected)
            if (thermal in setOf(ThermalState.UNKNOWN, ThermalState.MODERATE) && result.selected != null) assertTrue(result.selected <= RecordingQuality.FHD)
        }
    }
    @Test fun explicitHighProfileNeedsAdvertisedProfileAndExtraHeadroom() {
        assertEquals(RecordingQuality.UHD, VideoQualityPolicy.select(all, RecordingQuality.UHD, ThermalState.NOMINAL, 96L shl 20).selected)
        assertEquals(RecordingQuality.FHD, VideoQualityPolicy.select(all, RecordingQuality.UHD, ThermalState.NOMINAL, 95L shl 20).selected)
        assertEquals(QualitySelectionReason.REQUEST_UNAVAILABLE, VideoQualityPolicy.select(setOf(RecordingQuality.SD), RecordingQuality.FHD, ThermalState.NOMINAL, Long.MAX_VALUE).reason)
        assertNull(VideoQualityPolicy.select(emptySet(), null, ThermalState.UNKNOWN, Long.MAX_VALUE).selected)
    }
}
