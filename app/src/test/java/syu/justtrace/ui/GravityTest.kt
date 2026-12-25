package syu.justtrace.ui

import android.view.Surface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

private const val G = 9.81f
private const val SECOND = 1_000_000_000L

class GravityTest {

    // What the sensor reads with the phone's top edge raised by [degrees], the screen facing up
    private fun topRaised(degrees: Float): FloatArray {
        val radians = Math.toRadians(degrees.toDouble())
        return floatArrayOf(0f, G * sin(radians).toFloat(), G * cos(radians).toFloat())
    }

    private fun SteadySlant.add(topRaisedBy: Float, time: Long, rotation: Int = Surface.ROTATION_0) =
        add(topRaised(topRaisedBy), time, rotation)

    private fun assertSlant(degrees: Float, towards: Float, slant: Slant?) {
        assertEquals("degrees", degrees, slant!!.degrees, 0.01f)
        // -180 and 180 degrees are the same direction
        assertEquals("towards", 0.0, Math.IEEEremainder((slant.towards - towards).toDouble(), 360.0), 0.01)
    }

    @Test
    fun aPhoneLyingFlatLooksStraightDown() {
        assertEquals(0f, slantFromGravity(floatArrayOf(0f, 0f, G), Surface.ROTATION_0).degrees, 0f)
    }

    @Test
    fun raisingTheTopEdgeTiltsTheCameraForward() {
        assertSlant(15f, 0f, slantFromGravity(topRaised(15f), Surface.ROTATION_0))
    }

    @Test
    fun raisingTheRightEdgeTiltsItToTheRight() {
        val (_, y, z) = topRaised(15f)
        assertSlant(15f, 90f, slantFromGravity(floatArrayOf(y, 0f, z), Surface.ROTATION_0))
    }

    @Test
    fun aTurnedScreenTurnsTheDirection() {
        // The top edge of the phone is on the left of a screen turned a quarter to the left
        // (ROTATION_90), on the right of one turned to the right, and at the bottom upside down
        assertSlant(15f, -90f, slantFromGravity(topRaised(15f), Surface.ROTATION_90))
        assertSlant(15f, 90f, slantFromGravity(topRaised(15f), Surface.ROTATION_270))
        assertSlant(15f, 180f, slantFromGravity(topRaised(15f), Surface.ROTATION_180))
    }

    @Test
    fun aCameraLookingUpIsTiltedBeyondAQuarterTurn() {
        assertTrue(slantFromGravity(floatArrayOf(0f, 0f, -G), Surface.ROTATION_0).degrees > 90f)
    }

    @Test
    fun theFirstReadingIsTakenAsItIs() {
        assertSlant(15f, 0f, SteadySlant().add(15f, 0L))
    }

    @Test
    fun aTremblingReadingKeepsTheSlant() {
        val steady = SteadySlant()
        steady.add(15f, 0L)
        assertNull(steady.add(15.2f, SECOND / 10))
        assertNull(steady.add(14.8f, SECOND / 5))
    }

    @Test
    fun aNewTiltIsReachedSmoothly() {
        val steady = SteadySlant()
        steady.add(10f, 0L)
        val partWay = steady.add(20f, SECOND / 10)!!.degrees
        assertTrue("$partWay", partWay > 10.5f && partWay < 15f)
        var last = partWay
        for (i in 2..30) steady.add(20f, i * SECOND / 10)?.let { last = it.degrees }
        assertEquals(20f, last, HOLD_DEGREES)
    }

    @Test
    fun turningTheScreenChangesTheSlantAtOnce() {
        val steady = SteadySlant()
        steady.add(15f, 0L)
        assertSlant(15f, 180f, steady.add(15f, SECOND / 10, Surface.ROTATION_180))
    }

    @Test
    fun steepLooksAreNotAtFlatPaper() {
        assertEquals(Slant(), SteadySlant().add(60f, 0L))
    }

    @Test
    fun nearTheSteepestFlatPaperTheSlantDoesNotSwitchBackAndForth() {
        val steady = SteadySlant()
        assertSlant(49f, 0f, steady.add(49f, 0L))
        // Long steps, so that each reading is all but taken as it is
        assertEquals(Slant(), steady.add(51f, 1000 * SECOND))
        // Back just below the limit: still too steep
        assertNull(steady.add(49f, 2000 * SECOND))
        assertSlant(40f, 0f, steady.add(40f, 3000 * SECOND))
    }

    // What the sensor reads with the phone's left or right edge raised by [degrees]
    private fun leftRaised(degrees: Float) = topRaised(degrees).let { (_, y, z) -> floatArrayOf(-y, 0f, z) }
    private fun rightRaised(degrees: Float) = topRaised(degrees).let { (_, y, z) -> floatArrayOf(y, 0f, z) }

    @Test
    fun thePhoneLeansBackFromTheOneWhoLooksAtIt() {
        // Its far edge is the raised one, so that edge is up for them
        assertEquals(Hold.UPRIGHT, SteadyHold().add(topRaised(17f), 0L, Surface.ROTATION_0))
        assertEquals(Hold.TOP_RIGHT, SteadyHold().add(leftRaised(17f), 0L, Surface.ROTATION_0))
        assertEquals(Hold.TOP_LEFT, SteadyHold().add(rightRaised(17f), 0L, Surface.ROTATION_0))
    }

    @Test
    fun aPhoneHeldUprightOnItsSideIsNoticedToo() {
        assertEquals(Hold.TOP_RIGHT, SteadyHold().add(leftRaised(90f), 0L, Surface.ROTATION_0))
    }

    @Test
    fun aScreenThatHasTurnedAlreadyIsUpright() {
        assertEquals(Hold.UPRIGHT, SteadyHold().add(rightRaised(30f), 0L, Surface.ROTATION_90))
        assertEquals(Hold.UPRIGHT, SteadyHold().add(leftRaised(30f), 0L, Surface.ROTATION_270))
    }

    @Test
    fun aTurnedScreenCanLieOnItsSideToo() {
        assertEquals(Hold.TOP_RIGHT, SteadyHold().add(topRaised(17f), 0L, Surface.ROTATION_90))
        assertEquals(Hold.TOP_LEFT, SteadyHold().add(topRaised(17f), 0L, Surface.ROTATION_270))
    }

    @Test
    fun anAlmostFlatPhoneTellsNothing() {
        assertNull(SteadyHold().add(leftRaised(5f), 0L, Surface.ROTATION_0))
    }

    @Test
    fun aPhoneWithItsTopTowardsTheOneWhoLooksAtItTellsNothing() {
        assertNull(SteadyHold().add(topRaised(-17f), 0L, Surface.ROTATION_0))
    }

    @Test
    fun aCornerRaisedKeepsTheHold() {
        val steady = SteadyHold()
        steady.add(leftRaised(17f), 0L, Surface.ROTATION_0)
        val (side, _, z) = leftRaised(17f)
        assertNull(steady.add(floatArrayOf(side, -side, z), 1000 * SECOND, Surface.ROTATION_0))
        assertEquals(Hold.UPRIGHT, steady.add(topRaised(17f), 2000 * SECOND, Surface.ROTATION_0))
    }

    @Test
    fun aHoldIsToldOnce() {
        val steady = SteadyHold()
        steady.add(leftRaised(17f), 0L, Surface.ROTATION_0)
        assertNull(steady.add(leftRaised(20f), 1000 * SECOND, Surface.ROTATION_0))
    }
}
