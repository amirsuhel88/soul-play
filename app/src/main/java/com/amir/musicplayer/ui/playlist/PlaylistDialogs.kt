package com.amir.musicplayer.ui.playlist

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amir.musicplayer.R
import com.amir.musicplayer.ui.components.AlbumThumbnail
import com.amir.musicplayer.ui.library.PlaylistUiModel

/**
 * Dialog prompting the user for a new playlist name.
 */
@Composable
fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    PlaylistNameDialog(
        title = stringResource(R.string.playlists_create_title),
        confirmLabel = stringResource(R.string.playlists_create_confirm),
        initialName = "",
        onDismiss = onDismiss,
        onConfirm = onConfirm,
    )
}

/**
 * Dialog prompting the user to rename an existing playlist.
 */
@Composable
fun RenamePlaylistDialog(
    currentTitle: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    PlaylistNameDialog(
        title = stringResource(R.string.playlists_rename_title),
        confirmLabel = stringResource(R.string.playlists_save_confirm),
        initialName = currentTitle,
        onDismiss = onDismiss,
        onConfirm = onConfirm,
    )
}

@Composable
private fun PlaylistNameDialog(
    title: String,
    confirmLabel: String,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by rememberSaveable(initialName) { mutableStateOf(initialName) }
    val canConfirm = name.trim().isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(text = stringResource(R.string.playlists_name_label)) },
                placeholder = { Text(text = stringResource(R.string.playlists_name_placeholder)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name.trim()) },
                enabled = canConfirm,
            ) {
                Text(text = confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.playlists_cancel))
            }
        },
    )
}

/**
 * Confirmation dialog before permanently deleting a user playlist.
 */
@Composable
fun DeletePlaylistDialog(
    playlistTitle: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.playlists_delete_title)) },
        text = { Text(text = stringResource(R.string.playlists_delete_message, playlistTitle)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(R.string.playlists_delete_confirm),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.playlists_cancel))
            }
        },
    )
}

/**
 * Bottom sheet presenting queue and playlist actions for a selected track.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackOptionsSheet(
    trackTitle: String,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: (() -> Unit)?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
    ) {
        TrackOptionsContent(
            trackTitle = trackTitle,
            onPlayNext = onPlayNext,
            onAddToQueue = onAddToQueue,
            onAddToPlaylist = onAddToPlaylist,
        )
    }
}

@Composable
private fun TrackOptionsContent(
    trackTitle: String,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: (() -> Unit)?,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
    ) {
        Text(
            text = trackTitle,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        HorizontalDivider()
        ListItem(
            modifier = Modifier.clickable(onClick = onPlayNext),
            leadingContent = {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                    contentDescription = null,
                )
            },
            headlineContent = { Text(text = stringResource(R.string.track_action_play_next)) },
        )
        ListItem(
            modifier = Modifier.clickable(onClick = onAddToQueue),
            leadingContent = {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = null,
                )
            },
            headlineContent = { Text(text = stringResource(R.string.track_action_add_to_queue)) },
        )
        if (onAddToPlaylist != null) {
            ListItem(
                modifier = Modifier.clickable(onClick = onAddToPlaylist),
                leadingContent = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = null,
                    )
                },
                headlineContent = { Text(text = stringResource(R.string.playlists_add_to_playlist)) },
            )
        }
    }
}

/**
 * Bottom sheet allowing the user to add a track to an existing playlist or create a new one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(
    trackTitle: String,
    playlists: List<PlaylistUiModel>,
    onSelectPlaylist: (Long) -> Unit,
    onCreateNewPlaylist: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
    ) {
        AddToPlaylistSheetContent(
            trackTitle = trackTitle,
            playlists = playlists,
            onSelectPlaylist = onSelectPlaylist,
            onCreateNewPlaylist = onCreateNewPlaylist,
        )
    }
}

@Composable
private fun AddToPlaylistSheetContent(
    trackTitle: String,
    playlists: List<PlaylistUiModel>,
    onSelectPlaylist: (Long) -> Unit,
    onCreateNewPlaylist: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
    ) {
        Text(
            text = stringResource(R.string.playlists_add_to_playlist),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Text(
            text = trackTitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
        )
        Spacer(modifier = Modifier.height(8.dp))
        CreateNewPlaylistSheetRow(onClick = onCreateNewPlaylist)
        HorizontalDivider()
        LazyColumn {
            items(items = playlists, key = { it.id }) { playlist ->
                AddToPlaylistRow(
                    playlist = playlist,
                    onClick = { onSelectPlaylist(playlist.id) },
                )
            }
        }
    }
}

@Composable
private fun CreateNewPlaylistSheetRow(onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        headlineContent = {
            Text(
                text = stringResource(R.string.playlists_new_action),
                color = MaterialTheme.colorScheme.primary,
            )
        },
    )
}

@Composable
private fun AddToPlaylistRow(
    playlist: PlaylistUiModel,
    onClick: () -> Unit,
) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = {
            if (playlist.albumArt != null) {
                AlbumThumbnail(albumArt = playlist.albumArt)
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = null,
                )
            }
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
            )
        },
    )
}

/**
 * Shared Play All and Shuffle button row used in collection headers.
 */
@Composable
internal fun CollectionPlayActionsRow(
    enabled: Boolean,
    onPlayAll: () -> Unit,
    onShufflePlay: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onPlayAll, enabled = enabled) {
            Icon(imageVector = Icons.Rounded.PlayArrow, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = stringResource(R.string.library_play_all))
        }
        FilledTonalButton(onClick = onShufflePlay, enabled = enabled) {
            Icon(imageVector = Icons.Rounded.Shuffle, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = stringResource(R.string.playlists_shuffle_play))
        }
    }
}

/**
 * Shared empty state block for playlist and smart-collection detail screens.
 */
@Composable
internal fun CollectionEmptyMessage(
    title: String,
    body: String,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
