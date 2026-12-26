package syu.justtrace.ui

import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraInfo
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory

/*
 * Holding the focus where it is. CameraX's own focus lock focuses again first. That search often
 * fails on plain paper, and then the camera stays out of focus, so here the lens is told to stay
 * at the distance it already has.
 */

/** Reads from every camera frame how far away the lens is focused, and counts the [frames]. */
internal class FocusReader : CameraCaptureSession.CaptureCallback() {

    /** In the camera's own unit; null until the camera has told it. */
    @Volatile
    var distance: Float? = null
        private set

    val frames = FrameCounter()

    override fun onCaptureCompleted(
        session: CameraCaptureSession,
        request: CaptureRequest,
        result: TotalCaptureResult
    ) {
        result.get(CaptureResult.LENS_FOCUS_DISTANCE)?.let { distance = it }
        frames.add()
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun attachTo(builder: Preview.Builder) {
        Camera2Interop.Extender(builder).setSessionCaptureCallback(this)
    }
}

/** Whether the lens can be told to stay at a distance. */
@OptIn(ExperimentalCamera2Interop::class)
internal fun canHoldFocus(info: CameraInfo): Boolean {
    val camera = Camera2CameraInfo.from(info)
    val modes = camera.getCameraCharacteristic(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)
    val abilities = camera.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
    // 0 means a lens that can't move
    val nearest = camera.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)
    return modes != null && CameraMetadata.CONTROL_AF_MODE_OFF in modes &&
        abilities != null &&
        CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR in abilities &&
        nearest != null && nearest > 0f
}

/** Whether the camera can focus once and stay there, the next best where the lens can't be held. */
internal fun canFocusOnce(info: CameraInfo) = info.isFocusMeteringSupported(focusOnMiddle)

/**
 * Keeps the lens at [distance], as read by [FocusReader]. Without a distance it focuses once on the
 * middle of the view and stays there.
 */
internal fun CameraControl.lockFocus(distance: Float?) {
    if (distance != null) holdFocusAt(distance) else startFocusAndMetering(focusOnMiddle)
}

/** Lets the camera focus by itself. [wasHeld] is whether the lens may have been held. */
internal fun CameraControl.unlockFocus(wasHeld: Boolean) {
    if (wasHeld) holdFocusAt(null)
    cancelFocusAndMetering()
}

// Without "auto cancel" the camera doesn't go back to focusing by itself after a few seconds
private val focusOnMiddle: FocusMeteringAction by lazy {
    val middle = SurfaceOrientedMeteringPointFactory(1f, 1f).createPoint(0.5f, 0.5f)
    FocusMeteringAction.Builder(middle, FocusMeteringAction.FLAG_AF).disableAutoCancel().build()
}

/** Keeps the lens at [distance]; null lets the camera focus by itself. */
@OptIn(ExperimentalCamera2Interop::class)
private fun CameraControl.holdFocusAt(distance: Float?) {
    val options = CaptureRequestOptions.Builder()
    if (distance != null) {
        options.setCaptureRequestOption(
            CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_OFF
        )
        options.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, distance)
    }
    Camera2CameraControl.from(this).setCaptureRequestOptions(options.build())
}
