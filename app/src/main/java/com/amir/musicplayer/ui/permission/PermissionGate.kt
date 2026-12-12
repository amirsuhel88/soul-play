package com.amir.musicplayer.ui.permission

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.amir.musicplayer.R
import com.amir.musicplayer.ui.theme.SoulPlayTheme

private val RATIONALE_ICON_SIZE = 56.dp
private val RATIONALE_PADDING = 24.dp
private val RATIONALE_SPACING = 16.dp

/**
 * Runtime audio permission state driving [PermissionGate].
 */
sealed interface AudioPermissionState {
    /** Permission is granted and library access is available. */
    data object Granted : AudioPermissionState

    /** Permission has not been requested yet in this session/install. */
    data object NotRequested : AudioPermissionState

    /** Permission was denied, with [canAskAgain] indicating whether the system prompt can show. */
    data class Denied(
        val canAskAgain: Boolean = true,
    ) : AudioPermissionState

    /** Permission was permanently denied and must be enabled in system app settings. */
    data object PermanentlyDenied : AudioPermissionState
}

/**
 * Gates [content] behind the runtime audio storage permission appropriate for the device API level.
 */
@Composable
fun PermissionGate(
    revocationSignal: Int,
    onPermissionGranted: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val permission = remember { requiredAudioPermission() }
    var askedOnce by rememberSaveable { mutableStateOf(false) }

    fun refreshState(): AudioPermissionState =
        resolveAudioPermissionState(
            context = context,
            activity = activity,
            permission = permission,
            askedOnce = askedOnce,
        )

    var permissionState by remember { mutableStateOf(refreshState()) }
    val launcher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
        ) {
            askedOnce = true
            permissionState =
                resolveAudioPermissionState(
                    context = context,
                    activity = activity,
                    permission = permission,
                    askedOnce = true,
                )
        }

    PermissionRefreshEffects(
        revocationSignal = revocationSignal,
        onRefresh = { permissionState = refreshState() },
    )

    when (permissionState) {
        AudioPermissionState.Granted -> {
            LaunchedEffect(Unit) { onPermissionGranted() }
            content()
        }
        AudioPermissionState.NotRequested,
        is AudioPermissionState.Denied,
        AudioPermissionState.PermanentlyDenied,
        -> {
            PermissionRationaleScreen(
                permanentlyDenied = permissionState == AudioPermissionState.PermanentlyDenied,
                onGrant = { launcher.launch(permission) },
                onOpenSettings = { context.openAppSettings() },
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun PermissionRefreshEffects(
    revocationSignal: Int,
    onRefresh: () -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    onRefresh()
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(revocationSignal) {
        if (revocationSignal > 0) {
            onRefresh()
        }
    }
}

private fun resolveAudioPermissionState(
    context: Context,
    activity: Activity?,
    permission: String,
    askedOnce: Boolean,
): AudioPermissionState {
    val isGranted =
        ContextCompat.checkSelfPermission(
            context,
            permission,
        ) == PackageManager.PERMISSION_GRANTED
    val canAskAgain =
        activity != null &&
            ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
    return when {
        isGranted -> AudioPermissionState.Granted
        !askedOnce -> AudioPermissionState.NotRequested
        canAskAgain -> AudioPermissionState.Denied(canAskAgain = true)
        else -> AudioPermissionState.PermanentlyDenied
    }
}

/**
 * Displays the audio storage permission explanation and grant/settings CTA.
 */
@Composable
fun PermissionRationaleScreen(
    permanentlyDenied: Boolean,
    onGrant: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(RATIONALE_PADDING),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Rounded.LibraryMusic,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(RATIONALE_ICON_SIZE),
            )
            Spacer(modifier = Modifier.height(RATIONALE_SPACING))
            Text(
                text = stringResource(R.string.permission_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(RATIONALE_SPACING))
            Text(
                text =
                    stringResource(
                        if (permanentlyDenied) {
                            R.string.permission_permanently_denied_message
                        } else {
                            R.string.permission_rationale_message
                        },
                    ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(RATIONALE_PADDING))
            if (permanentlyDenied) {
                Button(onClick = onOpenSettings) {
                    Text(text = stringResource(R.string.permission_open_settings_button))
                }
            } else {
                Button(onClick = onGrant) {
                    Text(text = stringResource(R.string.permission_grant_button))
                }
            }
        }
    }
}

internal fun requiredAudioPermission(): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

private fun Context.openAppSettings() {
    val intent =
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    startActivity(intent)
}

@Preview(name = "Rationale Light", showBackground = true)
@Preview(
    name = "Rationale Dark",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    showBackground = true,
)
@Preview(name = "Rationale Large Font", fontScale = 2.0f, showBackground = true)
@Preview(name = "Rationale RTL", locale = "ar", showBackground = true)
@Composable
private fun PermissionRationalePreview() {
    SoulPlayTheme {
        PermissionRationaleScreen(
            permanentlyDenied = false,
            onGrant = {},
            onOpenSettings = {},
        )
    }
}

@Preview(name = "Permanently Denied", showBackground = true)
@Composable
private fun PermissionPermanentlyDeniedPreview() {
    SoulPlayTheme {
        PermissionRationaleScreen(
            permanentlyDenied = true,
            onGrant = {},
            onOpenSettings = {},
        )
    }
}
