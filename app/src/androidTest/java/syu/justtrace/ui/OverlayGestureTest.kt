package syu.justtrace.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/**
 * Real one- and two-finger touches on the picture and beside it. The calculation itself is in
 * PlacementTest.
 */
class OverlayGestureTest {

    @get:Rule
    val compose = createComposeRule()

    private var placement by mutableStateOf(Placement())
    private var locked by mutableStateOf(false)
    private var cameraZoom = 1f

    @Before
    fun showPicture() {
        compose.setContent {
            OverlayCanvas(
                bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888),
                fit = 0.6f,
                opacity = { 1f },
                placement = { placement },
                warp = { null },
                locked = locked,
                onPlacementChange = { _, change -> placement = change(placement) },
                onCameraZoom = { cameraZoom *= it },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("picture")
            )
        }
    }

    private fun touch(gesture: TouchInjectionScope.() -> Unit) {
        compose.onNodeWithTag("picture").performTouchInput(gesture)
        compose.waitForIdle()
    }

    /** One finger, a fifth of the width to the right. */
    private fun TouchInjectionScope.dragRight() {
        down(center)
        repeat(20) { moveBy(Offset(width * 0.01f, 0f)) }
        up()
    }

    /** Two fingers on opposite sides of [middle], moving to a new distance and angle. */
    private fun TouchInjectionScope.twoFingers(
        middle: Offset, fromRadius: Float, toRadius: Float, degrees: Float
    ) {
        fun arm(part: Float): Offset {
            val angle = Math.toRadians(degrees * part.toDouble())
            val radius = fromRadius + (toRadius - fromRadius) * part
            return Offset((cos(angle) * radius).toFloat(), (sin(angle) * radius).toFloat())
        }
        down(0, middle - arm(0f))
        down(1, middle + arm(0f))
        for (step in 1..40) {
            updatePointerTo(0, middle - arm(step / 40f))
            updatePointerTo(1, middle + arm(step / 40f))
            move()
        }
        up(0)
        up(1)
    }

    @Test
    fun oneFingerDrags() {
        touch { dragRight() }
        // The first few pixels are lost while the touch is recognised as a drag
        assertTrue("offset ${placement.offset}", placement.offset.x in 0.12f..0.2f)
        assertEquals(0f, placement.offset.y, 0.001f)
        assertEquals(1f, placement.zoom, 0f)
        assertEquals(0f, placement.twist, 0f)
    }

    @Test
    fun pinchResizesAroundTheFingersWithoutTurning() {
        touch { twoFingers(Offset(width * 0.75f, centerY), width * 0.1f, width * 0.2f, degrees = 3f) }
        assertTrue("zoom ${placement.zoom}", placement.zoom in 1.5f..2f)
        assertEquals(0f, placement.twist, 0f)
        // Growing around fingers on the right pushes the picture's centre to the left
        assertEquals(-0.25f * (placement.zoom - 1), placement.offset.x, 0.02f)
        assertEquals(1f, cameraZoom, 0f)
    }

    @Test
    fun pinchBesideThePictureZoomsTheCamera() {
        // The square picture is 0.6 of the width across, in the middle of a taller screen
        touch { twoFingers(Offset(centerX, height * 0.1f), width * 0.1f, width * 0.2f, degrees = 30f) }
        assertTrue("camera zoom $cameraZoom", cameraZoom in 1.5f..2f)
        assertEquals(Placement(), placement)
    }

    @Test
    fun oneFingerBesideThePictureStillDragsIt() {
        touch {
            down(Offset(centerX, height * 0.1f))
            repeat(20) { moveBy(Offset(width * 0.01f, 0f)) }
            up()
        }
        assertTrue("offset ${placement.offset}", placement.offset.x > 0.1f)
        assertEquals(1f, cameraZoom, 0f)
    }

    @Test
    fun lockedPictureStaysPut() {
        locked = true
        touch { twoFingers(center, width * 0.1f, width * 0.3f, degrees = 60f) }
        touch { dragRight() }
        assertEquals(Placement(), placement)
    }

    @Test
    fun twistTurns() {
        touch { twoFingers(center, width * 0.2f, width * 0.2f, degrees = 60f) }
        assertTrue("twist ${placement.twist}", placement.twist in 40f..60f)
    }
}
