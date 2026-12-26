package syu.justtrace.ui

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import syu.justtrace.R

/** The main screen: the camera, the picture over it and the controls. */
@Composable
fun CameraScreen(model: TraceViewModel = viewModel()) {
    KeepScreenOn()

    val context = LocalContext.current
    val imagePicker = rememberPicturePicker { model.open(context.applicationContext.contentResolver, it) }
    LaunchedEffect(model.openFailed) {
        if (model.openFailed) {
            Toast.makeText(context, R.string.image_failed, Toast.LENGTH_LONG).show()
            model.openFailedShown()
        }
    }

    LaunchedEffect(model) {
        if (model.shownImage == null) model.openHint(drawStartHint(context))
    }
    // The message about the camera takes the place of the instructions
    val hintHidden = model.showsHint && !model.cameraWorks
    val hintText = if (model.showsHint && !hintHidden) startHintText() else null

    // A new zoom is reached in a short glide instead of a jump. The camera view and the overlay's
    // tilt both follow the glide.
    val shownZoom = animateFloatAsState(
        targetValue = model.zoomRatio,
        animationSpec = spring(stiffness = Spring.StiffnessMedium, visibilityThreshold = 0.001f),
        label = "zoom"
    )

    // Both tell what they sense as it is on the screen, which isn't turned for the picker for long
    SlantSensor(enabled = model.measuresTilt && !imagePicker.screenTurned, onSlant = model::tiltMeasured)
    HoldSensor(enabled = !model.locked && !imagePicker.screenTurned, onHold = model::holdSensed)
    val iconTurn = animateFloatAsState(model.hold.degrees, label = "icon turn")

    val frames = remember { PreviewFrames() }
    val scope = rememberCoroutineScope()
    // While the paper is looked for, the button that started it waits
    var lookingForPaper by remember { mutableStateOf(false) }
    // Why the sheet wasn't found, shown for a while under the top bar
    var paperMessage by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(paperMessage) {
        if (paperMessage != null) {
            delay(PAPER_MESSAGE_MILLIS)
            paperMessage = null
        }
    }
    // A tap on Paper says why the sheet wasn't found. A new picture, once the camera is back from
    // the picture picker, and a reset picture are fitted only if a sheet is in view, without a word
    // otherwise. A reset is undone together with its fit.
    fun fitToPaper(quietly: Boolean = false, wait: Long = ZOOM_BACK_MILLIS, undoable: Boolean = true) {
        lookingForPaper = true
        paperMessage = null
        scope.launch {
            when (val look = lookForPaper(frames, model.camera.focalShare, wait)) {
                is PaperLook.Seen -> model.fitToPaper(look.sheet, undoable)
                is PaperLook.Unseen -> if (!quietly) paperMessage = look.message
            }
        }.invokeOnCompletion { lookingForPaper = false }
    }
    LaunchedEffect(model.paperFitPending, imagePicker.screenTurned) {
        if (model.paperFitPending && !imagePicker.screenTurned) {
            model.paperFitStarted()
            fitToPaper(quietly = true, wait = CAMERA_START_MILLIS)
        }
    }

    // The space the bars leave free. While they are hidden or the picture is locked, the last one
    // stays, so the picture doesn't move.
    var measuredSpace by remember { mutableStateOf<ClearSpace?>(null) }
    LaunchedEffect(model) {
        snapshotFlow { measuredSpace.takeIf { model.controlsVisible } }.filterNotNull().collectLatest { space ->
            val last = model.clearSpace
            if (last?.screen == space.screen) {
                animate(0f, 1f) { part, _ -> model.clearSpace = last.towards(space, part) }
            } else {
                model.clearSpace = space
            }
        }
    }
    val statusBar = WindowInsets.safeDrawing.getTop(LocalDensity.current).toFloat()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { model.showControls(!model.controlsShown) })
            }
    ) {
        CameraPreview(
            zoom = { shownZoom.value },
            flashlight = model.flashlight,
            focusLocked = model.holdsFocus,
            onCameraReady = model::cameraReady,
            onWorkingChange = { model.cameraWorks = it },
            frames = frames,
            modifier = Modifier.fillMaxSize()
        )

        OverlayCanvas(
            bitmap = model.shownImage.takeUnless { hintHidden },
            fit = model.fit,
            opacity = { model.opacity },
            placement = { model.placement },
            warp = { size -> viewWarp(model.slant, model.camera.focalShare, size, shownZoom.value) },
            locked = model.locked,
            onPlacementChange = model::changePlacement,
            onCameraZoom = model::zoomBy,
            modifier = Modifier
                .quarterTurned(imagePicker.contentTurn)
                .fillMaxSize()
                .semantics { if (hintText != null) contentDescription = hintText }
        )

        Column(modifier = Modifier.quarterTurned(imagePicker.contentTurn).fillMaxSize()) {
            CompositionLocalProvider(LocalIconTurn provides iconTurn) { TopBar(model) }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onGloballyPositioned {
                        // The bars take other room on a turned screen, only for a moment
                        if (imagePicker.screenTurned) return@onGloballyPositioned
                        val screen = it.parentLayoutCoordinates?.size?.toSize() ?: return@onGloballyPositioned
                        val top = it.positionInParent().y
                        measuredSpace = ClearSpace(screen, maxOf(top, statusBar), top + it.size.height)
                    }
                    // Below the top bar the status bar is out of the way already
                    .then(
                        if (model.topBarVisible) {
                            Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                        } else {
                            Modifier
                        }
                    )
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                    )
                    .padding(horizontal = 24.dp, vertical = 8.dp)
            ) {
                if (!model.cameraWorks) CameraProblem(Modifier.align(Alignment.Center))
                paperMessage?.let { PaperMessage(it, Modifier.align(Alignment.TopCenter)) }
            }
            CompositionLocalProvider(LocalIconTurn provides iconTurn) {
                ControlPanel(
                    model = model,
                    onOpenImage = { imagePicker.open(model.hold) },
                    onFitToPaper = if (lookingForPaper) null else { { fitToPaper() } },
                    onReset = if (lookingForPaper) null else {
                        {
                            model.reset()
                            fitToPaper(quietly = true, undoable = false)
                        }
                    }
                )
            }
        }
    }
}

// How long a new picture waits for the camera to show a frame before it is fitted to the paper
private const val CAMERA_START_MILLIS = 3000L

// How long a tap on Paper waits for a frame, as the camera is without one until its zoom is back
private const val ZOOM_BACK_MILLIS = 1000L

// As long as a long toast
private const val PAPER_MESSAGE_MILLIS = 3500L

/** Says why Paper found no sheet, near the top, clear of the buttons that may be needed next. */
@Composable
private fun PaperMessage(@StringRes message: Int, modifier: Modifier = Modifier) {
    Text(
        text = stringResource(message),
        style = MaterialTheme.typography.bodyMedium,
        color = Color.White,
        textAlign = TextAlign.Center,
        modifier = modifier
            .widthIn(max = 340.dp)
            .background(TextBackdrop, RoundedCornerShape(20.dp))
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = 16.dp, vertical = 10.dp)
    )
}

/** Stops the screen from turning off while this is shown. */
@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}
