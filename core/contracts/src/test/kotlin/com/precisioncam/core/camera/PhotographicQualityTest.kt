package com.precisioncam.core.camera

import com.precisioncam.core.device.FocusType
import org.junit.Assert.*
import org.junit.Test

class PhotographicQualityTest {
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
