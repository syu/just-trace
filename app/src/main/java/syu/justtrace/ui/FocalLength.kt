package syu.justtrace.ui

import android.hardware.camera2.CameraCharacteristics
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import androidx.compose.ui.geometry.Size

/*
 * How far the camera's lens is from its picture, in pixels of the view: what the camera tilt
 * needs to know how strongly the far part of the paper shrinks. It is given as a share of the
 * preview's long side, which doesn't depend on the screen.
 */

// CameraX's preview is 4:3 unless asked otherwise
private const val PREVIEW_ASPECT = 4f / 3f

// A share outside this range would mean a lens wider than about 100 degrees or narrower than
// about 45 degrees across the preview's long side: the camera has reported something wrong
private const val MIN_FOCAL_SHARE = 0.4f
private const val MAX_FOCAL_SHARE = 1.2f

/** A typical phone camera, close to a 24 mm lens on 35 mm film, for cameras that tell nothing. */
const val TYPICAL_FOCAL_SHARE = 0.7f

/**
 * The camera's focal length at 1x zoom, as a share of the long side of its preview, or
 * [TYPICAL_FOCAL_SHARE] if the camera doesn't report a believable one.
 */
@OptIn(ExperimentalCamera2Interop::class)
internal fun focalShareOf(info: CameraInfo): Float {
    val camera = Camera2CameraInfo.from(info)
    val active = camera.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
    return focalShare(
        focalMm = camera.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            ?.firstOrNull() ?: 0f,
        sensorWidthMm = camera.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
            ?.width ?: 0f,
        pixelArrayWidth = camera.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
            ?.width ?: 0,
        activeSize = active?.let { Size(it.width().toFloat(), it.height().toFloat()) } ?: Size.Zero
    ) ?: TYPICAL_FOCAL_SHARE
}

/**
 * The focal length of a lens of [focalMm] on a sensor [sensorWidthMm] wide with [pixelArrayWidth]
 * pixels, of which [activeSize] take the picture, as a share of the long side of a 4:3 preview cut
 * from that picture. Null when the values are missing or not believable.
 */
internal fun focalShare(
    focalMm: Float,
    sensorWidthMm: Float,
    pixelArrayWidth: Int,
    activeSize: Size
): Float? {
    if (focalMm <= 0f || sensorWidthMm <= 0f || pixelArrayWidth <= 0 || activeSize.minDimension <= 0f) {
        return null
    }
    val focalPixels = focalMm / sensorWidthMm * pixelArrayWidth
    // The preview is the widest 4:3 part of the sensor's picture
    val previewLong = minOf(activeSize.maxDimension, activeSize.minDimension * PREVIEW_ASPECT)
    return (focalPixels / previewLong).takeIf { it in MIN_FOCAL_SHARE..MAX_FOCAL_SHARE }
}

/**
 * The focal length in pixels of a [view] that the preview fills, cut to its shape, at [zoom]: the
 * camera's own zoom and any enlarging of the preview together. Android measures zoom by the field
 * of view, so this holds when the camera switches lenses too. The preview's long side lies along
 * the view's long side, as the sensor's does along the phone's.
 */
internal fun focalInView(share: Float, view: Size, zoom: Float): Float =
    share * maxOf(view.maxDimension, view.minDimension * PREVIEW_ASPECT) * zoom
