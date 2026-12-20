package syu.justtrace.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import syu.justtrace.R

/** The main screen: the camera, the picture over it and the controls. */
@Composable
fun CameraScreen(model: TraceViewModel = viewModel()) {
    KeepScreenOn()

    val context = LocalContext.current
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) model.open(context.applicationContext.contentResolver, uri)
    }
    LaunchedEffect(model.openFailed) {
        if (model.openFailed) {
            Toast.makeText(context, R.string.image_failed, Toast.LENGTH_LONG).show()
            model.openFailedShown()
        }
    }

    val accent = MaterialTheme.colorScheme.primary
    LaunchedEffect(model) {
        if (model.shownImage == null) model.openHint(drawStartHint(context, accent))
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

    SlantSensor(enabled = model.measuresTilt, onSlant = model::tiltMeasured)

    val frames = remember { PreviewFrames() }
    val scope = rememberCoroutineScope()
    // While the paper is looked for, the button that started it waits
    var lookingForPaper by remember { mutableStateOf(false) }
    // A tap on Paper says why the sheet wasn't found. A new picture is fitted only if a sheet is
    // in view, without a word otherwise, once the camera is back from the picture picker.
    fun fitToPaper(newPicture: Boolean = false) {
        lookingForPaper = true
        scope.launch {
            val wait = if (newPicture) CAMERA_START_MILLIS else 0L
            when (val look = lookForPaper(frames, model.camera.focalShare, wait)) {
                is PaperLook.Seen -> model.fitToPaper(look.sheet)
                is PaperLook.Unseen ->
                    if (!newPicture) Toast.makeText(context, look.message, Toast.LENGTH_LONG).show()
            }
        }.invokeOnCompletion { lookingForPaper = false }
    }
    LaunchedEffect(model.paperFitPending) {
        if (model.paperFitPending) {
            model.paperFitStarted()
            fitToPaper(newPicture = true)
        }
    }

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
            focusLocked = model.focusLocked,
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
                .fillMaxSize()
                .semantics { if (hintText != null) contentDescription = hintText }
        )

        Column(modifier = Modifier.fillMaxSize()) {
            TopBar(model)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                    )
                    .padding(horizontal = 24.dp, vertical = 8.dp)
            ) {
                if (!model.cameraWorks) CameraProblem(Modifier.align(Alignment.Center))
                if (model.showsHint) {
                    // Dark behind it, or it can't be read over white paper. At the bottom, as the
                    // instructions' title is just below the top bar.
                    PrivacyPolicyLink(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .background(TextBackdrop, CircleShape)
                    )
                }
            }
            ControlPanel(
                model = model,
                onOpenImage = { imagePicker.launch("image/*") },
                onFitToPaper = if (lookingForPaper) null else { { fitToPaper() } }
            )
        }
    }
}

// How long a new picture waits for the camera to show a frame before it is fitted to the paper
private const val CAMERA_START_MILLIS = 3000L

/** Stops the screen from turning off while this is shown. */
@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}
