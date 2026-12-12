package com.amir.musicplayer.ui.navigation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext

private const val MEDIUM_WIDTH_DP = 600

/**
 * Centralized adaptive layout decisions derived from [WindowWidthSizeClass].
 */
@Immutable
data class AppLayout(
    val isCompactWidth: Boolean,
) {
    val useNavigationRail: Boolean get() = !isCompactWidth
    val useTwoColumnNowPlaying: Boolean get() = !isCompactWidth
}

/**
 * Computes [AppLayout] while isolating `@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)` in
 * this single file and falling back safely to screen width dp in previews and Compose test hosts.
 */
@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
@Composable
fun rememberAppLayout(): AppLayout {
    val activity = LocalContext.current.findActivity()
    val isCompact =
        if (activity != null) {
            calculateWindowSizeClass(activity).widthSizeClass == WindowWidthSizeClass.Compact
        } else {
            LocalConfiguration.current.screenWidthDp < MEDIUM_WIDTH_DP
        }
    return AppLayout(isCompactWidth = isCompact)
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
