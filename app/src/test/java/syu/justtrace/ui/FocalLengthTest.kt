package syu.justtrace.ui

import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FocalLengthTest {

    // The Galaxy S24's main camera, as it reports itself: a 5.4 mm lens on an 8.16 mm wide sensor
    // of 4080 x 3060 pixels, so its lens is 2700 pixels away from the sensor
    private fun s24With(
        focalMm: Float = 5.4f,
        sensorWidthMm: Float = 8.16f,
        pixelArrayWidth: Int = 4080,
        activeSize: Size = Size(4080f, 3060f)
    ) = focalShare(focalMm, sensorWidthMm, pixelArrayWidth, activeSize)

    private val s24 = 2700f / 4080f

    @Test
    fun theS24LensIsTwoThirdsOfThePreviewsLongSide() {
        assertEquals(s24, s24With()!!, 0.0001f)
    }

    @Test
    fun theS24PreviewFillsTheScreenHeight() {
        // 1080 x 2340: the 4:3 preview is cut at the sides
        assertEquals(1549f, focalInView(s24, Size(1080f, 2340f), zoom = 1f), 1f)
        // Turned sideways, the same
        assertEquals(1549f, focalInView(s24, Size(2340f, 1080f), zoom = 1f), 1f)
    }

    @Test
    fun zoomScalesTheFocalLength() {
        assertEquals(1549f * 0.6f, focalInView(s24, Size(1080f, 2340f), zoom = 0.6f), 1f)
        assertEquals(1549f * 2f, focalInView(s24, Size(1080f, 2340f), zoom = 2f), 2f)
    }

    @Test
    fun aSquarishViewCutsThePreviewAtTheEnds() {
        // The preview's short side fills 1000 px, so its long side is 1333 px
        assertEquals(1333.3f * 0.5f, focalInView(0.5f, Size(1000f, 1000f), zoom = 1f), 0.1f)
    }

    @Test
    fun aWideSensorGivesThePreviewOnlyItsMiddle() {
        // A 16:9 sensor: the 4:3 preview takes 2400 of its 3200 pixels across
        val share = focalShare(4f, sensorWidthMm = 6.4f, pixelArrayWidth = 3200, activeSize = Size(3200f, 1800f))
        assertEquals(2000f / 2400f, share!!, 0.0001f)
    }

    @Test
    fun missingOrUnbelievableValuesGiveNothing() {
        assertNull(s24With(focalMm = 0f))
        assertNull(s24With(sensorWidthMm = 0f))
        assertNull(s24With(pixelArrayWidth = 0))
        assertNull(s24With(activeSize = Size.Zero))
        // A 54 mm "lens" on a phone sensor
        assertNull(s24With(focalMm = 54f))
    }
}
