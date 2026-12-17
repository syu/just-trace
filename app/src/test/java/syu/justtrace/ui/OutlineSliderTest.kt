package syu.justtrace.ui

import org.junit.Assert.assertEquals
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
    fun lowestLevelTurnsOutlineOn() {
        assertEquals(OUTLINE_LEVEL_MIN, outlineLevelForSlider(OUTLINE_LEVEL_MIN)!!, 0f)
    }

    @Test
    fun levelsAboveMinimumAreKept() {
        assertEquals(50f, outlineLevelForSlider(50f)!!, 0f)
        assertEquals(OUTLINE_LEVEL_MAX, outlineLevelForSlider(OUTLINE_LEVEL_MAX)!!, 0f)
    }
}
