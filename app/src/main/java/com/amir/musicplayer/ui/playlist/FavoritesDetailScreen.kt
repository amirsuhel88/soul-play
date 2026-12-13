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
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amir.musicplayer.R
import com.amir.musicplayer.data.local.artwork.AlbumArt
import com.amir.musicplayer.ui.components.TrackRow
import com.amir.musicplayer.ui.library.TrackUiModel
import com.amir.musicplayer.ui.theme.SoulPlayTheme

private val HEADER_ART_SIZE = 112.dp
private val HEADER_ART_RADIUS = 16.dp
private val SCREEN_PADDING = 16.dp
private const val CONTENT_TYPE_HEADER = "favorites_header"
private const val CONTENT_TYPE_TRACK = "favorites_track"

/** Stateful route for the built-in Favorites smart playlist screen. */
@Composable
fun FavoritesDetailRoute(
    bottomContentPadding: Dp,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FavoritesDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current

    LaunchedEffect(viewModel, resources) {
        viewModel.toastEvents.collect { toast ->
            snackbarHostState.showSnackbar(
                message = resources.getString(toast.messageRes, toast.playlistTitle),
            )
        }
    }

    FavoritesDetailScreen(
        uiState = uiState,
        bottomContentPadding = bottomContentPadding,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onPlayAll = viewModel::playAll,
        onShufflePlay = viewModel::shufflePlay,
        onTrackClick = viewModel::onTrackSelected,
        onToggleFavorite = viewModel::onToggleFavorite,
        onPlayNext = viewModel::onPlayNext,
        onAddToQueue = viewModel::onAddToQueue,
        onAddTrackToPlaylist = viewModel::onAddTrackToPlaylist,
        onCreatePlaylistWithTrack = viewModel::onCreatePlaylistWithTrack,
        modifier = modifier,
    )
}

/** Displays favorited tracks with Play All, Shuffle, Queue, and Add-to-Playlist actions. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesDetailScreen(
    uiState: FavoritesDetailUiState,
    bottomContentPadding: Dp,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onShufflePlay: () -> Unit,
    onTrackClick: (Int) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onAddTrackToPlaylist: (playlistId: Long, playlistTitle: String, trackId: Long) -> Unit,
    onCreatePlaylistWithTrack: (title: String, trackId: Long) -> Unit,
    modifier: Modifier = Modifier,
    onPlayNext: (Long) -> Unit = {},
    onAddToQueue: (Long) -> Unit = {},
) {
    val content = uiState as? FavoritesDetailUiState.Content
    var optionsTrack by remember { mutableStateOf<TrackUiModel?>(null) }
    var addingTrack by remember { mutableStateOf<TrackUiModel?>(null) }
    var pendingTrackForNewPlaylist by remember { mutableStateOf<TrackUiModel?>(null) }

    FavoritesDetailScaffold(
        uiState = uiState,
        bottomContentPadding = bottomContentPadding,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onPlayAll = onPlayAll,
        onShufflePlay = onShufflePlay,
        onTrackClick = onTrackClick,
        onToggleFavorite = onToggleFavorite,
        onTrackMoreClick = { track -> optionsTrack = track },
        modifier = modifier,
    )

    optionsTrack?.let { track ->
        TrackOptionsSheet(
            trackTitle = track.title,
            onPlayNext = {
                onPlayNext(track.id)
                optionsTrack = null
            },
            onAddToQueue = {
                onAddToQueue(track.id)
                optionsTrack = null
            },
            onAddToPlaylist = {
                optionsTrack = null
                addingTrack = track
            },
            onDismiss = { optionsTrack = null },
        )
    }

    FavoritesDetailDialogs(
        playlists = content?.playlists.orEmpty(),
        addingTrack = addingTrack,
        pendingTrackForNewPlaylist = pendingTrackForNewPlaylist,
        onAddTrackToPlaylist = onAddTrackToPlaylist,
        onCreatePlaylistWithTrack = onCreatePlaylistWithTrack,
        onDismissAdd = { addingTrack = null },
        onStartCreate = { track ->
            addingTrack = null
            pendingTrackForNewPlaylist = track
        },
        onDismissCreate = { pendingTrackForNewPlaylist = null },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FavoritesDetailScaffold(
    uiState: FavoritesDetailUiState,
    bottomContentPadding: Dp,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onShufflePlay: () -> Unit,
    onTrackClick: (Int) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onTrackMoreClick: (TrackUiModel) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = bottomContentPadding),
            )
        },
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.playlists_favorites_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.navigate_back_cd),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        FavoritesDetailBody(
            uiState = uiState,
            bottomContentPadding = bottomContentPadding,
            onPlayAll = onPlayAll,
            onShufflePlay = onShufflePlay,
            onTrackClick = onTrackClick,
            onToggleFavorite = onToggleFavorite,
            onTrackMoreClick = onTrackMoreClick,
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
        )
    }
}

@Composable
private fun FavoritesDetailDialogs(
    playlists: List<com.amir.musicplayer.ui.library.PlaylistUiModel>,
    addingTrack: TrackUiModel?,
    pendingTrackForNewPlaylist: TrackUiModel?,
    onAddTrackToPlaylist: (playlistId: Long, playlistTitle: String, trackId: Long) -> Unit,
    onCreatePlaylistWithTrack: (title: String, trackId: Long) -> Unit,
    onDismissAdd: () -> Unit,
    onStartCreate: (TrackUiModel) -> Unit,
    onDismissCreate: () -> Unit,
) {
    addingTrack?.let { track ->
        AddToPlaylistSheet(
            trackTitle = track.title,
            playlists = playlists,
            onSelectPlaylist = { playlistId ->
                val title = playlists.firstOrNull { it.id == playlistId }?.title.orEmpty()
                onAddTrackToPlaylist(playlistId, title, track.id)
                onDismissAdd()
            },
            onCreateNewPlaylist = { onStartCreate(track) },
            onDismiss = onDismissAdd,
        )
    }

    pendingTrackForNewPlaylist?.let { track ->
        CreatePlaylistDialog(
            onDismiss = onDismissCreate,
            onConfirm = { title ->
                onCreatePlaylistWithTrack(title, track.id)
                onDismissCreate()
            },
        )
    }
}

@Composable
private fun FavoritesDetailBody(
    uiState: FavoritesDetailUiState,
    bottomContentPadding: Dp,
    onPlayAll: () -> Unit,
    onShufflePlay: () -> Unit,
    onTrackClick: (Int) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onTrackMoreClick: (TrackUiModel) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (uiState) {
        FavoritesDetailUiState.Loading -> {
            Box(modifier = modifier, contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        is FavoritesDetailUiState.Content -> {
            FavoritesContentList(
                state = uiState,
                bottomContentPadding = bottomContentPadding,
                onPlayAll = onPlayAll,
                onShufflePlay = onShufflePlay,
                onTrackClick = onTrackClick,
                onToggleFavorite = onToggleFavorite,
                onTrackMoreClick = onTrackMoreClick,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun FavoritesContentList(
    state: FavoritesDetailUiState.Content,
    bottomContentPadding: Dp,
    onPlayAll: () -> Unit,
    onShufflePlay: () -> Unit,
    onTrackClick: (Int) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onTrackMoreClick: (TrackUiModel) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = bottomContentPadding + 16.dp),
    ) {
        item(key = "header", contentType = CONTENT_TYPE_HEADER) {
            FavoritesHeader(
                trackCount = state.tracks.size,
                onPlayAll = onPlayAll,
                onShufflePlay = onShufflePlay,
            )
            HorizontalDivider()
        }
        if (state.tracks.isEmpty()) {
            item(key = "empty") {
                CollectionEmptyMessage(
                    title = stringResource(R.string.playlists_favorites_empty_title),
                    body = stringResource(R.string.playlists_favorites_empty_body),
                )
            }
        } else {
            itemsIndexed(
                items = state.tracks,
                key = { _, track -> track.id },
                contentType = { _, _ -> CONTENT_TYPE_TRACK },
            ) { index, track ->
                TrackRow(
                    track = track,
                    isPlaying = track.id == state.activeTrackId,
                    onClick = { onTrackClick(index) },
                    onToggleFavorite = { onToggleFavorite(track.id) },
                    onMoreClick = { onTrackMoreClick(track) },
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun FavoritesHeader(
    trackCount: Int,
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
        Surface(
            modifier = Modifier.size(HEADER_ART_SIZE),
            shape = RoundedCornerShape(HEADER_ART_RADIUS),
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(48.dp),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.playlists_favorites_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text =
                    pluralStringResource(
                        R.plurals.library_album_tracks_count,
                        trackCount,
                        trackCount,
                    ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))
            CollectionPlayActionsRow(
                enabled = trackCount > 0,
                onPlayAll = onPlayAll,
                onShufflePlay = onShufflePlay,
            )
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun FavoritesDetailScreenPreview() {
    SoulPlayTheme {
        FavoritesDetailScreen(
            uiState =
                FavoritesDetailUiState.Content(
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
                    playlists = emptyList(),
                    activeTrackId = 1L,
                ),
            bottomContentPadding = 0.dp,
            snackbarHostState = remember { SnackbarHostState() },
            onBack = {},
            onPlayAll = {},
            onShufflePlay = {},
            onTrackClick = {},
            onToggleFavorite = {},
            onAddTrackToPlaylist = { _, _, _ -> },
            onCreatePlaylistWithTrack = { _, _ -> },
        )
    }
}
