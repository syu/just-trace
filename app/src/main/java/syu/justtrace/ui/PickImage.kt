package syu.justtrace.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import android.net.Uri
import android.provider.Settings
import android.view.Surface
import android.view.WindowManager.LayoutParams.ROTATION_ANIMATION_JUMPCUT
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.GetContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Constraints
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/*
 * Android's picture picker opens the way the screen is turned. The app's screen otherwise stays in
 * portrait, and Android doesn't notice that a phone almost flat on a stand lies on its side. So for
 * such a phone the app turns its screen the way the phone lies while the picker is open. What it
 * shows is turned back by as much, so behind the picker nothing moves on the phone.
 */

/**
 * Opens Android's picture picker with [open], upright for someone who sees the phone in that [Hold],
 * unless they turned off that Android turns the screen.
 *
 * @property screenTurned whether the screen is turned for the picker, or still turning back
 * @property contentTurn how far the app must turn what it shows then, in degrees clockwise
 */
internal class PicturePicker(val screenTurned: Boolean, val contentTurn: Float, val open: (Hold) -> Unit)

/** The picker, which gives the picture chosen to [onPicked]. */
@Composable
internal fun rememberPicturePicker(onPicked: (Uri) -> Unit): PicturePicker {
    val activity = LocalActivity.current
    val view = LocalView.current
    // Both are saved, as Android can start the app's screen again while the picker is open
    var isOpen by rememberSaveable { mutableStateOf(false) }
    // The screen's rotation before it was turned for the picker, or null while it isn't
    var before by rememberSaveable { mutableStateOf<Int?>(null) }
    // Whether the picker opens as soon as the screen has turned
    var opensNext by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(GetContent()) { uri ->
        isOpen = false
        activity?.turnScreen(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)
        if (uri != null) onPicked(uri)
    }

    // Read so that this runs again when the screen has turned
    LocalConfiguration.current
    val now = view.display?.rotation ?: Surface.ROTATION_0
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        // Someone who left the app before the picker opened doesn't expect it any more
        if (opensNext) {
            opensNext = false
            isOpen = false
            activity?.turnScreen(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)
        }
    }
    // In both, a large screen may ignore what the app asks for and never turn
    LaunchedEffect(opensNext, now) {
        if (!opensNext) return@LaunchedEffect
        delay(if (now == before) OPEN_ANYWAY_MILLIS else TURN_END_MILLIS)
        opensNext = false
        launcher.launch(PICTURES)
    }
    LaunchedEffect(isOpen, now) {
        if (isOpen || before == null) return@LaunchedEffect
        if (now != before) delay(TURN_BACK_MILLIS)
        before = null
    }

    return PicturePicker(
        screenTurned = before != null,
        contentTurn = before?.let { turnToStayStill(it, now) } ?: 0f,
        open = open@{ hold ->
            // A second quick tap
            if (isOpen) return@open
            val settings = view.context.contentResolver
            val screenTurns = Settings.System.getInt(settings, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
            val orientation = pickerOrientation(hold, screenTurns)
            isOpen = true
            if (orientation == null) {
                launcher.launch(PICTURES)
            } else {
                if (before == null) before = now
                activity?.turnScreen(orientation)
                opensNext = true
            }
        }
    )
}

private const val PICTURES = "image/*"

// Android needs this moment to show the turned screen. If the picker opens before, the turn is animated.
private const val TURN_END_MILLIS = 200L

// Longer than the screen takes to start turning
private const val OPEN_ANYWAY_MILLIS = 1000L

// Longer than the screen takes to turn
private const val TURN_BACK_MILLIS = 1500L

/**
 * Turns the screen without Android's animation, which would spin what stays still on the phone.
 * Android follows this only while the app's window is in front, so not once the picker is open.
 * Old versions, such as Android 6, show the animation all the same.
 */
private fun Activity.turnScreen(orientation: Int) {
    window.attributes = window.attributes.apply { rotationAnimation = ROTATION_ANIMATION_JUMPCUT }
    requestedOrientation = orientation
}

/**
 * How to turn the screen for the picker, or null to leave it as it is: for a phone held upright,
 * and for someone who doesn't let Android turn the screen, as [screenTurns] tells.
 */
internal fun pickerOrientation(hold: Hold, screenTurns: Boolean): Int? = when {
    !screenTurns || hold == Hold.UPRIGHT -> null
    hold == Hold.TOP_LEFT -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
    else -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
}

/**
 * How far, in degrees clockwise, to turn what the screen showed at the rotation [before], one of
 * [Surface]'s, so that it stays where it was on the phone when the screen's rotation is [now].
 */
internal fun turnToStayStill(before: Int, now: Int) = (before - now) * 90f

/** Turns the content as a whole by [degrees] clockwise, in quarter turns, to fill the same space. */
internal fun Modifier.quarterTurned(degrees: Float) = layout { measurable, space ->
    val isSideways = (degrees / 90).roundToInt() % 2 != 0
    val content = measurable.measure(
        if (isSideways) Constraints(space.minHeight, space.maxHeight, space.minWidth, space.maxWidth) else space
    )
    val width = if (isSideways) content.height else content.width
    val height = if (isSideways) content.width else content.height
    layout(width, height) {
        content.placeWithLayer((width - content.width) / 2, (height - content.height) / 2) { rotationZ = degrees }
    }
}
