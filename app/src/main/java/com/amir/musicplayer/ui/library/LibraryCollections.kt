package com.amir.musicplayer.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
private val PLAYLIST_ART_SIZE = 48.dp
private val PLAYLIST_ART_RADIUS = 10.dp
private const val CONTENT_TYPE_TRACK = "track"
private const val CONTENT_TYPE_ALBUM = "album"
private const val CONTENT_TYPE_ARTIST = "artist"
private const val CONTENT_TYPE_FOLDER = "folder"
private const val CONTENT_TYPE_PLAYLIST = "playlist"

@Composable
internal fun TrackList(
    tracks: List<TrackUiModel>,
    activeTrackId: Long?,
    bottomContentPadding: Dp,
    onToggleFavorite: (Long) -> Unit,
    onTrackClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onTrackMoreClick: ((TrackUiModel) -> Unit)? = null,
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
                onMoreClick = onTrackMoreClick?.let { callback -> { callback(track) } },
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
internal fun FolderList(
    folders: List<FolderUiModel>,
    bottomContentPadding: Dp,
    onFolderClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = bottomContentPadding + 8.dp),
    ) {
        items(
            items = folders,
            key = { it.path },
            contentType = { CONTENT_TYPE_FOLDER },
        ) { folder ->
            FolderRow(folder = folder, onClick = { onFolderClick(folder.path) })
            HorizontalDivider()
        }
    }
}

@Composable
private fun FolderRow(
    folder: FolderUiModel,
    onClick: () -> Unit,
) {
    val countText =
        pluralStringResource(
            R.plurals.library_album_tracks_count,
            folder.trackCount,
            folder.trackCount,
        )
    val subtitle = if (folder.path.isNotBlank()) "${folder.path} · $countText" else countText
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = {
            Surface(
                modifier = Modifier.size(PLAYLIST_ART_SIZE),
                shape = RoundedCornerShape(PLAYLIST_ART_RADIUS),
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        },
        headlineContent = {
            Text(
                text = folder.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            Text(
                text = subtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}

@Composable
internal fun PlaylistsTabContent(
    playlists: List<PlaylistUiModel>,
    favoritesCount: Int,
    bottomContentPadding: Dp,
    onFavoritesClick: () -> Unit,
    onPlaylistClick: (Long) -> Unit,
    onNewPlaylistClick: () -> Unit,
    onRenamePlaylistClick: (PlaylistUiModel) -> Unit,
    onDeletePlaylistClick: (PlaylistUiModel) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = bottomContentPadding + 16.dp),
    ) {
        item(key = "favorites_smart_playlist") {
            FavoritesSmartPlaylistRow(
                favoritesCount = favoritesCount,
                onClick = onFavoritesClick,
            )
            HorizontalDivider()
        }

        item(key = "playlists_create_header") {
            PlaylistsCreateHeader(onNewPlaylistClick = onNewPlaylistClick)
        }

        if (playlists.isEmpty()) {
            item(key = "playlists_empty_state") {
                PlaylistsEmptyState()
            }
        } else {
            items(
                items = playlists,
                key = { it.id },
                contentType = { CONTENT_TYPE_PLAYLIST },
            ) { playlist ->
                PlaylistRow(
                    playlist = playlist,
                    onClick = { onPlaylistClick(playlist.id) },
                    onRenameClick = { onRenamePlaylistClick(playlist) },
                    onDeleteClick = { onDeletePlaylistClick(playlist) },
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun PlaylistsCreateHeader(onNewPlaylistClick: () -> Unit) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = SCREEN_PADDING, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.library_tab_playlists),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FilledTonalButton(onClick = onNewPlaylistClick) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text(text = stringResource(R.string.playlists_new_action))
        }
    }
}

@Composable
private fun PlaylistsEmptyState() {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = SCREEN_PADDING, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(ITEM_SPACING))
        Text(
            text = stringResource(R.string.playlists_empty_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.playlists_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun FavoritesSmartPlaylistRow(
    favoritesCount: Int,
    onClick: () -> Unit,
) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = {
            Surface(
                modifier = Modifier.size(PLAYLIST_ART_SIZE),
                shape = RoundedCornerShape(PLAYLIST_ART_RADIUS),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        },
        headlineContent = {
            Text(
                text = stringResource(R.string.playlists_favorites_title),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            val countText =
                pluralStringResource(
                    R.plurals.library_album_tracks_count,
                    favoritesCount,
                    favoritesCount,
                )
            Text(
                text = "${stringResource(R.string.playlists_favorites_subtitle)} · $countText",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}

@Composable
private fun PlaylistRow(
    playlist: PlaylistUiModel,
    onClick: () -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = {
            PlaylistThumbnail(albumArt = playlist.albumArt)
        },
        headlineContent = {
            Text(
                text = playlist.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            Text(
                text =
                    pluralStringResource(
                        R.plurals.library_album_tracks_count,
                        playlist.trackCount,
                        playlist.trackCount,
                    ),
                maxLines = 1,
            )
        },
        trailingContent = {
            PlaylistOverflowMenu(
                playlistTitle = playlist.title,
                menuExpanded = menuExpanded,
                onExpand = { menuExpanded = true },
                onDismiss = { menuExpanded = false },
                onRenameClick = onRenameClick,
                onDeleteClick = onDeleteClick,
            )
        },
    )
}

@Composable
private fun PlaylistThumbnail(albumArt: com.amir.musicplayer.data.local.artwork.AlbumArt?) {
    if (albumArt != null) {
        AlbumThumbnail(
            albumArt = albumArt,
            size = PLAYLIST_ART_SIZE,
            cornerRadius = PLAYLIST_ART_RADIUS,
        )
    } else {
        Surface(
            modifier = Modifier.size(PLAYLIST_ART_SIZE),
            shape = RoundedCornerShape(PLAYLIST_ART_RADIUS),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PlaylistOverflowMenu(
    playlistTitle: String,
    menuExpanded: Boolean,
    onExpand: () -> Unit,
    onDismiss: () -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    Box {
        IconButton(onClick = onExpand) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = stringResource(R.string.playlists_options_cd, playlistTitle),
            )
        }
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = onDismiss,
        ) {
            DropdownMenuItem(
                text = { Text(text = stringResource(R.string.playlists_rename_action)) },
                onClick = {
                    onDismiss()
                    onRenameClick()
                },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.playlists_delete_action),
                        color = MaterialTheme.colorScheme.error,
                    )
                },
                onClick = {
                    onDismiss()
                    onDeleteClick()
                },
            )
        }
    }
}
