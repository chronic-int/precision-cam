package com.precisioncam.core.video

import com.precisioncam.core.performance.ThermalState
import org.junit.Assert.*
import org.junit.Test

class VideoAdmissionTest {
    @Test fun `thermal escalation stops existing clips without claiming critical for severe`() {
        assertEquals(RecordingError.THERMAL_THROTTLED, VideoAdmissionPolicy.continuationFailure(ThermalState.SEVERE, 0))
        assertEquals(RecordingError.THERMAL_CRITICAL, VideoAdmissionPolicy.continuationFailure(ThermalState.CRITICAL, 0))
        for (thermal in listOf(ThermalState.UNKNOWN, ThermalState.MODERATE)) {
            assertNull(VideoAdmissionPolicy.continuationFailure(thermal, 1_199_999_999_999))
            assertEquals(RecordingError.RESOURCE_LIMIT, VideoAdmissionPolicy.continuationFailure(thermal, 1_200_000_000_000))
            assertEquals(RecordingError.RESOURCE_LIMIT, VideoAdmissionPolicy.continuationFailure(thermal, Long.MAX_VALUE))
            assertNull(VideoAdmissionPolicy.continuationFailure(thermal, 1_200_000_000_000, configuredDurationMillis = 1_200_000)) // Recorder already owns this declared limit.
        }
        assertNull(VideoAdmissionPolicy.continuationFailure(ThermalState.NOMINAL, 1_900_000_000_000))
    }
    private fun assess(disk: Long = Long.MAX_VALUE, memory: Long = Long.MAX_VALUE, thermal: ThermalState = ThermalState.NOMINAL,
        audio: Boolean = false, permission: Boolean = false, session: Boolean = true, busy: Boolean = false) =
        VideoAdmissionPolicy.assess(session, true, audio, permission, busy, disk, memory, thermal)
    @Test fun `unknown and moderate record for a shorter time but not in smaller files`() {
        for (thermal in listOf(ThermalState.UNKNOWN, ThermalState.MODERATE)) {
            val limits = assess(thermal = thermal).limits!!
            assertEquals(1_200_000, limits.maximumDurationMillis)
            assertEquals(VideoAdmissionPolicy.MAXIMUM_BYTES, limits.maximumBytes)
        }
    }
    @Test fun `unknown audio permission never silently changes an audio request to silent`() {
        assertEquals(setOf(VideoAdmissionBlock.AUDIO_PERMISSION), assess(audio = true).blockers)
        assertNotNull(assess(audio = false).limits)
        assertNotNull(assess(audio = true, permission = true).limits)
    }
    @Test fun `overflow negative figures storage memory thermal busy and stale sessions deny`() {
        assertEquals(VideoAdmissionPolicy.MAXIMUM_BYTES, assess().limits!!.maximumBytes)
        assertEquals("The gallery copy must fit as well", 1L shl 30, assess(disk = 3 * (1L shl 30) + VideoAdmissionPolicy.DISK_RESERVE).limits!!.maximumBytes)
        assertTrue(VideoAdmissionBlock.STORAGE in assess(disk = Long.MIN_VALUE).blockers)
        assertTrue(VideoAdmissionBlock.MEMORY in assess(memory = -1).blockers)
        assertTrue(VideoAdmissionBlock.THERMAL in assess(thermal = ThermalState.SEVERE).blockers)
        assertTrue(VideoAdmissionBlock.SESSION in assess(session = false).blockers)
        assertTrue(VideoAdmissionBlock.BUSY in assess(busy = true).blockers)
    }
}
