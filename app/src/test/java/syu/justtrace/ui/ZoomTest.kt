package syu.justtrace.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ZoomTest {

    private fun assertSplit(expectedCamera: Float, expectedPreview: Float, split: ZoomSplit) {
        assertEquals("camera zoom", expectedCamera, split.cameraZoom, 0.0001f)
        assertEquals("preview scale", expectedPreview, split.previewScale, 0.0001f)
    }

    @Test
    fun cameraDoesAllZoomWithinItsRange() {
        assertSplit(2.5f, 1f, splitZoom(2.5f, cameraMin = 1f, cameraMax = 8f))
    }

    @Test
    fun previewIsEnlargedWhenCameraHasNoZoom() {
        // Some cameras (e.g. the emulator's back camera) report a range of 1..1
        assertSplit(1f, 3f, splitZoom(3f, cameraMin = 1f, cameraMax = 1f))
    }

    @Test
    fun previewMakesUpZoomBeyondCameraMax() {
        assertSplit(4f, 2f, splitZoom(8f, cameraMin = 1f, cameraMax = 4f))
    }

    @Test
    fun requestBelowCameraMinUsesMinWithoutShrinkingPreview() {
        assertSplit(1f, 1f, splitZoom(0.6f, cameraMin = 1f, cameraMax = 8f))
    }

    @Test
    fun wideAngleZoomBelowOneGoesToCamera() {
        assertSplit(0.6f, 1f, splitZoom(0.6f, cameraMin = 0.6f, cameraMax = 10f))
    }

    @Test
    fun sliderAlwaysReachesAtLeastFourTimes() {
        assertEquals(1f..4f, zoomSliderRange(cameraMin = 1f, cameraMax = 1f))
    }

    @Test
    fun sliderFollowsCameraRangeUpToTenTimes() {
        assertEquals(0.6f..8f, zoomSliderRange(cameraMin = 0.6f, cameraMax = 8f))
        assertEquals(1f..10f, zoomSliderRange(cameraMin = 1f, cameraMax = 30f))
    }
}
