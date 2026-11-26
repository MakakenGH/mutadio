package app.mutadio.ui.shell

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/**
 * Process-wide latch for the Android 13+ notification prompt. The prompt is
 * part of the first tune from the UI; if the user declines, playback still
 * starts and the latch keeps the app from asking again this process.
 */
internal object NotificationPermissionGate {
    var requestedThisProcess: Boolean = false
}

/**
 * Returns a request action for POST_NOTIFICATIONS. The action is a no-op on
 * older Android versions, when permission is already granted, and on every
 * tune after the first prompt in this process.
 */
@Composable
internal fun rememberNotificationPermissionRequest(): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    return remember(context, launcher) {
        {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !NotificationPermissionGate.requestedThisProcess &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                NotificationPermissionGate.requestedThisProcess = true
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
