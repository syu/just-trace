package syu.justtrace.ui

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import android.view.Surface
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Camera preview with zoom, flashlight and focus lock.
 *
 * The camera's own zoom is used as far as it goes. Any zoom beyond the camera's range (some
 * cameras report no zoom at all) is made up by enlarging the preview, so the requested zoom
 * is always visible. At the camera's widest the preview fills the view, which cuts off some of the
 * picture; zooming out further shrinks it until all of the picture shows, with black beside it.
 *
 * @param zoom the zoom to show; only read outside of composition, so a glide doesn't rebuild
 * anything
 * @param focusLocked keeps the focus as it is, so a hand in front of the paper doesn't change it;
 * false lets the camera focus by itself
 * @param onCameraReady called once the camera is known, with what it can do
 * @param onWholePictureScale called with how far the preview shrinks until all of the camera's picture
 * shows, as in [wholePictureScale], once that is known and when it changes
 * @param onWorkingChange called with false when there is no camera or it can't be opened, and
 * with true once it works
 */
@Composable
fun CameraPreview(
    zoom: () -> Float,
    flashlight: Boolean,
    focusLocked: Boolean,
    modifier: Modifier = Modifier,
    frames: PreviewFrames? = null,
    onCameraReady: (CameraAbilities) -> Unit = {},
    onWholePictureScale: (Float) -> Unit = {},
    onWorkingChange: (working: Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            // All of the picture; it is enlarged below to fill the view
            scaleType = PreviewView.ScaleType.FIT_CENTER
        }
    }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    // The size of the camera's picture as its sensor lies in the phone
    var sensorPicture by remember { mutableStateOf(Size.Zero) }
    var abilities by remember { mutableStateOf(CameraAbilities()) }
    // The camera closes whenever the app is in the background, and forgets its settings then
    var isOpen by remember { mutableStateOf(false) }
    var hasFailed by remember { mutableStateOf(false) }
    // True from when the camera is asked for a zoom until it shows it
    var zoomIsComing by remember { mutableStateOf(false) }

    val focusReader = remember { FocusReader() }
    // The locked focus, kept so that it is the same after the camera was closed
    var heldFocus: Float? by rememberSaveable { mutableStateOf(null) }

    fun connect() = startCamera(context, lifecycleOwner, previewView, focusReader) { connected, pictureSize ->
        camera = connected
        sensorPicture = pictureSize
        if (connected == null) {
            onWorkingChange(false)
        } else {
            abilities = abilitiesOf(connected.cameraInfo)
            onCameraReady(abilities)
        }
    }
    LaunchedEffect(Unit) { connect() }

    // CameraX tries again by itself after an error, but then it may never report the camera as
    // open (seen in 1.6.2: "Impermissible state transition"). Connecting again clears that.
    LaunchedEffect(hasFailed) {
        if (!hasFailed) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(RECONNECT_MILLIS)
                connect()
            }
        }
    }

    // The picture as it is on the screen, which can be turned, or hold a window of any shape
    val display = LocalView.current.display
    val configuration = LocalConfiguration.current
    val picture by rememberUpdatedState(
        remember(camera, sensorPicture, viewSize, configuration) {
            val turn = camera?.cameraInfo?.getSensorRotationDegrees(display?.rotation ?: Surface.ROTATION_0) ?: 0
            if (turn % 180 == 0) sensorPicture else Size(sensorPicture.height, sensorPicture.width)
        }
    )
    val wholeScale = wholePictureScale(viewSize.toSize(), picture)
    LaunchedEffect(camera, wholeScale) {
        if (camera != null) onWholePictureScale(wholeScale)
    }

    fun split(view: Size) =
        splitZoom(zoom(), abilities.minZoom, abilities.maxZoom, wholePictureScale(view, picture))

    DisposableEffect(frames) {
        frames?.source = {
            // Just before its first frame, as after the camera was closed, the view gives an empty one.
            // While the zoom changes, a frame shows less or more than the zoom says.
            val shows = previewView.previewStreamState.value == PreviewView.StreamState.STREAMING && !zoomIsComing
            if (shows) {
                previewView.bitmap?.let { PreviewFrame(it, picture, split(it.size).previewScale, zoom()) }
            } else {
                null
            }
        }
        onDispose { frames?.source = null }
    }

    // Null while the camera is closed, so every setting is applied again when it opens
    val control = remember(camera, isOpen) { camera?.cameraControl?.takeIf { isOpen } }

    // Ask the camera for the part of the zoom it supports. It opens at 1x. Asked for less before its
    // first frame, the Galaxy S24 says it does that but stays with its main lens, so wait for one.
    LaunchedEffect(control) {
        zoomIsComing = control != null && split(viewSize.toSize()).cameraZoom != 1f
        if (control == null) return@LaunchedEffect
        focusReader.frames.await(1)
        var asked = 1f
        snapshotFlow { split(viewSize.toSize()).cameraZoom }.collectLatest {
            if (it != asked) zoomIsComing = true
            asked = it
            control.setZoomRatio(it)
            if (zoomIsComing) {
                focusReader.frames.await(ZOOM_FRAMES)
                zoomIsComing = false
            }
        }
    }
    LaunchedEffect(control, flashlight) { control?.enableTorch(flashlight) }
    LaunchedEffect(control, focusLocked) {
        if (control == null) return@LaunchedEffect
        if (focusLocked) {
            if (abilities.canHoldFocus && heldFocus == null) heldFocus = focusReader.distance
            control.lockFocus(heldFocus)
        } else {
            heldFocus = null
            control.unlockFocus(abilities.canHoldFocus)
        }
    }

    DisposableEffect(camera) {
        val state = camera?.cameraInfo?.cameraState
        val observer = Observer<CameraState> {
            isOpen = it.type == CameraState.Type.OPEN
            if (isOpen) {
                hasFailed = false
                onWorkingChange(true)
            } else if (it.error != null) {
                hasFailed = true
                onWorkingChange(false)
            }
        }
        state?.observe(lifecycleOwner, observer)
        onDispose { state?.removeObserver(observer) }
    }

    Box(modifier = modifier.clipToBounds().onSizeChanged { viewSize = it }) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    // Fill the view, and make up for zoom the camera can't do itself
                    val scale = split(size).previewScale / wholePictureScale(size, picture)
                    scaleX = scale
                    scaleY = scale
                }
        )
    }
}

/** Gives the frame the camera preview shows. */
class PreviewFrames {
    internal var source: (() -> PreviewFrame?)? = null

    /** The frame shown now, or null if there is none. Only on the main thread. */
    internal fun grab(): PreviewFrame? = source?.invoke()
}

/**
 * A frame of the camera preview at [zoom], as large as the view, with all of the camera's picture in
 * its middle. [picture] has the picture's shape, and [previewScale] is as in [ZoomSplit].
 */
internal class PreviewFrame(val bitmap: Bitmap, val picture: Size, val previewScale: Float, val zoom: Float)

/** Counts the camera's frames as they come, on any thread. */
internal class FrameCounter {
    private val count = MutableStateFlow(0L)

    fun add() = count.update { it + 1 }

    /** Waits until [more] frames have come from now on, but no longer than [FRAMES_MILLIS]. */
    suspend fun await(more: Int) {
        val last = count.value + more
        withTimeoutOrNull(FRAMES_MILLIS) { count.first { it >= last } }
    }
}

// How many frames after it is asked for a zoom the camera shows it: the Galaxy S24 took up to 10 to
// change to its wide lens
private const val ZOOM_FRAMES = 15

// A camera that is slow in the dark, or tells of no frames, doesn't hold up the zoom for longer
internal const val FRAMES_MILLIS = 1000L

// Long enough for a slow camera to open before the next try
private const val RECONNECT_MILLIS = 4000L

/** What the phone's camera can do. */
data class CameraAbilities(
    val minZoom: Float = 1f,
    val maxZoom: Float = 1f,
    val hasFlashlight: Boolean = false,
    val canHoldFocus: Boolean = false,
    val canLockFocus: Boolean = false,
    /** The focal length at 1x as a share of the preview's long side; see [focalInView]. */
    val focalShare: Float = TYPICAL_FOCAL_SHARE
)

private fun abilitiesOf(info: CameraInfo): CameraAbilities {
    val zoom = info.zoomState.value
    val canHoldFocus = canHoldFocus(info)
    return CameraAbilities(
        minZoom = zoom?.minZoomRatio ?: 1f,
        maxZoom = zoom?.maxZoomRatio ?: 1f,
        hasFlashlight = info.hasFlashUnit(),
        canHoldFocus = canHoldFocus,
        canLockFocus = canHoldFocus || canFocusOnce(info),
        focalShare = focalShareOf(info)
    )
}

/**
 * How a requested zoom is shared between the camera and enlarging the preview. The preview fills the
 * view at a [previewScale] of 1, and is smaller below that.
 */
internal data class ZoomSplit(val cameraZoom: Float, val previewScale: Float)

/**
 * Splits [requested] zoom into what the camera can do ([cameraMin]..[cameraMax]) and the rest,
 * which is done by scaling the preview. The preview is never scaled below [wholePicture], where all of
 * the camera's picture shows.
 */
internal fun splitZoom(
    requested: Float,
    cameraMin: Float,
    cameraMax: Float,
    wholePicture: Float = 1f
): ZoomSplit {
    val max = maxOf(cameraMin, cameraMax)
    val cameraZoom = requested.coerceIn(cameraMin, max)
    val previewScale = maxOf(wholePicture, requested / cameraZoom)
    return ZoomSplit(cameraZoom, previewScale)
}

/** How many times larger the camera's [picture] must be to fit in [view] along its width and its height. */
private fun scalesToFit(view: Size, picture: Size) = view.width / picture.width to view.height / picture.height

/** The size of the camera's [picture] when it is as large as fits in [view]. */
internal fun wholePictureIn(view: Size, picture: Size): Size {
    val (across, down) = scalesToFit(view, picture)
    return picture * minOf(across, down)
}

/**
 * How large the camera's [picture] is when all of it fits in [view], beside when it fills the view.
 * 1 while either has no size yet.
 */
internal fun wholePictureScale(view: Size, picture: Size): Float {
    if (view.minDimension <= 0f || picture.minDimension <= 0f) return 1f
    val (across, down) = scalesToFit(view, picture)
    return minOf(across, down) / maxOf(across, down)
}

/**
 * Connects the back camera to [previewView], with its focus read by [focusReader]; [onResult]
 * gets it with the size of its picture, or null if that isn't possible.
 */
private fun startCamera(
    context: Context,
    lifecycleOwner: LifecycleOwner,
    previewView: PreviewView,
    focusReader: FocusReader,
    onResult: (Camera?, pictureSize: Size) -> Unit
) {
    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)

    cameraProviderFuture.addListener({
        // The screen may be gone by now, for example when the phone was turned
        if (lifecycleOwner.lifecycle.currentState == Lifecycle.State.DESTROYED) return@addListener
        var pictureSize = Size.Zero
        val camera = try {
            val cameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().also(focusReader::attachTo).build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }
            // Unbind all use cases before rebinding
            cameraProvider.unbindAll()
            cameraProvider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview).also {
                preview.resolutionInfo?.cropRect?.let {
                    pictureSize = Size(it.width().toFloat(), it.height().toFloat())
                }
            }
        } catch (e: Exception) {
            // CameraX reports a missing or broken camera with several kinds of exception
            Log.w("CameraPreview", "Can't start the camera", e)
            null
        }
        onResult(camera, pictureSize)
    }, ContextCompat.getMainExecutor(context))
}
