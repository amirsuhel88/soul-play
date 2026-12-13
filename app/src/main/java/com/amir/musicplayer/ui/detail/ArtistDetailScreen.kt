package com.amir.musicplayer.ui.detail

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import com.amir.musicplayer.ui.components.TrackRow
import com.amir.musicplayer.ui.library.TrackUiModel
import com.amir.musicplayer.ui.playlist.TrackOptionsSheet
import com.amir.musicplayer.ui.theme.SoulPlayTheme

private const val CONTENT_TYPE_HEADER = "header"
private const val CONTENT_TYPE_TRACK = "track"

/** Stateful route for the artist detail screen. */
@Composable
fun ArtistDetailRoute(
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ArtistDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ArtistDetailScreen(
        uiState = uiState,
        bottomContentPadding = bottomContentPadding,
        onBack = onBack,
        onPlayAll = viewModel::playAll,
        onTrackClick = viewModel::onTrackSelected,
        onToggleFavorite = viewModel::onToggleFavorite,
        onPlayNext = viewModel::onPlayNext,
        onAddToQueue = viewModel::onAddToQueue,
        modifier = modifier,
    )
}

/** Displays artist summary and playable tracks. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistDetailScreen(
    uiState: ArtistDetailUiState,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onTrackClick: (Int) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onPlayNext: (Long) -> Unit = {},
    onAddToQueue: (Long) -> Unit = {},
) {
    var optionsTrack by remember { mutableStateOf<TrackUiModel?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            ArtistDetailTopBar(
                artistName = (uiState as? ArtistDetailUiState.Content)?.artistName,
                onBack = onBack,
            )
        },
    ) { innerPadding ->
        ArtistDetailBody(
            uiState = uiState,
            bottomContentPadding = bottomContentPadding,
            onPlayAll = onPlayAll,
            onTrackClick = onTrackClick,
            onToggleFavorite = onToggleFavorite,
            onTrackMoreClick = { track -> optionsTrack = track },
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
        )
    }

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
            onAddToPlaylist = null,
            onDismiss = { optionsTrack = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArtistDetailTopBar(
    artistName: String?,
    onBack: () -> Unit,
) {
    TopAppBar(
        title = {
            val resolved =
                artistName?.ifBlank { stringResource(R.string.unknown_artist) }
                    ?: stringResource(R.string.library_tab_artists)
            Text(text = resolved, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.navigate_back_cd),
                )
            }
        },
    )
}

@Composable
private fun ArtistDetailBody(
    uiState: ArtistDetailUiState,
    bottomContentPadding: Dp,
    onPlayAll: () -> Unit,
    onTrackClick: (Int) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onTrackMoreClick: (TrackUiModel) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (uiState) {
        ArtistDetailUiState.Loading -> {
            Box(modifier = modifier, contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        is ArtistDetailUiState.Content -> {
            LazyColumn(
                modifier = modifier,
                contentPadding = PaddingValues(bottom = bottomContentPadding + 16.dp),
            ) {
                item(key = "artist_header_${uiState.artistId}", contentType = CONTENT_TYPE_HEADER) {
                    ArtistHeader(state = uiState, onPlayAll = onPlayAll)
                }
                itemsIndexed(
                    items = uiState.tracks,
                    key = { _, item -> item.id },
                    contentType = { _, _ -> CONTENT_TYPE_TRACK },
                ) { index, track ->
                    TrackRow(
                        track = track,
                        isPlaying = track.id == uiState.activeTrackId,
                        onClick = { onTrackClick(index) },
                        onToggleFavorite = { onToggleFavorite(track.id) },
                        onMoreClick = { onTrackMoreClick(track) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun ArtistHeader(
    state: ArtistDetailUiState.Content,
    onPlayAll: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = state.artistName.ifBlank { stringResource(R.string.unknown_artist) },
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val albumsLabel =
                pluralStringResource(
                    R.plurals.library_artist_albums_count,
                    state.albumCount,
                    state.albumCount,
                )
            val tracksLabel =
                pluralStringResource(
                    R.plurals.library_artist_tracks_count,
                    state.tracks.size,
                    state.tracks.size,
                )
            Text(
                text = "$albumsLabel · $tracksLabel",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Button(
            onClick = onPlayAll,
            enabled = state.tracks.isNotEmpty(),
        ) {
            Icon(imageVector = Icons.Rounded.PlayArrow, contentDescription = null)
            Spacer(modifier = Modifier.width(4.dp))
            Text(text = stringResource(R.string.library_play_all))
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large Font", fontScale = 2.0f)
@Composable
private fun ArtistDetailScreenPreview() {
    SoulPlayTheme {
        ArtistDetailScreen(
            uiState =
                ArtistDetailUiState.Content(
                    artistId = 10L,
                    artistName = "Aether",
                    albumCount = 2,
                    tracks =
                        listOf(
                            TrackUiModel(
                                id = 1L,
                                title = "Aurora",
                                artistName = "Aether",
                                albumTitle = "Midnight Horizons",
                                formattedDuration = "3:42",
                                albumArt = AlbumArt(1L, "", "Midnight Horizons"),
                                isFavorite = false,
                            ),
                        ),
                    activeTrackId = null,
                ),
            bottomContentPadding = 0.dp,
            onBack = {},
            onPlayAll = {},
            onTrackClick = {},
            onToggleFavorite = {},
        )
    }
}
