package syu.justtrace.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts.GetContent

/*
 * Android's picture picker opens the way the screen is turned. The app's own screen always stays in
 * portrait, and Android doesn't notice that a phone almost flat on a stand lies on its side. So for
 * such a phone the picker opens over a screen that is turned the way the phone lies.
 */

/**
 * Asks for a picture with Android's picker, upright for someone who sees the phone in this [Hold],
 * unless they turned off that Android turns the screen.
 */
internal class PickImage : ActivityResultContract<Hold, Uri?>() {

    override fun createIntent(context: Context, input: Hold): Intent {
        val screenTurns = Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
        val orientation = pickerOrientation(input, screenTurns)
            ?: return GetContent().createIntent(context, IMAGES)
        return Intent(context, TurnedPickerActivity::class.java).putExtra(ORIENTATION, orientation)
    }

    override fun parseResult(resultCode: Int, intent: Intent?) = GetContent().parseResult(resultCode, intent)
}

/**
 * How to turn the screen behind the picker, or null to leave it as it is: for a phone held upright,
 * and for someone who doesn't let Android turn the screen, as [screenTurns] tells.
 */
internal fun pickerOrientation(hold: Hold, screenTurns: Boolean): Int? = when {
    !screenTurns || hold == Hold.UPRIGHT -> null
    hold == Hold.TOP_LEFT -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
    else -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
}

/** An empty screen, turned as [PickImage] asks, that opens the picker and passes its picture on. */
class TurnedPickerActivity : ComponentActivity() {

    private val picker = registerForActivityResult(GetContent()) { uri ->
        if (uri != null) {
            // The right to read the picture came to this screen, so it is passed on as well
            setResult(Activity.RESULT_OK, Intent().setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = intent.getIntExtra(ORIENTATION, ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)
        // Turning the screen starts this again, with the picker already open
        if (savedInstanceState == null) picker.launch(IMAGES)
    }
}

private const val IMAGES = "image/*"
private const val ORIENTATION = "orientation"
