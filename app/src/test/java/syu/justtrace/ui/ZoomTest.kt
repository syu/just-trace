package syu.justtrace.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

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

    private val phoneRange = 0.6f..10f

    @Test
    fun oneIsInTheMiddleOfTheSlider() {
        assertEquals(-1f..1f, zoomSliderPositions(phoneRange))
        assertEquals(0f, sliderForZoom(1f, phoneRange), 0f)
        assertEquals(1f, zoomForSlider(0f, phoneRange), 0f)
        // Easy to hit: a little off still counts
        assertEquals(1f, zoomForSlider(0.02f, phoneRange), 0f)
        assertEquals(1f, zoomForSlider(-0.02f, phoneRange), 0f)
    }

    @Test
    fun cameraThatCannotZoomOutStartsAtOne() {
        assertEquals(0f..1f, zoomSliderPositions(1f..4f))
        assertEquals(1f, zoomForSlider(0f, 1f..4f), 0f)
    }

    @Test
    fun sliderReachesTheEndsOfTheRange() {
        for (range in listOf(phoneRange, 0.553f..7.958f, 1f..4f)) {
            val positions = zoomSliderPositions(range)
            assertEquals(range.start, zoomForSlider(positions.start, range), 0.005f)
            assertEquals(range.endInclusive, zoomForSlider(positions.endInclusive, range), 0.005f)
            assertEquals(positions.start, sliderForZoom(range.start, range), 0.0001f)
            assertEquals(positions.endInclusive, sliderForZoom(range.endInclusive, range), 0.0001f)
        }
    }

    @Test
    fun sliderStaysWhereItsZoomPutsIt() {
        for (hundredths in 60..1000) {
            val zoom = hundredths / 100f
            val position = sliderForZoom(zoom, phoneRange)
            if (abs(position) >= 0.03f) assertEquals(zoom, zoomForSlider(position, phoneRange), 0.0001f)
        }
    }

    @Test
    fun lowZoomGetsMoreRoomThanHighZoom() {
        val low = sliderForZoom(2f, phoneRange) - sliderForZoom(1f, phoneRange)
        val high = sliderForZoom(10f, phoneRange) - sliderForZoom(5f, phoneRange)
        assertTrue("1x to 2x: $low, 5x to 10x: $high", low > 2 * high)
    }
}
