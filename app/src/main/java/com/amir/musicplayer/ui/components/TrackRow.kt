package com.amir.musicplayer.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.amir.musicplayer.R
import com.amir.musicplayer.ui.library.TrackUiModel

/**
 * Shared track list row used across library and detail screens.
 */
@Composable
fun TrackRow(
    track: TrackUiModel,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    onMoreClick: (() -> Unit)? = null,
) {
    val containerColor =
        if (isPlaying) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surface
        }
    val titleColor =
        if (isPlaying) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurface
        }
    ListItem(
        modifier = modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = containerColor),
        leadingContent = { AlbumThumbnail(albumArt = track.albumArt) },
        headlineContent = {
            Text(
                text = track.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = titleColor,
            )
        },
        supportingContent = {
            Text(
                text = "${track.artistName} · ${track.formattedDuration}",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingContent = {
            Row {
                FavoriteIconButton(
                    trackTitle = track.title,
                    isFavorite = track.isFavorite,
                    onClick = onToggleFavorite,
                )
                if (onMoreClick != null) {
                    IconButton(onClick = onMoreClick) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.playlists_track_options_cd, track.title),
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun FavoriteIconButton(
    trackTitle: String,
    isFavorite: Boolean,
    onClick: () -> Unit,
) {
    val icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder
    val cdRes = if (isFavorite) R.string.library_favorite_remove_cd else R.string.library_favorite_add_cd
    val tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    IconButton(onClick = onClick) {
        Icon(
            imageVector = icon,
            contentDescription = stringResource(cdRes, trackTitle),
            tint = tint,
        )
    }
}
