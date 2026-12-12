package com.amir.musicplayer.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.amir.musicplayer.R
import com.amir.musicplayer.ui.components.AlbumThumbnail
import com.amir.musicplayer.ui.components.TrackRow

private val ALBUM_GRID_MIN_SIZE = 160.dp
private val SCREEN_PADDING = 16.dp
private val GRID_SPACING = 12.dp
private val ITEM_SPACING = 12.dp
private const val CONTENT_TYPE_TRACK = "track"
private const val CONTENT_TYPE_ALBUM = "album"
private const val CONTENT_TYPE_ARTIST = "artist"

@Composable
internal fun TrackList(
    tracks: List<TrackUiModel>,
    activeTrackId: Long?,
    bottomContentPadding: Dp,
    onToggleFavorite: (Long) -> Unit,
    onTrackClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = bottomContentPadding + 8.dp),
    ) {
        itemsIndexed(
            items = tracks,
            key = { _, item -> item.id },
            contentType = { _, _ -> CONTENT_TYPE_TRACK },
        ) { index, track ->
            TrackRow(
                track = track,
                isPlaying = track.id == activeTrackId,
                onClick = { onTrackClick(index) },
                onToggleFavorite = { onToggleFavorite(track.id) },
            )
            HorizontalDivider()
        }
    }
}

@Composable
internal fun AlbumGrid(
    albums: List<AlbumUiModel>,
    bottomContentPadding: Dp,
    onAlbumClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = ALBUM_GRID_MIN_SIZE),
        modifier = modifier.fillMaxSize(),
        contentPadding =
            PaddingValues(
                start = GRID_SPACING,
                end = GRID_SPACING,
                top = GRID_SPACING,
                bottom = bottomContentPadding + GRID_SPACING,
            ),
        horizontalArrangement = Arrangement.spacedBy(GRID_SPACING),
        verticalArrangement = Arrangement.spacedBy(GRID_SPACING),
    ) {
        items(
            items = albums,
            key = { it.id },
            contentType = { CONTENT_TYPE_ALBUM },
        ) { album ->
            AlbumGridCard(
                album = album,
                onClick = { onAlbumClick(album.id) },
            )
        }
    }
}

@Composable
private fun AlbumGridCard(
    album: AlbumUiModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column {
            AlbumThumbnail(
                albumArt = album.albumArt,
                cornerRadius = 0.dp,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
            )
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = album.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = album.artistName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text =
                        pluralStringResource(
                            R.plurals.library_album_tracks_count,
                            album.trackCount,
                            album.trackCount,
                        ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun ArtistList(
    artists: List<ArtistUiModel>,
    bottomContentPadding: Dp,
    onArtistClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = bottomContentPadding + 8.dp),
    ) {
        items(
            items = artists,
            key = { it.id },
            contentType = { CONTENT_TYPE_ARTIST },
        ) { artist ->
            ListItem(
                modifier = Modifier.clickable { onArtistClick(artist.id) },
                headlineContent = {
                    Text(
                        text = artist.name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                supportingContent = {
                    val albumsLabel =
                        pluralStringResource(
                            R.plurals.library_artist_albums_count,
                            artist.albumCount,
                            artist.albumCount,
                        )
                    val tracksLabel =
                        pluralStringResource(
                            R.plurals.library_artist_tracks_count,
                            artist.trackCount,
                            artist.trackCount,
                        )
                    Text(
                        text = "$albumsLabel · $tracksLabel",
                        maxLines = 1,
                    )
                },
            )
            HorizontalDivider()
        }
    }
}

@Composable
internal fun PlaylistsPlaceholderTab(
    bottomContentPadding: Dp,
    onBrowseSongs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .padding(horizontal = SCREEN_PADDING)
                .padding(bottom = bottomContentPadding),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(ITEM_SPACING))
        Text(
            text = stringResource(R.string.library_playlists_coming_soon_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.library_playlists_coming_soon_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(ITEM_SPACING))
        Button(onClick = onBrowseSongs) {
            Text(text = stringResource(R.string.library_tab_songs))
        }
    }
}
