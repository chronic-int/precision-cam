package com.precisioncam.core.camera

import com.precisioncam.core.device.FocusType
import org.junit.Assert.*
import org.junit.Test

class PhotographicQualityTest {
    @Test fun exactCeilingAndImmediateNeighboursAreInclusiveWithoutUpscaling() {
        assertEquals(16_900_000L, JpegCapturePolicy.MAX_PIXELS)
        for (pixels in 16_899_998..16_900_002) {
            val size = PhotoDimensions(pixels, 1)
            assertEquals(if (pixels <= 16_900_000) size else null, JpegCapturePolicy.preferred(listOf(size)))
        }
        assertEquals(PhotoDimensions(4096, 3072), JpegCapturePolicy.preferred(listOf(PhotoDimensions(4096, 3072))))
        assertEquals("A 13 MP sensor is an ordinary photo", PhotoDimensions(4160, 3120), JpegCapturePolicy.preferred(listOf(PhotoDimensions(4160, 3120))))
        assertNull(JpegCapturePolicy.preferred(listOf(PhotoDimensions(5000, 4000))))
    }
    @Test fun orientationDuplicatesOrderAndFallbackKeepRealAdvertisedDimensions() {
        val candidates = listOf(PhotoDimensions(3000, 4000), PhotoDimensions(5000, 3000), PhotoDimensions(4000, 3000))
        for (rotation in candidates.indices) {
            val ordered = candidates.drop(rotation) + candidates.take(rotation)
            assertTrue(JpegCapturePolicy.preferred(ordered) in listOf(candidates[0], candidates[2]))
        }
        assertEquals(PhotoDimensions(5000, 3000), JpegCapturePolicy.preferred(listOf(PhotoDimensions(5000, 3000), PhotoDimensions(5000, 3000))))
        assertEquals(PhotoDimensions(4000, 3000), JpegCapturePolicy.preferred(List(10) { PhotoDimensions(4000, 3000) }))
    }
    @Test fun seededSizeExplorationNeverExceedsCeilingOrInventsAPixelSize() {
        val random = java.util.Random(12900000)
        repeat(1000) {
            val sizes = List(20) { PhotoDimensions(1 + random.nextInt(15000), 1 + random.nextInt(15000)) }
            val chosen = JpegCapturePolicy.preferred(sizes)
            val allowed = sizes.filter { it.pixels <= JpegCapturePolicy.MAX_PIXELS }
            assertEquals(allowed.isEmpty(), chosen == null)
            if (chosen != null) {
                assertTrue(chosen in allowed)
                if (allowed.any { it.isFourThree }) assertTrue(chosen.isFourThree)
                assertFalse(allowed.any { it.isFourThree == chosen.isFourThree && it.pixels > chosen.pixels })
            }
        }
    }
    @Test fun invalidDimensionsAreRejectedAndExtremeOrientationsStayOverflowSafe() {
        for ((width, height) in listOf(0 to 1, 1 to 0, -1 to 1, 1 to Int.MIN_VALUE)) {
            assertThrows(IllegalArgumentException::class.java) { PhotoDimensions(width, height) }
        }
        assertNull(JpegCapturePolicy.preferred(listOf(PhotoDimensions(Int.MAX_VALUE, 1), PhotoDimensions(1, Int.MAX_VALUE))))
    }
    @Test fun payloadBoundaryAndHeapReserveAreIndependentOfResolution() {
        val limit = JpegAdmission.MAX_PAYLOAD_BYTES
        for (length in listOf(4L, limit - 1, limit)) {
            assertNull(JpegAdmission.assess(length, length * 3))
            assertEquals(JpegAdmissionFailure.HEAP_RESERVE, JpegAdmission.assess(length, length * 3 - 1))
        }
        for (length in listOf(Long.MIN_VALUE, -1, 0, 3)) assertEquals(JpegAdmissionFailure.INVALID_LENGTH, JpegAdmission.assess(length, Long.MAX_VALUE))
        for (length in listOf(limit + 1, Long.MAX_VALUE)) assertEquals(JpegAdmissionFailure.PAYLOAD_LIMIT, JpegAdmission.assess(length, Long.MAX_VALUE))
        assertEquals(JpegAdmissionFailure.HEAP_RESERVE, JpegAdmission.assess(4, -1))
        assertNull(JpegAdmission.assess(limit, Long.MAX_VALUE))
    }
    @Test fun discoveryIsImmutableAndNeverCrossesGenerationOrTreatsSlowSizesAsOrdinary() {
        val current = com.precisioncam.core.device.SessionGeneration("rear", "test", 1)
        val original = mutableListOf(PhotoDimensions(1280, 960))
        val inventory = JpegResolutionInventory(current, original, listOf(PhotoDimensions(8000, 6000)), null, false)
        original.clear()
        assertEquals(PhotoDimensions(1280, 960), inventory.ordinaryRequest(current))
        assertNull(inventory.ordinaryRequest(current.copy(number = 2)))
        assertNull(inventory.ordinaryRequest(current.copy(cameraId = "front")))
        assertNull(inventory.maximumSensorMode)
        assertEquals(emptyList<PhotoDimensions>(), JpegResolutionInventory(current, emptyList(), emptyList(), emptyList(), true).maximumSensorMode)
    }
    @Test fun boundedStandardPhotoResolutionReplacesSmallPreviewLikeTarget() {
        assertEquals(PhotoDimensions(4000, 3000), JpegCapturePolicy.preferred(listOf(
            PhotoDimensions(1920, 1440), PhotoDimensions(8000, 6000), PhotoDimensions(4000, 3000))))
    }
    @Test fun fourThreeIsPreferredWithoutInventingUnsupportedSizes() {
        assertEquals(PhotoDimensions(1600, 1200), JpegCapturePolicy.preferred(listOf(PhotoDimensions(3840, 2160), PhotoDimensions(1600, 1200))))
        assertNull(JpegCapturePolicy.preferred(emptyList()))
        assertNull(JpegCapturePolicy.preferred(listOf(PhotoDimensions(8000, 6000))))
    }
    @Test fun pixelArithmeticCannotOverflowInt() {
        assertEquals(4_611_686_014_132_420_609L, PhotoDimensions(Int.MAX_VALUE, Int.MAX_VALUE).pixels)
        assertNull(JpegCapturePolicy.preferred(listOf(PhotoDimensions(Int.MAX_VALUE, Int.MAX_VALUE))))
    }
    @Test fun fixedFocusAndAeOnlyNeverClaimAutofocusSuccess() {
        assertEquals(FocusFeedback.METERING_COMPLETE, FocusFeedbackPolicy.completed(FocusType.FIXED, true, true))
        assertEquals(FocusFeedback.METERING_COMPLETE, FocusFeedbackPolicy.completed(FocusType.VARIABLE, false, true))
    }
    @Test fun autofocusResultHasExplicitSuccessAndFailureWithoutSharpnessClaim() {
        assertEquals(FocusFeedback.AF_REPORTED_SUCCESS, FocusFeedbackPolicy.completed(FocusType.VARIABLE, true, true))
        assertEquals(FocusFeedback.AF_NOT_CONFIRMED, FocusFeedbackPolicy.completed(FocusType.VARIABLE, true, false))
    }
    @Test fun unknownOrUncorrelatedSensorTimeDoesNotBecomeShutterLag() {
        assertNull(CaptureTiming.shutterToExposureMillis(1_000, 2_000, false))
        assertNull(CaptureTiming.shutterToExposureMillis(2_000, 1_000, true))
        assertNull(CaptureTiming.shutterToExposureMillis(1_000, null, true))
        assertEquals(125.0, CaptureTiming.shutterToExposureMillis(1_000_000_000, 1_125_000_000, true)!!, 0.0001)
        assertNotNull(CaptureTiming.shutterToExposureMillis(0, Long.MAX_VALUE, true))
    }
}
