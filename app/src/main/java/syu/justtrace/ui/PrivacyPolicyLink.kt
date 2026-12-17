package syu.justtrace.ui

import android.widget.Toast
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import syu.justtrace.R

/** Opens the privacy policy in the browser, so the app itself never goes online. */
@Composable
fun PrivacyPolicyLink(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val address = stringResource(R.string.privacy_policy_address)
    TextButton(
        onClick = {
            try {
                uriHandler.openUri(address)
            } catch (e: IllegalArgumentException) {
                // No app on this phone opens web pages
                Toast.makeText(context, address, Toast.LENGTH_LONG).show()
            }
        },
        modifier = modifier
    ) {
        Text(
            text = stringResource(R.string.privacy_policy),
            color = Color.White.copy(alpha = 0.9f),
            textDecoration = TextDecoration.Underline
        )
    }
}
