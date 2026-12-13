package com.amir.musicplayer.ui.nowplaying

import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.media3.cast.MediaRouteButton
import androidx.media3.common.util.UnstableApi

/** Isolates Media3 Cast's unstable Compose route-picker API. */
@Composable
@OptIn(UnstableApi::class)
internal fun CastRouteButton(modifier: Modifier = Modifier) {
    MediaRouteButton(modifier = modifier)
}
