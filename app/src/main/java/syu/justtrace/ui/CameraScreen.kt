package syu.justtrace.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { model.showControls(!model.controlsShown) })
            }
    ) {
        CameraPreview(
            zoomRatio = model.zoomRatio,
            flashlight = model.flashlight,
            focusLocked = model.focusLocked,
            onCameraReady = model::cameraReady,
            onWorkingChange = { model.cameraWorks = it },
            modifier = Modifier.fillMaxSize()
        )

        OverlayCanvas(
            bitmap = model.shownImage,
            opacity = { model.opacity },
            placement = { model.placement },
            locked = model.locked,
            onPlacementChange = { change -> model.placement = change(model.placement) },
            modifier = Modifier.fillMaxSize()
        )

        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val cardModifier = Modifier
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                    )
                    .padding(horizontal = 24.dp, vertical = 8.dp)
                if (!model.cameraWorks) {
                    CameraProblem(cardModifier)
                } else if (!model.hasImage) {
                    StartHint(cardModifier)
                }
            }
            ControlPanel(model = model, onOpenImage = { imagePicker.launch("image/*") })
        }
    }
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
