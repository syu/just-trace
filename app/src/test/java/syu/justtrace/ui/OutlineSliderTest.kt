package syu.justtrace.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class OutlineSliderTest {

    @Test
    fun leftmostPositionMeansOff() {
        assertNull(outlineLevelForSlider(OUTLINE_SLIDER_OFF))
    }

    @Test
    fun positionsBelowLowestLevelMeanOff() {
        assertNull(outlineLevelForSlider(OUTLINE_LEVEL_MIN - 0.5f))
    }

    @Test
    fun aScreenReadersFirstStepTurnsOutlineOn() {
        // It moves a slider by a twentieth of its range
        val step = (OUTLINE_LEVEL_MAX - OUTLINE_SLIDER_OFF) / 20
        assertNotNull(outlineLevelForSlider(OUTLINE_SLIDER_OFF + step))
    }

    @Test
    fun lowestLevelTurnsOutlineOn() {
        assertEquals(OUTLINE_LEVEL_MIN, outlineLevelForSlider(OUTLINE_LEVEL_MIN)!!, 0f)
    }

    @Test
    fun levelsAboveMinimumAreKept() {
        assertEquals(50f, outlineLevelForSlider(50f)!!, 0f)
        assertEquals(OUTLINE_LEVEL_MAX, outlineLevelForSlider(OUTLINE_LEVEL_MAX)!!, 0f)
    }
}
