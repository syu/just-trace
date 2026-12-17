package syu.justtrace

import android.Manifest
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import syu.justtrace.ui.CameraScreen
import syu.justtrace.ui.PrivacyPolicyLink
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.google.accompanist.permissions.shouldShowRationale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app is always dark, so the system bars always need light icons
        val bars = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent {
            JustTraceTheme {
                PermissionScreen()
            }
        }
    }
}

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun PermissionScreen() {
    val context = LocalContext.current
    val appName = stringResource(R.string.app_name)

    // Whether the last question, since the app started or came back from its settings, ended
    // without access
    var refused by rememberSaveable { mutableStateOf(false) }
    val cameraPermission = rememberPermissionState(Manifest.permission.CAMERA) { granted ->
        refused = !granted
    }
    val settingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { refused = false }

    val status = cameraPermission.status
    when {
        status.isGranted -> CameraScreen()

        // Denied once: say why the camera is needed and ask again
        status.shouldShowRationale -> PermissionMessage(
            title = stringResource(R.string.permission_denied_title),
            text = stringResource(R.string.permission_denied_text),
            button = stringResource(R.string.allow_camera),
            onClick = { cameraPermission.launchPermissionRequest() }
        )

        // Refused for good, or the question was closed without an answer. Android
        // reports both the same way, and the app's settings help in both cases.
        refused -> PermissionMessage(
            title = stringResource(R.string.permission_blocked_title),
            text = stringResource(R.string.permission_blocked_text, appName),
            button = stringResource(R.string.open_settings),
            onClick = {
                settingsLauncher.launch(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null)
                    )
                )
            }
        )

        // Not asked yet, or a one-time permission ran out. Android reports a permanent denial
        // from an earlier run the same way; asking then returns at once and leads to the
        // settings message above.
        else -> PermissionMessage(
            title = stringResource(R.string.permission_welcome_title, appName),
            text = stringResource(R.string.permission_welcome_text),
            button = stringResource(R.string.allow_camera),
            onClick = { cameraPermission.launchPermissionRequest() }
        )
    }
}

/** A full-screen message with one button. */
@Composable
private fun PermissionMessage(title: String, text: String, button: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(onClick = onClick) {
                Text(button)
            }
            Spacer(modifier = Modifier.height(8.dp))
            PrivacyPolicyLink()
        }
    }
}

@Composable
fun JustTraceTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF1f7aa5),
            onPrimary = Color.White,
            secondary = Color(0xFF1f7aa5),
            background = colorResource(R.color.window_background)
        )
    ) {
        // Light text also where there is no Surface, such as the panel over the camera
        CompositionLocalProvider(
            LocalContentColor provides MaterialTheme.colorScheme.onBackground,
            content = content
        )
    }
}

