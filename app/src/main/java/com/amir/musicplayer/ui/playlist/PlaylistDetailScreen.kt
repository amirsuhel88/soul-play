package com.amir.musicplayer.ui.playlist

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amir.musicplayer.R
import com.amir.musicplayer.data.local.artwork.AlbumArt
import com.amir.musicplayer.ui.components.AlbumThumbnail
import com.amir.musicplayer.ui.components.TrackRow
import com.amir.musicplayer.ui.library.TrackUiModel
import com.amir.musicplayer.ui.theme.SoulPlayTheme

private val HEADER_ART_SIZE = 112.dp
private val HEADER_ART_RADIUS = 16.dp
private val SCREEN_PADDING = 16.dp
private const val CONTENT_TYPE_HEADER = "playlist_header"
private const val CONTENT_TYPE_TRACK = "playlist_track"

/** Stateful route for the playlist detail screen. */
@Composable
fun PlaylistDetailRoute(
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlaylistDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState) {
        if (uiState is PlaylistDetailUiState.Missing) {
            onBack()
        }
    }

    PlaylistDetailScreen(
        uiState = uiState,
        bottomContentPadding = bottomContentPadding,
        onBack = onBack,
        onPlayAll = viewModel::playAll,
        onShufflePlay = viewModel::shufflePlay,
        onTrackClick = viewModel::onTrackSelected,
        onToggleFavorite = viewModel::onToggleFavorite,
        onMoveTrackUp = viewModel::moveTrackUp,
        onMoveTrackDown = viewModel::moveTrackDown,
        onRemoveTrack = viewModel::removeTrack,
        onRenamePlaylist = viewModel::renamePlaylist,
        onDeletePlaylist = { viewModel.deletePlaylist(onDeleted = onBack) },
        modifier = modifier,
    )
}

/** Displays user playlist metadata, playback controls, and reorderable track list. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    uiState: PlaylistDetailUiState,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onShufflePlay: () -> Unit,
    onTrackClick: (Int) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onMoveTrackUp: (Int) -> Unit,
    onMoveTrackDown: (Int) -> Unit,
    onRemoveTrack: (Long) -> Unit,
    onRenamePlaylist: (String) -> Unit,
    onDeletePlaylist: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentState = uiState as? PlaylistDetailUiState.Content
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            PlaylistDetailTopBar(
                title = contentState?.title,
                hasContent = contentState != null,
                onBack = onBack,
                onRenameClick = { showRenameDialog = true },
                onDeleteClick = { showDeleteDialog = true },
            )
        },
    ) { innerPadding ->
        PlaylistDetailBody(
            uiState = uiState,
            bottomContentPadding = bottomContentPadding,
            onPlayAll = onPlayAll,
            onShufflePlay = onShufflePlay,
            onTrackClick = onTrackClick,
            onToggleFavorite = onToggleFavorite,
            onMoveTrackUp = onMoveTrackUp,
            onMoveTrackDown = onMoveTrackDown,
            onRemoveTrack = onRemoveTrack,
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
        )
    }

    if (showRenameDialog && contentState != null) {
        RenamePlaylistDialog(
            currentTitle = contentState.title,
            onDismiss = { showRenameDialog = false },
            onConfirm = { newTitle ->
                onRenamePlaylist(newTitle)
                showRenameDialog = false
            },
        )
    }

    if (showDeleteDialog && contentState != null) {
        DeletePlaylistDialog(
            playlistTitle = contentState.title,
            onDismiss = { showDeleteDialog = false },
            onConfirm = {
                showDeleteDialog = false
                onDeletePlaylist()
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaylistDetailTopBar(
    title: String?,
    hasContent: Boolean,
    onBack: () -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    TopAppBar(
        title = {
            Text(
                text = title ?: stringResource(R.string.library_tab_playlists),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.navigate_back_cd),
                )
            }
        },
        actions = {
            if (hasContent && title != null) {
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.playlists_options_cd, title),
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(text = stringResource(R.string.playlists_rename_action)) },
                            onClick = {
                                menuExpanded = false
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
                                menuExpanded = false
                                onDeleteClick()
                            },
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun PlaylistDetailBody(
    uiState: PlaylistDetailUiState,
    bottomContentPadding: Dp,
    onPlayAll: () -> Unit,
    onShufflePlay: () -> Unit,
    onTrackClick: (Int) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onMoveTrackUp: (Int) -> Unit,
    onMoveTrackDown: (Int) -> Unit,
    onRemoveTrack: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (uiState) {
        PlaylistDetailUiState.Loading,
        PlaylistDetailUiState.Missing,
        -> {
            Box(modifier = modifier, contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        is PlaylistDetailUiState.Content -> {
            PlaylistContentList(
                state = uiState,
                bottomContentPadding = bottomContentPadding,
                onPlayAll = onPlayAll,
                onShufflePlay = onShufflePlay,
                onTrackClick = onTrackClick,
                onToggleFavorite = onToggleFavorite,
                onMoveTrackUp = onMoveTrackUp,
                onMoveTrackDown = onMoveTrackDown,
                onRemoveTrack = onRemoveTrack,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun PlaylistContentList(
    state: PlaylistDetailUiState.Content,
    bottomContentPadding: Dp,
    onPlayAll: () -> Unit,
    onShufflePlay: () -> Unit,
    onTrackClick: (Int) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onMoveTrackUp: (Int) -> Unit,
    onMoveTrackDown: (Int) -> Unit,
    onRemoveTrack: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = bottomContentPadding + 16.dp),
    ) {
        item(key = "header", contentType = CONTENT_TYPE_HEADER) {
            PlaylistDetailHeader(
                state = state,
                onPlayAll = onPlayAll,
                onShufflePlay = onShufflePlay,
            )
            HorizontalDivider()
        }
        if (state.tracks.isEmpty()) {
            item(key = "empty") {
                CollectionEmptyMessage(
                    title = stringResource(R.string.playlists_detail_empty_title),
                    body = stringResource(R.string.playlists_detail_empty_body),
                )
            }
        } else {
            itemsIndexed(
                items = state.tracks,
                key = { _, track -> track.id },
                contentType = { _, _ -> CONTENT_TYPE_TRACK },
            ) { index, track ->
                PlaylistTrackRow(
                    track = track,
                    isPlaying = track.id == state.activeTrackId,
                    canMoveUp = index > 0,
                    canMoveDown = index < state.tracks.lastIndex,
                    onClick = { onTrackClick(index) },
                    onToggleFavorite = { onToggleFavorite(track.id) },
                    onMoveUp = { onMoveTrackUp(index) },
                    onMoveDown = { onMoveTrackDown(index) },
                    onRemove = { onRemoveTrack(track.id) },
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun PlaylistTrackRow(
    track: TrackUiModel,
    isPlaying: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Box {
        TrackRow(
            track = track,
            isPlaying = isPlaying,
            onClick = onClick,
            onToggleFavorite = onToggleFavorite,
            onMoreClick = { menuExpanded = true },
        )
        Box(modifier = Modifier.align(Alignment.BottomEnd)) {
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
            ) {
                if (canMoveUp) {
                    DropdownMenuItem(
                        text = { Text(text = stringResource(R.string.playlists_move_up)) },
                        onClick = {
                            menuExpanded = false
                            onMoveUp()
                        },
                    )
                }
                if (canMoveDown) {
                    DropdownMenuItem(
                        text = { Text(text = stringResource(R.string.playlists_move_down)) },
                        onClick = {
                            menuExpanded = false
                            onMoveDown()
                        },
                    )
                }
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.playlists_remove_track),
                            color = MaterialTheme.colorScheme.error,
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onRemove()
                    },
                )
            }
        }
    }
}

@Composable
private fun PlaylistDetailHeader(
    state: PlaylistDetailUiState.Content,
    onPlayAll: () -> Unit,
    onShufflePlay: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(SCREEN_PADDING),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlaylistHeaderArtwork(albumArt = state.albumArt)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = state.title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text =
                    pluralStringResource(
                        R.plurals.library_album_tracks_count,
                        state.tracks.size,
                        state.tracks.size,
                    ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))
            CollectionPlayActionsRow(
                enabled = state.tracks.isNotEmpty(),
                onPlayAll = onPlayAll,
                onShufflePlay = onShufflePlay,
            )
        }
    }
}

@Composable
private fun PlaylistHeaderArtwork(albumArt: AlbumArt?) {
    if (albumArt != null) {
        AlbumThumbnail(
            albumArt = albumArt,
            size = HEADER_ART_SIZE,
            cornerRadius = HEADER_ART_RADIUS,
        )
    } else {
        Surface(
            modifier = Modifier.size(HEADER_ART_SIZE),
            shape = RoundedCornerShape(HEADER_ART_RADIUS),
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

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PlaylistDetailScreenPreview() {
    SoulPlayTheme {
        PlaylistDetailScreen(
            uiState =
                PlaylistDetailUiState.Content(
                    playlistId = 1L,
                    title = "Evening Focus",
                    albumArt = AlbumArt(10L, "", "Horizon"),
                    tracks =
                        listOf(
                            TrackUiModel(
                                id = 1L,
                                title = "Midnight Echo",
                                artistName = "Neon Pulse",
                                albumTitle = "Horizon",
                                formattedDuration = "3:41",
                                albumArt = AlbumArt(10L, "", "Horizon"),
                                isFavorite = true,
                            ),
                        ),
                    activeTrackId = 1L,
                ),
            bottomContentPadding = 0.dp,
            onBack = {},
            onPlayAll = {},
            onShufflePlay = {},
            onTrackClick = {},
            onToggleFavorite = {},
            onMoveTrackUp = {},
            onMoveTrackDown = {},
            onRemoveTrack = {},
            onRenamePlaylist = {},
            onDeletePlaylist = {},
        )
    }
}
