package com.amir.musicplayer.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.amir.musicplayer.R
import com.amir.musicplayer.data.local.artwork.AlbumArt
import com.amir.musicplayer.ui.theme.SoulPlayTheme
import kotlin.math.abs

private val DEFAULT_THUMB_SIZE = 48.dp
private val DEFAULT_THUMB_RADIUS = 8.dp

/**
 * Reusable album artwork thumbnail with tonal monogram fallback and Coil caching.
 */
@Composable
fun AlbumThumbnail(
    albumArt: AlbumArt,
    modifier: Modifier = Modifier,
    size: Dp = DEFAULT_THUMB_SIZE,
    cornerRadius: Dp = DEFAULT_THUMB_RADIUS,
    decorative: Boolean = false,
) {
    val palette =
        listOf(
            MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer,
            MaterialTheme.colorScheme.secondaryContainer to
                MaterialTheme.colorScheme.onSecondaryContainer,
            MaterialTheme.colorScheme.tertiaryContainer to
                MaterialTheme.colorScheme.onTertiaryContainer,
            MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant,
        )
    val (bgColor, fgColor) = palette[abs(albumArt.albumId.hashCode()) % palette.size]
    val initialLetter =
        albumArt.albumTitle
            .trim()
            .firstOrNull()
            ?.uppercaseChar()
            ?.toString() ?: "?"

    Box(
        modifier =
            modifier
                .size(size)
                .clip(RoundedCornerShape(cornerRadius))
                .background(bgColor),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initialLetter,
            style = MaterialTheme.typography.titleMedium,
            color = fgColor,
        )
        AsyncImage(
            model = albumArt,
            contentDescription =
                if (decorative) {
                    null
                } else {
                    stringResource(R.string.library_album_art_cd, albumArt.albumTitle)
                },
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large Font", fontScale = 2.0f)
@Composable
private fun AlbumThumbnailPreview() {
    SoulPlayTheme {
        AlbumThumbnail(
            albumArt = AlbumArt(albumId = 42L, trackUri = "", albumTitle = "Solaris"),
            modifier = Modifier.padding(8.dp),
        )
    }
}
