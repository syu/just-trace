package syu.justtrace.ui

import android.content.pm.ActivityInfo
import android.view.Surface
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

    @Test
    fun whatIsShownStaysStillOnThePhoneWhenTheScreenTurns() {
        // Android turns what it shows clockwise on the phone by as many quarters as its rotation
        assertEquals(-90f, turnToStayStill(Surface.ROTATION_0, Surface.ROTATION_90), 0f)
        assertEquals(-270f, turnToStayStill(Surface.ROTATION_0, Surface.ROTATION_270), 0f)
        assertEquals(0f, turnToStayStill(Surface.ROTATION_90, Surface.ROTATION_90), 0f)
        assertEquals(90f, turnToStayStill(Surface.ROTATION_90, Surface.ROTATION_0), 0f)
    }
}
