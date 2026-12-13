package com.amir.musicplayer.ui.permission

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.content.ContextCompat
import com.amir.musicplayer.R
import com.amir.musicplayer.ui.theme.SoulPlayTheme

/**
 * Observes first playback on Android 13+ and prompts once for `POST_NOTIFICATIONS` without
 * blocking audio playback.
 */
@Composable
fun NotificationPermissionEffect(
    isPlaybackStarted: Boolean,
    promptAlreadyShown: Boolean,
    onPromptHandled: () -> Unit,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return

    val context = LocalContext.current
    var showRationaleDialog by rememberSaveable { mutableStateOf(false) }

    val launcher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
        ) { _ ->
            onPromptHandled()
        }

    LaunchedEffect(isPlaybackStarted, promptAlreadyShown) {
        if (isPlaybackStarted && !promptAlreadyShown) {
            if (context.hasNotificationPermission()) {
                onPromptHandled()
            } else {
                showRationaleDialog = true
            }
        }
    }

    if (showRationaleDialog) {
        NotificationPermissionRationaleDialog(
            onAllow = {
                showRationaleDialog = false
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            },
            onDismiss = {
                showRationaleDialog = false
                onPromptHandled()
            },
        )
    }
}

/**
 * Rationale dialog explaining why notification permission is requested on first playback.
 */
@Composable
fun NotificationPermissionRationaleDialog(
    onAllow: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.notification_permission_title)) },
        text = { Text(text = stringResource(R.string.notification_permission_rationale_message)) },
        confirmButton = {
            TextButton(onClick = onAllow) {
                Text(text = stringResource(R.string.notification_permission_allow))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.notification_permission_not_now))
            }
        },
    )
}

internal fun Context.hasNotificationPermission(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }

internal fun Context.openNotificationSettings() {
    val notificationIntent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    val opened = runCatching { startActivity(notificationIntent) }.isSuccess
    if (!opened) {
        val appDetailsIntent =
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        runCatching { startActivity(appDetailsIntent) }
    }
}

@Preview(name = "Notification Rationale Light")
@Preview(name = "Notification Rationale Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Notification Rationale Large Font", fontScale = 2.0f)
@Composable
private fun NotificationPermissionRationaleDialogPreview() {
    SoulPlayTheme {
        NotificationPermissionRationaleDialog(
            onAllow = {},
            onDismiss = {},
        )
    }
}
