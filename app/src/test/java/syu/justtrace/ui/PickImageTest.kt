package syu.justtrace.ui

import android.content.pm.ActivityInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PickImageTest {

    @Test
    fun thePickerTurnsTheWayThePhoneLies() {
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, pickerOrientation(Hold.TOP_LEFT, screenTurns = true))
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE, pickerOrientation(Hold.TOP_RIGHT, screenTurns = true)
        )
        assertNull(pickerOrientation(Hold.UPRIGHT, screenTurns = true))
    }

    @Test
    fun thePickerStaysAsItIsWhenTheScreenMayNotTurn() {
        for (hold in Hold.entries) assertNull(pickerOrientation(hold, screenTurns = false))
    }
}
